package com.gymguide.custom;

import com.gymguide.catalog.Catalog;
import com.gymguide.common.ApiException;
import com.gymguide.custom.CustomDtos.CustomRequest;
import com.gymguide.custom.CustomDtos.CustomView;
import com.gymguide.plan.store.LiftProgressRepository;
import com.gymguide.security.RateLimiter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Per-user exercise edits and photos. Every query is scoped by the caller's user id. */
@Service
public class CustomizationService {

    static final int MAX_PHOTOS_PER_EXERCISE = 6;
    static final int MAX_PHOTOS_PER_USER = 120;
    static final int UPLOADS_PER_HOUR = 40;

    private final CustomizationRepository customs;
    private final PhotoRepository photos;
    private final Catalog catalog;
    private final ImageSanitizer sanitizer;
    private final RateLimiter limiter;
    private final JsonMapper json;
    private final LiftProgressRepository lifts;

    public CustomizationService(CustomizationRepository customs, PhotoRepository photos, Catalog catalog,
                                ImageSanitizer sanitizer, RateLimiter limiter, JsonMapper json, LiftProgressRepository lifts) {
        this.customs = customs;
        this.photos = photos;
        this.catalog = catalog;
        this.sanitizer = sanitizer;
        this.limiter = limiter;
        this.json = json;
        this.lifts = lifts;
    }


    @Transactional(readOnly = true)
    public List<CustomView> list(UUID userId) {
        Map<String, ExerciseCustomization> byExercise = new LinkedHashMap<>();
        for (ExerciseCustomization c : customs.findByUserId(userId)) byExercise.put(c.getExerciseId(), c);
        Map<String, List<UUID>> photoIds = photoIdsByExercise(userId);
        Set<String> ids = new LinkedHashSet<>(byExercise.keySet());
        ids.addAll(photoIds.keySet());
        List<CustomView> out = new ArrayList<>();
        for (String id : ids) out.add(view(id, byExercise.get(id), photoIds.getOrDefault(id, List.of())));
        return out;
    }

    /** Personal overrides keyed by exercise id, for the plan view. */
    @Transactional(readOnly = true)
    public Map<String, CustomContent> overrides(UUID userId) {
        Map<String, CustomContent> out = new HashMap<>();
        for (ExerciseCustomization c : customs.findByUserId(userId)) out.put(c.getExerciseId(), read(c));
        return out;
    }

    @Transactional(readOnly = true)
    public byte[] photo(UUID userId, UUID photoId) {
        return photos.findByIdAndUserId(photoId, userId)
                .orElseThrow(() -> ApiException.notFound("Photo not found."))
                .getData();
    }


    @Transactional
    public CustomView save(UUID userId, String exerciseId, CustomRequest req) {
        requireExercise(exerciseId);
        CustomContent content = normalize(req);
        var existing = customs.findByUserIdAndExerciseId(userId, exerciseId);
        if (content.isEmpty()) {
            existing.ifPresent(customs::delete);
        } else {
            ExerciseCustomization c = existing.orElseGet(() -> new ExerciseCustomization(userId, exerciseId));
            c.update(json.writeValueAsString(content));
            customs.save(c);
        }
        lifts.findByUserIdAndExerciseId(userId, exerciseId).ifPresent(lifts::delete);
        return current(userId, exerciseId);
    }

    @Transactional
    public void reset(UUID userId, String exerciseId) {
        requireExercise(exerciseId);
        customs.findByUserIdAndExerciseId(userId, exerciseId).ifPresent(customs::delete);
        photos.deleteAll(userId, exerciseId);
        lifts.findByUserIdAndExerciseId(userId, exerciseId).ifPresent(lifts::delete);
    }

    @Transactional
    public CustomView addPhoto(UUID userId, String exerciseId, byte[] upload) {
        requireExercise(exerciseId);
        limiter.hit("photo:" + userId, UPLOADS_PER_HOUR, Duration.ofHours(1));
        if (photos.countByUserIdAndExerciseId(userId, exerciseId) >= MAX_PHOTOS_PER_EXERCISE) {
            throw ApiException.conflict("photo_limit", "You can keep up to " + MAX_PHOTOS_PER_EXERCISE + " photos per exercise. Delete one first.");
        }
        if (photos.countByUserId(userId) >= MAX_PHOTOS_PER_USER) {
            throw ApiException.conflict("photo_limit", "You've reached " + MAX_PHOTOS_PER_USER + " photos. Delete some to add more.");
        }
        photos.save(new ExercisePhoto(userId, exerciseId, sanitizer.toJpeg(upload)));
        return current(userId, exerciseId);
    }

    @Transactional
    public CustomView deletePhoto(UUID userId, UUID photoId) {
        ExercisePhoto p = photos.findByIdAndUserId(photoId, userId)
                .orElseThrow(() -> ApiException.notFound("Photo not found."));
        photos.delete(p);
        photos.flush();
        return current(userId, p.getExerciseId());
    }


    private CustomView current(UUID userId, String exerciseId) {
        ExerciseCustomization c = customs.findByUserIdAndExerciseId(userId, exerciseId).orElse(null);
        return view(exerciseId, c, photoIdsByExercise(userId).getOrDefault(exerciseId, List.of()));
    }

    private Map<String, List<UUID>> photoIdsByExercise(UUID userId) {
        Map<String, List<UUID>> out = new LinkedHashMap<>();
        for (PhotoRef r : photos.refs(userId)) out.computeIfAbsent(r.exerciseId(), k -> new ArrayList<>()).add(r.id());
        return out;
    }

    private CustomView view(String exerciseId, ExerciseCustomization c, List<UUID> photoIds) {
        CustomContent x = c == null ? new CustomContent(null, null, null, null, null, false, null, null, null, null) : read(c);
        return new CustomView(exerciseId, x.name(), x.steps(), x.cues(), x.mistakes(), x.notes(), x.hideDefaultImages(),
                x.sets(), x.repsMin(), x.repsMax(), x.restSec(), List.copyOf(photoIds), c == null ? null : c.getUpdatedAt());
    }

    private CustomContent read(ExerciseCustomization c) {
        return json.readValue(c.getContent(), CustomContent.class);
    }

    private void requireExercise(String exerciseId) {
        if (exerciseId == null || exerciseId.length() > 40 || catalog.exercise(exerciseId).isEmpty()) {
            throw ApiException.notFound("No such exercise.");
        }
    }

    static CustomContent normalize(CustomRequest r) {
        if ((r.repsMin() == null) != (r.repsMax() == null)) {
            throw ApiException.badRequest("invalid_reps", "Enter both the lowest and highest reps, or leave both empty.");
        }
        if (r.repsMin() != null && r.repsMin() > r.repsMax()) {
            throw ApiException.badRequest("invalid_reps", "The lowest reps can't be more than the highest.");
        }
        return new CustomContent(text(r.name()), lines(r.steps()), lines(r.cues()), lines(r.mistakes()), text(r.notes()),
                r.hideDefaultImages(), r.sets(), r.repsMin(), r.repsMax(), r.restSec());
    }

    private static String text(String s) {
        if (s == null) return null;
        String t = s.strip();
        return t.isEmpty() ? null : t;
    }

    private static List<String> lines(List<String> list) {
        if (list == null) return null;
        return list.stream().filter(Objects::nonNull).map(String::strip).filter(s -> !s.isEmpty()).toList();
    }
}
