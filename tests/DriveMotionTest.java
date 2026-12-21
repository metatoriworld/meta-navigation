package com.metatoriworld.metanavigation;

public final class DriveMotionTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        check(DriveMotion.delta(359, 1) == 2, "north wrap forward");
        check(DriveMotion.delta(1, 359) == -2, "north wrap backward");
        check(DriveMotion.stableHeading(90, 93, 50) == 90, "straight jitter");
        check(DriveMotion.stableHeading(90, 240, 0) == 90, "stopped heading");
        check(DriveMotion.stableHeading(90, 240, null) == 90, "unknown speed");
        check(DriveMotion.stableHeading(90, Float.NaN, 50) == 90, "invalid heading");
        check(DriveMotion.stableHeading(Float.NaN, 360, 30) == 0, "initial heading");
        check(DriveMotion.stableHeading(90, 180, 30) > 160, "real turn");
        check(DriveMotion.mixHeading(359, 1, .5f) == 0, "interpolate through north");
        check(DriveMotion.progress(1000, 800) == 1, "never extrapolate");
        check(DriveMotion.progress(-1, 800) == 0, "nonnegative fraction");
        check(DriveMotion.duration(1000) == 800, "normal interval");
        check(DriveMotion.duration(10000) == 900, "bounded dropout recovery");
        check(DriveMotion.holdStationary(4, 4, 0), "stopped jitter");
        check(!DriveMotion.holdStationary(4, 4, 20), "moving fix retained");
        check(!DriveMotion.holdStationary(20, 0, 0), "large correction retained");
        System.out.println("16 display motion checks passed");
    }
}
