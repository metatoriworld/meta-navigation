package com.metatoriworld.metanavigation;

/** SDK presentation decisions without altering route or voice data. */
public final class GuidePresentation {
    private GuidePresentation() {}
    public static boolean actionable(int code, int distance) {
        return code >= 0 && code != 100 && distance >= 0;
    }
    /** 0=current; 1=following direction; -1=no verified actionable direction. */
    public static int primary(int currentCode, int currentDistance, int nextCode, int nextDistance) {
        if (actionable(currentCode, currentDistance)) return 0;
        if (actionable(nextCode, nextDistance)) return 1;
        return -1;
    }
    public static boolean secondary(int currentCode, int currentDistance, int nextCode, int nextDistance) {
        return actionable(currentCode, currentDistance) && actionable(nextCode, nextDistance)
            && nextDistance > currentDistance;
    }
    public static boolean canShowSafetyData(boolean trusted, boolean running) {
        return trusted && running;
    }
}
