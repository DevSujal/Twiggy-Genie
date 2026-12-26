package com.twiggy.genie.cart;

import com.twiggy.genie.auth.AuthenticatedUser;
import com.twiggy.genie.cart.CartDtos.AddToCartRequest;
import com.twiggy.genie.cart.CartDtos.CartView;
import com.twiggy.genie.cart.CartDtos.UpdateCartItemRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cart")
public class CartController {

	private final CartService cartService;

	public CartController(CartService cartService) {
		this.cartService = cartService;
	}

	@GetMapping
	public CartView viewCart(@AuthenticationPrincipal AuthenticatedUser currentUser) {
		return cartService.viewCart(currentUser.userId());
	}

	@PostMapping("/items")
	public CartView addItem(
			@AuthenticationPrincipal AuthenticatedUser currentUser,
			@Valid @RequestBody AddToCartRequest request) {
		int qty = request.quantity() == null ? 1 : request.quantity();
		boolean clearIfDifferent = Boolean.TRUE.equals(request.clearIfDifferentRestaurant());
		return cartService.addToCart(currentUser.userId(), request.dishId(), qty, request.notes(), clearIfDifferent);
	}

	@PatchMapping("/items/{dishId}")
	public CartView updateItem(
			@AuthenticationPrincipal AuthenticatedUser currentUser,
			@PathVariable String dishId,
			@Valid @RequestBody UpdateCartItemRequest request) {
		int qty = request.quantity() == null ? 1 : request.quantity();
		return cartService.updateCartItem(currentUser.userId(), dishId, qty, request.notes());
	}

	@DeleteMapping("/items/{dishId}")
	public CartView removeItem(
			@AuthenticationPrincipal AuthenticatedUser currentUser,
			@PathVariable String dishId) {
		return cartService.removeCartItem(currentUser.userId(), dishId);
	}

	@DeleteMapping
	public CartView clearCart(@AuthenticationPrincipal AuthenticatedUser currentUser) {
		return cartService.clearCart(currentUser.userId());
	}
}
