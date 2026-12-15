package com.gymguide.plan.engine.rx;

/** Sets × reps @ effort, plus rest. rir = reps in reserve at the end of each set. */
public record Prescription(int sets, int repsMin, int repsMax, int restSec, int rir, String intensity) {

    public Prescription withSets(int s) {
        return new Prescription(s, repsMin, repsMax, restSec, rir, intensity);
    }

    public Prescription withReps(int min, int max) {
        return new Prescription(sets, min, max, restSec, rir, intensity);
    }

    public Prescription withRest(int r) {
        return new Prescription(sets, repsMin, repsMax, r, rir, intensity);
    }

    public Prescription withRir(int r) {
        return new Prescription(sets, repsMin, repsMax, restSec, r, intensity);
    }

    public Prescription withIntensity(String i) {
        return new Prescription(sets, repsMin, repsMax, restSec, rir, i);
    }

    public double avgReps() {
        return (repsMin + repsMax) / 2.0;
    }
}
