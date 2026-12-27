package com.twiggy.genie.order;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.cart.CartDtos.CartItemView;
import com.twiggy.genie.cart.CartDtos.CartView;
import com.twiggy.genie.cart.CartEntity;
import com.twiggy.genie.cart.CartItemRepository;
import com.twiggy.genie.cart.CartRepository;
import com.twiggy.genie.cart.OrderConfirmationEntity;
import com.twiggy.genie.cart.OrderConfirmationRepository;
import com.twiggy.genie.catalog.DishEntity;
import com.twiggy.genie.catalog.DishRepository;
import com.twiggy.genie.catalog.PromptInjectionSanitizer;
import com.twiggy.genie.catalog.RestaurantEntity;
import com.twiggy.genie.catalog.RestaurantRepository;
import com.twiggy.genie.order.CommerceExceptions.GuardrailViolationException;
import com.twiggy.genie.order.CommerceExceptions.ResourceNotFoundException;
import com.twiggy.genie.order.OrderDtos.OrderItemView;
import com.twiggy.genie.order.OrderDtos.OrderView;
import com.twiggy.genie.profile.UserEntity;
import com.twiggy.genie.profile.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

	private static final Logger log = LoggerFactory.getLogger(OrderService.class);

	private static final Set<OrderStatus> CANCELLABLE = Set.of(
			OrderStatus.PLACED, OrderStatus.ACCEPTED, OrderStatus.PREPARING);

	private final OrderRepository orderRepository;
	private final OrderItemRepository orderItemRepository;
	private final OrderConfirmationRepository confirmationRepository;
	private final CartRepository cartRepository;
	private final CartItemRepository cartItemRepository;
	private final RestaurantRepository restaurantRepository;
	private final DishRepository dishRepository;
	private final UserRepository userRepository;
	private final GuardrailValidator guardrailValidator;
	private final PromptInjectionSanitizer sanitizer;
	private final ObjectMapper objectMapper;

	public OrderService(
			OrderRepository orderRepository,
			OrderItemRepository orderItemRepository,
			OrderConfirmationRepository confirmationRepository,
			CartRepository cartRepository,
			CartItemRepository cartItemRepository,
			RestaurantRepository restaurantRepository,
			DishRepository dishRepository,
			UserRepository userRepository,
			GuardrailValidator guardrailValidator,
			PromptInjectionSanitizer sanitizer,
			ObjectMapper objectMapper) {
		this.orderRepository = orderRepository;
		this.orderItemRepository = orderItemRepository;
		this.confirmationRepository = confirmationRepository;
		this.cartRepository = cartRepository;
		this.cartItemRepository = cartItemRepository;
		this.restaurantRepository = restaurantRepository;
		this.dishRepository = dishRepository;
		this.userRepository = userRepository;
		this.guardrailValidator = guardrailValidator;
		this.sanitizer = sanitizer;
		this.objectMapper = objectMapper;
	}

	@Transactional
	public OrderView placeOrder(
			UUID userId,
			String confirmationId,
			boolean confirmHighValue,
			String deliveryAddressOverride) {
		if (confirmationId == null || confirmationId.isBlank()) {
			throw new GuardrailViolationException(
					"CONFIRMATION_MISSING",
					"A valid confirmationId from preview_order is required to place an order.",
					HttpStatus.BAD_REQUEST);
		}
		UserEntity user = userRepository.findById(userId)
				.orElseThrow(() -> new ResourceNotFoundException("User not found"));

		OrderConfirmationEntity confirmation = confirmationRepository.findByIdAndUserId(confirmationId.trim(), userId)
				.orElseThrow(() -> new GuardrailViolationException(
						"CONFIRMATION_INVALID",
						"Confirmation ID is invalid or does not belong to this user.",
						HttpStatus.BAD_REQUEST));

		if (confirmation.getUsedAt() != null) {
			throw new GuardrailViolationException(
					"CONFIRMATION_USED",
					"Confirmation ID has already been used. Call preview_order to generate a new confirmation ID.",
					HttpStatus.CONFLICT);
		}
		Instant now = Instant.now();
		if (confirmation.getExpiresAt().isBefore(now)) {
			throw new GuardrailViolationException(
					"CONFIRMATION_EXPIRED",
					"Confirmation ID has expired. Call preview_order to generate a new confirmation ID.",
					HttpStatus.GONE);
		}

		boolean highValue = Boolean.TRUE.equals(confirmation.getRequiresReconfirmation())
				|| guardrailValidator.requiresReconfirmation(confirmation.getTotalAmount());
		if (highValue && !confirmHighValue) {
			throw new GuardrailViolationException(
					"RECONFIRMATION_REQUIRED",
					"Order total ₹" + confirmation.getTotalAmount().toPlainString()
							+ " exceeds ₹2,000. Explicit re-confirmation (confirmHighValue=true) is required to place this order.",
					HttpStatus.CONFLICT);
		}

		SnapshotPayload snapshot = readSnapshot(confirmation.getCartSnapshotJson());
		CartView cart = snapshot.cart();
		if (cart == null || cart.restaurantId() == null || cart.items() == null || cart.items().isEmpty()) {
			throw new GuardrailViolationException("EMPTY_CART", "Order confirmation snapshot has no items.", HttpStatus.BAD_REQUEST);
		}

		RestaurantEntity restaurant = restaurantRepository.findById(cart.restaurantId())
				.orElseThrow(() -> new ResourceNotFoundException("Restaurant not found: " + cart.restaurantId()));
		guardrailValidator.assertRestaurantOpen(restaurant);

		List<DishEntity> verifiedDishes = new ArrayList<>(cart.items().size());
		for (CartItemView item : cart.items()) {
			DishEntity dish = dishRepository.findById(item.dishId())
					.orElseThrow(() -> new ResourceNotFoundException("Dish not found: " + item.dishId()));
			guardrailValidator.assertDishAllowedForUser(dish, user);
			verifiedDishes.add(dish);
		}

		// Mark confirmation single-use before persisting order
		confirmation.setUsedAt(now);
		confirmationRepository.save(confirmation);

		String deliveryAddress = firstNonBlank(deliveryAddressOverride, snapshot.deliveryAddress(), user.getAddress());
		String orderId = "ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();

		OrderEntity order = new OrderEntity(
				orderId,
				user,
				restaurant,
				confirmation,
				OrderStatus.PLACED,
				confirmation.getTotalAmount(),
				deliveryAddress,
				cart.estimatedEtaMinutes());
		orderRepository.save(order);

		List<OrderItemEntity> orderItems = new ArrayList<>(cart.items().size());
		for (int i = 0; i < cart.items().size(); i++) {
			CartItemView item = cart.items().get(i);
			DishEntity dish = verifiedDishes.get(i);
			orderItems.add(new OrderItemEntity(
					UUID.randomUUID(),
					order,
					user,
					dish,
					sanitizer.sanitize(dish.getName()),
					item.quantity(),
					item.unitPrice()));
		}
		orderItemRepository.saveAll(orderItems);

		// Clear the user's cart after successful order placement
		Optional<CartEntity> cartOpt = cartRepository.findByUserId(userId);
		if (cartOpt.isPresent()) {
			CartEntity activeCart = cartOpt.get();
			cartItemRepository.deleteByCartIdAndUserId(activeCart.getId(), userId);
			activeCart.setRestaurant(null);
			activeCart.setUpdatedAt(now);
			cartRepository.save(activeCart);
		}

		log.info("Order placed: orderId={}, userId={}, restaurantId={}, confirmationId={}, total={}, confirmHighValue={}",
				order.getId(), userId, restaurant.getId(), confirmation.getId(), order.getTotalAmount(), confirmHighValue);
		return toOrderView(order, orderItems);
	}

	@Transactional(readOnly = true)
	public OrderView trackOrder(UUID userId, String orderId) {
		OrderEntity order = orderRepository.findByIdAndUserId(orderId.trim(), userId)
				.orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
		List<OrderItemEntity> items = orderItemRepository.findByOrderIdAndUserIdOrderByDishNameAsc(order.getId(), userId);
		return toOrderView(order, items);
	}

	@Transactional(readOnly = true)
	public List<OrderView> listOrders(UUID userId) {
		return orderRepository.findByUserIdOrderByPlacedAtDesc(userId).stream()
				.map(order -> toOrderView(
						order,
						orderItemRepository.findByOrderIdAndUserIdOrderByDishNameAsc(order.getId(), userId)))
				.toList();
	}

	@Transactional
	public OrderView cancelOrder(UUID userId, String orderId) {
		OrderEntity order = orderRepository.findByIdAndUserId(orderId.trim(), userId)
				.orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderId));
		OrderStatus previousStatus = order.getStatus();
		guardrailValidator.assertCanCancel(order);

		Instant now = Instant.now();
		order.setStatus(OrderStatus.CANCELLED);
		order.setStatusUpdatedAt(now);
		order.setCancelledAt(now);
		orderRepository.save(order);
		log.info("Order cancelled: orderId={}, userId={}, previousStatus={}", order.getId(), userId, previousStatus);

		List<OrderItemEntity> items = orderItemRepository.findByOrderIdAndUserIdOrderByDishNameAsc(order.getId(), userId);
		return toOrderView(order, items);
	}

	private OrderView toOrderView(OrderEntity order, List<OrderItemEntity> items) {
		List<OrderItemView> itemViews = items.stream()
				.map(item -> new OrderItemView(
						item.getDish().getId(),
						sanitizer.sanitize(item.getDishName()),
						item.getQuantity(),
						item.getUnitPrice(),
						item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity()))))
				.toList();

		return new OrderView(
				order.getId(),
				order.getRestaurant().getId(),
				sanitizer.sanitize(order.getRestaurant().getName()),
				order.getStatus(),
				CANCELLABLE.contains(order.getStatus()),
				order.getTotalAmount(),
				order.getDeliveryAddress(),
				order.getEtaMinutes(),
				order.getConfirmation() == null ? null : order.getConfirmation().getId(),
				order.getPlacedAt(),
				order.getStatusUpdatedAt(),
				order.getCancelledAt(),
				itemViews);
	}

	private SnapshotPayload readSnapshot(String json) {
		try {
			return objectMapper.readValue(json, SnapshotPayload.class);
		} catch (Exception ex) {
			throw new IllegalStateException("Failed to deserialize order confirmation snapshot", ex);
		}
	}

	private static String firstNonBlank(String... values) {
		for (String v : values) {
			if (v != null && !v.isBlank()) {
				return v.trim();
			}
		}
		return null;
	}

	private record SnapshotPayload(CartView cart, String deliveryAddress) {
	}
}
