package com.gymguide.auth;

import com.gymguide.auth.AuthDtos.AuthResponse;
import com.gymguide.auth.AuthDtos.LoginRequest;
import com.gymguide.auth.AuthDtos.RecoveryResetRequest;
import com.gymguide.auth.AuthDtos.RegisterRequest;
import com.gymguide.common.ApiException;
import com.gymguide.config.KeyMaterial;
import com.gymguide.security.RateLimiter;
import com.gymguide.security.TokenService;
import com.gymguide.user.SecurityQuestion;
import com.gymguide.user.UserAccount;
import com.gymguide.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;

@Service
public class AuthService {

    static final int MAX_LOGIN_FAILURES = 5;
    static final Duration LOGIN_LOCK = Duration.ofMinutes(15);
    static final int MAX_RECOVERY_FAILURES = 5;
    static final Duration RECOVERY_LOCK = Duration.ofHours(1);

    private static final String GENERIC_LOGIN_ERROR = "Username or password is incorrect.";
    private static final String GENERIC_RECOVERY_ERROR = "Those recovery details don't match.";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final RateLimiter limiter;
    private final byte[] pepper;
    private final String dummyHash;

    public AuthService(UserRepository users, PasswordEncoder encoder, TokenService tokens,
                       RateLimiter limiter, KeyMaterial keys) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
        this.limiter = limiter;
        this.pepper = keys.jwtKey();
        this.dummyHash = encoder.encode("timing-equaliser-not-a-real-password");
    }

    @Transactional
    public AuthResponse register(RegisterRequest req, String ip) {
        limiter.hit("register:ip:" + ip, 5, Duration.ofHours(1));
        String username = Credentials.normalizeUsername(req.username());
        Credentials.validateUsername(username);
        Credentials.validatePassword(req.password(), username);
        String answer = Credentials.normalizeAnswer(req.securityAnswer());
        if (answer.length() < 2) throw ApiException.badRequest("weak_answer", "Answer must be at least 2 characters.");
        if (users.existsByUsername(username)) throw ApiException.conflict("username_taken", "That username is taken.");

        String code = Credentials.newRecoveryCode();
        UserAccount user = new UserAccount(username, encoder.encode(req.password()), req.securityQuestion(),
                encoder.encode(answer), encoder.encode(Credentials.normalizeRecoveryCode(code)));
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("username_taken", "That username is taken.");
        }
        var t = tokens.issue(user);
        return new AuthResponse(t.token(), t.expiresAt(), username, false, code);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse login(LoginRequest req, String ip) {
        String username = Credentials.normalizeUsername(req.username());
        limiter.hit("login:ip:" + ip, 20, Duration.ofMinutes(10));
        limiter.hit("login:user:" + username, 10, Duration.ofMinutes(10));

        var maybe = users.findByUsername(username);
        if (maybe.isEmpty()) {
            encoder.matches(req.password(), dummyHash);
            throw ApiException.unauthorized(GENERIC_LOGIN_ERROR);
        }
        UserAccount user = maybe.get();
        Instant now = Instant.now();
        if (user.isLocked(now)) {
            throw new ApiException(HttpStatus.LOCKED, "account_locked",
                    "Too many failed attempts. This account is locked for a few minutes.");
        }
        if (!encoder.matches(req.password(), user.getPasswordHash())) {
            user.registerFailedLogin(now, MAX_LOGIN_FAILURES, LOGIN_LOCK);
            users.save(user);
            throw ApiException.unauthorized(GENERIC_LOGIN_ERROR);
        }
        user.clearLoginFailures();
        users.save(user);
        var t = tokens.issue(user);
        return new AuthResponse(t.token(), t.expiresAt(), user.getUsername(), user.isOnboarded(), null);
    }

    /** Returns the user's question, or a stable decoy for unknown usernames to avoid account enumeration. */
    @Transactional(readOnly = true)
    public String recoveryQuestion(String rawUsername, String ip) {
        limiter.hit("recq:ip:" + ip, 10, Duration.ofMinutes(15));
        String username = Credentials.normalizeUsername(rawUsername);
        return users.findByUsername(username)
                .map(u -> u.getSecurityQuestion().text)
                .orElseGet(() -> decoyQuestion(username).text);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public AuthResponse resetPassword(RecoveryResetRequest req, String ip) {
        String username = Credentials.normalizeUsername(req.username());
        limiter.hit("reset:ip:" + ip, 5, Duration.ofMinutes(15));
        limiter.hit("reset:user:" + username, 5, Duration.ofHours(1));

        boolean useCode = req.recoveryCode() != null && !req.recoveryCode().isBlank();
        boolean useAnswer = req.securityAnswer() != null && !req.securityAnswer().isBlank();
        if (!useCode && !useAnswer) {
            throw ApiException.badRequest("missing_proof", "Enter your security answer or your recovery code.");
        }

        var maybe = users.findByUsername(username);
        if (maybe.isEmpty()) {
            encoder.matches("x", dummyHash);
            throw ApiException.unauthorized(GENERIC_RECOVERY_ERROR);
        }
        UserAccount user = maybe.get();
        Instant now = Instant.now();
        if (user.isRecoveryLocked(now)) {
            throw new ApiException(HttpStatus.LOCKED, "recovery_locked",
                    "Recovery is locked for this account for up to an hour after repeated failures.");
        }
        boolean ok = useCode
                ? encoder.matches(Credentials.normalizeRecoveryCode(req.recoveryCode()), user.getRecoveryCodeHash())
                : encoder.matches(Credentials.normalizeAnswer(req.securityAnswer()), user.getSecurityAnswerHash());
        if (!ok) {
            user.registerFailedRecovery(now, MAX_RECOVERY_FAILURES, RECOVERY_LOCK);
            users.save(user);
            throw ApiException.unauthorized(GENERIC_RECOVERY_ERROR);
        }
        Credentials.validatePassword(req.newPassword(), username);
        user.changePassword(encoder.encode(req.newPassword()));
        user.clearRecoveryFailures();
        String newCode = null;
        if (useCode) {
            newCode = Credentials.newRecoveryCode();
            user.setRecoveryCodeHash(encoder.encode(Credentials.normalizeRecoveryCode(newCode)));
        }
        users.save(user);
        limiter.reset("login:user:" + username);
        var t = tokens.issue(user);
        return new AuthResponse(t.token(), t.expiresAt(), user.getUsername(), user.isOnboarded(), newCode);
    }

    SecurityQuestion decoyQuestion(String username) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(pepper);
            byte[] h = md.digest(username.getBytes(StandardCharsets.UTF_8));
            SecurityQuestion[] all = SecurityQuestion.values();
            return all[Math.floorMod(h[0], all.length)];
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
