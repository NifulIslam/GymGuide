package com.gymguide.plan.store;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.UUID;

/**
 * Per-day session state machine: NOT_STARTED → IN_PROGRESS → COMPLETED (reset returns to NOT_STARTED).
 * slotStates holds one char per exercise: P pending, D done, S skipped.
 */
@Entity
@Table(name = "day_progress")
public class DayProgress {

    public enum Status { IN_PROGRESS, COMPLETED }

    public static final char PENDING = 'P';
    public static final char DONE = 'D';
    public static final char SKIPPED = 'S';

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "day_date", nullable = false)
    private LocalDate dayDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "slot_states", nullable = false, length = 200)
    private String slotStates;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected DayProgress() {
    }

    public DayProgress(UUID userId, LocalDate date, int slots) {
        this.id = UUID.randomUUID();
        this.userId = userId;
        this.dayDate = date;
        this.status = Status.IN_PROGRESS;
        this.slotStates = String.valueOf(PENDING).repeat(slots);
        this.startedAt = Instant.now();
    }

    /** Keeps the state string aligned with the plan after a mid-week regeneration or swap. */
    public void replaceStates(String states) {
        this.slotStates = states;
    }

    public void resize(int slots) {
        if (slotStates.length() == slots) return;
        char[] next = new char[slots];
        Arrays.fill(next, PENDING);
        for (int i = 0; i < Math.min(slots, slotStates.length()); i++) next[i] = slotStates.charAt(i);
        slotStates = new String(next);
    }

    public void mark(int slot, char state) {
        if (status == Status.COMPLETED) throw new IllegalStateException("Day already completed");
        char[] c = slotStates.toCharArray();
        c[slot] = state;
        slotStates = new String(c);
    }

    public char state(int slot) {
        return slotStates.charAt(slot);
    }

    public void complete() {
        slotStates = slotStates.replace(PENDING, SKIPPED);
        status = Status.COMPLETED;
        completedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public LocalDate getDayDate() { return dayDate; }
    public Status getStatus() { return status; }
    public String getSlotStates() { return slotStates; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getCompletedAt() { return completedAt; }
}
