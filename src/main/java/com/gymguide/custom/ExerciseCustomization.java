package com.gymguide.custom;

import com.gymguide.crypto.EncryptedConverters;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "exercise_customizations")
public class ExerciseCustomization {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "exercise_id", nullable = false, length = 40)
    private String exerciseId;

    @Convert(converter = EncryptedConverters.StringConverter.class)
    @Column(name = "content", nullable = false, length = 60000)
    private String content;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ExerciseCustomization() {
    }

    public ExerciseCustomization(UUID userId, String exerciseId) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.exerciseId = exerciseId;
    }

    public void update(String contentJson) {
        this.content = contentJson;
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getExerciseId() { return exerciseId; }
    public String getContent() { return content; }
    public Instant getUpdatedAt() { return updatedAt; }
}
