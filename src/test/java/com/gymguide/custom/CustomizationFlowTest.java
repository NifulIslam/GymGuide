package com.gymguide.custom;

import com.gymguide.ApiTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CustomizationFlowTest extends ApiTestSupport {

    private static final int WEDNESDAY = 2;

    @Autowired
    JdbcTemplate jdbc;

    private JsonNode firstExercise(String token) throws Exception {
        return read(getAs(token, "/api/plan/current").andExpect(status().isOk()).andReturn())
                .get("days").get(WEDNESDAY).get("exercises").get(0);
    }

    private static Map<String, Object> edit(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        m.put("hideDefaultImages", false);
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static byte[] png(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(255, 91, 36, 200));
        g.fillRect(0, 0, w / 2, h);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private ResultActions upload(String token, String exerciseId, byte[] bytes, String type) throws Exception {
        return mvc.perform(multipart("/api/custom/" + exerciseId + "/photos")
                .file(new MockMultipartFile("file", "photo", type, bytes))
                .header("Authorization", "Bearer " + token));
    }

    private ResultActions deleteAs(String token, String url) throws Exception {
        return call(delete(url), token, null);
    }

    @Test
    void customizationEndpointsRequireSignIn() throws Exception {
        getAs(null, "/api/custom").andExpect(status().isUnauthorized());
        putAs(null, "/api/custom/pushup", edit("name", "x")).andExpect(status().isUnauthorized());
    }

    @Test
    void editsShowUpInTheLibraryDataAndThePlanAndCanBeReset() throws Exception {
        String token = onboardedUser();
        JsonNode first = firstExercise(token);
        String id = first.get("plan").get("exerciseId").asString();

        JsonNode saved = read(putAs(token, "/api/custom/" + id, edit(
                "name", "  My bench  ",
                "steps", List.of("Set the pins at hole 4", " ", "Press"),
                "cues", List.of("Squeeze the bar"),
                "mistakes", List.of(),
                "notes", "Seat height 3",
                "sets", 5, "repsMin", 5, "repsMax", 5, "restSec", 180))
                .andExpect(status().isOk()).andReturn());
        assertThat(saved.get("name").asString()).isEqualTo("My bench");
        assertThat(saved.get("steps").size()).isEqualTo(2);
        assertThat(saved.get("mistakes").size()).isZero();

        JsonNode list = read(getAs(token, "/api/custom").andExpect(status().isOk()).andReturn());
        assertThat(list.size()).isEqualTo(1);
        assertThat(list.get(0).get("notes").asString()).isEqualTo("Seat height 3");

        JsonNode plan = firstExercise(token).get("plan");
        assertThat(plan.get("name").asString()).isEqualTo("My bench");
        assertThat(plan.get("sets").asInt()).isEqualTo(5);
        assertThat(plan.get("repsMin").asInt()).isEqualTo(5);
        assertThat(plan.get("repsLabel").asString()).isEqualTo("5 reps");
        assertThat(plan.get("restSec").asInt()).isEqualTo(180);

        deleteAs(token, "/api/custom/" + id).andExpect(status().isNoContent());
        assertThat(read(getAs(token, "/api/custom").andReturn()).size()).isZero();
        JsonNode back = firstExercise(token).get("plan");
        assertThat(back.get("name").asString()).isEqualTo(first.get("plan").get("name").asString());
        assertThat(back.get("sets").asInt()).isEqualTo(first.get("plan").get("sets").asInt());
    }

    @Test
    void personalRepTargetDrivesProgression() throws Exception {
        String token = onboardedUser();
        JsonNode first = firstExercise(token);
        String id = first.get("plan").get("exerciseId").asString();
        putAs(token, "/api/custom/" + id, edit("sets", 2, "repsMin", 4, "repsMax", 6)).andExpect(status().isOk());

        double kg = firstExercise(token).get("suggestedKg").asDouble();
        List<Map<String, Object>> sets = List.of(Map.of("weightKg", kg, "reps", 6), Map.of("weightKg", kg, "reps", 6));
        JsonNode after = read(postAs(token, "/api/plan/days/" + WEDNESDAY + "/exercises/0", Map.of("action", "DONE", "sets", sets))
                .andExpect(status().isOk()).andReturn());
        JsonNode logged = after.get("days").get(WEDNESDAY).get("exercises").get(0);
        assertThat(logged.get("plan").get("repsMax").asInt()).isEqualTo(4);
        assertThat(logged.get("suggestedKg").asDouble()).isEqualTo(kg);
    }

    @Test
    void savingOnlyDefaultsRemovesTheRow() throws Exception {
        String token = onboardedUser();
        putAs(token, "/api/custom/pushup", edit("name", "Push-ups my way")).andExpect(status().isOk());
        putAs(token, "/api/custom/pushup", edit("name", "   ")).andExpect(status().isOk());
        assertThat(read(getAs(token, "/api/custom").andReturn()).size()).isZero();
    }

    @Test
    void invalidEditsAreRejected() throws Exception {
        String token = onboardedUser();
        putAs(token, "/api/custom/does_not_exist", edit("name", "x")).andExpect(status().isNotFound());
        putAs(token, "/api/custom/pushup", edit("repsMin", 8)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_reps"));
        putAs(token, "/api/custom/pushup", edit("repsMin", 12, "repsMax", 8)).andExpect(status().isBadRequest());
        putAs(token, "/api/custom/pushup", edit("sets", 50)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.sets").exists());
        putAs(token, "/api/custom/pushup", edit("steps", Collections.nCopies(16, "step"))).andExpect(status().isBadRequest());
        putAs(token, "/api/custom/pushup", edit("notes", "x".repeat(1001))).andExpect(status().isBadRequest());
    }

    @Test
    void photosAreSanitisedPrivateAndEncrypted() throws Exception {
        String alice = onboardedUser();
        String bob = onboardedUser();

        JsonNode view = read(upload(alice, "pushup", png(900, 600), "image/png").andExpect(status().isOk()).andReturn());
        assertThat(view.get("photos").size()).isEqualTo(1);
        String photoId = view.get("photos").get(0).asString();

        byte[] served = getAs(alice, "/api/custom/photos/" + photoId)
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(served[0]).isEqualTo((byte) 0xFF);
        assertThat(served[1]).isEqualTo((byte) 0xD8);
        BufferedImage decoded = ImageIO.read(new java.io.ByteArrayInputStream(served));
        assertThat(decoded.getWidth()).isEqualTo(900);

        getAs(bob, "/api/custom/photos/" + photoId).andExpect(status().isNotFound());
        deleteAs(bob, "/api/custom/photos/" + photoId).andExpect(status().isNotFound());
        assertThat(read(getAs(bob, "/api/custom").andReturn()).size()).isZero();

        byte[] stored = jdbc.queryForObject("select data from exercise_photos where id = ?", byte[].class, java.util.UUID.fromString(photoId));
        assertThat(stored).isNotNull();
        assertThat(stored[0] == (byte) 0xFF && stored[1] == (byte) 0xD8).isFalse();

        JsonNode afterDelete = read(deleteAs(alice, "/api/custom/photos/" + photoId).andExpect(status().isOk()).andReturn());
        assertThat(afterDelete.get("photos").size()).isZero();
    }

    @Test
    void largePhotosAreDownscaled() throws Exception {
        String token = onboardedUser();
        JsonNode view = read(upload(token, "pushup", png(3200, 1600), "image/png").andExpect(status().isOk()).andReturn());
        byte[] served = getAs(token, "/api/custom/photos/" + view.get("photos").get(0).asString())
                .andReturn().getResponse().getContentAsByteArray();
        BufferedImage img = ImageIO.read(new java.io.ByteArrayInputStream(served));
        assertThat(Math.max(img.getWidth(), img.getHeight())).isEqualTo(ImageSanitizer.MAX_SIDE);
    }

    @Test
    void nonImagesAndOverLimitUploadsAreRejected() throws Exception {
        String token = onboardedUser();
        upload(token, "pushup", "<svg onload=alert(1)>".getBytes(), "image/png").andExpect(status().isBadRequest());
        upload(token, "pushup", new byte[0], "image/png").andExpect(status().isBadRequest());
        upload(token, "does_not_exist", png(100, 100), "image/png").andExpect(status().isNotFound());

        byte[] small = png(64, 64);
        for (int i = 0; i < CustomizationService.MAX_PHOTOS_PER_EXERCISE; i++) {
            upload(token, "pushup", small, "image/png").andExpect(status().isOk());
        }
        upload(token, "pushup", small, "image/png").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("photo_limit"));
    }

    @Test
    void editsAreEncryptedAtRestAndRemovedWithTheAccount() throws Exception {
        String token = onboardedUser();
        String name = read(getAs(token, "/api/profile").andReturn()).get("username").asString();
        putAs(token, "/api/custom/pushup", edit("notes", "Secret grip note")).andExpect(status().isOk());
        upload(token, "pushup", png(64, 64), "image/png").andExpect(status().isOk());

        String stored = jdbc.queryForObject(
                "select c.content from exercise_customizations c join users u on u.id = c.user_id where u.username = ?", String.class, name);
        assertThat(stored).startsWith("v1:").doesNotContain("Secret");

        postAs(token, "/api/account/delete", Map.of("currentPassword", PASSWORD)).andExpect(status().isNoContent());
        List<Integer> counts = new ArrayList<>();
        for (String table : List.of("exercise_customizations", "exercise_photos")) {
            counts.add(jdbc.queryForObject("select count(*) from " + table + " t where not exists (select 1 from users u where u.id = t.user_id)", Integer.class));
        }
        assertThat(counts).containsOnly(0);
    }
}
