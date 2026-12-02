package personal.needs;

public final class RopeRoutePolicyTest {
    private static void check(boolean value) { if (!value) throw new AssertionError(); }
    public static void main(String[] args) {
        check(RopeRoutePolicy.allow(true,true,true,0,1));
        check(RopeRoutePolicy.allow(false,true,true,2,0));
        check(!RopeRoutePolicy.allow(true,true,true,1,1));
        check(RopeRoutePolicy.allow(false,true,false,0,0));
        check(!RopeRoutePolicy.allow(true,true,false,0,0));
        check(RopeRoutePolicy.allow(true,false,true,0,0));
        check(!RopeRoutePolicy.allow(false,false,true,0,0));
        check(RopeRoutePolicy.allow(true,false,false,0,0));
        check(RopeRoutePolicy.allow(false,false,false,0,0));
        System.out.println("RopeRoutePolicy: same-building floors, base exit, entry and courtyard passed");
    }
}
