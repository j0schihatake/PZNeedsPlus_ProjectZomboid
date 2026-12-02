package personal.needs;

/** Building identity must not suppress connections between its floors. */
final class RopeRoutePolicy {
    private RopeRoutePolicy() {}
    static boolean allow(boolean up, boolean currentlyInside, boolean goalInside,
                         int currentFloor, int goalFloor) {
        if (currentlyInside && goalInside) return currentFloor != goalFloor;
        return up ? !currentlyInside : !goalInside;
    }
}
