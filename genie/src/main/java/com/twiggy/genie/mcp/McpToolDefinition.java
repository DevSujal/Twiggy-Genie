package com.twiggy.genie.mcp;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record McpToolDefinition(
		String name,
		String description,
		Map<String, Object> inputSchema,
		Map<String, Object> outputSchema) {
}
