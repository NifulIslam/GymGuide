package com.gymguide.plan.store;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "catch_up")
public class CatchUpItem {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "week_start", nullable = false)
    private LocalDate weekStart;

    @Column(name = "from_date", nullable = false)
    private LocalDate fromDate;

    @Column(name = "exercise_id", nullable = false, length = 40)
    private String exerciseId;

    @Column(name = "plan_json", nullable = false, length = 4000)
    private String planJson;

    @Column(nullable = false, length = 12)
    private String status;

    protected CatchUpItem() {
    }

    public CatchUpItem(UUID userId, LocalDate weekStart, LocalDate fromDate, String exerciseId, String planJson) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.weekStart = weekStart;
        this.fromDate = fromDate;
        this.exerciseId = exerciseId;
        this.planJson = planJson;
        this.status = "PENDING";
    }

    public void setStatus(String status) { this.status = status; }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public LocalDate getWeekStart() { return weekStart; }
    public LocalDate getFromDate() { return fromDate; }
    public String getExerciseId() { return exerciseId; }
    public String getPlanJson() { return planJson; }
    public String getStatus() { return status; }
}
