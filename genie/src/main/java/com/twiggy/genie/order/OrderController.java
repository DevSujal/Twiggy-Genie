package com.twiggy.genie.order;

import com.twiggy.genie.auth.AuthenticatedUser;
import com.twiggy.genie.cart.CartDtos.OrderPreviewResponse;
import com.twiggy.genie.cart.CartService;
import com.twiggy.genie.order.OrderDtos.OrderView;
import com.twiggy.genie.order.OrderDtos.PlaceOrderRequest;
import com.twiggy.genie.order.OrderDtos.PreviewOrderRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

	private final CartService cartService;
	private final OrderService orderService;

	public OrderController(CartService cartService, OrderService orderService) {
		this.cartService = cartService;
		this.orderService = orderService;
	}

	@PostMapping("/preview")
	public OrderPreviewResponse previewOrder(
			@AuthenticationPrincipal AuthenticatedUser currentUser,
			@Valid @RequestBody(required = false) PreviewOrderRequest request) {
		String address = request == null ? null : request.deliveryAddress();
		return cartService.previewOrder(currentUser.userId(), address);
	}

	@PostMapping
	public ResponseEntity<OrderView> placeOrder(
			@AuthenticationPrincipal AuthenticatedUser currentUser,
			@Valid @RequestBody PlaceOrderRequest request) {
		boolean confirmHighValue = Boolean.TRUE.equals(request.confirmHighValue());
		OrderView created = orderService.placeOrder(
				currentUser.userId(),
				request.confirmationId(),
				confirmHighValue,
				request.deliveryAddress());
		return ResponseEntity.status(HttpStatus.CREATED).body(created);
	}

	@GetMapping
	public List<OrderView> listOrders(@AuthenticationPrincipal AuthenticatedUser currentUser) {
		return orderService.listOrders(currentUser.userId());
	}

	@GetMapping("/{orderId}")
	public OrderView trackOrder(
			@AuthenticationPrincipal AuthenticatedUser currentUser,
			@PathVariable String orderId) {
		return orderService.trackOrder(currentUser.userId(), orderId);
	}

	@PostMapping("/{orderId}/cancel")
	public OrderView cancelOrder(
			@AuthenticationPrincipal AuthenticatedUser currentUser,
			@PathVariable String orderId) {
		return orderService.cancelOrder(currentUser.userId(), orderId);
	}
}
