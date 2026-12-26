package com.twiggy.genie.order;

import org.springframework.http.HttpStatus;

public final class CommerceExceptions {

	private CommerceExceptions() {
	}

	public static class ResourceNotFoundException extends RuntimeException {
		public ResourceNotFoundException(String message) {
			super(message);
		}
	}

	public static class GuardrailViolationException extends RuntimeException {
		private final String code;
		private final HttpStatus status;

		public GuardrailViolationException(String code, String message) {
			this(code, message, HttpStatus.UNPROCESSABLE_ENTITY);
		}

		public GuardrailViolationException(String code, String message, HttpStatus status) {
			super(message);
			this.code = code;
			this.status = status;
		}

		public String getCode() {
			return code;
		}

		public HttpStatus getStatus() {
			return status;
		}
	}
}
