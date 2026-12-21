package com.metatoriworld.metanavigation;

/** Display-only interpolation. Never use a generated frame for route progress or warnings. */
public final class DriveMotion {
    private DriveMotion() {}
    public static float normalize(float a) { return ((a % 360f) + 360f) % 360f; }
    public static float delta(float from, float to) {
        return normalize(to - from + 180f) - 180f;
    }
    public static float stableHeading(float previous, float measured, Integer speedKph) {
        if (!Float.isFinite(measured)) return previous;
        if (!Float.isFinite(previous)) return normalize(measured);
        if (speedKph == null || speedKph < 5) return previous;
        float change = delta(previous, measured);
        if (Math.abs(change) <= 5f) return previous;
        return normalize(previous + change * (Math.abs(change) < 25f ? .45f : .85f));
    }
    public static long duration(long intervalMs) {
        return Math.max(160L, Math.min(900L, intervalMs * 4L / 5L));
    }
    public static float progress(long elapsedMs, long durationMs) {
        return Math.max(0f, Math.min(1f, elapsedMs / (float)Math.max(1L, durationMs)));
    }
    public static float mix(float a, float b, float t) { return a + (b - a) * t; }
    public static float mixHeading(float a, float b, float t) {
        return normalize(a + delta(a, b) * t);
    }
    public static boolean holdStationary(float dx, float dy, Integer speedKph) {
        return speedKph != null && speedKph <= 2 && Math.hypot(dx, dy) <= 8.0;
    }
}
