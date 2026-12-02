package personal.needs;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.WeakHashMap;
import zombie.ai.states.PathFindState;
import zombie.characters.IsoGameCharacter;
import zombie.characters.IsoZombie;
import zombie.iso.IsoGridSquare;
import zombie.iso.objects.IsoWindow;

/** Portal fallback inside one A-Life movement action. Walking still uses B42.
 * Building window indices avoid scanning every world square. No probe request
 * is sent to PolygonalMap2, so planning never cancels another actor's path.
 */
public final class RopeRoutes {
    public static final int RUNNING=1,DONE=2,FAILED=-1;
    private record Point(float x,float y,float z) {}
    private record Portal(int insideX,int insideY,int topZ,int outsideX,int outsideY,int bottomZ,boolean up,double cost) {
        Point approach() { return up ? new Point(outsideX+.5f,outsideY+.5f,bottomZ) : new Point(insideX+.5f,insideY+.5f,topZ); }
        String key() { return insideX+":"+insideY+":"+topZ+":"+up; }
        IsoWindow window(IsoGameCharacter body) {
            var inside=body.getCell().getGridSquare(insideX,insideY,topZ);
            var outside=body.getCell().getGridSquare(outsideX,outsideY,topZ);
            return inside==null || outside==null ? null : inside.getWindowTo(outside);
        }
    }
    private enum Phase { APPROACH,CLIMB,FINAL }
    private static final class Route {
        Point goal,target;
        Portal portal;
        Phase phase;
        final HashSet<String> tried=new HashSet<>();
        long start,progressAt,legAt;
        float px,py,pz;
        int crossings;
    }
    private final NativeRopeBridge motor;
    private final WeakHashMap<IsoGameCharacter,Route> routes=new WeakHashMap<>();
    private boolean enabled=false;
    public void setEnabled(boolean value) { enabled=value; }
    public RopeRoutes(NativeRopeBridge motor) { this.motor=motor; }

