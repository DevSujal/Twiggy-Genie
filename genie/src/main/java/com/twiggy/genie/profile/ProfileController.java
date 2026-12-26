package com.twiggy.genie.profile;

import com.twiggy.genie.auth.AuthenticatedUser;
import com.twiggy.genie.profile.ProfileDtos.ProfileResponse;
import com.twiggy.genie.profile.ProfileDtos.UpdateProfileRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {

	private final ProfileService profileService;

	public ProfileController(ProfileService profileService) {
		this.profileService = profileService;
	}

	@GetMapping
	public ProfileResponse getProfile(@AuthenticationPrincipal AuthenticatedUser currentUser) {
		return profileService.getProfile(currentUser.userId());
	}

	@PutMapping
	public ProfileResponse replaceProfile(
			@AuthenticationPrincipal AuthenticatedUser currentUser,
			@Valid @RequestBody UpdateProfileRequest request) {
		return profileService.updateProfile(currentUser.userId(), request);
	}

	@PatchMapping
	public ProfileResponse patchProfile(
			@AuthenticationPrincipal AuthenticatedUser currentUser,
			@Valid @RequestBody UpdateProfileRequest request) {
		return profileService.updateProfile(currentUser.userId(), request);
	}
}
