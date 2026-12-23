package com.gymguide.plan;

import com.gymguide.ApiTestSupport;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PlanFlowTest extends ApiTestSupport {

    private static final int MONDAY = 0, WEDNESDAY = 2, FRIDAY = 4;

    private JsonNode week(String token) throws Exception {
        return read(getAs(token, "/api/plan/current").andExpect(status().isOk()).andReturn());
    }

    private Map<String, Object> done(JsonNode exercise) {
        JsonNode plan = exercise.get("plan");
        if (plan.get("role").asString().equals("CARDIO")) return Map.of("action", "DONE");
        List<Map<String, Object>> sets = new ArrayList<>();
        double kg = exercise.get("suggestedKg").isNull() ? 0 : exercise.get("suggestedKg").asDouble();
        for (int i = 0; i < plan.get("sets").asInt(); i++) sets.add(Map.of("weightKg", kg, "reps", plan.get("repsMax").asInt()));
        return Map.of("action", "DONE", "sets", sets);
    }

    @Test
    void planNeedsAProfileFirst() throws Exception {
        String token = register(uniqueName()).get("token").asString();
        getAs(token, "/api/plan/current")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("not_onboarded"));
    }

    @Test
    void weekShowsMissedTodayUpcomingAndRestDays() throws Exception {
        JsonNode w = week(onboardedUser());
        assertThat(w.get("weekStart").asString()).isEqualTo("2026-12-14");
        assertThat(w.get("today").asString()).isEqualTo("2026-12-16");
        JsonNode days = w.get("days");
        assertThat(days.size()).isEqualTo(7);
        assertThat(days.get(MONDAY).get("status").asString()).isEqualTo("MISSED");
        assertThat(days.get(MONDAY).get("playable").asBoolean()).isTrue();
        assertThat(days.get(1).get("status").asString()).isEqualTo("REST");
        assertThat(days.get(WEDNESDAY).get("status").asString()).isEqualTo("TODAY");
        assertThat(days.get(FRIDAY).get("status").asString()).isEqualTo("UPCOMING");
        assertThat(days.get(FRIDAY).get("playable").asBoolean()).isFalse();
        assertThat(days.get(WEDNESDAY).get("exercises").size()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void futureDaysCannotBeStarted() throws Exception {
        String token = onboardedUser();
        postAs(token, "/api/plan/days/" + FRIDAY + "/start", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("not_yet"));
        postAs(token, "/api/plan/days/1/start", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("rest_day"));
    }

    @Test
    void doingEveryExerciseCompletesTheDayAndMissedDaysCanBeCaughtUp() throws Exception {
        String token = onboardedUser();
        for (int day : new int[]{WEDNESDAY, MONDAY}) {
            JsonNode exercises = week(token).get("days").get(day).get("exercises");
            JsonNode last = null;
            for (int slot = 0; slot < exercises.size(); slot++) {
                if (exercises.get(slot).get("plan").get("optional").asBoolean()) continue;
                last = read(postAs(token, "/api/plan/days/" + day + "/exercises/" + slot, done(exercises.get(slot)))
                        .andExpect(status().isOk()).andReturn());
            }
            assertThat(last).isNotNull();
            assertThat(last.get("days").get(day).get("status").asString()).isEqualTo("DONE");
        }
        JsonNode w = week(token);
        assertThat(w.get("stats").get("completedThisWeek").asInt()).isEqualTo(2);
        assertThat(w.get("stats").get("setsThisWeek").asInt()).isPositive();

        postAs(token, "/api/plan/days/" + WEDNESDAY + "/exercises/0", Map.of("action", "SKIP"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("day_completed"));
        JsonNode afterReset = read(postAs(token, "/api/plan/days/" + WEDNESDAY + "/reset", null)
                .andExpect(status().isOk()).andReturn());
        assertThat(afterReset.get("days").get(WEDNESDAY).get("status").asString()).isEqualTo("TODAY");
    }

    @Test
    void hittingTheTargetKeepsTheWeightAndRecordsTheSession() throws Exception {
        String token = onboardedUser();
        JsonNode first = week(token).get("days").get(WEDNESDAY).get("exercises").get(0);
        assertThat(first.get("suggestedKg").isNull()).isFalse();
        double start = first.get("suggestedKg").asDouble();

        JsonNode after = read(postAs(token, "/api/plan/days/" + WEDNESDAY + "/exercises/0", done(first))
                .andExpect(status().isOk()).andReturn());
        JsonNode same = after.get("days").get(WEDNESDAY).get("exercises").get(0);
        assertThat(same.get("suggestedKg").asDouble()).isEqualTo(start);
        assertThat(same.get("progression").asString()).contains("4 weeks");
        assertThat(same.get("last").asString()).startsWith("Last time");
        assertThat(after.get("weightUnit").asString()).isEqualTo("LB");
    }

    @Test
    void planIsStableUntilInputsChange() throws Exception {
        String token = onboardedUser();
        JsonNode a = week(token);
        JsonNode b = week(token);
        assertThat(b.get("planVersion").asInt()).isEqualTo(a.get("planVersion").asInt());
        assertThat(b.get("days").toString()).isEqualTo(a.get("days").toString());

        putAs(token, "/api/profile", profile(Map.of("MONDAY", 45, "TUESDAY", 45, "THURSDAY", 90, "SATURDAY", 60)))
                .andExpect(status().isOk());
        JsonNode c = week(token);
        assertThat(c.get("planVersion").asInt()).isGreaterThan(a.get("planVersion").asInt());
        assertThat(c.get("trainingDays").asInt()).isEqualTo(4);
        assertThat(c.get("days").get(WEDNESDAY).get("status").asString()).isEqualTo("REST");
    }

    @Test
    void swapReplacesAPendingExerciseWithAValidAlternative() throws Exception {
        String token = onboardedUser();
        JsonNode day = week(token).get("days").get(WEDNESDAY);
        JsonNode alts = read(getAs(token, "/api/plan/days/" + WEDNESDAY + "/exercises/1/alternatives")
                .andExpect(status().isOk()).andReturn());
        assertThat(alts.size()).isPositive();
        String pick = alts.get(0).get("id").asString();
        assertThat(pick).isNotEqualTo(day.get("exercises").get(1).get("plan").get("exerciseId").asString());

        JsonNode swapped = read(postAs(token, "/api/plan/days/" + WEDNESDAY + "/exercises/1/swap", Map.of("exerciseId", pick))
                .andExpect(status().isOk()).andReturn());
        assertThat(swapped.get("days").get(WEDNESDAY).get("exercises").get(1).get("plan").get("exerciseId").asString())
                .isEqualTo(pick);

        postAs(token, "/api/plan/days/" + WEDNESDAY + "/exercises/1/swap", Map.of("exerciseId", "treadmill_walk_does_not_exist"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void profileValidationRejectsBadInput() throws Exception {
        String token = register(uniqueName()).get("token").asString();
        Map<String, Object> sevenDays = profile(Map.of("MONDAY", 60, "TUESDAY", 60, "WEDNESDAY", 60, "THURSDAY", 60,
                "FRIDAY", 60, "SATURDAY", 60, "SUNDAY", 60));
        putAs(token, "/api/profile", sevenDays).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_schedule"));

        Map<String, Object> oddLength = profile(Map.of("MONDAY", 50, "THURSDAY", 60));
        putAs(token, "/api/profile", oddLength).andExpect(status().isBadRequest());

        Map<String, Object> sameGoals = profile(Map.of("MONDAY", 60, "THURSDAY", 60));
        sameGoals.put("secondaryGoal", "HYPERTROPHY");
        putAs(token, "/api/profile", sameGoals).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_goal"));

        Map<String, Object> badEquipment = profile(Map.of("MONDAY", 60, "THURSDAY", 60));
        badEquipment.put("equipment", List.of("jetpack"));
        putAs(token, "/api/profile", badEquipment).andExpect(status().isBadRequest());

        Map<String, Object> tooHeavy = profile(Map.of("MONDAY", 60, "THURSDAY", 60));
        tooHeavy.put("weightKg", 900);
        putAs(token, "/api/profile", tooHeavy).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.weightKg").exists());
    }

    @Test
    void catalogIsPublicAndComplete() throws Exception {
        JsonNode c = read(getAs(null, "/api/catalog").andExpect(status().isOk()).andReturn());
        assertThat(c.get("equipment").size()).isGreaterThanOrEqualTo(25);
        assertThat(c.get("exercises").size()).isGreaterThanOrEqualTo(70);
        JsonNode ex = c.get("exercises").get(0);
        assertThat(ex.get("steps").size()).isPositive();
        assertThat(ex.get("mistakes").size()).isPositive();
        assertThat(ex.get("images").size()).isEqualTo(2);
    }
}
