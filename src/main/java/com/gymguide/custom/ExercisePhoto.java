package com.gymguide.custom;

import com.gymguide.crypto.EncryptedConverters;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/** A user's own photo for an exercise: always a re-encoded JPEG, encrypted at rest. */
@Entity
@Table(name = "exercise_photos")
public class ExercisePhoto {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "exercise_id", nullable = false, length = 40)
    private String exerciseId;

    @Convert(converter = EncryptedConverters.BytesConverter.class)
    @JdbcTypeCode(SqlTypes.VARBINARY)
    @Column(name = "data", nullable = false, length = 8_000_000)
    private byte[] data;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ExercisePhoto() {
    }

    public ExercisePhoto(UUID userId, String exerciseId, byte[] jpeg) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.exerciseId = exerciseId;
        this.data = jpeg;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getExerciseId() { return exerciseId; }
    public byte[] getData() { return data; }
    public Instant getCreatedAt() { return createdAt; }
}
