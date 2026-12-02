package personal.needs;

import java.util.WeakHashMap;
import me.zed_0xff.zombie_buddy.Exposer;
import zombie.characters.CharacterStat;
import zombie.characters.IsoGameCharacter;
import zombie.characters.IsoPlayer;

/** Game-thread integration. No bytecode patches or global Stats.set hooks. */
@Exposer.LuaClass
public final class PZNeedsPlusAPI {
    private static final PZNeedsPlusAPI INSTANCE = new PZNeedsPlusAPI();
    private final WeakHashMap<IsoGameCharacter, RecoveryState> states = new WeakHashMap<>();
    private boolean override;
    private double general, combat, fatigue;
    public static PZNeedsPlusAPI getInstance() { return INSTANCE; }
    private final NativeRopeBridge ropes = new NativeRopeBridge();
    private final RopeRoutes ropeRoutes = new RopeRoutes(ropes);
    public void configureTraversal(boolean enabled) { ropes.setEnabled(enabled); ropeRoutes.setEnabled(enabled); }
    public int npcRopeActiveCount() { return ropes.activeCount(); }
    public boolean npcRopeRouteBegin(IsoGameCharacter body, float x, float y, float z, long now) { return ropeRoutes.begin(body, x, y, z, now); }
    public int npcRopeRouteStep(IsoGameCharacter body, long now) { return ropeRoutes.step(body, now); }
    public void npcRopeRouteCancel(IsoGameCharacter body) { ropeRoutes.cancel(body); }
    public boolean npcRopeRouteMoving(IsoGameCharacter body) { return ropeRoutes.moving(body); }
    public float npcRopeRouteTargetX(IsoGameCharacter body) { return ropeRoutes.targetX(body); }
    public float npcRopeRouteTargetY(IsoGameCharacter body) { return ropeRoutes.targetY(body); }
    public float npcRopeRouteTargetZ(IsoGameCharacter body) { return ropeRoutes.targetZ(body); }
    public boolean npcRopeWindowDown(IsoGameCharacter body, zombie.iso.objects.IsoWindow window, long now) { return ropes.windowDown(body, window, now); }
    public boolean npcRopeBegin(IsoGameCharacter body, boolean up, long now) { return ropes.begin(body, up, now); }
    public int npcRopeUpdate(IsoGameCharacter body, long now) { return ropes.update(body, now); }
    public void npcRopeTick(long now) { ropes.tick(now); }
    public boolean npcRopeActive(IsoGameCharacter body) { return ropes.active(body); }
    public void npcRopeCancel(IsoGameCharacter body) { ropes.cancel(body); }
    public String version() { return "0.2.2-dev"; }
    private static double factor(double percent, double maximum) {
        return Double.isFinite(percent) ? Math.max(0, Math.min(maximum, percent)) / 100 : 0;
    }
    public void configure(boolean combatOverride, double generalPercent, double combatPercent, double fatiguePercent) {
        double g = factor(generalPercent, 100), c = factor(combatPercent, 90), f = factor(fatiguePercent, 90);
        if (override != combatOverride || general != g || combat != c || fatigue != f) states.clear();
        override = combatOverride; general = g; combat = c; fatigue = f;
    }
    public void reset() { states.clear(); ropeRoutes.reset(); ropes.reset(); }
    public void update(IsoGameCharacter body, long now) {
        if (body == null || body.isDead()) { states.remove(body); return; }
        if (general == 0 && (!override || combat == 0 && fatigue == 0)) return;
        var stats = body.getStats();
        if (stats == null) return;
        var state = states.computeIfAbsent(body, unused -> new RecoveryState());
        boolean fighting = body.isAttacking() || body instanceof IsoPlayer player && player.isTargetedByZombie();
        float e = stats.get(CharacterStat.ENDURANCE), f = stats.get(CharacterStat.FATIGUE);
        state.sample(now, fighting, e, f, override, general, combat, fatigue);
        if (Double.isFinite(state.endurance()) && state.endurance() != e)
            stats.set(CharacterStat.ENDURANCE, (float) Math.min(CharacterStat.ENDURANCE.getMaximumValue(), state.endurance()));
        if (Double.isFinite(state.fatigue()) && state.fatigue() != f)
            stats.set(CharacterStat.FATIGUE, (float) Math.max(CharacterStat.FATIGUE.getMinimumValue(), state.fatigue()));
        state.commit(stats.get(CharacterStat.ENDURANCE), stats.get(CharacterStat.FATIGUE));
    }
}
