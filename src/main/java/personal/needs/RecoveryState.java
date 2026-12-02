package personal.needs;

/** Per-body arithmetic; stores only primitive values, never a body reference. */
public final class RecoveryState {
    private double endurance = Double.NaN;
    private double fatigue = Double.NaN;
    private long combatUntil = Long.MIN_VALUE;
    private long previousAt = Long.MIN_VALUE;
    private double nextEndurance;
    private double nextFatigue;

    public void sample(long now, boolean fighting, double currentEndurance, double currentFatigue,
                       boolean combatOverride, double generalFactor, double combatFactor,
                       double fatigueFactor) {
        if (now < previousAt) {
            endurance = Double.NaN; fatigue = Double.NaN; combatUntil = Long.MIN_VALUE;
        }
        previousAt = now;
        if (fighting) combatUntil = now + 750;
        boolean combat = fighting || now < combatUntil;
        double factor = combat && combatOverride ? combatFactor : generalFactor;
        nextEndurance = currentEndurance;
        nextFatigue = currentFatigue;
        if (Double.isFinite(endurance) && Double.isFinite(currentEndurance) && currentEndurance < endurance)
            nextEndurance += (endurance - currentEndurance) * factor;
        if (combat && combatOverride && Double.isFinite(fatigue) && Double.isFinite(currentFatigue)
                && currentFatigue > fatigue)
            nextFatigue -= (currentFatigue - fatigue) * fatigueFactor;
    }

    public double endurance() { return nextEndurance; }
    public double fatigue() { return nextFatigue; }
    // Commit actual post-write stats. A rejected setter must not invent recovery.
    public void commit(double actualEndurance, double actualFatigue) {
        endurance = actualEndurance; fatigue = actualFatigue;
    }
}
