package com.gymguide.account;

import com.gymguide.auth.AuthDtos.AuthResponse;
import com.gymguide.auth.Credentials;
import com.gymguide.common.ApiException;
import com.gymguide.security.AuthUser;
import com.gymguide.security.RateLimiter;
import com.gymguide.security.TokenService;
import com.gymguide.user.SecurityQuestion;
import com.gymguide.user.UserAccount;
import com.gymguide.user.UserRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;

@RestController
@RequestMapping("/api/account")
public class AccountController {

    public record AccountView(String username, Instant createdAt, String securityQuestion, String securityQuestionText) {
    }

    public record PasswordCheck(@NotBlank(message = "Enter your current password") @Size(max = 128) String currentPassword) {
    }

    public record ChangePassword(@NotBlank(message = "Enter your current password") @Size(max = 128) String currentPassword,
                                 @NotBlank(message = "Choose a new password") @Size(max = 128) String newPassword) {
    }

    public record ChangeSecurity(@NotBlank(message = "Enter your current password") @Size(max = 128) String currentPassword,
                                 @NotNull(message = "Pick a question") SecurityQuestion question,
                                 @NotBlank(message = "Enter an answer") @Size(min = 2, max = 100) String answer) {
    }

    public record RecoveryCode(String recoveryCode) {
    }

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final RateLimiter limiter;

    public AccountController(UserRepository users, PasswordEncoder encoder, TokenService tokens, RateLimiter limiter) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.limiter = limiter;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public AccountView me(@AuthenticationPrincipal AuthUser auth) {
        UserAccount u = load(auth);
        return new AccountView(u.getUsername(), u.getCreatedAt(), u.getSecurityQuestion().name(), u.getSecurityQuestion().text);
    }

    @PutMapping("/password")
    @Transactional
    public AuthResponse changePassword(@AuthenticationPrincipal AuthUser auth, @Valid @RequestBody ChangePassword req) {
        UserAccount u = verified(auth, req.currentPassword());
        Credentials.validatePassword(req.newPassword(), u.getUsername());
        u.changePassword(encoder.encode(req.newPassword()));
        users.save(u);
        var t = tokens.issue(u);
        return new AuthResponse(t.token(), t.expiresAt(), u.getUsername(), u.isOnboarded(), null);
    }

    @PutMapping("/security")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeSecurity(@AuthenticationPrincipal AuthUser auth, @Valid @RequestBody ChangeSecurity req) {
        UserAccount u = verified(auth, req.currentPassword());
        u.setSecurity(req.question(), encoder.encode(Credentials.normalizeAnswer(req.answer())));
        users.save(u);
    }

    @PostMapping("/recovery-code")
    @Transactional
    public RecoveryCode newRecoveryCode(@AuthenticationPrincipal AuthUser auth, @Valid @RequestBody PasswordCheck req) {
        UserAccount u = verified(auth, req.currentPassword());
        String code = Credentials.newRecoveryCode();
        u.setRecoveryCodeHash(encoder.encode(Credentials.normalizeRecoveryCode(code)));
        users.save(u);
        return new RecoveryCode(code);
    }

    @PostMapping("/logout-all")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logoutAll(@AuthenticationPrincipal AuthUser auth) {
        UserAccount u = load(auth);
        u.revokeTokens();
        users.save(u);
    }

    @PostMapping("/delete")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthUser auth, @Valid @RequestBody PasswordCheck req) {
        users.delete(verified(auth, req.currentPassword()));
    }

    private UserAccount verified(AuthUser auth, String password) {
        limiter.hit("acct:" + auth.id(), 10, Duration.ofMinutes(15));
        UserAccount u = load(auth);
        if (!encoder.matches(password, u.getPasswordHash())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "wrong_password", "Current password is incorrect.");
        }
        return u;
    }

    private UserAccount load(AuthUser auth) {
        return users.findById(auth.id()).orElseThrow(() -> ApiException.unauthorized("Account not found."));
    }
}
