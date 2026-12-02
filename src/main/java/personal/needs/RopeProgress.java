package personal.needs;

/** Completion policy: reaching a different Z in mid-air is never success. */
public final class RopeProgress {
    public static final int RUNNING=1, DONE=2, FAILED=-1;
    private final int landingLevel;
    private final long started;
    private boolean cancelled;
    private boolean engineSeen;
    private boolean timedOut;
    public RopeProgress(int landingLevel, long started) {
        this.landingLevel=landingLevel; this.started=started;
    }
    public void cancel() { cancelled=true; }
    public int update(long now, boolean dead, boolean climbing, boolean nativeState,
                      boolean solidFloor, double z) {
        if (dead) return FAILED;
        engineSeen |= nativeState || climbing;
        timedOut |= now<started || now-started>60000;
        // Never interrupt the engine above the ground, including after cancel.
        if (climbing || !solidFloor) return RUNNING;
        if (cancelled || timedOut) return FAILED;
        if (engineSeen && Double.isFinite(z) && Math.abs(z-landingLevel)<0.15) return DONE;
        return now-started>1500 ? FAILED : RUNNING;
    }
}
