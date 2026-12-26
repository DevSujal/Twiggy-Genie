package com.twiggy.genie.profile;

import com.twiggy.genie.profile.ProfileDtos.ProfileResponse;
import com.twiggy.genie.profile.ProfileDtos.UpdateProfileRequest;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProfileService {

	private final UserRepository userRepository;

	public ProfileService(UserRepository userRepository) {
		this.userRepository = userRepository;
	}

	@Transactional(readOnly = true)
	public UserEntity requireUser(UUID userId) {
		return userRepository.findById(userId)
				.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
	}

	@Transactional(readOnly = true)
	public ProfileResponse getProfile(UUID userId) {
		return ProfileResponse.from(requireUser(userId));
	}

	@Transactional
	public ProfileResponse updateProfile(UUID userId, UpdateProfileRequest request) {
		UserEntity user = requireUser(userId);
		if (request.address() != null) {
			user.setAddress(request.address().trim());
		}
		if (request.city() != null) {
			user.setCity(request.city().trim());
		}
		if (request.diet() != null) {
			user.setDiet(DietaryProfileUtils.normalizeDiet(request.diet(), user.getDiet()));
		}
		if (request.allergens() != null) {
			user.setAllergens(DietaryProfileUtils.normalizeAllergens(request.allergens()));
		}
		if (request.defaultBudget() != null) {
			user.setDefaultBudget(request.defaultBudget());
		}
		return ProfileResponse.from(userRepository.save(user));
	}
}
