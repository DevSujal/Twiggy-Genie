package com.twiggy.genie.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
import com.twiggy.genie.config.AppCommerceProperties;
import com.twiggy.genie.order.CommerceExceptions.GuardrailViolationException;
import com.twiggy.genie.order.OrderDtos.OrderView;
import com.twiggy.genie.profile.UserEntity;
import com.twiggy.genie.profile.UserRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OrderServiceTest {

	private OrderRepository orderRepository;
	private OrderItemRepository orderItemRepository;
	private OrderConfirmationRepository confirmationRepository;
	private CartRepository cartRepository;
	private CartItemRepository cartItemRepository;
	private RestaurantRepository restaurantRepository;
	private DishRepository dishRepository;
	private UserRepository userRepository;
	private ObjectMapper objectMapper;
	private OrderService orderService;

	private UserEntity user;
	private RestaurantEntity restaurant;
	private DishEntity dish;

	@BeforeEach
	void setUp() {
		orderRepository = mock(OrderRepository.class);
		orderItemRepository = mock(OrderItemRepository.class);
		confirmationRepository = mock(OrderConfirmationRepository.class);
		cartRepository = mock(CartRepository.class);
		cartItemRepository = mock(CartItemRepository.class);
		restaurantRepository = mock(RestaurantRepository.class);
		dishRepository = mock(DishRepository.class);
		userRepository = mock(UserRepository.class);
		objectMapper = new ObjectMapper();
		orderService = new OrderService(
				orderRepository,
				orderItemRepository,
				confirmationRepository,
				cartRepository,
				cartItemRepository,
				restaurantRepository,
				dishRepository,
				userRepository,
				new GuardrailValidator(new AppCommerceProperties()),
				new PromptInjectionSanitizer(),
				objectMapper);

		user = new UserEntity(
				UUID.randomUUID(), "u@example.com", "hash", null,
				"10 Main St", "Bengaluru", "veg", List.of("peanut"), BigDecimal.valueOf(3000), false, Instant.now());
		restaurant = new RestaurantEntity(
				"R001", "Dosa Plaza", "Bengaluru", "South Indian", "Cooked fresh.",
				12.97, 77.59, 4.5, "10:00-23:00", true, (short) 2);
		dish = new DishEntity(
				"D0001", restaurant, "Masala Dosa", "veg", true, (short) 2, List.of(),
				BigDecimal.valueOf(250), 15, 4.4);

		when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
		when(restaurantRepository.findById("R001")).thenReturn(Optional.of(restaurant));
		when(dishRepository.findById("D0001")).thenReturn(Optional.of(dish));
		when(orderRepository.save(any(OrderEntity.class))).thenAnswer(inv -> inv.getArgument(0));
		when(orderItemRepository.saveAll(any())).thenAnswer(inv -> inv.getArgument(0));
		when(confirmationRepository.save(any(OrderConfirmationEntity.class))).thenAnswer(inv -> inv.getArgument(0));
	}

	private String snapshotJson(int qty, BigDecimal unitPrice) throws Exception {
		BigDecimal total = unitPrice.multiply(BigDecimal.valueOf(qty));
		CartView cart = new CartView(
				"R001", "Dosa Plaza", true,
				List.of(new CartItemView("D0001", "Masala Dosa", "veg", true, 2, List.of(), qty, unitPrice, total, null)),
				qty, total, 25, total.compareTo(BigDecimal.valueOf(2000)) > 0);
		return objectMapper.writeValueAsString(Map.of("cart", cart, "deliveryAddress", "10 Main St"));
	}

	@Test
	void rejectsExpiredAndUsedConfirmationIds() throws Exception {
		OrderConfirmationEntity expired = new OrderConfirmationEntity(
				"cfm_exp", user, snapshotJson(1, BigDecimal.valueOf(250)),
				BigDecimal.valueOf(250), false, Instant.now().minusSeconds(10));
		when(confirmationRepository.findByIdAndUserId("cfm_exp", user.getId())).thenReturn(Optional.of(expired));

		assertThatThrownBy(() -> orderService.placeOrder(user.getId(), "cfm_exp", false, null))
				.isInstanceOf(GuardrailViolationException.class)
				.extracting("code").isEqualTo("CONFIRMATION_EXPIRED");

		OrderConfirmationEntity used = new OrderConfirmationEntity(
				"cfm_used", user, snapshotJson(1, BigDecimal.valueOf(250)),
				BigDecimal.valueOf(250), false, Instant.now().plusSeconds(300));
		used.setUsedAt(Instant.now());
		when(confirmationRepository.findByIdAndUserId("cfm_used", user.getId())).thenReturn(Optional.of(used));

		assertThatThrownBy(() -> orderService.placeOrder(user.getId(), "cfm_used", false, null))
				.isInstanceOf(GuardrailViolationException.class)
				.extracting("code").isEqualTo("CONFIRMATION_USED");
	}

	@Test
	void requiresExplicitReconfirmationOver2000WithoutConsumingId() throws Exception {
		OrderConfirmationEntity highVal = new OrderConfirmationEntity(
				"cfm_big", user, snapshotJson(10, BigDecimal.valueOf(250)),
				BigDecimal.valueOf(2500), true, Instant.now().plusSeconds(300));
		when(confirmationRepository.findByIdAndUserId("cfm_big", user.getId())).thenReturn(Optional.of(highVal));
		CartEntity cart = new CartEntity(UUID.randomUUID(), user, restaurant);
		when(cartRepository.findByUserId(user.getId())).thenReturn(Optional.of(cart));

		assertThatThrownBy(() -> orderService.placeOrder(user.getId(), "cfm_big", false, null))
				.isInstanceOf(GuardrailViolationException.class)
				.extracting("code").isEqualTo("RECONFIRMATION_REQUIRED");
		assertThat(highVal.getUsedAt()).isNull();

		OrderView placed = orderService.placeOrder(user.getId(), "cfm_big", true, null);
		assertThat(placed.status()).isEqualTo(OrderStatus.PLACED);
		assertThat(placed.totalAmount()).isEqualByComparingTo("2500");
		assertThat(highVal.getUsedAt()).isNotNull();
	}
}
