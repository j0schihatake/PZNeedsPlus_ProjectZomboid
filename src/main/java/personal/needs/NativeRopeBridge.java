package personal.needs;

import java.util.WeakHashMap;
import zombie.ai.State;
import zombie.ai.states.ClimbState;
import zombie.ai.states.ClimbDownState;
import zombie.characters.IsoGameCharacter;
import zombie.characters.action.ActionGroup;
import zombie.core.skinnedmodel.advancedanimation.AnimationSet;
import zombie.core.skinnedmodel.advancedanimation.AnimationVariableHandle;
import zombie.iso.IsoGridSquare;
import zombie.iso.objects.IsoWindow;
import zombie.network.GameClient;
import zombie.network.GameServer;

/** Explicit motor, not an automatic route finder. All scope is per body.
 * B42's native states move the character; this addon never writes coordinates.
 */
public final class NativeRopeBridge {
    private static final AnimationVariableHandle CAN_DOWN=AnimationVariableHandle.alloc("CanClimbDownRope");
    private record Session(RopeProgress progress, AnimationSet previous, AnimationSet temporary,
                           ActionGroup previousGroup, ActionGroup temporaryGroup,
                           boolean hadCanDown, boolean previousCanDown, State previousUp, State previousDown) {}
    private final WeakHashMap<IsoGameCharacter,Session> sessions=new WeakHashMap<>();
    private final WeakHashMap<IsoGameCharacter,Integer> outcomes=new WeakHashMap<>();

