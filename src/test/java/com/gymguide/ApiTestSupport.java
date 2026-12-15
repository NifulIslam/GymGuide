package com.gymguide;

import com.gymguide.security.RateLimiter;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(ApiTestSupport.FixedClock.class)
public abstract class ApiTestSupport {

    /** A Wednesday: Monday and Tuesday are in the past, Thursday onwards is upcoming. */
    public static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");
    public static final String PASSWORD = "Squat-rack-2026";
    public static final String ANSWER = "Rex the Dog";

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected JsonMapper json;
    @Autowired
    protected RateLimiter limiter;

    @BeforeEach
    void resetRateLimits() {
        limiter.clear();
    }

    protected static String uniqueName() {
        return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    protected String body(Object o) {
        return json.writeValueAsString(o);
    }

    protected JsonNode read(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    protected ResultActions call(MockHttpServletRequestBuilder req, String token, Object payload) throws Exception {
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (payload != null) req.contentType(MediaType.APPLICATION_JSON).content(body(payload));
        return mvc.perform(req);
    }

    protected ResultActions getAs(String token, String url) throws Exception {
        return call(get(url), token, null);
    }

    protected ResultActions postAs(String token, String url, Object payload) throws Exception {
        return call(post(url), token, payload);
    }

    protected ResultActions putAs(String token, String url, Object payload) throws Exception {
        return call(put(url), token, payload);
    }

    protected JsonNode register(String username) throws Exception {
        return read(postAs(null, "/api/auth/register", Map.of(
                "username", username, "password", PASSWORD,
                "securityQuestion", "FIRST_PET", "securityAnswer", ANSWER))
                .andExpect(status().isCreated()).andReturn());
    }

    protected Map<String, Object> profile(Map<String, Integer> schedule) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("displayName", "Sam");
        p.put("heightCm", 178);
        p.put("weightKg", 80);
        p.put("age", 30);
        p.put("sex", "MALE");
        p.put("experience", "INTERMEDIATE");
        p.put("primaryGoal", "HYPERTROPHY");
        p.put("secondaryGoal", "STRENGTH");
        p.put("split", "AUTO");
        p.put("timezone", "UTC");
        p.put("equipment", List.of("barbell", "rack", "bench", "dumbbells", "cable", "lat_pulldown", "leg_press",
                "leg_curl", "leg_extension", "treadmill", "bike", "pullup_bar"));
        p.put("schedule", schedule);
        return p;
    }

    /** Registers and onboards a user training Mon / Wed / Fri; returns the token. */
    protected String onboardedUser() throws Exception {
        String token = register(uniqueName()).get("token").asString();
        putAs(token, "/api/profile", profile(Map.of("MONDAY", 60, "WEDNESDAY", 60, "FRIDAY", 60)))
                .andExpect(status().isOk());
        return token;
    }
}
