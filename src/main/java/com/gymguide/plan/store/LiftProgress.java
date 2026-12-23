package com.gymguide.plan.store;

import com.gymguide.plan.engine.LiftProgression.State;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "lift_progress")
public class LiftProgress {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "exercise_id", nullable = false, length = 40)
    private String exerciseId;

    @Column(name = "weight_kg")
    private Double weightKg;

    @Column(nullable = false)
    private int sets;

    @Column(name = "target_reps", nullable = false)
    private int targetReps;

    @Column(name = "reps_min", nullable = false)
    private int repsMin;

    @Column(name = "reps_max", nullable = false)
    private int repsMax;

    @Column(name = "baseline_sets", nullable = false)
    private int baselineSets;

    @Column(name = "weight_week", nullable = false)
    private LocalDate weightWeek;

    @Column(name = "progressed_week")
    private LocalDate progressedWeek;

    @Column(name = "last_session_week")
    private LocalDate lastSessionWeek;

    @Column(name = "last_hit", nullable = false)
    private boolean lastHit;

    protected LiftProgress() {
    }

    public LiftProgress(UUID userId, String exerciseId, State s) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.exerciseId = exerciseId;
        apply(s);
    }

    public void apply(State s) {
        this.weightKg = s.weightKg();
        this.sets = s.sets();
        this.targetReps = s.targetReps();
        this.repsMin = s.repsMin();
        this.repsMax = s.repsMax();
        this.baselineSets = s.baselineSets();
        this.weightWeek = s.weightWeek();
        this.progressedWeek = s.progressedWeek();
        this.lastSessionWeek = s.lastSessionWeek();
        this.lastHit = s.lastHit();
    }

    public State state() {
        return new State(weightKg, sets, targetReps, repsMin, repsMax, baselineSets, weightWeek, progressedWeek, lastSessionWeek, lastHit);
    }

    public UUID getUserId() { return userId; }
    public String getExerciseId() { return exerciseId; }
}
