package com.twiggy.genie.mcp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.auth.AuthenticatedUser;
import com.twiggy.genie.cart.CartDtos.CartView;
import com.twiggy.genie.mcp.McpToolExecutor.ToolExecutionResult;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

class McpControllerTest {

	private final ObjectMapper objectMapper = new ObjectMapper();
	private McpToolRegistry registry;
	private McpToolExecutor executor;
	private McpController controller;
	private AuthenticatedUser user;

	@BeforeEach
	void setUp() {
		registry = new McpToolRegistry();
		executor = mock(McpToolExecutor.class);
		controller = new McpController(registry, executor, objectMapper);
		user = new AuthenticatedUser(UUID.randomUUID(), "user@example.com", false);
	}

	@Test
	void initializeReturnsCapabilitiesAndSessionHeader() throws Exception {
		String body = """
				{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"test","version":"1.0"}}}
				""";
		ResponseEntity<String> response = controller.handlePost(user, MediaType.APPLICATION_JSON_VALUE, null, body);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(response.getHeaders().getFirst(McpController.MCP_SESSION_HEADER)).startsWith("mcp_");
		JsonNode root = objectMapper.readTree(response.getBody());
		assertThat(root.path("result").path("protocolVersion").asText()).isEqualTo("2025-03-26");
		assertThat(root.path("result").path("serverInfo").path("name").asText()).isEqualTo("twiggy-genie");
	}

	@Test
	void toolsListReturnsAllEightRequiredToolsWithSchemas() throws Exception {
		String body = """
				{"jsonrpc":"2.0","id":2,"method":"tools/list"}
				""";
		ResponseEntity<String> response = controller.handlePost(user, MediaType.APPLICATION_JSON_VALUE, "mcp_1", body);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		JsonNode tools = objectMapper.readTree(response.getBody()).path("result").path("tools");
		assertThat(tools).hasSize(8);

		List<String> names = new java.util.ArrayList<>();
		for (JsonNode tool : tools) {
			names.add(tool.path("name").asText());
			assertThat(tool.path("inputSchema").path("type").asText()).isEqualTo("object");
			assertThat(tool.path("outputSchema").path("type").asText()).isEqualTo("object");
		}
		assertThat(names).containsExactly(
				"search_restaurants",
				"get_menu",
				"add_to_cart",
				"view_cart",
				"preview_order",
				"place_order",
				"track_order",
				"cancel_order");
	}

	@Test
	void toolsCallSupportsJsonAndSseAcceptHeaders() throws Exception {
		CartView cart = new CartView("R001", "Chaat Hub 1", true, List.of(), 0, BigDecimal.ZERO, 0, false);
		when(executor.execute(user.userId(), "view_cart", Map.of())).thenReturn(ToolExecutionResult.ok(cart, cart));

		String body = """
				{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"view_cart","arguments":{}}}
				""";

		ResponseEntity<String> jsonRes = controller.handlePost(user, MediaType.APPLICATION_JSON_VALUE, "mcp_1", body);
		assertThat(jsonRes.getStatusCode()).isEqualTo(HttpStatus.OK);
		JsonNode result = objectMapper.readTree(jsonRes.getBody()).path("result");
		assertThat(result.path("isError").asBoolean()).isFalse();
		assertThat(result.path("structuredContent").path("restaurantId").asText()).isEqualTo("R001");

		ResponseEntity<String> sseRes = controller.handlePost(user, MediaType.TEXT_EVENT_STREAM_VALUE, "mcp_1", body);
		assertThat(sseRes.getHeaders().getContentType()).isNotNull();
		assertThat(sseRes.getHeaders().getContentType().isCompatibleWith(MediaType.TEXT_EVENT_STREAM)).isTrue();
		assertThat(sseRes.getBody()).startsWith("event: message\ndata: ").endsWith("\n\n");
	}

	@Test
	void handlesNotificationsErrorsAndHttpMethodsPerSpec() throws Exception {
		ResponseEntity<String> notif = controller.handlePost(
				user, MediaType.APPLICATION_JSON_VALUE, "mcp_1",
				"{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}");
		assertThat(notif.getStatusCode()).isEqualTo(HttpStatus.ACCEPTED);

		ResponseEntity<String> unknownTool = controller.handlePost(
				user, MediaType.APPLICATION_JSON_VALUE, "mcp_1",
				"{\"jsonrpc\":\"2.0\",\"id\":4,\"method\":\"tools/call\",\"params\":{\"name\":\"hack_db\"}}");
		assertThat(objectMapper.readTree(unknownTool.getBody()).path("error").path("code").asInt()).isEqualTo(-32602);

		ResponseEntity<String> unknownMethod = controller.handlePost(
				user, MediaType.APPLICATION_JSON_VALUE, "mcp_1",
				"{\"jsonrpc\":\"2.0\",\"id\":5,\"method\":\"resources/read\"}");
		assertThat(objectMapper.readTree(unknownMethod.getBody()).path("error").path("code").asInt()).isEqualTo(-32601);

		assertThat(controller.handleGet().getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
		assertThat(controller.handleDelete().getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
	}
}
