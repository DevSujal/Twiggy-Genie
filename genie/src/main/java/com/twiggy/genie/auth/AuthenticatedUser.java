package com.twiggy.genie.auth;

import java.util.UUID;

public record AuthenticatedUser(UUID userId, String email, boolean evalUser) {
}
