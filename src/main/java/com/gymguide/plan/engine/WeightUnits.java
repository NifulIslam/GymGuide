package com.gymguide.plan.engine;

/** Display conversion. Loads are always stored in kilograms. */
public final class WeightUnits {

    public static final double LB_PER_KG = 2.2046226218;
    public static final String LB = "LB";
    public static final String KG = "KG";

    private WeightUnits() {
    }

    public static String normalize(String unit) {
        return KG.equalsIgnoreCase(unit) ? KG : LB;
    }

    public static boolean pounds(String unit) {
        return !KG.equals(normalize(unit));
    }

    public static double toDisplay(double kg, String unit) {
        if (!pounds(unit)) return round(kg, 1);
        return round(kg * LB_PER_KG, 1);
    }

    public static double toKg(double display, String unit) {
        if (!pounds(unit)) return display;
        return display / LB_PER_KG;
    }

    public static String label(String unit) {
        return pounds(unit) ? "lb" : "kg";
    }

    public static String format(double kg, String unit) {
        double v = toDisplay(kg, unit);
        String n = v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
        return n + " " + label(unit);
    }

    private static double round(double v, int places) {
        double f = Math.pow(10, places);
        return Math.round(v * f) / f;
    }
}
