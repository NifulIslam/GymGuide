package com.gymguide.auth;

import com.gymguide.user.SecurityQuestion;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @NotBlank(message = "Choose a username") @Size(min = 3, max = 32, message = "Username must be 3–32 characters") String username,
            @NotBlank(message = "Choose a password") @Size(max = 128, message = "Password is too long") String password,
            @NotNull(message = "Pick a security question") SecurityQuestion securityQuestion,
            @NotBlank(message = "Answer your security question") @Size(min = 2, max = 100, message = "Answer must be 2–100 characters") String securityAnswer) {
    }

    public record LoginRequest(
            @NotBlank(message = "Enter your username") @Size(max = 64) String username,
            @NotBlank(message = "Enter your password") @Size(max = 128) String password) {
    }

    public record RecoveryQuestionRequest(@NotBlank(message = "Enter your username") @Size(max = 64) String username) {
    }

    public record RecoveryResetRequest(
            @NotBlank(message = "Enter your username") @Size(max = 64) String username,
            @Size(max = 100) String securityAnswer,
            @Size(max = 40) String recoveryCode,
            @NotBlank(message = "Choose a new password") @Size(max = 128) String newPassword) {
    }

    public record AuthResponse(String token, Instant expiresAt, String username, boolean onboarded, String recoveryCode) {
    }

    public record QuestionResponse(String question) {
    }

    public record QuestionOption(String id, String text) {
    }
}
