package com.twiggy.genie.auth;

import com.twiggy.genie.auth.AuthDtos.AuthResponse;
import com.twiggy.genie.auth.AuthDtos.EvalTokenRequest;
import com.twiggy.genie.auth.AuthDtos.EvalTokenResponse;
import com.twiggy.genie.auth.AuthDtos.LoginRequest;
import com.twiggy.genie.auth.AuthDtos.SignupRequest;
import com.twiggy.genie.auth.AuthExceptions.DuplicateEmailException;
import com.twiggy.genie.auth.AuthExceptions.InvalidCredentialsException;
import com.twiggy.genie.profile.DietaryProfileUtils;
import com.twiggy.genie.profile.ProfileDtos.ProfileResponse;
import com.twiggy.genie.profile.UserEntity;
import com.twiggy.genie.profile.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

	private static final Logger log = LoggerFactory.getLogger(AuthService.class);

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final TokenService tokenService;

	public AuthService(
			UserRepository userRepository,
			PasswordEncoder passwordEncoder,
			TokenService tokenService) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.tokenService = tokenService;
	}

	@Transactional
	public AuthResponse signup(SignupRequest request) {
		String email = request.email().trim().toLowerCase(Locale.ROOT);
		if (userRepository.existsByEmailIgnoreCase(email)) {
			throw new DuplicateEmailException("An account with this email already exists.");
		}

		UUID userId = UUID.randomUUID();
		String diet = DietaryProfileUtils.normalizeDiet(request.diet(), "nonveg");
		List<String> allergens = DietaryProfileUtils.normalizeAllergens(request.allergens());
		String passwordHash = passwordEncoder.encode(request.password());
		String token = tokenService.issueToken(userId, false);

		UserEntity user = new UserEntity(
				userId,
				email,
				passwordHash,
				TokenService.sha256Hex(token),
				request.address() == null ? null : request.address().trim(),
				request.city() == null ? null : request.city().trim(),
				diet,
				allergens,
				request.defaultBudget(),
				false,
				Instant.now());

		UserEntity saved = userRepository.save(user);
		log.info("User signed up: userId={}, diet={}, city={}", saved.getId(), saved.getDiet(), saved.getCity());
		return new AuthResponse(token, saved.getId(), ProfileResponse.from(saved));
	}

	@Transactional
	public AuthResponse login(LoginRequest request) {
		String email = request.email().trim().toLowerCase(Locale.ROOT);
		UserEntity user = userRepository.findByEmailIgnoreCase(email)
				.filter(u -> u.getPasswordHash() != null)
				.orElseThrow(() -> new InvalidCredentialsException("Invalid email or password."));

		if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
			throw new InvalidCredentialsException("Invalid email or password.");
		}

		String token = tokenService.issueToken(user.getId(), false);
		user.setTokenHash(TokenService.sha256Hex(token));
		userRepository.save(user);
		log.info("User logged in: userId={}", user.getId());
		return new AuthResponse(token, user.getId(), ProfileResponse.from(user));
	}

	@Transactional
	public EvalTokenResponse createEvalToken(EvalTokenRequest request) {
		UUID userId = UUID.randomUUID();
		String diet = DietaryProfileUtils.normalizeDiet(request == null ? null : request.diet(), "nonveg");
		List<String> allergens = DietaryProfileUtils.normalizeAllergens(request == null ? null : request.allergens());
		String city = (request == null || request.city() == null || request.city().isBlank())
				? null
				: request.city().trim();
		String token = tokenService.issueToken(userId, true);

		UserEntity evalUser = new UserEntity(
				userId,
				null,
				null,
				TokenService.sha256Hex(token),
				null,
				city,
				diet,
				allergens,
				request == null ? null : request.budget(),
				true,
				Instant.now());

		userRepository.save(evalUser);
		log.info("Eval token issued: userId={}, diet={}, city={}, allergens={}", userId, diet, city, allergens);
		return new EvalTokenResponse(token);
	}
}
