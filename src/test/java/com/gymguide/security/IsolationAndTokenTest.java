package com.gymguide.security;

import com.gymguide.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;

import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class IsolationAndTokenTest extends ApiTestSupport {

    @Autowired
    JdbcTemplate jdbc;

    private static final int WEDNESDAY = 2;

    @Test
    void protectedEndpointsRequireAToken() throws Exception {
        for (String url : List.of("/api/plan/current", "/api/profile", "/api/account")) {
            getAs(null, url).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("unauthorized"));
        }
        getAs("not-a-jwt", "/api/profile").andExpect(status().isUnauthorized());
    }

    @Test
    void tamperedTokenIsRejected() throws Exception {
        String token = onboardedUser();
        String[] parts = token.split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]));
        String forged = payload.replaceFirst("\"ver\":\\d+", "\"ver\":99");
        String tampered = parts[0] + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(forged.getBytes()) + "." + parts[2];
        getAs(tampered, "/api/profile").andExpect(status().isUnauthorized());
    }

    @Test
    void usersOnlyEverSeeTheirOwnData() throws Exception {
        String alice = onboardedUser();
        String bob = onboardedUser();

        postAs(alice, "/api/plan/days/" + WEDNESDAY + "/start", null).andExpect(status().isOk());
        postAs(alice, "/api/plan/days/" + WEDNESDAY + "/exercises/0",
                Map.of("action", "DONE", "sets", List.of(Map.of("weightKg", 60, "reps", 8))))
                .andExpect(status().isOk());

        JsonNode bobWeek = read(getAs(bob, "/api/plan/current").andExpect(status().isOk()).andReturn());
        JsonNode bobDay = bobWeek.get("days").get(WEDNESDAY);
        assertThat(bobDay.get("status").asString()).isEqualTo("TODAY");
        assertThat(bobDay.get("exercises").get(0).get("state").asString()).isEqualTo("PENDING");
        assertThat(bobWeek.get("stats").get("setsThisWeek").asInt()).isZero();

        JsonNode aliceWeek = read(getAs(alice, "/api/plan/current").andReturn());
        assertThat(aliceWeek.get("days").get(WEDNESDAY).get("exercises").get(0).get("state").asString()).isEqualTo("DONE");

        String aliceName = read(getAs(alice, "/api/profile").andReturn()).get("username").asString();
        String bobName = read(getAs(bob, "/api/profile").andReturn()).get("username").asString();
        assertThat(aliceName).isNotEqualTo(bobName);
    }

    @Test
    void logoutEverywhereInvalidatesExistingTokens() throws Exception {
        String token = onboardedUser();
        postAs(token, "/api/account/logout-all", null).andExpect(status().isNoContent());
        getAs(token, "/api/profile").andExpect(status().isUnauthorized());
    }

    @Test
    void passwordChangeIssuesNewTokenAndRevokesOld() throws Exception {
        String token = onboardedUser();
        putAs(token, "/api/account/password", Map.of("currentPassword", "Wrong-pass-123", "newPassword", "Brand-new-pass-9"))
                .andExpect(status().isForbidden());
        JsonNode res = read(putAs(token, "/api/account/password", Map.of("currentPassword", PASSWORD, "newPassword", "Brand-new-pass-9"))
                .andExpect(status().isOk()).andReturn());
        getAs(token, "/api/profile").andExpect(status().isUnauthorized());
        getAs(res.get("token").asString(), "/api/profile").andExpect(status().isOk());
    }

    @Test
    void deletingAccountRemovesAllData() throws Exception {
        String token = onboardedUser();
        String name = read(getAs(token, "/api/profile").andReturn()).get("username").asString();
        getAs(token, "/api/plan/current").andExpect(status().isOk());

        postAs(token, "/api/account/delete", Map.of("currentPassword", PASSWORD)).andExpect(status().isNoContent());
        getAs(token, "/api/profile").andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("select count(*) from users where username = ?", Integer.class, name)).isZero();
    }

    @Test
    void personalFieldsAreEncryptedAtRest() throws Exception {
        String token = onboardedUser();
        String name = read(getAs(token, "/api/profile").andReturn()).get("username").asString();
        Map<String, Object> row = jdbc.queryForMap(
                "select display_name, height_cm, weight_kg, age, sex, password_hash, security_answer_hash from users where username = ?", name);
        for (String col : List.of("DISPLAY_NAME", "HEIGHT_CM", "WEIGHT_KG", "AGE", "SEX")) {
            assertThat((String) row.get(col)).startsWith("v1:").doesNotContain("Sam", "178", "80", "MALE");
        }
        assertThat((String) row.get("PASSWORD_HASH")).startsWith("$2").doesNotContain(PASSWORD);
        assertThat((String) row.get("SECURITY_ANSWER_HASH")).startsWith("$2");

        getAs(token, "/api/profile")
                .andExpect(jsonPath("$.displayName").value("Sam"))
                .andExpect(jsonPath("$.heightCm").value(178.0))
                .andExpect(jsonPath("$.sex").value("MALE"));
    }

    @Test
    void securityHeadersArePresent() throws Exception {
        getAs(null, "/api/catalog")
                .andExpect(status().isOk())
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().exists("Content-Security-Policy"))
                .andExpect(header().exists("Referrer-Policy"));
    }

    @Test
    void globalLimiterCapsApiTrafficPerIp() throws Exception {
        for (int i = 0; i < GlobalRateLimitFilter.LIMIT_PER_MINUTE; i++) {
            getAs(null, "/api/auth/questions").andExpect(status().isOk());
        }
        getAs(null, "/api/auth/questions").andExpect(status().isTooManyRequests());
    }
}
