package com.metatoriworld.metanavigation;
public final class GuidePresentationTest {
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
    public static void main(String[] args) {
        check(GuidePresentation.primary(100,0,2,311)==1,"departure promotes upcoming right turn");
        check(GuidePresentation.primary(100,0,2,112)==1,"departure still skipped as distance falls");
        check(GuidePresentation.primary(100,10,2,112)==1,"departure never actionable");
        check(GuidePresentation.primary(1,0,2,112)==0,"real turn at zero retained");
        check(GuidePresentation.primary(1,-1,2,112)==1,"passed turn skipped");
        check(GuidePresentation.primary(100,0,2,-1)==-1,"no fabricated turn for unverified next");
        check(GuidePresentation.primary(101,0,-1,-1)==0,"arrival retained");
        check(GuidePresentation.primary(1000,0,2,112)==0,"waypoint retained");
        check(!GuidePresentation.secondary(100,0,2,112),"no duplicate promoted turn");
        check(!GuidePresentation.secondary(2,112,2,112),"no duplicate direction");
        check(GuidePresentation.secondary(2,112,1,220),"genuine following turn");
        check(!GuidePresentation.canShowSafetyData(false,true),"untrusted GPS");
        check(!GuidePresentation.canShowSafetyData(true,false),"no safety state");
        check(GuidePresentation.canShowSafetyData(true,true),"verified safety mode");
        System.out.println("GuidePresentationTest passed");
    }
}
