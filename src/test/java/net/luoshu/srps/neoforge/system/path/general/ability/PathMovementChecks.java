package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.network.PathMovementSync;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;

import java.util.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;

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
        rejects(() -> node(CONSTANT).withPreset(-1));rejects(() -> node(CONSTANT).withPreset(20));rejects(() -> node(CONSTANT).withPreset(1100));
        rejects(() -> PathAbilityDesign.Graph.validateRoute(List.of(node(CONSTANT),node(READ))));
        rejects(() -> node(RANGE).withPreset(1201));
        var motion=node(MOTION);
        check(motion.setting()==1 && motion.withPreset(1).setting()==1,"existing movement modes retain default strength");
        for(int mode=0;mode<2;mode++)for(int tier=1;tier<=PathAbilityDesign.Node.MAX_ACTION_TIER;tier++) {
            var configured=motion.withMotion(mode,tier);
            check(configured.motionMode()==mode && configured.actionTier()==tier,"mode and tier are independent");
            for(var candidatePath:net.luoshu.srps.neoforge.system.path.general.PathType.values()) {
                var heal=node(HEAL).withActionTier(tier);
                check(heal.configuration().exclusivePath()==net.luoshu.srps.neoforge.registry.SrpsPaths.ABUNDANCE,"healing belongs to abundance at every tier");
                if(candidatePath==net.luoshu.srps.neoforge.registry.SrpsPaths.ABUNDANCE)heal.configuration().validateAvailable(candidatePath);
                else rejects(() -> heal.configuration().validateAvailable(candidatePath));
                if(candidatePath==net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE) {
                    configured.configuration().validateAvailable(candidatePath);
                    node(SUPPORT).withActionTier(tier).configuration().validateAvailable(candidatePath);
                } else {
                    if(mode==0)rejects(() -> configured.configuration().validateAvailable(candidatePath));
                    else configured.configuration().validateAvailable(candidatePath);
                    var support=node(SUPPORT).withActionTier(tier);
                    rejects(() -> support.configuration().validateAvailable(candidatePath));
                }
            }
            check(configured.setting()==tier/5.0 && configured.cost()>=2 && configured.cost()<=11.9,"movement tiers retain refunds and an affordable maximum");
            check(configured.withMotion(1-mode,tier).actionTier()==tier,"changing mode preserves strength tier");
            var nodes=List.of(node(READ),node(RATIO),node(DIRECTION),node(SELF),configured);
            var edges=new ArrayList<PathAbilityDesign.Edge>();
            for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
            var snapshot=new PathAbilityPresets.Snapshot(new PathAbilityDesign.Graph(nodes,edges),Collections.nCopies(5,PathAbilityRule.DEFAULT));
            var path=net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE;
            check(PathAbilityPresets.unshare(path,PathAbilityPresets.share(path,snapshot)).equals(snapshot),"movement tier survives share roundtrip");
        }
        rejects(() -> motion.withMotion(2,5));rejects(() -> motion.withMotion(0,0));rejects(() -> motion.withMotion(0,11));rejects(() -> motion.withPreset(20));
        var path=net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE;
        try(var affinity=PathNodeAffinities.register(path,"tier-check",PathNodeAffinities.Status.CONFLICT,n -> n.kind()==MOTION)) {
            check(Math.abs(motion.withMotion(1,9).cost(path)-10.23)<1e-8,"tier fee is not multiplied by affinity penalty");
        } catch(Exception error) {throw new AssertionError(error);}
        check(node(RATIO).withPreset(2000).setting()==2,"amplification reaches 200 percent");
        check(node(RANGE).withRange(new PathAbilityDesign.RangeSettings(8,true,false)).setting()==8,"range reaches eight blocks");
        check(node(RANGE).withRange(new PathAbilityDesign.RangeSettings(60,true,false)).setting()==8,"oversized range is capped without losing saved nodes");
        check(node(RANGE).withRange(new PathAbilityDesign.RangeSettings(.01,false,true)).setting()==.01,"positive fractional radius is retained");
        for(double invalid:new double[]{0,-1,Double.NaN,Double.POSITIVE_INFINITY})rejects(() -> new PathAbilityDesign.RangeSettings(invalid,false,true));
        rejects(() -> new PathAbilityRule(SrpsTriggers.MOVE,List.of()).validateAvailable(net.luoshu.srps.neoforge.registry.SrpsPaths.HUNT));
        var state=new PathAbilityCircuitState();state.cooldown("a",10);state.clear();
        check(!state.ready("a",29) && state.ready("a",30) && state.ready("b",10),"independent cooldown survives editing");
        check(state.accumulate("charge",12,10,2)==12,"charge retains overflow");
        check(state.charge("charge",210)==0,"charge expires after 200 ticks");
        var segment=new PathAbilityMovement.Segment(new AABB(0,0,0,1,2,1),new Vec3(4,0,0));
        check(PathAbilityMovement.intersects(segment,new AABB(2,0,0,3,2,1)),"fast movement detects crossed entity");
        check(!PathAbilityMovement.intersects(segment,new AABB(2,0,2,3,2,3)),"nearby entity is not a collision");
        var diagonal=new PathAbilityMovement.Segment(new AABB(0,0,0,1,1,1),new Vec3(4,0,4));
        check(!PathAbilityMovement.intersects(diagonal,new AABB(0,0,3,1,1,4)),"swept AABB alone is insufficient");
        check(!PathAbilityMovement.finite(new Vec3(Double.NaN,0,0)),"reject non-finite movement");
        var impulse=new PathMovementSync.Impulse(.01,0,-.02);
        var current=new Vec3(-.2,-.0784,.1);
        check(impulse.apply(current).distanceTo(new Vec3(-.19,-.0784,.08))<1e-10,"relative impulse preserves gravity and newer controls");
        check(Math.abs(new PathMovementSync.Impulse(.1,0,0).apply(new Vec3(1.99,0,0)).length()-2.09)<1e-10,"client does not cap impulses");
        check(new PathMovementSync.Impulse(.1,0,0).apply(new Vec3(3,0,0)).equals(new Vec3(3.1,0,0)),"do not erase faster vanilla flight or knockback");
        var buffer=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),net.minecraft.core.RegistryAccess.EMPTY);
        try {
            PathMovementSync.Impulse.CODEC.encode(buffer,impulse);
            check(PathMovementSync.Impulse.CODEC.decode(buffer).equals(impulse),"relative impulse network roundtrip");
        } finally {buffer.release();}
        rejects(() -> new PathMovementSync.Impulse(Double.NaN,0,0));
        check(new PathMovementSync.Impulse(20,20,0).apply(Vec3.ZERO).equals(new Vec3(20,20,0)),"large impulse is not truncated");
        check(node(READ).affinity(net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE)==PathNodeAffinities.Status.GOOD,"speed has movement affinity");
        check(node(READ).withPreset(1).affinity(net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE)==PathNodeAffinities.Status.POOR,"health is not movement affinity");
        System.out.println("Movement checks passed: compositions, parameter bounds, swept contacts and independent cooldowns.");
    }
    private static PathAbilityDesign.Node node(PathAbilityDesign.Kind kind) {return PathAbilityDesign.Node.module(kind.getSerializedName(),kind,0,0);}
    private static void check(boolean success,String message) {if(!success)throw new AssertionError(message);}
    private static void rejects(Runnable action) {
        try {action.run();}catch(IllegalArgumentException expected) {return;}
        throw new AssertionError("Expected invalid movement graph or parameter");
    }
}
