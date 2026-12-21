package com.metatoriworld.metanavigation;

public final class GuidanceHealthTest {
    private static int checks;
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
        checks++;
    }
    public static void main(String[] args) {
        GuidanceHealth h = new GuidanceHealth();
        check(h.state(0) == GuidanceHealth.State.IDLE, "initial idle");
        check(!h.acceptFix(1), "no guidance before start");
        h.begin();
        check(h.state(10) == GuidanceHealth.State.STARTING && !h.acceptFix(10), "wait SDK start");
        h.started();
        check(h.state(11) == GuidanceHealth.State.WAITING, "indoor / no valid satellite");
        check(!h.fresh(11), "no live announcements before valid fix");
        check(!GuidanceHealth.usablePosition(false, true, 1, 2, 0), "invalid raw");
        check(!GuidanceHealth.usablePosition(true, false, 1, 2, 0), "untrusted match");
        check(!GuidanceHealth.usablePosition(true, true, Double.NaN, 2, 0), "nonfinite position");
        check(!GuidanceHealth.usablePosition(true, true, 1, 2, 10001), "old SDK measurement");
        check(!GuidanceHealth.usablePosition(true, true, 1, 2, -5001), "future measurement");
        check(GuidanceHealth.usablePosition(true, true, 1, 2, 100), "valid SDK measurement");
        check(!GuidanceHealth.canShowRouteData(true, false, false), "route absent");
        check(!GuidanceHealth.canShowRouteData(true, true, false), "wrong route");
        check(!GuidanceHealth.canShowRouteData(false, true, true), "bad GPS");
        check(GuidanceHealth.canShowRouteData(true, true, true), "verified route match");
        check(h.acceptFix(1000) && h.fresh(1000), "live guidance");
        check(h.fresh(6000) && !h.fresh(6001), "silent callback timeout");
        check(h.state(6001) == GuidanceHealth.State.WAITING, "signal loss waiting");
        check(h.acceptFix(7000) && h.fresh(7000), "signal recovery");
        h.invalidateFix();
        check(!h.fresh(7001), "explicit invalid GPS clears previous fix");
        h.reroute(8000);
        check(h.blockedByRoute(8000) && !h.acceptFix(8000), "hide old route during reroute");
        h.reroute(10000);
        check(h.state(37999) == GuidanceHealth.State.REROUTING, "reroute pending");
        check(h.state(38000) == GuidanceHealth.State.RETRY_REQUIRED, "reroute timeout");
        h.resolved();
        check(h.state(38000) == GuidanceHealth.State.WAITING && !h.fresh(38000), "new route needs new fix");
        check(h.acceptFix(39000), "recover after reroute");
        h.routeError();
        check(h.state(39001) == GuidanceHealth.State.RETRY_REQUIRED && !h.acceptFix(39001), "reroute error blocks stale route");
        h.end();
        check(h.state(39002) == GuidanceHealth.State.IDLE && !h.fresh(39002), "end clears guide");
        h.begin();h.started();
        check(!h.fresh(40000) && h.acceptFix(40000), "new session has no prior state");
        System.out.println("PASS: " + checks + " guidance regression checks");
    }
}
