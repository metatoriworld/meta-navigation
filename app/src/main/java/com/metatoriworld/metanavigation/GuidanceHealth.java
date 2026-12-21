package com.metatoriworld.metanavigation;

/** Pure state and position validation shared by live guidance and host-side regression tests.
 *  No SDK or Android dependencies; no simulated coordinates enter the live SDK. */
public final class GuidanceHealth {
    public enum State { IDLE, STARTING, WAITING, ACTIVE, REROUTING, RETRY_REQUIRED }
    public static final long FIX_TTL_MS = 5000L;
    public static final long REROUTE_TIMEOUT_MS = 30000L;
    private State state = State.IDLE;
    private long lastFix = -1L;
    private long rerouteAt = -1L;

    public void begin() { state = State.STARTING; invalidateFix(); rerouteAt = -1L; }
    public void started() { if (state == State.STARTING) state = State.WAITING; }
    public void end() { state = State.IDLE; invalidateFix(); rerouteAt = -1L; }
    public boolean hasStarted() { return state != State.IDLE && state != State.STARTING; }
    public void reroute(long now) {
        if (!hasStarted()) return;
        if (state != State.REROUTING) rerouteAt = now;
        state = State.REROUTING; invalidateFix();
    }
    public void resolved() {
        if (hasStarted()) { state = State.WAITING; invalidateFix(); rerouteAt = -1L; }
    }
    public void routeError() {
        if (hasStarted()) { state = State.RETRY_REQUIRED; invalidateFix(); rerouteAt = -1L; }
    }
    public void invalidateFix() {
        lastFix = -1L;
        if (state == State.ACTIVE) state = State.WAITING;
    }
    public boolean acceptFix(long now) {
        if (state != State.WAITING && state != State.ACTIVE) return false;
        lastFix = now; state = State.ACTIVE; return true;
    }
    public State state(long now) {
        if (state == State.ACTIVE && !fresh(now)) return State.WAITING;
        if (state == State.REROUTING && now - rerouteAt >= REROUTE_TIMEOUT_MS) return State.RETRY_REQUIRED;
        return state;
    }
    public boolean fresh(long now) {
        return state == State.ACTIVE && lastFix >= 0 && now >= lastFix && now - lastFix <= FIX_TTL_MS;
    }
    public boolean blockedByRoute(long now) {
        State s = state(now);
        return s == State.REROUTING || s == State.RETRY_REQUIRED;
    }
    /** SDK reports UTC measurement time; do not refresh an old fix just because a callback arrived. */
    public static boolean usablePosition(boolean valid, boolean trusted, double x, double y, long ageMs) {
        return valid && trusted && Double.isFinite(x) && Double.isFinite(y)
            && ageMs >= -5000L && ageMs <= 10000L;
    }
    public static boolean canShowRouteData(boolean positionValid, boolean primaryRoutePresent,
                                           boolean sameDisplayedRoute) {
        return positionValid && primaryRoutePresent && sameDisplayedRoute;
    }
}