    private static double distance(IsoGameCharacter body,Point target) {
        double dx=body.getX()-target.x,dy=body.getY()-target.y,dz=body.getZ()-target.z;
        return dx*dx+dy*dy+dz*dz*9;
    }
    private static boolean arrived(IsoGameCharacter body,Point target) {
        return Math.abs(body.getZ()-target.z)<.15 && distance(body,target)<.36;
    }
    private ArrayList<Portal> candidates(IsoGameCharacter body,Point goal,HashSet<String> tried) {
        var result=new ArrayList<Portal>();
        var here=body.getCurrentSquare();
        var there=body.getCell().getGridSquare((int)Math.floor(goal.x),(int)Math.floor(goal.y),(int)Math.floor(goal.z));
        var currentBuilding=here==null ? null : here.getBuilding();
        var goalBuilding=there==null ? null : there.getBuilding();
        var buildings=body.getCell().getBuildingList();
        int inspected=0;
        for (int bi=0;bi<buildings.size() && inspected<256;bi++) {
            var building=buildings.get(bi);
            var def=building.getDef();
            if (def==null || body.getX()<def.getX()-48 || body.getX()>def.getX2()+48
                    || body.getY()<def.getY()-48 || body.getY()>def.getY2()+48) continue;
            for (int wi=0;wi<building.windows.size() && inspected<256;wi++) {
                var window=building.windows.get(wi);inspected++;
                if (window==null || !window.IsOpen() || window.isBarricaded()) continue;
                var a=window.getSquare();
                if (a==null) continue;
                var b=body.getCell().getGridSquare(a.getX()-(window.isNorth()?0:1),
                        a.getY()-(window.isNorth()?1:0),a.getZ());
                if (b==null) continue;
                IsoGridSquare inside=a.getBuilding()==building ? a : b.getBuilding()==building ? b : null;
                if (inside==null || !inside.TreatAsSolidFloor()) continue;
                var outside=inside==a ? b : a;
                if (!IsoWindow.isTopOfSheetRopeHere(outside)) continue;
                Integer bottom=NativeRopeBridge.landing(body,outside,false);
                if (bottom==null) continue;
                for (boolean up:new boolean[]{true,false}) {
                    if (!RopeRoutePolicy.allow(up,currentBuilding==building,goalBuilding==building,
                            (int)Math.floor(body.getZ()),(int)Math.floor(goal.z))) continue;
                    var approach=up ? new Point(outside.getX()+.5f,outside.getY()+.5f,bottom)
                            : new Point(inside.getX()+.5f,inside.getY()+.5f,inside.getZ());
                    var end=up ? new Point(inside.getX()+.5f,inside.getY()+.5f,inside.getZ())
                            : new Point(outside.getX()+.5f,outside.getY()+.5f,bottom);
                    double cost=Math.sqrt(distance(body,approach))
                            +Math.hypot(end.x-goal.x,end.y-goal.y)+Math.abs(end.z-goal.z)*4;
                    var portal=new Portal(inside.getX(),inside.getY(),inside.getZ(),outside.getX(),outside.getY(),bottom,up,cost);
                    if (!tried.contains(portal.key())) result.add(portal);
                }
            }
        }
        result.sort(Comparator.comparingDouble(Portal::cost));
        return result;
    }
    private static boolean walk(IsoGameCharacter body,Point point) {
        var square=body.getCell().getGridSquare((int)Math.floor(point.x),(int)Math.floor(point.y),(int)Math.floor(point.z));
        if (square==null || !square.TreatAsSolidFloor()) return false;
        var behavior=body.getPathFindBehavior2();
        if (behavior==null) return false;
        behavior.cancel();body.setPath2(null);
        if (body instanceof IsoZombie zombie) { zombie.setTarget(null);zombie.setUseless(true); }
        behavior.pathToLocationF(point.x,point.y,point.z);
        body.setVariable("bPathfind",true);
        body.changeState(PathFindState.instance());
        return true;
    }
    private boolean choose(IsoGameCharacter body,Route route,long now) {
        if (route.tried.size()>=8 || route.crossings>=4) return false;
        for (var portal:candidates(body,route.goal,route.tried)) {
            if (route.tried.size()>=8) break;
            route.tried.add(portal.key());
            if (walk(body,portal.approach())) {
                route.portal=portal;route.target=portal.approach();route.phase=Phase.APPROACH;
                progress(body,route,now);route.legAt=now;return true;
            }
        }
        return false;
    }
    private static void progress(IsoGameCharacter body,Route route,long now) {
        route.px=body.getX();route.py=body.getY();route.pz=body.getZ();route.progressAt=now;
    }
    public boolean begin(IsoGameCharacter body,float x,float y,float z,long now) {
        if (!enabled || zombie.network.GameClient.client || zombie.network.GameServer.server || body==null || body.isDead() || motor.active(body) || !Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) return false;
        var route=new Route();route.goal=new Point(x,y,z);route.start=now;
        if (!choose(body,route,now)) return false;
        routes.put(body,route);return true;
    }
    public boolean moving(IsoGameCharacter body) {
        var route=routes.get(body);return route!=null && route.phase!=Phase.CLIMB;
    }
    public float targetX(IsoGameCharacter body) { var r=routes.get(body);return r==null ? body.getX() : r.target.x; }
    public float targetY(IsoGameCharacter body) { var r=routes.get(body);return r==null ? body.getY() : r.target.y; }
    public float targetZ(IsoGameCharacter body) { var r=routes.get(body);return r==null ? body.getZ() : r.target.z; }
    public void cancel(IsoGameCharacter body) { motor.cancel(body);routes.remove(body); }
    public void reset() { routes.clear(); }
    private int finish(IsoGameCharacter body,int status) { routes.remove(body);return status; }
    public int step(IsoGameCharacter body,long now) {
        var route=routes.get(body);
        if (route==null) return FAILED;
        if (!enabled || body.isDead() || now<route.start || now-route.start>120000) {
            cancel(body);return FAILED;
        }
        if (route.phase==Phase.CLIMB) {
            int status=motor.update(body,now);
            if (status==RopeProgress.RUNNING) return RUNNING;
            if (status!=RopeProgress.DONE) return finish(body,FAILED);
            route.crossings++;
            route.target=route.goal;route.phase=Phase.FINAL;
            if (!walk(body,route.target)) return finish(body,FAILED);
            progress(body,route,now);route.legAt=now;return RUNNING;
        }
        if (arrived(body,route.target)) {
            if (route.phase==Phase.FINAL) return finish(body,DONE);
            body.getPathFindBehavior2().cancel();body.setVariable("bPathfind",false);
            boolean begun=route.portal.up ? motor.begin(body,true,now) : motor.windowDown(body,route.portal.window(body),now);
            if (!begun) return choose(body,route,now) ? RUNNING : finish(body,FAILED);
            route.phase=Phase.CLIMB;return RUNNING;
        }
        double dx=body.getX()-route.px,dy=body.getY()-route.py,dz=body.getZ()-route.pz;
        if (dx*dx+dy*dy+dz*dz>.04) progress(body,route,now);
        if (now-route.progressAt>6000 || now-route.legAt>45000)
            return choose(body,route,now) ? RUNNING : finish(body,FAILED);
        return RUNNING;
    }
}