    private boolean enabled=false;
    public void setEnabled(boolean value) { if (enabled==value) return; enabled=value; if (!value) for (var session:sessions.values()) session.progress.cancel(); }
    public int activeCount() { return sessions.size(); }
    private boolean available(IsoGameCharacter body) {
        return enabled && !GameClient.client && !GameServer.server && body!=null && !body.isDead()
                && !sessions.containsKey(body) && sessions.size()<64 && !body.isClimbing();
    }
    static Integer landing(IsoGameCharacter body,IsoGridSquare square,boolean up) {
        if (square==null || (up ? !body.canClimbSheetRope(square) : !body.canClimbDownSheetRope(square))) return null;
        int x=square.getX(), y=square.getY(), z=square.getZ();
        for (int level=z; level>=-32 && level<32; level+=up ? 1 : -1) {
            var next=body.getCell().getGridSquare(x,y,level);
            if (next==null || !IsoWindow.isSheetRopeHere(next)) return null;
            if (up && IsoWindow.isTopOfSheetRopeHere(next)) return level==z ? null : level;
            if (!up && level<z && next.TreatAsSolidFloor()) return next.isFree(false) ? level : null;
        }
        return null;
    }
    private Session prepare(IsoGameCharacter body,int landing,long now) {
        var component=body.getStateMachineComponent();
        var up=component.tryGetAIState("climbrope");
        var down=component.tryGetAIState("climbdownrope");
        if (up!=null && up!=ClimbState.instance() || down!=null && down!=ClimbDownState.instance()) return null;
        var group=ActionGroup.getActionGroup("player");
        var animator=component.getAdvancedAnimator();
        var animations=AnimationSet.GetAnimationSet("player",false);
        if (group==null || animator==null || animations==null
                || group.findState("climbrope")==null || group.findState("climbdownrope")==null
                || group.findState("climbwindow")==null || !animations.containsState("climbrope")
                || !animations.containsState("climbdownrope") || !animations.containsState("climbwindow")) return null;
        var context=body.getActionContext();
        var session=new Session(new RopeProgress(landing,now),animator.animSet,animations,
                context.getGroup(),group,body.getVariable(CAN_DOWN)!=null,body.getVariableBoolean("CanClimbDownRope"),up,down);
        outcomes.remove(body);
        sessions.put(body,session);
        component.registerAIState("climbrope",ClimbState.instance());
        component.registerAIState("climbdownrope",ClimbDownState.instance());
        // Changing this context does not modify the shared ActionGroup objects.
        context.setGroup(group);
        animator.setAnimSet(animations);
        return session;
    }
    public boolean begin(IsoGameCharacter body,boolean up,long now) {
        if (!available(body)) return false;
        Integer end=landing(body,body.getCurrentSquare(),up);
        if (end==null) return false;
        var session=prepare(body,end,now);
        if (session==null) return false;
        if (up) body.climb(); else body.climbDown();
        body.getActionContext().setCurrentState(session.temporaryGroup.findState(up ? "climbrope" : "climbdownrope"));
        return true;
    }
    public boolean windowDown(IsoGameCharacter body,IsoWindow window,long now) {
        if (!available(body) || window==null || !window.IsOpen() || window.isBarricaded()
                || !window.canClimbThrough(body)) return false;
        var here=body.getCurrentSquare();var one=window.getSquare();
        if (here==null || one==null || !here.TreatAsSolidFloor()) return false;
        var other=body.getCell().getGridSquare(one.getX()-(window.isNorth()?0:1),
                one.getY()-(window.isNorth()?1:0),one.getZ());
        IsoGridSquare outside=here==one ? other : here==other ? one : null;
        Integer end=landing(body,outside,false);
        if (end==null) return false;
        var session=prepare(body,end,now);
        if (session==null) return false;
        body.climbThroughWindow(window);
        body.getActionContext().setCurrentState(session.temporaryGroup.findState("climbwindow"));
        // Native ClimbThroughWindowState explicitly skips this outcome for a
        // zombie shell, although its positioning and rope chain are valid.
        body.setVariable("ClimbWindowOutcome","rope");
        body.setVariable("CanClimbDownRope",true);
        return true;
    }
    private void restore(IsoGameCharacter body,Session session) {
        var animator=body.getStateMachineComponent().getAdvancedAnimator();
        var context=body.getActionContext();
        if (context.getGroup()==session.temporaryGroup && session.previousGroup!=null)
            context.setGroup(session.previousGroup);
        if (animator!=null && animator.animSet==session.temporary && session.previous!=null)
            animator.setAnimSet(session.previous);
        var component=body.getStateMachineComponent();
        if (component.tryGetAIState("climbrope")==ClimbState.instance()) component.registerAIState("climbrope",session.previousUp);
        if (component.tryGetAIState("climbdownrope")==ClimbDownState.instance()) component.registerAIState("climbdownrope",session.previousDown);
        if (session.hadCanDown) body.setVariable("CanClimbDownRope",session.previousCanDown);
        else body.clearVariable("CanClimbDownRope");
    }
    public void tick(long now) {
        if (sessions.isEmpty()) return;
        for (var body:sessions.keySet().toArray(new IsoGameCharacter[0])) update(body,now);
    }
    public void reset() {
        for (var entry:sessions.entrySet()) restore(entry.getKey(),entry.getValue());
        sessions.clear();outcomes.clear();
    }
    public boolean active(IsoGameCharacter body) { return sessions.containsKey(body); }
    public void cancel(IsoGameCharacter body) {
        var session=sessions.get(body);
        if (session!=null) session.progress.cancel();
    }
    public int update(IsoGameCharacter body,long now) {
        var session=sessions.get(body);
        if (session==null) return outcomes.getOrDefault(body,0);
        var square=body.getCurrentSquare();
        boolean window="climbwindow".equalsIgnoreCase(body.getCurrentActionContextStateName());
        boolean nativeState=body.getCurrentState()==ClimbState.instance()
                || body.getCurrentState()==ClimbDownState.instance();
        int result=session.progress.update(now,body.isDead(),body.isClimbing() || window,nativeState || window,
                square!=null && square.TreatAsSolidFloor(),body.getZ());
        if (result!=RopeProgress.RUNNING) {
            restore(body,session);
            sessions.remove(body);outcomes.put(body,result);
        }
        return result;
    }
}
