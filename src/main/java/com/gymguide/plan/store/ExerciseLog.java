package com.gymguide.plan.store;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "exercise_logs")
public class ExerciseLog {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "exercise_id", nullable = false, length = 40)
    private String exerciseId;

    @Column(name = "performed_on", nullable = false)
    private LocalDate performedOn;

    @Column(name = "sets_desc", nullable = false, length = 400)
    private String setsDesc;

    @Column(name = "top_weight")
    private Double topWeight;

    @Column(name = "total_volume", nullable = false)
    private double totalVolume;

    @Column(name = "hit_top", nullable = false)
    private boolean hitTop;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ExerciseLog() {
    }

    public ExerciseLog(UUID userId, String exerciseId, LocalDate performedOn, String setsDesc,
                       Double topWeight, double totalVolume, boolean hitTop) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.exerciseId = exerciseId;
        this.performedOn = performedOn;
        this.setsDesc = setsDesc;
        this.topWeight = topWeight;
        this.totalVolume = totalVolume;
        this.hitTop = hitTop;
        this.createdAt = Instant.now();
    }

    public int setCount() {
        return setsDesc.isEmpty() ? 0 : setsDesc.split(",").length;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getExerciseId() { return exerciseId; }
    public LocalDate getPerformedOn() { return performedOn; }
    public String getSetsDesc() { return setsDesc; }
    public Double getTopWeight() { return topWeight; }
    public double getTotalVolume() { return totalVolume; }
    public boolean isHitTop() { return hitTop; }
    public Instant getCreatedAt() { return createdAt; }
}
