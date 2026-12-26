package com.twiggy.genie.auth;

public final class AuthExceptions {

	private AuthExceptions() {
	}

	public static class DuplicateEmailException extends RuntimeException {
		public DuplicateEmailException(String message) {
			super(message);
		}
	}

	public static class InvalidCredentialsException extends RuntimeException {
		public InvalidCredentialsException(String message) {
			super(message);
		}
	}
}
