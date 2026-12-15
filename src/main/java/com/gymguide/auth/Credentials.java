package com.gymguide.auth;

import com.gymguide.common.ApiException;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Normalisation and policy rules for usernames, passwords, answers and recovery codes. */
public final class Credentials {

    private static final Pattern USERNAME = Pattern.compile("^[a-z0-9._-]{3,32}$");
    private static final String CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Set<String> COMMON = Set.of(
            "password", "password1", "password123", "12345678", "123456789", "1234567890", "qwerty123",
            "qwertyuiop", "iloveyou1", "letmein123", "welcome123", "admin1234", "abc12345", "football1",
            "monkey123", "dragon123", "sunshine1", "trustno1", "passw0rd", "gym12345", "fitness1");

    private Credentials() {
    }

    public static String normalizeUsername(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    public static void validateUsername(String username) {
        if (!USERNAME.matcher(username).matches()) {
            throw ApiException.badRequest("invalid_username",
                    "Username: 3–32 characters using letters, numbers, dot, dash or underscore.");
        }
    }

    public static void validatePassword(String password, String username) {
        if (password == null || password.length() < 10) {
            throw ApiException.badRequest("weak_password", "Password must be at least 10 characters.");
        }
        boolean letter = password.chars().anyMatch(Character::isLetter);
        boolean digit = password.chars().anyMatch(Character::isDigit);
        if (!letter || !digit) {
            throw ApiException.badRequest("weak_password", "Use at least one letter and one number.");
        }
        String lower = password.toLowerCase(Locale.ROOT);
        if (COMMON.contains(lower) || lower.contains(username)) {
            throw ApiException.badRequest("weak_password", "That password is too easy to guess.");
        }
    }

    public static String normalizeAnswer(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    public static String newRecoveryCode() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            if (i > 0 && i % 4 == 0) sb.append('-');
            sb.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
        }
        return sb.toString();
    }

    public static String normalizeRecoveryCode(String raw) {
        return raw == null ? "" : raw.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }
}
