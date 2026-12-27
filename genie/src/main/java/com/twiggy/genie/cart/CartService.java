package com.twiggy.genie.cart;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.cart.CartDtos.CartItemView;
import com.twiggy.genie.cart.CartDtos.CartView;
import com.twiggy.genie.cart.CartDtos.OrderPreviewResponse;
import com.twiggy.genie.catalog.DishEntity;
import com.twiggy.genie.catalog.DishRepository;
import com.twiggy.genie.catalog.EtaCalculator;
import com.twiggy.genie.catalog.PromptInjectionSanitizer;
import com.twiggy.genie.catalog.RestaurantEntity;
import com.twiggy.genie.config.AppCommerceProperties;
import com.twiggy.genie.order.CommerceExceptions.GuardrailViolationException;
import com.twiggy.genie.order.CommerceExceptions.ResourceNotFoundException;
import com.twiggy.genie.order.GuardrailValidator;
import com.twiggy.genie.profile.UserEntity;
import com.twiggy.genie.profile.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartService {

	private static final Logger log = LoggerFactory.getLogger(CartService.class);

	private final CartRepository cartRepository;
	private final CartItemRepository cartItemRepository;
	private final OrderConfirmationRepository confirmationRepository;
	private final DishRepository dishRepository;
	private final UserRepository userRepository;
	private final GuardrailValidator guardrailValidator;
	private final EtaCalculator etaCalculator;
	private final PromptInjectionSanitizer sanitizer;
	private final AppCommerceProperties commerceProperties;
	private final ObjectMapper objectMapper;

	public CartService(
			CartRepository cartRepository,
			CartItemRepository cartItemRepository,
			OrderConfirmationRepository confirmationRepository,
			DishRepository dishRepository,
			UserRepository userRepository,
			GuardrailValidator guardrailValidator,
			EtaCalculator etaCalculator,
			PromptInjectionSanitizer sanitizer,
			AppCommerceProperties commerceProperties,
			ObjectMapper objectMapper) {
		this.cartRepository = cartRepository;
		this.cartItemRepository = cartItemRepository;
		this.confirmationRepository = confirmationRepository;
		this.dishRepository = dishRepository;
		this.userRepository = userRepository;
		this.guardrailValidator = guardrailValidator;
		this.etaCalculator = etaCalculator;
		this.sanitizer = sanitizer;
		this.commerceProperties = commerceProperties;
		this.objectMapper = objectMapper;
	}

	@Transactional
	public CartView addToCart(UUID userId, String dishId, int quantity, String notes, boolean clearIfDifferentRestaurant) {
		if (quantity <= 0) {
			throw new IllegalArgumentException("quantity must be at least 1");
		}
		UserEntity user = requireUser(userId);
		DishEntity dish = dishRepository.findById(dishId.trim())
				.orElseThrow(() -> new ResourceNotFoundException("Dish not found: " + dishId));

		// Deterministic M5 guardrails: open restaurant, diet, allergens
		guardrailValidator.assertDishAllowedForUser(dish, user);

		CartEntity cart = getOrCreateCart(user);
		RestaurantEntity targetRestaurant = dish.getRestaurant();

		if (cart.getRestaurant() != null && !cart.getRestaurant().getId().equals(targetRestaurant.getId())) {
			List<CartItemEntity> existingItems = cartItemRepository.findByCartIdAndUserIdOrderByCreatedAtAsc(cart.getId(), userId);
			if (!existingItems.isEmpty()) {
				if (!clearIfDifferentRestaurant) {
					throw new GuardrailViolationException(
							"MIXED_RESTAURANT",
							"Your cart currently contains items from " + cart.getRestaurant().getName()
									+ " (" + cart.getRestaurant().getId() + "). Clear the cart or pass clearIfDifferentRestaurant=true before adding from "
									+ targetRestaurant.getName() + ".",
							HttpStatus.CONFLICT);
				}
				cartItemRepository.deleteByCartIdAndUserId(cart.getId(), userId);
			}
		}

		cart.setRestaurant(targetRestaurant);
		cart.setUpdatedAt(Instant.now());
		cartRepository.save(cart);

		Optional<CartItemEntity> existingOpt = cartItemRepository.findByCartIdAndDishIdAndUserId(cart.getId(), dish.getId(), userId);
		if (existingOpt.isPresent()) {
			CartItemEntity existing = existingOpt.get();
			existing.setQuantity(existing.getQuantity() + quantity);
			existing.setUnitPrice(dish.getPrice());
			if (notes != null) {
				existing.setNotes(notes.trim());
			}
			cartItemRepository.save(existing);
		} else {
			CartItemEntity item = new CartItemEntity(
					UUID.randomUUID(),
					cart,
					user,
					dish,
					quantity,
					dish.getPrice(),
					notes == null ? null : notes.trim());
			cartItemRepository.save(item);
		}

		CartView view = buildCartView(cart, user);
		log.info("Added to cart: userId={}, restaurantId={}, dishId={}, qty={}, subtotal={}",
				userId, targetRestaurant.getId(), dish.getId(), quantity, view.subtotal());
		return view;
	}

	@Transactional
	public CartView updateCartItem(UUID userId, String dishId, int quantity, String notes) {
		UserEntity user = requireUser(userId);
		CartEntity cart = getOrCreateCart(user);
		CartItemEntity item = cartItemRepository.findByCartIdAndDishIdAndUserId(cart.getId(), dishId.trim(), userId)
				.orElseThrow(() -> new ResourceNotFoundException("Dish not in cart: " + dishId));

		if (quantity <= 0) {
			cartItemRepository.delete(item);
		} else {
			guardrailValidator.assertDishAllowedForUser(item.getDish(), user);
			item.setQuantity(quantity);
			item.setUnitPrice(item.getDish().getPrice());
			if (notes != null) {
				item.setNotes(notes.trim());
			}
			cartItemRepository.save(item);
		}

		List<CartItemEntity> remaining = cartItemRepository.findByCartIdAndUserIdOrderByCreatedAtAsc(cart.getId(), userId);
		if (remaining.isEmpty()) {
			cart.setRestaurant(null);
		}
		cart.setUpdatedAt(Instant.now());
		cartRepository.save(cart);
		CartView view = buildCartView(cart, user);
		log.info("Cart item updated: userId={}, dishId={}, qty={}, subtotal={}",
				userId, item.getDish().getId(), quantity, view.subtotal());
		return view;
	}

	@Transactional
	public CartView removeCartItem(UUID userId, String dishId) {
		return updateCartItem(userId, dishId, 0, null);
	}

	@Transactional
	public CartView clearCart(UUID userId) {
		UserEntity user = requireUser(userId);
		CartEntity cart = getOrCreateCart(user);
		cartItemRepository.deleteByCartIdAndUserId(cart.getId(), userId);
		cart.setRestaurant(null);
		cart.setUpdatedAt(Instant.now());
		cartRepository.save(cart);
		log.info("Cart cleared: userId={}", userId);
		return buildCartView(cart, user);
	}

	@Transactional(readOnly = true)
	public CartView viewCart(UUID userId) {
		UserEntity user = requireUser(userId);
		Optional<CartEntity> cartOpt = cartRepository.findByUserId(userId);
		if (cartOpt.isEmpty()) {
			return emptyCartView();
		}
		return buildCartView(cartOpt.get(), user);
	}

	@Transactional
	public OrderPreviewResponse previewOrder(UUID userId, String deliveryAddressOverride) {
		UserEntity user = requireUser(userId);
		CartEntity cart = cartRepository.findByUserId(userId)
				.orElseThrow(() -> new GuardrailViolationException("EMPTY_CART", "Your cart is empty.", HttpStatus.BAD_REQUEST));
		List<CartItemEntity> items = cartItemRepository.findByCartIdAndUserIdOrderByCreatedAtAsc(cart.getId(), userId);
		if (items.isEmpty() || cart.getRestaurant() == null) {
			throw new GuardrailViolationException("EMPTY_CART", "Your cart is empty.", HttpStatus.BAD_REQUEST);
		}

		// Re-validate every item and restaurant open status before issuing confirmation ID
		guardrailValidator.assertRestaurantOpen(cart.getRestaurant());
		for (CartItemEntity item : items) {
			guardrailValidator.assertDishAllowedForUser(item.getDish(), user);
		}

		CartView cartView = buildCartView(cart, user);
		BigDecimal totalAmount = cartView.subtotal();
		boolean requiresReconfirmation = guardrailValidator.requiresReconfirmation(totalAmount);
		String reconfirmationMessage = requiresReconfirmation
				? "Order total ₹" + totalAmount.toPlainString() + " exceeds ₹"
						+ commerceProperties.getReconfirmationThreshold().toPlainString()
						+ ". Explicit re-confirmation is required before placing this order."
				: null;

		long ttlSeconds = Math.max(30L, commerceProperties.getConfirmationTtlSeconds());
		Instant expiresAt = Instant.now().plusSeconds(ttlSeconds);
		String confirmationId = "cfm_" + UUID.randomUUID().toString().replace("-", "");
		String deliveryAddress = (deliveryAddressOverride != null && !deliveryAddressOverride.isBlank())
				? deliveryAddressOverride.trim()
				: user.getAddress();

		String snapshotJson = serializeSnapshot(cartView, deliveryAddress);
		OrderConfirmationEntity confirmation = new OrderConfirmationEntity(
				confirmationId,
				user,
				snapshotJson,
				totalAmount,
				requiresReconfirmation,
				expiresAt);
		confirmationRepository.save(confirmation);
		log.info("Order preview created: userId={}, confirmationId={}, total={}, requiresReconfirmation={}, expiresAt={}",
				userId, confirmationId, totalAmount, requiresReconfirmation, expiresAt);

		return new OrderPreviewResponse(
				confirmationId,
				expiresAt,
				ttlSeconds,
				requiresReconfirmation,
				reconfirmationMessage,
				deliveryAddress,
				cartView,
				totalAmount);
	}

	private CartEntity getOrCreateCart(UserEntity user) {
		return cartRepository.findByUserId(user.getId())
				.orElseGet(() -> cartRepository.save(new CartEntity(UUID.randomUUID(), user, null)));
	}

	private CartView buildCartView(CartEntity cart, UserEntity user) {
		List<CartItemEntity> items = cartItemRepository.findByCartIdAndUserIdOrderByCreatedAtAsc(cart.getId(), user.getId());
		if (items.isEmpty()) {
			return emptyCartView();
		}

		List<CartItemView> itemViews = items.stream()
				.map(item -> {
					DishEntity d = item.getDish();
					BigDecimal unitPrice = d.getPrice();
					BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(item.getQuantity()));
					return new CartItemView(
							d.getId(),
							sanitizer.sanitize(d.getName()),
							d.getVegType(),
							Boolean.TRUE.equals(d.getJainFriendly()),
							d.getSpiceLevel(),
							List.copyOf(d.getAllergens()),
							item.getQuantity(),
							unitPrice,
							lineTotal,
							item.getNotes());
				})
				.toList();

		BigDecimal subtotal = itemViews.stream()
				.map(CartItemView::lineTotal)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		int itemCount = itemViews.stream().mapToInt(CartItemView::quantity).sum();
		int maxPrep = items.stream().mapToInt(i -> i.getDish().getPrepMinutes()).max().orElse(15);

		RestaurantEntity restaurant = cart.getRestaurant();
		int eta = etaCalculator.estimateDeliveryEtaMinutes(maxPrep, restaurant, user.getCity());
		boolean requiresReconfirm = guardrailValidator.requiresReconfirmation(subtotal);

		return new CartView(
				restaurant == null ? null : restaurant.getId(),
				restaurant == null ? null : sanitizer.sanitize(restaurant.getName()),
				restaurant == null ? null : Boolean.TRUE.equals(restaurant.getIsOpen()),
				itemViews,
				itemCount,
				subtotal,
				eta,
				requiresReconfirm);
	}

	private static CartView emptyCartView() {
		return new CartView(null, null, null, List.of(), 0, BigDecimal.ZERO, 0, false);
	}

	private UserEntity requireUser(UUID userId) {
		return userRepository.findById(userId)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));
	}

	private String serializeSnapshot(CartView cartView, String deliveryAddress) {
		try {
			return objectMapper.writeValueAsString(new PreviewSnapshot(cartView, deliveryAddress));
		} catch (JsonProcessingException ex) {
			throw new IllegalStateException("Failed to serialize order confirmation snapshot", ex);
		}
	}

	private record PreviewSnapshot(CartView cart, String deliveryAddress) {
	}
}
