package com.twiggy.genie.auth;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.twiggy.genie.config.AppSecurityProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Issues and verifies HS256 JWT bearer tokens with zero external JWT dependencies.
 */
@Service
public class TokenService {

	private static final Logger log = LoggerFactory.getLogger(TokenService.class);
	private static final String HMAC_ALG = "HmacSHA256";
	private static final String HEADER_JSON = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
	private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
	private static final Base64.Encoder B64_URL_ENC = Base64.getUrlEncoder().withoutPadding();
	private static final Base64.Decoder B64_URL_DEC = Base64.getUrlDecoder();

	private final ObjectMapper objectMapper;
	private final byte[] secretKey;
	private final long expirationSeconds;

	public TokenService(ObjectMapper objectMapper, AppSecurityProperties properties) {
		this.objectMapper = objectMapper;
		this.expirationSeconds = Math.max(60L, properties.getJwtExpirationSeconds());
		this.secretKey = resolveSecretKey(properties.getJwtSecret());
	}

	public String issueToken(UUID userId, boolean evalUser) {
		long now = Instant.now().getEpochSecond();
		long exp = now + expirationSeconds;

		Map<String, Object> claims = new LinkedHashMap<>();
		claims.put("sub", userId.toString());
		claims.put("eval", evalUser);
		claims.put("iat", now);
		claims.put("exp", exp);
		claims.put("jti", UUID.randomUUID().toString());

		try {
			String headerPart = B64_URL_ENC.encodeToString(HEADER_JSON.getBytes(StandardCharsets.UTF_8));
			String payloadPart = B64_URL_ENC.encodeToString(objectMapper.writeValueAsBytes(claims));
			String signingInput = headerPart + "." + payloadPart;
			String sigPart = B64_URL_ENC.encodeToString(hmacSha256(signingInput));
			return signingInput + "." + sigPart;
		} catch (Exception ex) {
			throw new IllegalStateException("Failed to sign JWT token", ex);
		}
	}

	public Optional<TokenClaims> verifyToken(String token) {
		if (token == null || token.isBlank()) {
			return Optional.empty();
		}
		String[] parts = token.split("\\.");
		if (parts.length != 3) {
			return Optional.empty();
		}
		try {
			String headerJson = new String(B64_URL_DEC.decode(parts[0]), StandardCharsets.UTF_8);
			Map<String, Object> header = objectMapper.readValue(headerJson, MAP_TYPE);
			if (!"HS256".equals(header.get("alg"))) {
				return Optional.empty();
			}

			String signingInput = parts[0] + "." + parts[1];
			byte[] expectedSig = hmacSha256(signingInput);
			byte[] actualSig = B64_URL_DEC.decode(parts[2]);
			if (!MessageDigest.isEqual(expectedSig, actualSig)) {
				return Optional.empty();
			}

			Map<String, Object> claims = objectMapper.readValue(B64_URL_DEC.decode(parts[1]), MAP_TYPE);
			Object subObj = claims.get("sub");
			Object expObj = claims.get("exp");
			if (!(subObj instanceof String sub) || !(expObj instanceof Number expNum)) {
				return Optional.empty();
			}
			long now = Instant.now().getEpochSecond();
			if (expNum.longValue() <= now) {
				return Optional.empty();
			}
			UUID userId = UUID.fromString(sub);
			boolean evalUser = Boolean.TRUE.equals(claims.get("eval"));
			return Optional.of(new TokenClaims(userId, evalUser, Instant.ofEpochSecond(expNum.longValue())));
		} catch (Exception ex) {
			return Optional.empty();
		}
	}

	public static String sha256Hex(String value) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 unavailable", ex);
		}
	}

	public static boolean constantTimeEquals(String a, String b) {
		if (a == null || b == null) {
			return false;
		}
		return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
	}

	private byte[] hmacSha256(String signingInput) throws GeneralSecurityException {
		Mac mac = Mac.getInstance(HMAC_ALG);
		mac.init(new SecretKeySpec(secretKey, HMAC_ALG));
		return mac.doFinal(signingInput.getBytes(StandardCharsets.UTF_8));
	}

	private static byte[] resolveSecretKey(String configured) {
		if (configured == null || configured.isBlank()) {
			byte[] ephemeral = new byte[32];
			new SecureRandom().nextBytes(ephemeral);
			log.warn("JWT_SECRET is not set — generated an ephemeral signing key for this run (tokens reset on restart).");
			return ephemeral;
		}
		byte[] bytes = configured.trim().getBytes(StandardCharsets.UTF_8);
		if (bytes.length < 32) {
			throw new IllegalStateException("JWT_SECRET must be at least 32 characters long.");
		}
		return bytes;
	}

	public record TokenClaims(UUID userId, boolean evalUser, Instant expiresAt) {
	}
}
