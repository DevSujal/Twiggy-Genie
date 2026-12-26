package com.twiggy.genie.auth;

import com.twiggy.genie.auth.AuthDtos.EvalTokenRequest;
import com.twiggy.genie.auth.AuthDtos.EvalTokenResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/eval")
public class EvalTokenController {

	private final AuthService authService;

	public EvalTokenController(AuthService authService) {
		this.authService = authService;
	}

	@PostMapping("/token")
	public ResponseEntity<EvalTokenResponse> createEvalToken(
			@Valid @RequestBody(required = false) EvalTokenRequest request) {
		return ResponseEntity.ok(authService.createEvalToken(request));
	}
}
