package com.gymguide.plan.store;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "workout_plans")
public class WorkoutPlanEntity {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "week_start", nullable = false)
    private LocalDate weekStart;

    @Column(name = "inputs_hash", nullable = false, length = 64)
    private String inputsHash;

    @Column(name = "structure_hash", length = 64)
    private String structureHash;

    @Column(nullable = false)
    private int version;

    @Column(name = "plan_json", nullable = false, length = 200000)
    private String planJson;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected WorkoutPlanEntity() {
    }

    public WorkoutPlanEntity(UUID userId, LocalDate weekStart) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.weekStart = weekStart;
        this.createdAt = Instant.now();
    }

    public void replace(String hash, String json) {
        replace(hash, null, json);
    }

    public void replace(String hash, String structure, String json) {
        this.inputsHash = hash;
        if (structure != null) this.structureHash = structure;
        this.planJson = json;
        this.version++;
        this.createdAt = Instant.now();
    }

    public void updateJson(String json) {
        this.planJson = json;
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public LocalDate getWeekStart() { return weekStart; }
    public String getInputsHash() { return inputsHash; }
    public String getStructureHash() { return structureHash; }
    public int getVersion() { return version; }
    public String getPlanJson() { return planJson; }
}
