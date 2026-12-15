package com.gymguide.auth;

import com.gymguide.ApiTestSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthFlowTest extends ApiTestSupport {

    private Map<String, Object> login(String user, String password) {
        return Map.of("username", user, "password", password);
    }

    private Map<String, Object> reset(String user, String answer, String code, String newPassword) {
        Map<String, Object> m = new HashMap<>();
        m.put("username", user);
        m.put("securityAnswer", answer);
        m.put("recoveryCode", code);
        m.put("newPassword", newPassword);
        return m;
    }

    @Test
    void registerReturnsTokenAndOneTimeRecoveryCode() throws Exception {
        String name = uniqueName();
        JsonNode res = register(name);
        assertThat(res.get("token").asString()).isNotBlank();
        assertThat(res.get("recoveryCode").asString()).matches("[A-Z2-9]{4}(-[A-Z2-9]{4}){3}");
        assertThat(res.get("onboarded").asBoolean()).isFalse();

        postAs(null, "/api/auth/login", login(name, PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recoveryCode").doesNotExist());
    }

    @Test
    void usernamesAreCaseInsensitiveAndUnique() throws Exception {
        String name = uniqueName();
        register(name);
        postAs(null, "/api/auth/register", Map.of("username", name.toUpperCase(), "password", PASSWORD,
                "securityQuestion", "FIRST_PET", "securityAnswer", ANSWER))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("username_taken"));
    }

    @Test
    void weakPasswordsAreRejected() throws Exception {
        for (String weak : new String[]{"short1", "onlyletters", "1234567890", "password123"}) {
            postAs(null, "/api/auth/register", Map.of("username", uniqueName(), "password", weak,
                    "securityQuestion", "FIRST_PET", "securityAnswer", ANSWER))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void wrongPasswordGivesGenericErrorForKnownAndUnknownUsers() throws Exception {
        String name = uniqueName();
        register(name);
        String known = postAs(null, "/api/auth/login", login(name, "Wrong-pass-123"))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String unknown = postAs(null, "/api/auth/login", login(uniqueName(), "Wrong-pass-123"))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        assertThat(known).isEqualTo(unknown);
    }

    @Test
    void accountLocksAfterRepeatedFailures() throws Exception {
        String name = uniqueName();
        register(name);
        for (int i = 0; i < AuthService.MAX_LOGIN_FAILURES; i++) {
            postAs(null, "/api/auth/login", login(name, "Wrong-pass-123")).andExpect(status().isUnauthorized());
        }
        postAs(null, "/api/auth/login", login(name, PASSWORD))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("account_locked"));
    }

    @Test
    void loginIsRateLimitedPerUsername() throws Exception {
        String name = uniqueName();
        for (int i = 0; i < 10; i++) {
            postAs(null, "/api/auth/login", login(name, "Wrong-pass-123")).andExpect(status().isUnauthorized());
        }
        postAs(null, "/api/auth/login", login(name, "Wrong-pass-123"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    @Test
    void registrationIsRateLimitedPerIp() throws Exception {
        for (int i = 0; i < 5; i++) register(uniqueName());
        mvc.perform(post("/api/auth/register").contentType("application/json")
                        .content(body(Map.of("username", uniqueName(), "password", PASSWORD,
                                "securityQuestion", "FIRST_PET", "securityAnswer", ANSWER))))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void recoveryQuestionDoesNotRevealWhetherAccountExists() throws Exception {
        String name = uniqueName();
        register(name);
        postAs(null, "/api/auth/recovery/question", Map.of("username", name))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.question").value("What was the name of your first pet?"));

        String ghost = uniqueName();
        String first = read(postAs(null, "/api/auth/recovery/question", Map.of("username", ghost))
                .andExpect(status().isOk()).andReturn()).get("question").asString();
        String second = read(postAs(null, "/api/auth/recovery/question", Map.of("username", ghost))
                .andExpect(status().isOk()).andReturn()).get("question").asString();
        assertThat(first).isNotBlank().isEqualTo(second);
    }

    @Test
    void resetWithSecurityAnswerRevokesOldTokens() throws Exception {
        String name = uniqueName();
        String oldToken = register(name).get("token").asString();
        getAs(oldToken, "/api/account").andExpect(status().isOk());

        JsonNode res = read(postAs(null, "/api/auth/recovery/reset", reset(name, "  rex THE   dog ", null, "New-password-77"))
                .andExpect(status().isOk()).andReturn());
        assertThat(res.get("recoveryCode").isNull()).isTrue();

        getAs(oldToken, "/api/account").andExpect(status().isUnauthorized());
        getAs(res.get("token").asString(), "/api/account").andExpect(status().isOk());
        postAs(null, "/api/auth/login", login(name, PASSWORD)).andExpect(status().isUnauthorized());
        postAs(null, "/api/auth/login", login(name, "New-password-77")).andExpect(status().isOk());
    }

    @Test
    void recoveryCodeIsSingleUseAndRotates() throws Exception {
        String name = uniqueName();
        String code = register(name).get("recoveryCode").asString();

        JsonNode res = read(postAs(null, "/api/auth/recovery/reset", reset(name, null, code.toLowerCase(), "New-password-77"))
                .andExpect(status().isOk()).andReturn());
        String rotated = res.get("recoveryCode").asString();
        assertThat(rotated).isNotBlank().isNotEqualTo(code);

        postAs(null, "/api/auth/recovery/reset", reset(name, null, code, "Another-pass-88"))
                .andExpect(status().isUnauthorized());
        postAs(null, "/api/auth/recovery/reset", reset(name, null, rotated, "Another-pass-88"))
                .andExpect(status().isOk());
    }

    @Test
    void recoveryLocksAfterRepeatedWrongAnswers() throws Exception {
        String name = uniqueName();
        register(name);
        for (int i = 0; i < AuthService.MAX_RECOVERY_FAILURES; i++) {
            postAs(null, "/api/auth/recovery/reset", reset(name, "wrong answer", null, "New-password-77"))
                    .andExpect(status().isUnauthorized());
            limiter.clear();
        }
        postAs(null, "/api/auth/recovery/reset", reset(name, ANSWER, null, "New-password-77"))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("recovery_locked"));
    }

    @Test
    void recoveryAttemptsAreRateLimited() throws Exception {
        String name = uniqueName();
        register(name);
        for (int i = 0; i < 5; i++) {
            postAs(null, "/api/auth/recovery/reset", reset(name, "wrong", null, "New-password-77"));
        }
        postAs(null, "/api/auth/recovery/reset", reset(name, ANSWER, null, "New-password-77"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void questionsListIsPublic() throws Exception {
        getAs(null, "/api/auth/questions")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7));
    }
}
