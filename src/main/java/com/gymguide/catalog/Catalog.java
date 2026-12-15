package com.gymguide.catalog;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** Read-only exercise and equipment catalog, loaded once from classpath JSON. */
@Component
public class Catalog {

    public record EquipmentDef(String id, String name, String category, String image) {
    }

    private final Map<String, ExerciseDef> exercises;
    private final List<EquipmentDef> equipment;
    private final Set<String> equipmentIds;

    public Catalog(JsonMapper json) {
        this.exercises = Arrays.stream(read(json, "catalog/exercises.json", ExerciseDef[].class))
                .collect(Collectors.toMap(ExerciseDef::id, e -> e, (a, b) -> a, LinkedHashMap::new));
        this.equipment = List.of(read(json, "catalog/equipment.json", EquipmentDef[].class));
        this.equipmentIds = equipment.stream().map(EquipmentDef::id).collect(Collectors.toUnmodifiableSet());
    }

    private static <T> T read(JsonMapper json, String path, Class<T> type) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return json.readValue(in, type);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load " + path, e);
        }
    }

    public List<ExerciseDef> exercises() {
        return List.copyOf(exercises.values());
    }

    public Optional<ExerciseDef> exercise(String id) {
        return Optional.ofNullable(exercises.get(id));
    }

    public List<EquipmentDef> equipment() {
        return equipment;
    }

    public boolean isKnownEquipment(String id) {
        return equipmentIds.contains(id);
    }
}
