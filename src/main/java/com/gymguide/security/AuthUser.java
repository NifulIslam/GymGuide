package com.gymguide.security;

import java.util.UUID;

/** Authenticated principal resolved from a verified JWT. */
public record AuthUser(UUID id, String username) {
}
