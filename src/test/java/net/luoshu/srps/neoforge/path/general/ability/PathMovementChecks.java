package net.luoshu.srps.neoforge.path.general.ability;

import java.util.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static net.luoshu.srps.neoforge.path.general.ability.PathAbilityDesign.Kind.*;

// 检查通用组合、扫掠接触和跨编辑的运动预算。
public final class PathMovementChecks {
    public static void run() {
        for(var kinds:List.of(List.of(SELF,FILTER,SUPPORT),List.of(SELF,SUPPORT),
            List.of(READ,RATIO,DIRECTION,SELF,FILTER,MOTION),List.of(READ,RATIO,DIRECTION,SELF,MOTION),
            List.of(READ,RATIO,RANGE,FILTER,HARM),List.of(READ,RATIO,DIRECTION,RANGE,MOTION))) {
            var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
            for(int i=0;i<kinds.size();i++) {
                nodes.add(PathAbilityDesign.Node.module("n"+i,kinds.get(i),0,0));
                edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"n"+(i-1),"n"+i));
            }
            check(new PathAbilityDesign.Graph(nodes,edges).compile(1).size()==1,"composed result must compile: "+kinds);
        }
        rejects(() -> PathAbilityDesign.Graph.validateRoute(List.of(node(READ),node(RATIO),node(SELF),node(MOTION))));
        rejects(() -> node(FILTER).withPreset(1000));
        rejects(() -> node(RANGE).withPreset(1201));
        check(node(RATIO).withPreset(2000).setting()==2,"amplification reaches 200 percent");
        check(node(RANGE).withPreset(1200).setting()==6,"range caps at six blocks");
        rejects(() -> new PathAbilityRule(PathAbilityRule.Trigger.MOVE,List.of()).validateAvailable(net.luoshu.srps.neoforge.path.general.PathType.HUNT));
        var state=new PathAbilityCircuitState();state.spendMotion(10,.2);state.clear();
        check(Math.abs(state.motionAllowance(10)-.05)<1e-8,"editing must not reset same-tick motion budget");
        check(state.motionAllowance(11)==.25,"new tick renews motion budget");
        var segment=new PathAbilityMovement.Segment(new AABB(0,0,0,1,2,1),new Vec3(4,0,0));
        check(PathAbilityMovement.intersects(segment,new AABB(2,0,0,3,2,1)),"fast movement detects crossed entity");
        check(!PathAbilityMovement.intersects(segment,new AABB(2,0,2,3,2,3)),"nearby entity is not a collision");
        var diagonal=new PathAbilityMovement.Segment(new AABB(0,0,0,1,1,1),new Vec3(4,0,4));
        check(!PathAbilityMovement.intersects(diagonal,new AABB(0,0,3,1,1,4)),"swept AABB alone is insufficient");
        check(!PathAbilityMovement.finite(new Vec3(Double.NaN,0,0)),"reject non-finite movement");
        var impulse=new PathMovementSync.Impulse(.01,0,-.02);
        var current=new Vec3(-.2,-.0784,.1);
        check(impulse.apply(current).distanceTo(new Vec3(-.19,-.0784,.08))<1e-10,"relative impulse preserves gravity and newer controls");
        check(Math.abs(new PathMovementSync.Impulse(.1,0,0).apply(new Vec3(1.99,0,0)).length()-2)<1e-10,"client caps late impulses against its current velocity");
        check(new PathMovementSync.Impulse(.1,0,0).apply(new Vec3(3,0,0)).equals(new Vec3(3,0,0)),"do not erase faster vanilla flight or knockback");
        var buffer=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),net.minecraft.core.RegistryAccess.EMPTY);
        try {
            PathMovementSync.Impulse.CODEC.encode(buffer,impulse);
            check(PathMovementSync.Impulse.CODEC.decode(buffer).equals(impulse),"relative impulse network roundtrip");
        } finally {buffer.release();}
        rejects(() -> new PathMovementSync.Impulse(Double.NaN,0,0));
        rejects(() -> new PathMovementSync.Impulse(.2,.2,0));
        check(node(READ).affinity(net.luoshu.srps.neoforge.path.general.PathType.TRAILBLAZE)==PathNodeAffinities.Status.GOOD,"speed has movement affinity");
        check(node(READ).withPreset(1).affinity(net.luoshu.srps.neoforge.path.general.PathType.TRAILBLAZE)==PathNodeAffinities.Status.POOR,"health is not movement affinity");
        System.out.println("Movement checks passed: compositions, parameter bounds, swept contacts and shared motion budget.");
    }
    private static PathAbilityDesign.Node node(PathAbilityDesign.Kind kind) {return PathAbilityDesign.Node.module(kind.getSerializedName(),kind,0,0);}
    private static void check(boolean success,String message) {if(!success)throw new AssertionError(message);}
    private static void rejects(Runnable action) {
        try {action.run();}catch(IllegalArgumentException expected) {return;}
        throw new AssertionError("Expected invalid movement graph or parameter");
    }
}
