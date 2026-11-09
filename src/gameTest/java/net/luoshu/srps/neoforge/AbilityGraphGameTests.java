package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.initial.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.luoshu.srps.neoforge.ui.PathAbilityMenu;
import net.luoshu.srps.neoforge.path.trailblaze.TrailblazeMobilityTalents;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

// 验证真实事件转换、共享费用、组合占槽、持久化及失效边界。
@GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AbilityGraphGameTests {
    @GameTest(template="empty") public static void foodReaderIsCommonAndPreservesOldGraphs(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
        var food=PathAbilityDesign.Node.module("old-food",PathAbilityDesign.Kind.TB_FOOD,0,0);
        h.assertTrue(!food.kind().trailblaze() && food.kind().stateNumber() && food.kind().getSerializedName().equals("tb_food"),"Food reader retained exclusive ownership or broke old ID");
        h.assertTrue(food.affinity(PATH)==PathNodeAffinities.Status.POOR,"Food retained movement affinity");
        var graph=chain(PathAbilityDesign.Kind.TB_FOOD,PathAbilityDesign.Kind.STRENGTH,PathAbilityDesign.Kind.AFFIX);
        var encoded=PathAbilityDesign.Graph.CODEC.encodeStart(NbtOps.INSTANCE,graph).getOrThrow();
        PathAbilityCircuits.save(p,PATH,PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow());
        p.getFoodData().setFoodLevel(10);signal(p,1);
        near(h,.5,PathDetectorTalents.activeStrength(p,PATH,AffixType.SPEED),"Common food did not control strength");
        try {PathAbilityDesign.Graph.validateRoute(List.of(food,PathAbilityDesign.Node.module("r",PathAbilityDesign.Kind.RATIO,0,0)));throw new AssertionError("Food manufactured damage");}catch(IllegalArgumentException expected) {}
        h.succeed();
    }
    @GameTest(template="empty") public static void mobilitySkillsRequirePurchaseActivationAndPayForMotion(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);p.setSprinting(true);p.setYRot(0);p.setXRot(0);p.setDeltaMovement(0,.42,.2);
        h.assertTrue(!TrailblazeMobilityTalents.leap(p),"Unpurchased leap executed");
        mobilityGraph(p);near(h,9820,PathData.getPathExp(p,PATH),"Three mobility skill purchases incorrect");
        h.assertTrue(!TrailblazeMobilityTalents.leap(p),"Untriggered leap executed");signal(p,1);
        PathData.setImaginaryEnergy(p,0);h.assertTrue(!TrailblazeMobilityTalents.leap(p),"Leap ran without energy");
        PathData.setImaginaryEnergy(p,100);
        TrailblazeMobilityTalents.jump(new net.neoforged.neoforge.event.entity.living.LivingEvent.LivingJumpEvent(p));
        near(h,1.5,p.getDeltaMovement().horizontalDistance(),"Leap failed to launch");near(h,.65,p.getDeltaMovement().y,"Leap height incorrect");near(h,96,PathData.getImaginaryEnergy(p),"Leap cost incorrect");
        h.assertTrue(!TrailblazeMobilityTalents.leap(p),"Leap ignored shared cooldown");
        var state=p.getData(SrpsPathData.CIRCUIT_STATE);long now=PathRewards.time(p);
        var restored=PathAbilityCircuitState.CODEC.parse(NbtOps.INSTANCE,PathAbilityCircuitState.CODEC.encodeStart(NbtOps.INSTANCE,state).getOrThrow()).getOrThrow();
        h.assertTrue(!restored.canLeap(now) && restored.canLeap(now+20),"Leap cooldown did not persist");h.succeed();
    }
    @GameTest(template="empty") public static void airDashTurnsBrakesAndRequiresRealLanding(GameTestHelper h) {
        var p=player(h);mobilityGraph(p);signal(p,1);p.setOnGround(false);p.setYRot(0);p.setXRot(0);p.setDeltaMovement(-.4,-1,0);p.fallDistance=12;
        var state=p.getData(SrpsPathData.CIRCUIT_STATE);
        PathData.setImaginaryEnergy(p,0);h.assertTrue(!TrailblazeMobilityTalents.dash(p) && state.canAirDash(),"Failed dash consumed charge");
        PathData.setImaginaryEnergy(p,100);
        TrailblazeMobilityTalents.input(p,false,true);
        near(h,0,p.getDeltaMovement().x,"Dash retained old direction");near(h,1.6,p.getDeltaMovement().z,"Dash speed incorrect");near(h,.2,p.getDeltaMovement().y,"Dash did not brake fall");
        near(h,0,p.fallDistance,"Dash did not reset prior fall distance");near(h,96,PathData.getImaginaryEnergy(p),"Dash cost incorrect");
        h.assertTrue(!TrailblazeMobilityTalents.dash(p),"Repeated packet gained extra dash");
        var restored=PathAbilityCircuitState.CODEC.parse(NbtOps.INSTANCE,PathAbilityCircuitState.CODEC.encodeStart(NbtOps.INSTANCE,state).getOrThrow()).getOrThrow();
        restored.clear();h.assertTrue(!restored.canAirDash(),"Reload or reconnect restored airborne dash");
        p.setOnGround(true);h.getLevel().setBlockAndUpdate(p.blockPosition().below(),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        TrailblazeMobilityTalents.landed(p);h.assertTrue(!state.canAirDash(),"Ground flag without support restored dash");
        h.getLevel().setBlockAndUpdate(p.blockPosition().below(),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        TrailblazeMobilityTalents.landed(p);h.assertTrue(state.canAirDash(),"Landing did not restore dash");
        h.assertTrue(!TrailblazeMobilityTalents.dash(p),"Ground dash executed");p.setOnGround(false);
        h.assertTrue(TrailblazeMobilityTalents.dash(p),"Second jump could not dash");
        PathAbilityCircuits.save(p,PATH,PathAbilityDesign.Graph.EMPTY);state.landed();
        h.assertTrue(!TrailblazeMobilityTalents.dash(p),"Disconnected dash executed");h.succeed();
    }
    @GameTest(template="empty") public static void climbingWorksInAirOnlyWhileHeldAndPaid(GameTestHelper h) {
        var p=player(h);mobilityGraph(p);signal(p,1);p.setOnGround(false);p.setDeltaMovement(0,-.5,0);p.fallDistance=8;
        h.assertTrue(!p.onClimbable(),"Fixture unexpectedly has ladder");
        h.assertTrue(!TrailblazeMobilityTalents.travel(p),"Climbing ran without key input");
        TrailblazeMobilityTalents.input(p,true,false);var state=p.getData(SrpsPathData.CIRCUIT_STATE);long now=PathRewards.time(p);
        var position=p.position();p.connection.aboveGroundTickCount=79;
        h.assertTrue(TrailblazeMobilityTalents.travel(p),"Climbing in empty air failed");
        near(h,.45,p.getDeltaMovement().y,"Climb speed incorrect");near(h,99.9,PathData.getImaginaryEnergy(p),"Climb cost incorrect");near(h,0,p.fallDistance,"Climb retained fall distance");
        h.assertTrue(p.position().equals(position) && p.connection.aboveGroundTickCount==0,"Climb teleported or failed to clear floating count");
        h.assertTrue(!TrailblazeMobilityTalents.travel(p),"Climbing charged twice in one tick");
        TrailblazeMobilityTalents.input(p,false,false);state.traversed(now,0);
        h.assertTrue(!TrailblazeMobilityTalents.travel(p),"Released key still climbed");
        state.climbInput(true,now-10);h.assertTrue(!TrailblazeMobilityTalents.travel(p),"Expired heartbeat still climbed");
        TrailblazeMobilityTalents.input(p,true,false);PathData.setImaginaryEnergy(p,0);p.connection.aboveGroundTickCount=50;
        h.assertTrue(!TrailblazeMobilityTalents.travel(p) && p.connection.aboveGroundTickCount==50,"Unpaid climb altered floating allowance");
        PathData.setImaginaryEnergy(p,100);p.getAbilities().flying=true;
        h.assertTrue(!TrailblazeMobilityTalents.travel(p),"Climb boosted creative flight");p.getAbilities().flying=false;p.setShiftKeyDown(true);
        h.assertTrue(!TrailblazeMobilityTalents.travel(p),"Sneaking did not stop climb");p.setShiftKeyDown(false);
        var restored=PathAbilityCircuitState.CODEC.parse(NbtOps.INSTANCE,PathAbilityCircuitState.CODEC.encodeStart(NbtOps.INSTANCE,state).getOrThrow()).getOrThrow();
        h.assertTrue(!restored.climbHeld(now),"Held key survived relog");
        PathAbilityCircuits.save(p,PATH,PathAbilityDesign.Graph.EMPTY);
        h.assertTrue(!TrailblazeMobilityTalents.travel(p),"Disconnected climb executed");h.succeed();
    }
    @GameTest(template="empty") public static void mobilityInputCodecPreservesIntent(GameTestHelper h) {
        for(boolean climb:List.of(false,true))for(boolean dash:List.of(false,true)) {
            var buffer=io.netty.buffer.Unpooled.buffer();
            try {
                var input=new net.luoshu.srps.neoforge.network.SrpsMobilityNetwork.Input(climb,dash);
                net.luoshu.srps.neoforge.network.SrpsMobilityNetwork.Input.CODEC.encode(buffer,input);
                h.assertTrue(input.equals(net.luoshu.srps.neoforge.network.SrpsMobilityNetwork.Input.CODEC.decode(buffer)),"Mobility packet lost key intent");
            } finally {buffer.release();}
        }
        h.succeed();
    }
    @GameTest(template="empty") public static void mobilitySixthRankPurchasesExecutesAndSamples(GameTestHelper h) {
        var p=player(h);mobilityGraph(p,5);signal(p,1);
        near(h,9370,PathData.getPathExp(p,PATH),"Six ranks across three skills cost incorrect");
        for(var affix:List.of(AffixType.LONG_JUMP,AffixType.CLIMBING,AffixType.AIR_STEER)) {
            h.assertTrue(PathDetectorTalents.unlockedTier(p,PATH,affix)==5,"Sixth rank not purchased");
            near(h,10.5,PathAbilityDesign.Node.effect(affix,5).cost(PATH),"Sixth rank connection cost incorrect");
            try {PathDetectorTalents.purchaseBulk(p,PATH,affix,6);throw new AssertionError("Seventh rank accepted");}catch(IllegalArgumentException expected) {}
        }
        var saved=PathAbilityDesign.Graph.CODEC.encodeStart(NbtOps.INSTANCE,PathAbilityCircuits.graph(p,PATH)).getOrThrow();
        h.assertTrue(PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,saved).getOrThrow().nodes().stream().allMatch(n -> n.tier()==5),"Sixth rank lost in codec");
        p.setSprinting(true);p.setYRot(0);p.setXRot(0);p.setDeltaMovement(0,.42,.2);
        h.assertTrue(TrailblazeMobilityTalents.leap(p),"Sixth rank leap failed");
        near(h,2.4,p.getDeltaMovement().horizontalDistance(),"Sixth rank leap speed incorrect");near(h,.8,p.getDeltaMovement().y,"Sixth rank leap height incorrect");
        p.setOnGround(false);h.assertTrue(TrailblazeMobilityTalents.dash(p),"Sixth rank dash failed");
        near(h,2.5,p.getDeltaMovement().horizontalDistance(),"Sixth rank dash speed incorrect");
        var state=p.getData(SrpsPathData.CIRCUIT_STATE);state.trackMovement(p);p.setPos(p.position().add(0,.2,2.5));state.trackMovement(p);
        near(h,2.5,state.travelMotion().horizontalDistance(),"Legitimate top-rank movement treated as teleport");
        state.traversed(PathRewards.time(p),0);TrailblazeMobilityTalents.input(p,true,false);
        h.assertTrue(TrailblazeMobilityTalents.travel(p),"Sixth rank climbing failed");near(h,.75,p.getDeltaMovement().y,"Sixth rank climb speed incorrect");
        near(h,91.9,PathData.getImaginaryEnergy(p),"Higher ranks changed use energy");h.succeed();
    }
    private static void mobilityGraph(ServerPlayer p) {mobilityGraph(p,2);}
    private static void mobilityGraph(ServerPlayer p,int tier) {
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();int root=0;
        for(var affix:List.of(AffixType.LONG_JUMP,AffixType.CLIMBING,AffixType.AIR_STEER)) {
            PathDetectorTalents.purchaseBulk(p,PATH,affix,tier);PathDetectorTalents.configureRule(p,PATH,root,new PathAbilityRule(PathAbilityRule.Trigger.HIT,List.of()));
            var node=PathAbilityDesign.Node.effect(affix,tier);nodes.add(node);edges.add(new PathAbilityDesign.Edge("root."+root++,node.id()));
        }
        PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(nodes,edges));
    }
    @GameTest(template="empty") public static void exclusiveOwnershipIsIndependentOfAffinity(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        for(var kind:PathAbilityDesign.Kind.values()) {
            var node=PathAbilityDesign.Node.module("ownership",kind,0,0);
            if(kind==PathAbilityDesign.Kind.AFFIX)continue;
            for(var path:PathType.values())h.assertTrue(node.belongsTo(path)==(!kind.trailblaze() || path==PATH),"Node ownership followed affinity");
        }
        for(var affix:AffixType.values()) {
            var node=PathAbilityDesign.Node.effect(affix,0);
            for(var path:PathType.values())h.assertTrue(node.belongsTo(path)==(!affix.exclusive() || affix.owner()==path),"Skill ownership followed affinity");
        }
        var foreign=PathAbilityDesign.Node.effect(AffixType.ARMOR_BURST,0);
        var graph=new PathAbilityDesign.Graph(List.of(foreign),List.of(new PathAbilityDesign.Edge("root.0",foreign.id())));
        h.assertTrue(!PathAbilityCircuits.canConnect(p,PATH,"root.0",foreign),"Foreign skill could connect");
        try {PathAbilityCircuits.save(p,PATH,graph);throw new AssertionError("Foreign skill saved");}catch(IllegalArgumentException expected) {}
        p.setData(SrpsPathData.ABILITY_DESIGNS,new PathAbilityDesign(Map.of(PATH,graph)));
        h.assertTrue(PathAbilityCircuits.routes(p,PATH).size()==1 && PathAbilityCircuits.activeRoutes(p,PATH).isEmpty(),"Foreign saved skill remained executable");
        var ui=PathAbilityMenu.create(p,PATH);
        h.assertTrue(ui.ui.rootElement.select("#affix-card-armor_burst").findAny().isEmpty(),"Foreign saved skill appeared in canvas");
        h.succeed();
    }
    @GameTest(template="empty") public static void explorationStepChecksCollisionAndBreathingRequiresWater(GameTestHelper h) {
        var p=player(h);var origin=h.absolutePos(new BlockPos(2,2,2));p.setPos(origin.getX()+.5,origin.getY(),origin.getZ()+.5);p.setYRot(0);p.setXRot(0);p.setOnGround(true);p.horizontalCollision=true;
        var stone=net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        h.getLevel().setBlockAndUpdate(origin.south(),stone);h.getLevel().setBlockAndUpdate(origin.above(2),stone);
        var step=net.luoshu.srps.neoforge.path.trailblaze.TrailblazeNode.TB_STEP;var node=PathAbilityDesign.Node.module("step",step.kind(),0,0);var before=p.position();
        h.assertTrue(!step.execute(p,node) && p.position().equals(before),"Step crossed blocked ceiling");
        near(h,100,PathData.getImaginaryEnergy(p),"Blocked step spent energy");
        h.getLevel().setBlockAndUpdate(origin.above(2),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        PathData.setImaginaryEnergy(p,9);h.assertTrue(!step.execute(p,node),"Step ignored insufficient energy");
        PathData.setImaginaryEnergy(p,100);h.assertTrue(step.execute(p,node),"Safe step failed");
        near(h,before.y+1,p.getY(),"Step height incorrect");near(h,90,PathData.getImaginaryEnergy(p),"Step energy incorrect");
        var q=player(h);q.setPos(origin.getX()+.5,origin.getY(),origin.getZ()+.5);q.setAirSupply(100);
        var breathe=net.luoshu.srps.neoforge.path.trailblaze.TrailblazeNode.TB_BREATHE;var air=PathAbilityDesign.Node.module("air",breathe.kind(),0,0);
        h.assertTrue(!breathe.execute(q,air),"Breathing ran out of water");
        h.getLevel().setBlockAndUpdate(origin,net.minecraft.world.level.block.Blocks.WATER.defaultBlockState());
        h.getLevel().setBlockAndUpdate(origin.above(),net.minecraft.world.level.block.Blocks.WATER.defaultBlockState());
        q.baseTick();q.baseTick();q.setAirSupply(100);
        h.assertTrue(q.isUnderWater() && breathe.execute(q,air),"Underwater breathing did not execute");
        h.assertTrue(q.getAirSupply()==130,"Breathing restored wrong oxygen");near(h,94,PathData.getImaginaryEnergy(q),"Breathing energy incorrect");h.succeed();
    }
    @GameTest(template="empty") public static void explorationNodesPersistAndEnforceOwnership(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        var types=net.luoshu.srps.neoforge.path.trailblaze.TrailblazeNode.values();
        h.assertTrue(types.length==19,"Exploration catalog incomplete");
        for(var type:types) {
            var node=PathAbilityDesign.Node.module("explore",type.kind(),0,0);
            var encoded=PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,node).getOrThrow();
            h.assertTrue(node.equals(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow()),"Node persistence changed");
            h.assertTrue(node.affinity(PATH)==PathNodeAffinities.Status.GOOD,"Exploration affinity missing");
            h.assertTrue(!type.available(p,PathType.PRESERVATION,node),"Exclusive node escaped ownership");
            var graph=new PathAbilityDesign.Graph(List.of(node),List.of(new PathAbilityDesign.Edge("root.0",node.id())));
            PathAbilityCircuits.save(p,PATH,graph);
            var buffer=io.netty.buffer.Unpooled.buffer();try {
                var design=new PathAbilityDesign(Map.of(PATH,graph));PathAbilityDesign.STREAM_CODEC.encode(buffer,design);
                h.assertTrue(PathAbilityDesign.STREAM_CODEC.decode(buffer).equals(design),"Exploration network roundtrip failed");
            }finally {buffer.release();}
            if(type.number()) {
                try {PathAbilityDesign.Graph.validateRoute(List.of(node,PathAbilityDesign.Node.module("ratio",PathAbilityDesign.Kind.RATIO,0,0)));throw new AssertionError("Environment manufactured output");}catch(IllegalArgumentException expected) {}
                PathAbilityDesign.Graph.validateRoute(List.of(node,PathAbilityDesign.Node.module("strength",PathAbilityDesign.Kind.STRENGTH,0,0),PathAbilityDesign.Node.effect(AffixType.SPEED,0)));
                h.assertTrue(type.read(p)>=0 && type.read(p)<=1,"Environment read out of bounds");
            }
        }
        PathAbilityCircuits.save(p,PATH,PathAbilityDesign.Graph.EMPTY);PathData.setLevel(p,PATH,39);
        var action=chain(PathAbilityDesign.Kind.TB_EXTINGUISH);
        try {PathAbilityCircuits.save(p,PATH,action);throw new AssertionError("Level lock bypassed");}catch(IllegalArgumentException expected) {}
        PathData.setLevel(p,PATH,40);PathAbilityCircuits.save(p,PATH,action);
        try {PathAbilityCircuits.configurePreset(p,PATH,"n0",2);throw new AssertionError("Upgrade level bypassed");}catch(IllegalArgumentException expected) {}
        h.assertTrue(PathAbilityCircuits.graph(p,PATH).equals(action),"Rejected upgrade mutated graph");h.succeed();
    }
    @GameTest(template="empty") public static void explorationActionsSpendAndSharePersistentCooldown(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.TB_EXTINGUISH));
        p.setRemainingFireTicks(100);PathData.setImaginaryEnergy(p,0);signal(p,1);
        h.assertTrue(p.getRemainingFireTicks()==100,"Exploration action ran without energy");
        PathData.setImaginaryEnergy(p,100);signal(p,1);
        h.assertTrue(p.getRemainingFireTicks()==80,"Fire duration reduction incorrect");near(h,98,PathData.getImaginaryEnergy(p),"Fire action energy incorrect");
        var state=p.getData(SrpsPathData.CIRCUIT_STATE);long now=PathRewards.time(p);
        var encoded=PathAbilityCircuitState.CODEC.encodeStart(NbtOps.INSTANCE,state).getOrThrow();
        var restored=PathAbilityCircuitState.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow();
        h.assertTrue(!restored.canPhase(now) && restored.canPhase(now+20),"Exploration cooldown did not persist");
        PathAbilityCircuits.configurePreset(p,PATH,"n0",2);signal(p,1);
        h.assertTrue(p.getRemainingFireTicks()==80,"Editing refreshed exploration cooldown");
        var q=player(h);rule(q,PathAbilityRule.Trigger.HIT);PathAbilityCircuits.save(q,PATH,chain(PathAbilityDesign.Kind.TB_CUSHION));
        q.setOnGround(false);q.setDeltaMovement(0,-.5,0);q.fallDistance=8;signal(q,1);
        near(h,6,q.fallDistance,"Cushion did not reduce fall distance");near(h,90,PathData.getImaginaryEnergy(q),"Cushion energy incorrect");
        PathAbilityCircuits.save(q,PATH,chain(PathAbilityDesign.Kind.TB_EXTINGUISH));q.setRemainingFireTicks(100);signal(q,1);
        h.assertTrue(q.getRemainingFireTicks()==100,"Different actions bypassed shared cooldown");h.succeed();
    }
    @GameTest(template="empty") public static void explorationMotionExcludesTeleportsAndFlight(GameTestHelper h) {
        var p=player(h);var state=p.getData(SrpsPathData.CIRCUIT_STATE);p.setOnGround(true);state.trackMovement(p);
        p.setPos(p.getX()+1,p.getY(),p.getZ());state.trackMovement(p);
        near(h,1,state.travelMotion().horizontalDistance(),"Walking motion missing");
        h.assertTrue(state.travelled("walk",false,1) && !state.travelled("walk",false,1),"Walking distance duplicated");
        h.assertTrue(!state.travelled("swim",true,1),"Walking counted as swimming");
        p.setPos(p.getX()+20,p.getY(),p.getZ());state.trackMovement(p);
        near(h,0,state.travelMotion().length(),"Teleport counted as travel");
        p.getAbilities().flying=true;p.setPos(p.getX()+1,p.getY(),p.getZ());state.trackMovement(p);
        near(h,0,state.travelMotion().length(),"Creative flight counted as travel");
        h.assertTrue(!state.travelled("walk",false,1),"Excluded travel advanced distance");h.succeed();
    }
    @GameTest(template="empty") public static void editHistoryRestoresBatchesAndBranches(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF));
        var initial=PathAbilityPresets.capture(p,PATH);PathAbilityEditHistory.begin(p,PATH);
        var runtime=new PathAbilityRuntime(Map.of(PATH.getSerializedName()+"/0",123L));p.setData(SrpsPathData.ABILITY_RUNTIME,runtime);
        PathAbilityEditHistory.edit(p,PATH,() -> PathAbilityCircuits.move(p,PATH,"n1",500,200));var moved=PathAbilityPresets.capture(p,PATH);
        PathAbilityEditHistory.restore(p,PATH,false);h.assertTrue(PathAbilityPresets.capture(p,PATH).equals(initial),"Move undo did not restore graph");
        h.assertTrue(p.getData(SrpsPathData.ABILITY_RUNTIME).equals(runtime),"Move undo reset runtime");
        PathAbilityEditHistory.restore(p,PATH,true);h.assertTrue(PathAbilityPresets.capture(p,PATH).equals(moved),"Move redo changed graph");
        h.assertTrue(p.getData(SrpsPathData.ABILITY_RUNTIME).equals(runtime),"Move redo reset runtime");
        PathAbilityEditHistory.edit(p,PATH,() -> PathAbilityCircuits.configurePreset(p,PATH,"n1",1250));
        PathAbilityEditHistory.restore(p,PATH,false);h.assertTrue(PathAbilityPresets.capture(p,PATH).equals(moved),"Parameter undo lost previous value");
        var extra=PathAbilityDesign.Node.module("history-extra",PathAbilityDesign.Kind.COUNT,800,200);
        PathAbilityEditHistory.edit(p,PATH,() -> PathAbilityCircuits.add(p,PATH,extra));
        try {PathAbilityEditHistory.restore(p,PATH,true);throw new AssertionError("New edit retained redo branch");}catch(IllegalArgumentException expected) {}
        var beforeDelete=PathAbilityPresets.capture(p,PATH);
        PathAbilityEditHistory.edit(p,PATH,() -> PathAbilityCircuits.editSelection(p,PATH,Set.of("n0","n1"),0,0,true));var deleted=PathAbilityPresets.capture(p,PATH);
        PathAbilityEditHistory.restore(p,PATH,false);h.assertTrue(PathAbilityPresets.capture(p,PATH).equals(beforeDelete),"Batch delete undo lost nodes or wires");
        PathAbilityEditHistory.restore(p,PATH,true);h.assertTrue(PathAbilityPresets.capture(p,PATH).equals(deleted),"Batch delete redo differs");
        var addition=new PathAbilityDesign.Graph(List.of(PathAbilityDesign.Node.module("history-copy",PathAbilityDesign.Kind.COUNT,900,200)),List.of());
        PathAbilityEditHistory.edit(p,PATH,() -> PathAbilityCircuits.paste(p,PATH,addition));
        try {PathAbilityEditHistory.edit(p,PATH,() -> PathAbilityCircuits.paste(p,PATH,addition));throw new AssertionError("Duplicate paste accepted");}catch(IllegalArgumentException expected) {}
        PathAbilityEditHistory.restore(p,PATH,false);h.assertTrue(PathAbilityPresets.capture(p,PATH).equals(deleted),"Failed edit polluted history");
        PathAbilityEditHistory.edit(p,PATH,() -> PathDetectorTalents.configureRule(p,PATH,0,new PathAbilityRule(PathAbilityRule.Trigger.HURT,List.of())));
        PathAbilityEditHistory.restore(p,PATH,false);h.assertTrue(PathDetectorTalents.slot(p,PATH,0).rule().trigger()==PathAbilityRule.Trigger.HIT,"Rule undo failed");
        PathAbilityEditHistory.restore(p,PATH,true);h.assertTrue(PathDetectorTalents.slot(p,PATH,0).rule().trigger()==PathAbilityRule.Trigger.HURT,"Rule redo failed");
        var other=player(h);PathAbilityEditHistory.begin(other,PATH);
        try {PathAbilityEditHistory.restore(other,PATH,false);throw new AssertionError("Another player inherited history");}catch(IllegalArgumentException expected) {}
        PathAbilityCircuits.move(p,PATH,"history-extra",950,230);var external=PathAbilityPresets.capture(p,PATH);
        try {PathAbilityEditHistory.restore(p,PATH,false);throw new AssertionError("External graph change was overwritten");}catch(IllegalArgumentException expected) {}
        h.assertTrue(PathAbilityPresets.capture(p,PATH).equals(external),"Stale undo changed graph");h.succeed();
    }
    @GameTest(template="empty") public static void editHistoryRevalidatesUnlocksAndBounds(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
        PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(List.of(PathAbilityDesign.Node.effect(AffixType.SPEED,2)),List.of()));
        PathAbilityEditHistory.begin(p,PATH);PathAbilityEditHistory.edit(p,PATH,() -> PathAbilityCircuits.remove(p,PATH,"effect.speed"));
        var loadout=p.getData(SrpsPathData.TALENTS);var entry=loadout.entry(PATH);
        p.setData(SrpsPathData.TALENTS,loadout.with(PATH,new PathTalentLoadout.Entry(Map.of(),entry.connections().stream().map(s -> new PathTalentLoadout.Slot(s.affix(),-1,s.rule())).toList(),entry.primary(),false)));
        try {PathAbilityEditHistory.restore(p,PATH,false);throw new AssertionError("Undo restored locked skill");}catch(IllegalArgumentException expected) {}
        h.assertTrue(PathAbilityCircuits.graph(p,PATH).nodes().isEmpty(),"Rejected undo partially restored graph");
        p.setData(SrpsPathData.TALENTS,loadout);double balance=PathData.getPathExp(p,PATH);
        PathAbilityEditHistory.restore(p,PATH,false);h.assertTrue(PathAbilityCircuits.graph(p,PATH).nodes().size()==1,"Rejected restore lost history cursor");
        h.assertTrue(PathData.getPathExp(p,PATH)==balance && PathDetectorTalents.unlockedTier(p,PATH,AffixType.SPEED)==2,"Undo changed purchases");
        PathAbilityEditHistory.begin(p,PATH);
        try {PathAbilityEditHistory.restore(p,PATH,false);throw new AssertionError("Reopened session retained history");}catch(IllegalArgumentException expected) {}
        for(int i=1;i<=71;i++) {int x=i;PathAbilityEditHistory.edit(p,PATH,() -> PathAbilityCircuits.move(p,PATH,"effect.speed",x,100));}
        for(int i=0;i<64;i++)PathAbilityEditHistory.restore(p,PATH,false);
        try {PathAbilityEditHistory.restore(p,PATH,false);throw new AssertionError("History exceeded 64 edits");}catch(IllegalArgumentException expected) {}
        h.assertTrue(PathAbilityCircuits.graph(p,PATH).nodes().getFirst().x()==7,"Bounded history restored wrong position");h.succeed();
    }
    @GameTest(template="empty") public static void interfaceGrowthPurchasesUnlockAndRetainServerValidatedSlots(GameTestHelper h) {
        var p=player(h);PathData.setLevel(p,PATH,19);p.setData(SrpsPathData.INTERFACE_PROGRESS,PathInterfaceProgress.EMPTY);
        double before=PathData.getPathExp(p,PATH);boolean rejected=false;
        try {PathInterfaceGrowth.purchase(p,PATH,"growth_1");}catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && PathData.getPathExp(p,PATH)==before && PathInterfaceGrowth.slotCount(p,PATH)==0,"Growth bypassed level twenty");
        PathData.setLevel(p,PATH,20);
        h.assertTrue(PathInterfaceGrowth.slotCount(p,PATH)==1,"First interface did not open at twenty");
        rejected=false;try {PathDetectorTalents.configureRule(p,PATH,1,PathAbilityRule.DEFAULT);}catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected,"Closed interface accepted configuration");
        PathData.setPathExp(p,PATH,19);var unchanged=p.getData(SrpsPathData.INTERFACE_PROGRESS);
        rejected=false;try {PathInterfaceGrowth.purchase(p,PATH,"growth_1");}catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && PathData.getPathExp(p,PATH)==19 && unchanged.equals(p.getData(SrpsPathData.INTERFACE_PROGRESS)),"Insufficient funds changed growth");
        PathData.setPathExp(p,PATH,1000);PathInterfaceGrowth.purchase(p,PATH,"growth_1");
        h.assertTrue(PathData.getPathExp(p,PATH)==980 && PathInterfaceGrowth.capacity(p,PATH,0)==14,"First finite branch granted wrong amount");
        rejected=false;try {PathInterfaceGrowth.purchase(p,PATH,"growth_1");}catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && PathData.getPathExp(p,PATH)==980,"Completed branch charged again");
        rejected=false;try {PathInterfaceGrowth.purchase(p,PATH,"growth_2");}catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && PathData.getPathExp(p,PATH)==980,"Future branch bypassed its level");
        PathData.setLevel(p,PATH,30);PathInterfaceGrowth.purchase(p,PATH,"growth_2");
        h.assertTrue(PathData.getPathExp(p,PATH)==960 && PathInterfaceGrowth.capacity(p,PATH,0)==30
            && PathInterfaceGrowth.slotCount(p,PATH)==2 && PathInterfaceGrowth.capacity(p,PATH,1)==1,"Branch crossing capacity lost or gifted growth");
        PathDetectorTalents.configureRule(p,PATH,1,PathAbilityRule.DEFAULT);
        PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(List.of(PathAbilityDesign.Node.effect(AffixType.SPEED,0)),
            List.of(new PathAbilityDesign.Edge("root.1",PathAbilityDesign.effectId(AffixType.SPEED)))));
        h.assertTrue(PathAbilityCircuits.routes(p,PATH).getFirst().root()==1,"Graph compiler ignored purchased slot");
        PathData.setLevel(p,PATH,31);
        h.assertTrue(PathInterfaceGrowth.capacity(p,PATH,1)==2,"Upgrading did not continue growth after purchase");
        int oldLimit=PathAbilityConfig.INTERFACE_CAPACITY_LIMIT.get();
        try {
            PathAbilityConfig.INTERFACE_CAPACITY_LIMIT.set(60);PathInterfaceGrowth.reconcile(p);
            h.assertTrue(PathInterfaceGrowth.slotCount(p,PATH)==2 && PathInterfaceGrowth.capacity(p,PATH,0)==49
                && PathInterfaceGrowth.capacity(p,PATH,1)==0,"Raised limit lost investment or gifted later interface initial capacity");
            PathAbilityConfig.INTERFACE_CAPACITY_LIMIT.set(12);PathInterfaceGrowth.reconcile(p);
            h.assertTrue(PathInterfaceGrowth.purchased(p,PATH)==0 && PathData.getPathExp(p,PATH)==1000,"Lower cap failed to refund excess purchases");
            PathInterfaceGrowth.reconcile(p);
            h.assertTrue(PathData.getPathExp(p,PATH)==1000,"Repeated reconcile refunded twice");
            PathAbilityConfig.INTERFACE_CAPACITY_LIMIT.set(30);PathInterfaceGrowth.reconcile(p);
            h.assertTrue(PathInterfaceGrowth.slotCount(p,PATH)==2 && PathData.getPathExp(p,PATH)==1000,"Config cycle lost opened slot or duplicated refund");
            h.assertTrue(PathAbilityCircuits.routes(p,PATH).size()==1,"Config change deleted graph");
        } finally {PathAbilityConfig.INTERFACE_CAPACITY_LIMIT.set(oldLimit);}
        h.succeed();
    }
    @GameTest(template="empty") public static void legacyAndMaximumLevelInterfacesCanFinishGrowth(GameTestHelper h) {
        var p=player(h);p.setData(SrpsPathData.INTERFACE_PROGRESS,PathInterfaceProgress.EMPTY);PathInterfaceGrowth.reconcile(p);
        h.assertTrue(PathInterfaceGrowth.slotCount(p,PATH)==5 && PathInterfaceGrowth.capacity(p,PATH,4)==12,"Upgrade growth did not reach every interface");
        double points=PathData.getPathExp(p,PATH);
        for(var branch:PathInterfaceGrowthPlan.forPath(PATH).branches())PathInterfaceGrowth.purchase(p,PATH,branch.id());
        h.assertTrue(PathInterfaceGrowth.capacity(p,PATH,4)==30 && PathData.getPathExp(p,PATH)==points-180,"Nine finite branches did not finish exactly full");
        var data=p.getData(SrpsPathData.INTERFACE_PROGRESS);
        h.assertTrue(data.entry(PathType.HUNT).equals(PathInterfaceProgress.Entry.EMPTY),"Growth leaked into another path");
        var tag=PathInterfaceProgress.CODEC.encodeStart(NbtOps.INSTANCE,data).getOrThrow();
        p.setData(SrpsPathData.INTERFACE_PROGRESS,PathInterfaceProgress.CODEC.parse(NbtOps.INSTANCE,tag).getOrThrow());
        h.assertTrue(PathInterfaceGrowth.capacity(p,PATH,4)==30,"Reload lost purchased capacity");
        boolean rejected=false;try {PathInterfaceGrowth.purchase(p,PATH,"growth_9");}catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && PathData.getPathExp(p,PATH)==points-180,"Full growth charged again");
        p.setData(SrpsPathData.INTERFACE_PROGRESS,data.with(PATH,new PathInterfaceProgress.Entry(90,5)));PathInterfaceGrowth.reconcile(p);
        h.assertTrue(PathInterfaceGrowth.purchased(p,PATH)==18 && PathData.getPathExp(p,PATH)==points-180+720,"Legacy excess was silently discarded");
        var exact=PathInterfaceGrowth.project(32,0,0,30);
        h.assertTrue(exact.count()==2 && exact.capacity(1)==0,"New interface received a free initial budget");h.succeed();
    }
    @GameTest(template="empty") public static void affinityCostsUseServerConfigAndMultipleMatches(GameTestHelper h) throws Exception {
        var distance=PathAbilityDesign.Node.module("distance",PathAbilityDesign.Kind.DISTANCE,0,0);
        var count=PathAbilityDesign.Node.module("count",PathAbilityDesign.Kind.COUNT,0,0);
        double previous=PathAbilityConfig.MISMATCH_PERCENT.get();
        try {
            PathAbilityConfig.MISMATCH_PERCENT.set(20.0);
            near(h,1,distance.cost(PATH),"Movement affinity was penalized");
            near(h,1.2,count.cost(PATH),"Non-movement node missed penalty");
            near(h,.7,count.withPreset(1000).cost(PATH),"Fractional refund was affected by affinity");
            near(h,4,PathAbilityDesign.Node.effect(AffixType.SPEED,0).cost(PATH),"Movement skill was penalized");
            near(h,1,count.cost(PathType.HUNT),"Undefined path concept was penalized");
            try(var extension=PathNodeAffinities.register(PathType.HUNT,"移动",node -> node.kind()==PathAbilityDesign.Kind.DISTANCE)) {
                h.assertTrue(distance.affinities().containsAll(Set.of(PATH,PathType.HUNT)),"Multiple affinities conflicted");
                near(h,1,distance.cost(PathType.HUNT),"Second affinity was penalized");
            }
            PathAbilityConfig.MISMATCH_PERCENT.set(50.0);near(h,1.5,count.cost(PATH),"Config change was ignored");
            PathAbilityConfig.MISMATCH_PERCENT.set(0.0);near(h,1,count.cost(PATH),"Zero penalty did not disable adjustment");
        } finally {PathAbilityConfig.MISMATCH_PERCENT.set(previous);}
        h.succeed();
    }
    @GameTest(template="empty") public static void conflictRulesDoubleSurchargeAndRevalidateInterfaces(GameTestHelper h) throws Exception {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);PathData.setLevel(p,PATH,20);
        var graph=chain(PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL);
        PathAbilityCircuits.save(p,PATH,graph);
        near(h,0,PathAbilityCircuits.remaining(p,PATH,"root.0"),"Poor affinity budget baseline incorrect");
        h.assertTrue(PathAbilityCircuits.activeRoutes(p,PATH).size()==1,"Exact budget route was disabled");
        var heal=graph.nodes().getLast();var distance=PathAbilityDesign.Node.module("distance",PathAbilityDesign.Kind.DISTANCE,0,0);
        h.assertTrue(heal.affinity(PATH)==PathNodeAffinities.Status.POOR && distance.affinity(PATH)==PathNodeAffinities.Status.GOOD,"Default affinities changed");
        try(var conflict=PathNodeAffinities.register(PATH,"测试冲突",PathNodeAffinities.Status.CONFLICT,node -> node.kind()==PathAbilityDesign.Kind.HEAL);
            var good=PathNodeAffinities.register(PathType.HUNT,"测试兼容",node -> node.kind()==PathAbilityDesign.Kind.HEAL)) {
            h.assertTrue(heal.affinity(PATH)==PathNodeAffinities.Status.CONFLICT && heal.affinity(PathType.HUNT)==PathNodeAffinities.Status.GOOD,"Path-specific statuses conflicted");
            near(h,5.6,heal.cost(PATH),"Conflict did not double extra fee");
            near(h,4,heal.cost(PathType.HUNT),"Conflict leaked into another path");
            h.assertTrue(!heal.affinities().contains(PATH) && heal.affinities().contains(PathType.HUNT),"Conflict included in compatible paths");
            h.assertTrue(PathAbilityCircuits.activeRoutes(p,PATH).isEmpty(),"Conflict did not disable over-budget interface");
            try(var override=PathNodeAffinities.register(PATH,"测试良好",node -> node.kind()==PathAbilityDesign.Kind.HEAL)) {
                h.assertTrue(heal.affinity(PATH)==PathNodeAffinities.Status.CONFLICT,"Good rule bypassed explicit conflict");
            }
        }
        h.assertTrue(heal.affinity(PATH)==PathNodeAffinities.Status.POOR && PathAbilityCircuits.activeRoutes(p,PATH).size()==1,"Removing conflict failed to restore interface");h.succeed();
    }
    @GameTest(template="empty") public static void parameterRefundIsIndependentOfAffinity(GameTestHelper h) throws Exception {
        for(var kind:PathAbilityDesign.Kind.values())if(!kind.presets().isEmpty()) {
            var node=PathAbilityDesign.Node.module("refund",kind,0,0);var low=node.withPreset(1000);var high=node.withPreset(1200);
            double refund=node.cost()-low.cost();
            for(var status:PathNodeAffinities.Status.values())try(var rule=PathNodeAffinities.register(PATH,"返还验证",status,n -> n.id().equals("refund"))) {
                near(h,refund,node.cost(PATH)-low.cost(PATH),"Affinity changed refund for "+kind+" / "+status);
                near(h,Math.round(high.cost()*(1+status.extraPercent()/100)*100)/100.0,high.cost(PATH),"Increased parameter fee changed");
                var encoded=PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,low).getOrThrow();
                near(h,low.cost(PATH),PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow().cost(PATH),"Persistence changed refund");
            }
        }
        var four=PathAbilityDesign.Node.module("refund",PathAbilityDesign.Kind.BASE_VALUE,0,0);
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);PathData.setLevel(p,PATH,40);
        PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(List.of(four),List.of(new PathAbilityDesign.Edge("root.0",four.id()))));
        for(var status:PathNodeAffinities.Status.values())try(var registered=PathNodeAffinities.register(PATH,"接口返还验证",status,n -> n.id().equals("refund"))) {
            PathAbilityCircuits.configurePreset(p,PATH,"refund",0);double before=PathAbilityCircuits.remaining(p,PATH,"root.0");
            PathAbilityCircuits.configurePreset(p,PATH,"refund",1000);near(h,2,PathAbilityCircuits.remaining(p,PATH,"root.0")-before,"Interface refund changed with affinity");
            PathAbilityCircuits.configurePreset(p,PATH,"refund",0);near(h,before,PathAbilityCircuits.remaining(p,PATH,"root.0"),"Repeated adjustment created fees");
        }
        h.succeed();
    }
    @GameTest(template="empty") public static void skillTierFeesAreFixedAndIndependentOfAffinity(GameTestHelper h) throws Exception {
        double previous=PathAbilityConfig.SKILL_TIER_EXTRA_COST.get();
        try {
            PathAbilityConfig.SKILL_TIER_EXTRA_COST.set(.5);
            for(var status:PathNodeAffinities.Status.values())try(var registered=PathNodeAffinities.register(PATH,"技能档费验证",status,node -> node.kind()==PathAbilityDesign.Kind.AFFIX)) {
                var base=PathAbilityDesign.Node.effect(AffixType.SPEED,0);
                for(int tier=0;tier<=8;tier++) {
                    var node=base.withTier(tier);near(h,tier*.5,node.cost(PATH)-base.cost(PATH),"Affinity changed fixed tier fee");
                    var encoded=PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,node).getOrThrow();
                    near(h,node.cost(PATH),PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow().cost(PATH),"Tier fee changed after persistence");
                }
            }
            var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
            PathAbilityCircuits.save(p,PATH,PathAbilityCircuits.direct(p,PATH,0,AffixType.SPEED,0));double before=PathAbilityCircuits.remaining(p,PATH,"root.0");
            PathAbilityCircuits.save(p,PATH,PathAbilityCircuits.direct(p,PATH,0,AffixType.SPEED,2));near(h,1,before-PathAbilityCircuits.remaining(p,PATH,"root.0"),"Server ignored tier fee");
            PathAbilityConfig.SKILL_TIER_EXTRA_COST.set(.25);near(h,.5,PathAbilityDesign.Node.effect(AffixType.SPEED,2).tierExtraCost(),"Tier fee config ignored");
            PathAbilityConfig.SKILL_TIER_EXTRA_COST.set(0.0);near(h,4,PathAbilityDesign.Node.effect(AffixType.SPEED,2).cost(PATH),"Zero tier fee did not disable cost");
        } finally {PathAbilityConfig.SKILL_TIER_EXTRA_COST.set(previous);}
        h.succeed();
    }
    @GameTest(template="empty") public static void clipboardPasteValidatesWholeBatch(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF));
        var value=PathAbilityDesign.Node.module("paste.value",PathAbilityDesign.Kind.EVENT_VALUE,600,200);
        var ratio=PathAbilityDesign.Node.module("paste.ratio",PathAbilityDesign.Kind.RATIO,720,200).withPreset(1250);
        var addition=new PathAbilityDesign.Graph(List.of(value,ratio),List.of(new PathAbilityDesign.Edge(value.id(),ratio.id())));
        PathAbilityCircuits.paste(p,PATH,addition);var saved=PathAbilityCircuits.graph(p,PATH);
        h.assertTrue(saved.nodes().contains(ratio) && saved.edges().containsAll(addition.edges()),"Paste lost parameters or internal wire");
        try {PathAbilityCircuits.paste(p,PATH,addition);throw new AssertionError("Duplicate paste accepted");}catch(IllegalArgumentException expected) {}
        var extra=PathAbilityDesign.Node.module("paste.extra",PathAbilityDesign.Kind.COUNT,800,200);
        try {PathAbilityCircuits.paste(p,PATH,new PathAbilityDesign.Graph(List.of(extra),List.of(new PathAbilityDesign.Edge("root.0",extra.id()))));throw new AssertionError("External clipboard wire accepted");}catch(IllegalArgumentException expected) {}
        try {PathAbilityCircuits.paste(p,PATH,new PathAbilityDesign.Graph(List.of(PathAbilityDesign.Node.effect(AffixType.SPEED,9)),List.of()));throw new AssertionError("Locked pasted skill accepted");}catch(IllegalArgumentException expected) {}
        h.assertTrue(PathAbilityCircuits.graph(p,PATH).equals(saved),"Rejected clipboard batch partially saved");h.succeed();
    }
    @GameTest(template="empty") public static void selectionEditsAreAtomicAndKeepParameters(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF));
        var before=PathAbilityCircuits.graph(p,PATH);
        PathAbilityCircuits.editSelection(p,PATH,Set.of("n0","n1"),30,25,false);
        var moved=PathAbilityCircuits.graph(p,PATH);
        h.assertTrue(moved.edges().equals(before.edges()),"Group move changed wires");
        for(int i=0;i<3;i++) {
            var a=before.nodes().get(i);var b=moved.nodes().get(i);
            h.assertTrue(b.x()==a.x()+(i<2?30:0) && b.y()==a.y()+(i<2?25:0) && b.preset()==a.preset(),"Group move changed spacing or parameters");
        }
        try {PathAbilityCircuits.editSelection(p,PATH,Set.of("n0","missing"),1,1,false);throw new AssertionError("Missing selection accepted");}catch(IllegalArgumentException expected) {}
        try {PathAbilityCircuits.editSelection(p,PATH,Set.of("n0","n1"),2000,0,false);throw new AssertionError("Invalid group move accepted");}catch(IllegalArgumentException expected) {}
        h.assertTrue(PathAbilityCircuits.graph(p,PATH).equals(moved),"Rejected move partially saved");
        PathAbilityCircuits.editSelection(p,PATH,Set.of("n0","n1"),0,0,true);
        h.assertTrue(PathAbilityCircuits.graph(p,PATH).nodes().size()==1 && PathAbilityCircuits.graph(p,PATH).edges().isEmpty(),"Batch delete left nodes or wires");
        h.succeed();
    }
    @GameTest(template="empty") public static void sliderParametersPriceAndPersistAtomically(GameTestHelper h) {
        for(var kind:PathAbilityDesign.Kind.values())if(!kind.presets().isEmpty()) {
            var node=PathAbilityDesign.Node.module("parameter",kind,240,260);
            for(int preset=1000;preset<=1500;preset++) {
                var adjusted=node.withPreset(preset);
                h.assertTrue(Double.isFinite(adjusted.setting()) && adjusted.setting()>=0,"Invalid slider value");
                h.assertTrue(adjusted.cost()>=node.defaultCost()*.5,"Refund exceeded half default allowance");
                if(adjusted.setting()>node.setting())h.assertTrue(adjusted.cost()>node.cost(),"Larger multiplier was free");
                var encoded=PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,adjusted).getOrThrow();
                h.assertTrue(adjusted.equals(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow()),"Slider value did not round-trip");
            }
        }
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL));
        PathAbilityCircuits.connectConfigured(p,PATH,"n0","n1",0,1050);
        near(h,1,PathAbilityCircuits.graph(p,PATH).nodes().stream().filter(n -> n.id().equals("n1")).findFirst().orElseThrow().cost(),"Half multiplier allowance incorrect");
        PathAbilityCircuits.move(p,PATH,"n1",300,400);
        h.assertTrue(PathAbilityCircuits.graph(p,PATH).nodes().stream().filter(n -> n.id().equals("n1")).findFirst().orElseThrow().preset()==1050,"Moving lost slider value");
        var before=PathAbilityCircuits.graph(p,PATH);boolean rejected=false;
        try {PathAbilityCircuits.connectConfigured(p,PATH,"n0","n1",0,1501);}catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && before.equals(PathAbilityCircuits.graph(p,PATH)),"Invalid parameter changed graph before rejection");
        var count=PathAbilityDesign.Node.module("count",PathAbilityDesign.Kind.COUNT,0,0).withPreset(1000);
        near(h,.5,count.cost(),"Odd default allowance lost fractional refund");h.succeed();
    }
    @GameTest(template="empty") public static void connectionCostsShareOnePoolAndAllowOverBudgetEdits(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);PathData.setLevel(p,PATH,20);
        h.assertTrue(PathAbilityCircuits.capacity(19,0)==0 && PathAbilityCircuits.capacity(20,0)==12
            && PathAbilityCircuits.capacity(38,0)==30 && PathAbilityCircuits.capacity(39,0)==30
            && PathAbilityCircuits.capacity(32,1)==0 && PathAbilityCircuits.capacity(40,0)==30 && PathAbilityCircuits.capacity(40,1)==12,"Interface growth curve changed");
        var graph=chain(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL);
        PathAbilityCircuits.save(p,PATH,graph);
        var extra=PathAbilityDesign.Node.module("extra",PathAbilityDesign.Kind.HEAL,600,300);PathAbilityCircuits.add(p,PATH,extra);
        h.assertTrue(PathAbilityCircuits.remaining(p,PATH,"n2")==1.2 && PathAbilityCircuits.skillBudgetExhausted(p,PATH,"n2"),"Branches copied remaining budget");
        h.assertTrue(PathAbilityCircuits.canConnect(p,PATH,"n2",extra),"Over-budget connection hidden");
        PathAbilityCircuits.connect(p,PATH,"n2","extra",0);
        h.assertTrue(PathAbilityCircuits.routes(p,PATH).size()==2 && PathAbilityCircuits.activeRoutes(p,PATH).isEmpty(),"Over-budget graph not preserved and disabled");
        float health=p.getHealth();double energy=PathData.getImaginaryEnergy(p);signal(p,10);
        near(h,health,p.getHealth(),"Over-budget numeric branch healed");near(h,energy,PathData.getImaginaryEnergy(p),"Disabled graph consumed energy");
        var saved=PathAbilityCircuits.graph(p,PATH);
        var rules=java.util.stream.IntStream.range(0,5).mapToObj(i -> PathDetectorTalents.slot(p,PATH,i).rule()).toList();
        PathAbilityCircuits.applyPreset(p,PATH,saved,rules);
        h.assertTrue(saved.equals(PathAbilityCircuits.graph(p,PATH)),"Preset application rejected over-budget design");
        var encoded=PathAbilityDesign.Graph.CODEC.encodeStart(NbtOps.INSTANCE,saved).getOrThrow();
        h.assertTrue(PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow().equals(saved),"Over-budget graph lost persistence");
        PathData.setLevel(p,PATH,24);
        h.assertTrue(PathAbilityCircuits.activeRoutes(p,PATH).size()==2,"Sufficient budget did not reactivate graph");
        signal(p,10);near(h,health+2,p.getHealth(),"Within-budget branches did not resume");
        PathData.setLevel(p,PATH,40);PathDetectorTalents.configureRule(p,PATH,1,new PathAbilityRule(PathAbilityRule.Trigger.HIT,List.of()));
        PathAbilityCircuits.connect(p,PATH,"root.1","n0",0);
        h.assertTrue(PathAbilityCircuits.overBudget(p,PATH,"extra") && PathAbilityCircuits.remaining(p,PATH,"root.0")==30,"Reparent did not transfer entire subtree cost");
        PathAbilityCircuits.disconnect(p,PATH,"extra");
        h.assertTrue(!PathAbilityCircuits.overBudget(p,PATH,"n0") && PathAbilityCircuits.remaining(p,PATH,"root.1")==1.2,"Removing excess did not restore subtree");h.succeed();
    }
    @GameTest(template="empty") public static void overBudgetDisablesEveryBranchWithoutDisablingOtherInterfaces(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);PathData.setLevel(p,PATH,42);
        PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.DAMAGE,2);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.DEFENSE,1);
        PathDetectorTalents.configureRule(p,PATH,1,new PathAbilityRule(PathAbilityRule.Trigger.HIT,List.of()));
        var speed=PathAbilityDesign.Node.effect(AffixType.SPEED,2);var damage=PathAbilityDesign.Node.effect(AffixType.DAMAGE,2);
        var defense=PathAbilityDesign.Node.effect(AffixType.DEFENSE,1);var counter=PathAbilityDesign.Node.module("counter",PathAbilityDesign.Kind.COUNT,0,0);
        var over=new PathAbilityDesign.Graph(List.of(speed,damage,defense,counter),List.of(new PathAbilityDesign.Edge("root.0",defense.id()),
            new PathAbilityDesign.Edge("root.1",speed.id()),new PathAbilityDesign.Edge(speed.id(),damage.id()),new PathAbilityDesign.Edge(damage.id(),counter.id())));
        PathAbilityCircuits.save(p,PATH,over);signal(p,1);h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)==2,"Within-budget skills did not activate");
        var added=PathAbilityDesign.Node.module("excess",PathAbilityDesign.Kind.EVENT_VALUE,0,0);
        PathAbilityCircuits.place(p,PATH,"counter",added);
        h.assertTrue(PathAbilityCircuits.overBudget(p,PATH,speed.id()),"Unfinished descendant did not consume budget");
        signal(p,1);h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)<0 && PathDetectorTalents.activeTier(p,PATH,AffixType.DAMAGE)<0,"Over-budget subtree kept an earlier skill active");
        h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.DEFENSE)==1,"Over-budget subtree disabled healthy interface");
        PathAbilityCircuits.remove(p,PATH,"excess");signal(p,1);
        h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)==2 && PathDetectorTalents.activeTier(p,PATH,AffixType.DAMAGE)==2,"Deleting excess did not restore skills");h.succeed();
    }
    @GameTest(template="empty") public static void skillOutputProvidesSelfAndContinuesToAnotherSkill(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.DAMAGE,2);
        var speed=PathAbilityDesign.Node.effect(AffixType.SPEED,2);var health=PathAbilityDesign.Node.module("hp",PathAbilityDesign.Kind.TARGET_HEALTH,0,0);
        var strength=PathAbilityDesign.Node.module("power",PathAbilityDesign.Kind.STRENGTH,0,0);var damage=PathAbilityDesign.Node.effect(AffixType.DAMAGE,2);
        var graph=new PathAbilityDesign.Graph(List.of(speed,health,strength,damage),List.of(new PathAbilityDesign.Edge("root.0",speed.id()),
            new PathAbilityDesign.Edge(speed.id(),health.id()),new PathAbilityDesign.Edge(health.id(),strength.id()),new PathAbilityDesign.Edge(strength.id(),damage.id())));
        PathAbilityCircuits.save(p,PATH,graph);signal(p,1);
        h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)==2 && PathDetectorTalents.activeTier(p,PATH,AffixType.DAMAGE)==2,"Skill output stopped execution or lost self target");h.succeed();
    }
    @GameTest(template="empty") public static void successfulActionOutputsNumberOnceAndFailureStopsChildren(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF,
            PathAbilityDesign.Kind.HEAL,PathAbilityDesign.Kind.STRENGTH,PathAbilityDesign.Kind.AFFIX));
        float before=p.getHealth();signal(p,10);near(h,before+2,p.getHealth(),"Shared action executed twice");
        h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)==2,"Action number did not reach downstream strength");
        PathAbilityCircuits.save(p,PATH,PathAbilityCircuits.graph(p,PATH));p.setHealth(p.getMaxHealth());signal(p,10);
        h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)<0,"Failed action still triggered children");h.succeed();
    }
    private static final PathType PATH=PathType.TRAILBLAZE;
    private static ServerPlayer player(GameTestHelper h) {
        var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"Comp"+UUID.randomUUID().toString().substring(0,8))) {
            @Override public boolean isInvulnerableTo(DamageSource source) {return false;}
            @Override public void teleportTo(double x,double y,double z) {setPos(x,y,z);}
        };
        try {
            var field=ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");field.setAccessible(true);field.setInt(p,0);
        } catch(ReflectiveOperationException error) {throw new AssertionError(error);}
        var pos=h.absolutePos(new BlockPos(2,2,2));p.setPos(pos.getX(),pos.getY(),pos.getZ());h.getLevel().addNewPlayer(p);
        p.setGameMode(GameType.SURVIVAL);PathRewards.unlock(p,PATH);PathData.setLevel(p,PATH,100);MainPathManager.select(p,PATH);
        PathData.setPathExp(p,PATH,10000);PathData.setImaginaryEnergy(p,100);
        p.getAttribute(SrpsAttributes.ATTACK).removeModifiers();p.getAttribute(SrpsAttributes.ATTACK).setBaseValue(1);
        p.getAttribute(SrpsAttributes.DEFENSE).removeModifiers();p.getAttribute(SrpsAttributes.DEFENSE).setBaseValue(0);
        p.setHealth(p.getMaxHealth()-30);return p;
    }
    private static PathAbilityDesign.Graph chain(PathAbilityDesign.Kind... kinds) {
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();String previous="root.0";
        for(int i=0;i<kinds.length;i++) {
            var node=kinds[i]==PathAbilityDesign.Kind.AFFIX?PathAbilityDesign.Node.effect(AffixType.SPEED,2):PathAbilityDesign.Node.module("n"+i,kinds[i],240+i*90,240);
            nodes.add(node);edges.add(new PathAbilityDesign.Edge(previous,node.id()));previous=node.id();
        }
        return new PathAbilityDesign.Graph(nodes,edges);
    }
    private static void rule(ServerPlayer player,PathAbilityRule.Trigger trigger) {PathDetectorTalents.configureRule(player,PATH,0,new PathAbilityRule(trigger,List.of()));}
    private static void signal(ServerPlayer p,double amount) {PathAbilityRuntime.trigger(p,null,PathAbilityRule.Trigger.HIT,null,amount);}
    private static void near(GameTestHelper h,double expected,double actual,String message) {h.assertTrue(Math.abs(expected-actual)<.001,message+": "+actual+" != "+expected);}
    @GameTest(template="empty") public static void choicesFollowTypesWithoutForcingOneNodeOrder(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.PATH);
        var value=PathAbilityDesign.Node.module("value",PathAbilityDesign.Kind.EVENT_VALUE,0,0);
        var ratio=PathAbilityDesign.Node.module("ratio",PathAbilityDesign.Kind.RATIO,0,0);
        var self=PathAbilityDesign.Node.module("self",PathAbilityDesign.Kind.SELF,0,0);
        var heal=PathAbilityDesign.Node.module("heal",PathAbilityDesign.Kind.HEAL,0,0);
        h.assertTrue(!PathAbilityCircuits.canConnect(p,PATH,"root.0",value),"Non-damage trigger offered event damage");
        h.assertTrue(!PathAbilityCircuits.canConnect(p,PATH,"root.0",ratio),"Ratio offered without a value");
        h.assertTrue(!PathAbilityCircuits.canConnect(p,PATH,"root.0",heal),"Healing offered without prerequisites");
        h.assertTrue(PathAbilityCircuits.canConnect(p,PATH,"root.0",self),"Target-first order was unnecessarily hidden");
        rule(p,PathAbilityRule.Trigger.HIT);
        h.assertTrue(PathAbilityCircuits.canConnect(p,PATH,"root.0",value),"Damage trigger cannot read its value");
        PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(List.of(self),List.of(new PathAbilityDesign.Edge("root.0","self"))));
        h.assertTrue(PathAbilityCircuits.canConnect(p,PATH,"self",value),"Target before value was unnecessarily blocked");
        h.assertTrue(!PathAbilityCircuits.canConnect(p,PATH,"self",PathAbilityDesign.Node.module("other",PathAbilityDesign.Kind.OTHER,0,0)),"Duplicate target offered");
        PathAbilityCircuits.add(p,PATH,value);PathAbilityCircuits.connect(p,PATH,"self","value",0);
        h.assertTrue(!PathAbilityCircuits.canConfigureRule(p,PATH,0,PathAbilityRule.DEFAULT),"Unfinished value chain offered a non-damage source");
        h.assertTrue(PathAbilityCircuits.canConnect(p,PATH,"value",ratio),"Valid ratio was hidden");
        h.assertTrue(!PathAbilityCircuits.canConnect(p,PATH,"value",PathAbilityDesign.Node.effect(AffixType.SPEED,0)),"Numeric chain offered an attribute skill");
        PathAbilityCircuits.add(p,PATH,ratio);PathAbilityCircuits.connect(p,PATH,"value","ratio",0);
        h.assertTrue(PathAbilityCircuits.canConnect(p,PATH,"ratio",heal),"Valid target-first healing was hidden");
        h.assertTrue(!PathAbilityCircuits.canConnect(p,PATH,"ratio",PathAbilityDesign.Node.module("again",PathAbilityDesign.Kind.RATIO,0,0)),"Repeated scaling offered");
        h.assertTrue(!PathAbilityCircuits.canConnect(p,PATH,"ratio",self),"Cycle offered");
        PathAbilityCircuits.add(p,PATH,heal);PathAbilityCircuits.connect(p,PATH,"ratio","heal",0);
        h.assertTrue(!PathAbilityCircuits.canConnect(p,PATH,"heal",value),"Terminal effect offered an output");
        h.assertTrue(!PathAbilityCircuits.canConfigureRule(p,PATH,0,PathAbilityRule.DEFAULT),"Changing a value route to a non-damage source offered");
        h.succeed();
    }
    @GameTest(template="empty") public static void graphRoundTripAndInvalidTopologyAreAtomic(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        var graph=chain(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL);
        PathAbilityCircuits.save(p,PATH,graph);var value=p.getData(SrpsPathData.ABILITY_DESIGNS);
        var nbt=PathAbilityDesign.CODEC.encodeStart(NbtOps.INSTANCE,value).getOrThrow();
        h.assertTrue(PathAbilityDesign.CODEC.parse(NbtOps.INSTANCE,nbt).getOrThrow().equals(value),"Graph lost on NBT round trip");
        var buffer=io.netty.buffer.Unpooled.buffer();try {PathAbilityDesign.STREAM_CODEC.encode(buffer,value);h.assertTrue(PathAbilityDesign.STREAM_CODEC.decode(buffer).equals(value),"Graph network changed edges");}finally {buffer.release();}
        var cyclic=new PathAbilityDesign.Graph(List.of(PathAbilityDesign.Node.module("a",PathAbilityDesign.Kind.COUNT,0,0),PathAbilityDesign.Node.module("b",PathAbilityDesign.Kind.COUNT,0,0)),List.of(new PathAbilityDesign.Edge("a","b"),new PathAbilityDesign.Edge("b","a")));
        try {PathAbilityCircuits.save(p,PATH,cyclic);h.fail("Cycle accepted");}catch(IllegalArgumentException expected) {}
        h.assertTrue(p.getData(SrpsPathData.ABILITY_DESIGNS).equals(value),"Rejected graph changed persisted state");
        try {PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.HEAL));h.fail("Untyped healing accepted");}catch(IllegalArgumentException expected) {}
        h.succeed();
    }
    @GameTest(template="empty") public static void originalSpeedNodeIsDrivenByCountAndRealHits(GameTestHelper h) {
        var p=player(h);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);rule(p,PathAbilityRule.Trigger.HIT);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.AFFIX));
        var cow=h.spawn(EntityType.COW,new BlockPos(3,2,3));cow.setNoAi(true);
        for(int i=0;i<2;i++) {cow.invulnerableTime=0;cow.hurt(p.damageSources().playerAttack(p),1);h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)<0,"Count activated early");}
        cow.invulnerableTime=0;cow.hurt(p.damageSources().playerAttack(p),1);PathDetectorTalents.refresh(p);
        h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)==2,"Third actual hit did not activate original speed node");
        PathAbilityCircuits.disconnect(p,PATH,PathAbilityDesign.effectId(AffixType.SPEED));
        signal(p,10);h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)<0,"Disconnected effect still executed");h.succeed();
    }
    @GameTest(template="empty") public static void orderOfConditionAndCountChangesResult(GameTestHelper h) {
        var p=player(h);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);rule(p,PathAbilityRule.Trigger.HIT);p.setHealth(p.getMaxHealth());
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.CONDITION,PathAbilityDesign.Kind.AFFIX));
        signal(p,1);signal(p,1);p.setHealth(p.getMaxHealth()*.4f);signal(p,1);
        h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)==2,"Count before condition did not count high-health hits");
        p.setHealth(p.getMaxHealth());PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.CONDITION,PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.AFFIX));
        signal(p,1);signal(p,1);p.setHealth(p.getMaxHealth()*.4f);signal(p,1);
        h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)<0,"Condition before count incorrectly counted failed inputs");
        signal(p,1);signal(p,1);h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)==2,"Three passing inputs did not activate");h.succeed();
    }
    @GameTest(template="empty") public static void reflectionEmergesFromReceivedValueTargetAndDamage(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HURT);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.OTHER,PathAbilityDesign.Kind.HARM));
        var cow=h.spawn(EntityType.COW,new BlockPos(3,2,3));cow.setNoAi(true);float before=cow.getHealth();double energy=PathData.getImaginaryEnergy(p);
        p.getAttribute(SrpsAttributes.DEFENSE).removeModifiers();p.getAttribute(SrpsAttributes.DEFENSE).setBaseValue(0);
        p.hurt(p.damageSources().mobAttack(cow),10);near(h,before-2,cow.getHealth(),"Graph did not derive reflection");near(h,energy-4,PathData.getImaginaryEnergy(p),"Reflection cost incorrect");h.succeed();
    }
    @GameTest(template="empty") public static void graphHealingIsCappedAndBudgetSurvivesRewiring(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        var graph=chain(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL);
        PathAbilityCircuits.save(p,PATH,graph);float before=p.getHealth();signal(p,10000);near(h,before+2,p.getHealth(),"Output not capped");
        PathAbilityCircuits.save(p,PATH,graph);signal(p,10000);near(h,before+2,p.getHealth(),"Rewiring reset cooldown");
        h.runAfterDelay(21,() -> {float health=p.getHealth();signal(p,10000);near(h,health+2,p.getHealth(),"Second emission failed");});
        h.runAfterDelay(42,() -> {float health=p.getHealth();signal(p,10000);near(h,health,p.getHealth(),"Rolling budget exceeded");h.succeed();});
    }
    @GameTest(template="empty") public static void splitDoesNotDuplicateSignalCountOrNumber(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        var nodes=new ArrayList<>(chain(PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL).nodes());
        nodes.add(PathAbilityDesign.Node.module("heal2",PathAbilityDesign.Kind.HEAL,0,0));
        var edges=new ArrayList<>(chain(PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL).edges());
        edges.add(new PathAbilityDesign.Edge("n3","heal2"));PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(nodes,edges));
        float before=p.getHealth();signal(p,10);near(h,before,p.getHealth(),"Shared counter advanced twice");signal(p,10);near(h,before,p.getHealth(),"Shared counter advanced twice on second event");
        signal(p,10);near(h,before+2,p.getHealth(),"Branch copied value instead of dividing it");h.succeed();
    }
    @GameTest(template="empty") public static void accumulationAndNoEnergyHaveNoFreeOutput(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.STORE,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL));
        float before=p.getHealth();signal(p,5);near(h,before,p.getHealth(),"Partial charge emitted");
        MainPathManager.abandon(p,PATH);MainPathManager.select(p,PATH);p.setHealth(p.getMaxHealth()-30);before=p.getHealth();
        signal(p,5);near(h,before,p.getHealth(),"Abandon preserved charge");signal(p,5);near(h,before+2,p.getHealth(),"Charge did not release");
        PathData.setImaginaryEnergy(p,0);float health=p.getHealth();signal(p,Double.NaN);signal(p,Double.POSITIVE_INFINITY);signal(p,0);
        ExclusiveTalents.secondary(() -> signal(p,100));near(h,health,p.getHealth(),"Invalid or secondary source emitted");h.succeed();
    }
    @GameTest(template="empty") public static void graphRejectsLockedRootAndUnboughtEffects(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        try {PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.AFFIX));h.fail("Unbought speed tier accepted");}catch(IllegalArgumentException expected) {}
        PathData.setLevel(p,PATH,20);p.setData(SrpsPathData.INTERFACE_PROGRESS,PathInterfaceProgress.EMPTY);PathInterfaceGrowth.reconcile(p);
        var node=PathAbilityDesign.Node.effect(AffixType.SPEED,0);
        try {PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(List.of(node),List.of(new PathAbilityDesign.Edge("root.1",node.id()))));h.fail("Locked root accepted");}catch(IllegalArgumentException expected) {}
        PathAbilityMenu.create(p,PATH);h.succeed();
    }
    @GameTest(template="empty") public static void everyOriginalCommonEffectAcceptsTheSameCounterNode(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        for(var affix:AffixType.COMMON) {
            PathDetectorTalents.purchaseBulk(p,PATH,affix,1);
            var counter=PathAbilityDesign.Node.module("counter",PathAbilityDesign.Kind.COUNT,242,145);var effect=PathAbilityDesign.Node.effect(affix,1);
            PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(List.of(counter,effect),List.of(new PathAbilityDesign.Edge("root.0","counter"),new PathAbilityDesign.Edge("counter",effect.id()))));
            signal(p,1);signal(p,1);h.assertTrue(PathDetectorTalents.activeTier(p,PATH,affix)<0,"Common effect bypassed counter: "+affix);
            signal(p,1);h.assertTrue(PathDetectorTalents.activeTier(p,PATH,affix)==1,"Common effect was not composable: "+affix);
        }
        h.succeed();
    }
    @GameTest(template="empty") public static void movingAndRetieringKeepActualTopology(GameTestHelper h) {
        var p=player(h);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);rule(p,PathAbilityRule.Trigger.HIT);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.AFFIX));
        signal(p,1);signal(p,1);PathAbilityCircuits.move(p,PATH,"n0",300,180);signal(p,1);
        h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)==2,"Moving reset counter");
        PathDetectorTalents.install(p,PATH,0,AffixType.SPEED,1,new PathAbilityRule(PathAbilityRule.Trigger.HIT,List.of()));
        h.assertTrue(PathAbilityCircuits.graph(p,PATH).edges().contains(new PathAbilityDesign.Edge("n0","effect.speed")),"Retiering rebuilt a direct wire");
        h.assertTrue(PathAbilityCircuits.installedTier(p,PATH,AffixType.SPEED)==1,"Retiering did not update effect");h.succeed();
    }
    @GameTest(template="empty") public static void enabledExclusiveActionsAlsoAcceptGraphSignals(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        for(var affix:PathTalentRules.exclusiveAffixes(PATH)) {
            PathDetectorTalents.purchaseBulk(p,PATH,affix,0);
            var counter=PathAbilityDesign.Node.module("counter",PathAbilityDesign.Kind.COUNT,242,145);var effect=PathAbilityDesign.Node.effect(affix,0);
            PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(List.of(counter,effect),List.of(new PathAbilityDesign.Edge("root.0","counter"),new PathAbilityDesign.Edge("counter",effect.id()))));
            signal(p,1);signal(p,1);h.assertTrue(ExclusiveTalents.activeLevel(p,affix)==0,"Exclusive bypassed count: "+affix);
            signal(p,1);h.assertTrue(ExclusiveTalents.activeLevel(p,affix)==1,"Exclusive action did not accept graph activation: "+affix);
        }
        h.succeed();
    }
    @GameTest(template="empty") public static void placementAddsNodeAndEdgeAtomically(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        var counter=PathAbilityDesign.Node.module("placed",PathAbilityDesign.Kind.COUNT,260,180);
        PathAbilityCircuits.place(p,PATH,"root.0",counter);
        var before=PathAbilityCircuits.graph(p,PATH);
        h.assertTrue(before.nodes().contains(counter) && before.edges().contains(new PathAbilityDesign.Edge("root.0","placed")),"Placement did not commit node and wire together");
        try {PathAbilityCircuits.place(p,PATH,"root.0",counter);h.fail("Duplicate placement accepted");}catch(IllegalArgumentException expected) {}
        h.assertTrue(before.equals(PathAbilityCircuits.graph(p,PATH)),"Duplicate left partial state");
        var invalid=PathAbilityDesign.Node.module("bad",PathAbilityDesign.Kind.RATIO,400,180);
        try {PathAbilityCircuits.place(p,PATH,"placed",invalid);h.fail("Bad placement accepted");}catch(IllegalArgumentException expected) {}
        h.assertTrue(before.equals(PathAbilityCircuits.graph(p,PATH)),"Rejected placement left an orphan");
        try {PathAbilityCircuits.place(p,PATH,"placed",PathAbilityDesign.Node.effect(AffixType.HEALING,1));h.fail("Unbought placement accepted");}catch(IllegalArgumentException expected) {}
        h.assertTrue(before.equals(PathAbilityCircuits.graph(p,PATH)),"Unbought placement mutated graph");h.succeed();
    }
    @GameTest(template="empty") public static void compatibilityChecksDownstreamWithoutRestrictingLegalOrder(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        var existing=chain(PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL);
        PathAbilityCircuits.save(p,PATH,existing);
        PathDetectorTalents.configureRule(p,PATH,1,new PathAbilityRule(PathAbilityRule.Trigger.SPRINT,List.of()));
        h.assertTrue(!PathAbilityCircuits.canConnect(p,PATH,"root.1",existing.nodes().getFirst()),"Picker ignored incompatible downstream value reader");
        PathAbilityCircuits.save(p,PATH,PathAbilityDesign.Graph.EMPTY);
        var self=PathAbilityDesign.Node.module("self",PathAbilityDesign.Kind.SELF,0,0);PathAbilityCircuits.place(p,PATH,"root.0",self);
        var value=PathAbilityDesign.Node.module("value",PathAbilityDesign.Kind.EVENT_VALUE,100,0);
        h.assertTrue(PathAbilityCircuits.canConnect(p,PATH,"self",value),"Picker restricted valid target-before-value order");
        PathAbilityCircuits.place(p,PATH,"self",value);PathAbilityCircuits.place(p,PATH,"value",PathAbilityDesign.Node.module("ratio",PathAbilityDesign.Kind.RATIO,200,0));
        PathAbilityCircuits.place(p,PATH,"ratio",PathAbilityDesign.Node.module("heal",PathAbilityDesign.Kind.HEAL,300,0));
        h.assertTrue(PathAbilityCircuits.routes(p,PATH).size()==1,"Valid alternative order did not compile");h.succeed();
    }
    @GameTest(template="empty") public static void placedSkillKeepsPositionWhenTierChanges(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
        var effect=new PathAbilityDesign.Node("effect.speed",PathAbilityDesign.Kind.AFFIX,AffixType.SPEED,2,PathAbilityRule.Modifier.LOW_HEALTH,520,160);
        PathAbilityCircuits.place(p,PATH,"root.0",effect);
        PathDetectorTalents.install(p,PATH,0,AffixType.SPEED,1,new PathAbilityRule(PathAbilityRule.Trigger.HIT,List.of()));
        var saved=PathAbilityCircuits.graph(p,PATH).nodes().stream().filter(node -> node.id().equals(effect.id())).findFirst().orElseThrow();
        h.assertTrue(saved.x()==520 && saved.y()==160 && saved.tier()==1,"Retiering lost placed position");h.succeed();
    }
    @GameTest(template="empty") public static void stateNumbersControlOwnedStrengthWithoutCreatingDamage(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
        p.setHealth(p.getMaxHealth()*.5f);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.MISSING_HEALTH,PathAbilityDesign.Kind.STRENGTH,PathAbilityDesign.Kind.AFFIX));
        signal(p,10000);near(h,1.1,PathDetectorTalents.activeMultiplier(p,AffixType.SPEED),"State strength did not scale the purchased bonus");
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.STRENGTH,PathAbilityDesign.Kind.AFFIX));
        signal(p,10000);near(h,1.2,PathDetectorTalents.activeMultiplier(p,AffixType.SPEED),"Strength exceeded owned tier");
        signal(p,.5);near(h,1.01,PathDetectorTalents.activeMultiplier(p,AffixType.SPEED),"Small damage was normalized as a state fraction");
        var before=PathAbilityCircuits.graph(p,PATH);
        try {PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.MISSING_HEALTH,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.OTHER,PathAbilityDesign.Kind.HARM));h.fail("Missing health minted damage");}
        catch(IllegalArgumentException expected) {}
        h.assertTrue(before.equals(PathAbilityCircuits.graph(p,PATH)),"Rejected conversion changed graph");h.succeed();
    }
    @GameTest(template="empty") public static void everyStateReaderFeedsTheSameAttributeLibrary(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        for(var affix:AffixType.COMMON)PathDetectorTalents.purchaseBulk(p,PATH,affix,1);
        for(var reader:List.of(PathAbilityDesign.Kind.HEALTH,PathAbilityDesign.Kind.MISSING_HEALTH,PathAbilityDesign.Kind.ENERGY,PathAbilityDesign.Kind.EQUIPMENT))
            for(var affix:AffixType.COMMON) {
                var read=PathAbilityDesign.Node.module("read",reader,0,0);var strength=PathAbilityDesign.Node.module("strength",PathAbilityDesign.Kind.STRENGTH,90,0);var effect=PathAbilityDesign.Node.effect(affix,1);
                PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(List.of(read,strength,effect),List.of(new PathAbilityDesign.Edge("root.0","read"),new PathAbilityDesign.Edge("read","strength"),new PathAbilityDesign.Edge("strength",effect.id()))));
                signal(p,1);h.assertTrue(PathDetectorTalents.activeTier(p,PATH,affix)==1,"State reader failed for "+reader+" / "+affix);
                double amount=PathDetectorTalents.activeStrength(p,PATH,affix);h.assertTrue(amount>=0 && amount<=1,"Invalid strength");
            }
        h.succeed();
    }
    @GameTest(template="empty") public static void nonCombatBaseNumbersProvideBoundedPaidHealing(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.PATH);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.BASE_VALUE,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL));
        float before=p.getHealth();double energy=PathData.getImaginaryEnergy(p);
        for(int i=0;i<100;i++)PathAbilityRuntime.trigger(p,PATH,PathAbilityRule.Trigger.PATH);
        near(h,before+.5,p.getHealth(),"Repeated continuous signals duplicated supply");near(h,energy-1,PathData.getImaginaryEnergy(p),"Support healing was free");
        try {PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.BASE_VALUE,PathAbilityDesign.Kind.ENEMIES,PathAbilityDesign.Kind.HARM));h.fail("Support supply allowed damage");}
        catch(IllegalArgumentException expected) {}
        PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
        try {PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.BASE_VALUE,PathAbilityDesign.Kind.STRENGTH,PathAbilityDesign.Kind.AFFIX));h.fail("Support supply escaped into attribute strength");}
        catch(IllegalArgumentException expected) {}
        h.succeed();
    }
    @GameTest(template="empty") public static void sourceNumbersAreSplitAcrossInterfacesBeforeAccumulation(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);PathDetectorTalents.configureRule(p,PATH,1,new PathAbilityRule(PathAbilityRule.Trigger.HIT,List.of()));
        var first=chain(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.STORE,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL);
        var nodes=new ArrayList<>(first.nodes());var edges=new ArrayList<>(first.edges());String previous="root.1";
        for(var n:first.nodes()) {
            var copy=new PathAbilityDesign.Node("copy."+n.id(),n.kind(),n.affix(),n.tier(),n.condition(),n.x(),n.y());nodes.add(copy);edges.add(new PathAbilityDesign.Edge(previous,copy.id()));previous=copy.id();
        }
        PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(nodes,edges));float before=p.getHealth();signal(p,5);signal(p,5);signal(p,5);
        near(h,before,p.getHealth(),"Each interface accumulated a copy of the source");signal(p,5);near(h,before+2,p.getHealth(),"Split stores did not release bounded value");h.succeed();
    }
    @GameTest(template="empty") public static void budgetsSurviveSerializationButChargesAndStrengthDoNot(GameTestHelper h) {
        var state=new PathAbilityCircuitState();state.activate(PATH);state.reserve(100,2);state.supply(100);state.receive(100,3);
        state.repaired(100,4);state.feed(100,2);state.phased(100);
        state.accumulate("store",1,100);state.activateEffect("effect.speed",200,.5);
        var encoded=PathAbilityCircuitState.CODEC.encodeStart(NbtOps.INSTANCE,state).getOrThrow();
        var restored=PathAbilityCircuitState.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow();restored.activate(PATH);
        near(h,0,restored.allowance(100),"Reload reset cooldown");near(h,2,restored.allowance(121),"Reload reset rolling budget");
        near(h,0,restored.supply(100),"Reload reset support interval");near(h,1,restored.receivable(100),"Reload reset received healing budget");
        near(h,1,restored.repairAllowance(100),"Reload reset combined repair budget");near(h,0,restored.foodAllowance(100),"Reload reset food budget");
        h.assertTrue(!restored.canPhase(119) && restored.canPhase(120),"Reload reset phase cooldown");
        near(h,0,restored.charge("store",100),"Reload retained charge");h.assertTrue(!restored.active("effect.speed",100),"Reload retained activation window");
        near(h,.5,restored.supply(120),"Restored supply never recovered");h.succeed();
    }
    @GameTest(template="empty") public static void completionFinishesStateChainsAndRejectsStalePreviews(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
        var prefix=chain(PathAbilityDesign.Kind.MISSING_HEALTH);PathAbilityCircuits.save(p,PATH,prefix);
        var suggested=PathAbilityCircuits.completion(p,PATH,"n0").orElseThrow();
        h.assertTrue(suggested.size()==2 && suggested.getFirst().kind()==PathAbilityDesign.Kind.STRENGTH && suggested.getLast().affix()==AffixType.SPEED,"Completion did not reuse owned skill");
        PathAbilityCircuits.finish(p,PATH,"n0",prefix);h.assertTrue(PathAbilityCircuits.routes(p,PATH).size()==1,"Completion did not make executable graph");
        signal(p,1);h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)==2,"Completed skill did not execute");
        var before=PathAbilityCircuits.graph(p,PATH);
        try {PathAbilityCircuits.finish(p,PATH,"n0",prefix);h.fail("Stale preview accepted");}catch(IllegalArgumentException expected) {}
        h.assertTrue(before.equals(PathAbilityCircuits.graph(p,PATH)),"Stale preview changed graph");h.succeed();
    }
    @GameTest(template="empty") public static void pickerRejectsPrefixesThatCannotFinishWithinLimits(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.COUNT));
        h.assertTrue(!PathAbilityCircuits.canConnect(p,PATH,"n5",PathAbilityDesign.Node.module("state",PathAbilityDesign.Kind.HEALTH,0,0)),"Picker offered a state reader with no room to convert and finish");
        h.assertTrue(PathAbilityCircuits.canConnect(p,PATH,"n5",PathAbilityDesign.Node.effect(AffixType.SPEED,0)),"Picker hid direct finish");
        PathAbilityCircuits.save(p,PATH,PathAbilityDesign.Graph.EMPTY);rule(p,PathAbilityRule.Trigger.PATH);
        h.assertTrue(!PathAbilityCircuits.canConnect(p,PATH,"root.0",PathAbilityDesign.Node.module("other",PathAbilityDesign.Kind.OTHER,0,0)),"Non-event source offered missing opponent");h.succeed();
    }
    @GameTest(template="empty") public static void supportSupplyAndRecipientHaveIndependentRollingCaps(GameTestHelper h) {
        var state=new PathAbilityCircuitState();double total=0;
        for(long time:List.of(0L,20L,40L,60L,80L))total+=state.supply(time);
        near(h,2,total,"Support supply exceeded five-second cap");near(h,.5,state.supply(100),"Support supply failed to recover");
        state.receive(100,4);near(h,0,state.receivable(199),"Recipient cap ended early");near(h,4,state.receivable(200),"Recipient cap did not recover");h.succeed();
    }
    @GameTest(template="empty") public static void sprintDistanceIgnoresTeleportAndRiding(GameTestHelper h) {
        var p=player(h);p.setSprinting(true);var state=p.getData(SrpsPathData.CIRCUIT_STATE);state.activate(PATH);state.trackMovement(p);
        p.setPos(p.getX()+100,p.getY(),p.getZ());state.trackMovement(p);h.assertTrue(!state.moved("distance"),"Teleport counted as sprinting");
        for(int i=0;i<10;i++) {p.setPos(p.getX()+1,p.getY(),p.getZ());state.trackMovement(p);}
        h.assertTrue(state.moved("distance") && !state.moved("distance"),"Distance did not trigger exactly once");h.succeed();
    }
    @GameTest(template="empty") public static void accumulationConvertsSmallSupportNumbersIntoActualDurability(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.PATH);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.BASE_VALUE,PathAbilityDesign.Kind.STORE,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.REPAIR));
        var sword=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD);sword.setDamageValue(10);p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,sword);
        PathAbilityRuntime.trigger(p,PATH,PathAbilityRule.Trigger.PATH);h.assertTrue(sword.getDamageValue()==10,"Fraction repaired too early");
        h.runAfterDelay(21,() -> PathAbilityRuntime.trigger(p,PATH,PathAbilityRule.Trigger.PATH));
        h.runAfterDelay(42,() -> PathAbilityRuntime.trigger(p,PATH,PathAbilityRule.Trigger.PATH));
        h.runAfterDelay(63,() -> {PathAbilityRuntime.trigger(p,PATH,PathAbilityRule.Trigger.PATH);h.assertTrue(sword.getDamageValue()==8,"Maintenance did not produce two real durability points");h.succeed();});
    }
    @GameTest(template="empty") public static void referenceTargetsCanBeReadBeforeReturningToSelfAttributes(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.OTHER,PathAbilityDesign.Kind.TARGET_HEALTH,PathAbilityDesign.Kind.STRENGTH,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.AFFIX));
        var cow=h.spawn(EntityType.COW,new BlockPos(3,2,3));cow.setNoAi(true);cow.setHealth(cow.getMaxHealth()*.5f);
        PathAbilityRuntime.trigger(p,null,PathAbilityRule.Trigger.HIT,cow,10);near(h,1.1,PathDetectorTalents.activeMultiplier(p,AffixType.SPEED),"Reference target's state was lost");h.succeed();
    }
    @GameTest(template="empty") public static void stateComparisonsCanGateDamageNumbersWithoutLosingTheOriginalEvent(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);p.setHealth(p.getMaxHealth()*.4f);float before=p.getHealth();
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.HEALTH,PathAbilityDesign.Kind.BELOW,PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL));
        signal(p,5);near(h,before+1,p.getHealth(),"Comparison lost original damage or converted health into healing");
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.HEALTH,PathAbilityDesign.Kind.BELOW,PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL));
        p.setHealth(p.getMaxHealth()*.8f);before=p.getHealth();signal(p,10000);near(h,before,p.getHealth(),"Failed comparison still executed numeric chain");h.succeed();
    }
    @GameTest(template="empty") public static void nodeParameterSelectionPersistsAndResetsOnlySessionProgress(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.AFFIX));
        PathAbilityCircuits.configurePreset(p,PATH,"n0",1);signal(p,1);h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)<0,"Two-count fired early");
        signal(p,1);h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)==2,"Two-count did not fire");
        PathAbilityCircuits.move(p,PATH,"n0",333,222);
        var graph=PathAbilityCircuits.graph(p,PATH);h.assertTrue(graph.nodes().getFirst().preset()==1,"Moving reset selected preset");
        var encoded=PathAbilityDesign.Graph.CODEC.encodeStart(NbtOps.INSTANCE,graph).getOrThrow();
        h.assertTrue(PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow().equals(graph),"Preset failed NBT roundtrip");
        var buffer=io.netty.buffer.Unpooled.buffer();try {
            PathAbilityDesign.STREAM_CODEC.encode(buffer,new PathAbilityDesign(Map.of(PATH,graph)));
            h.assertTrue(PathAbilityDesign.STREAM_CODEC.decode(buffer).paths().get(PATH).equals(graph),"Preset failed network roundtrip");
        }finally {buffer.release();}
        try {PathAbilityCircuits.configurePreset(p,PATH,"n0",3);h.fail("Invalid preset accepted");}catch(IllegalArgumentException expected) {}
        h.assertTrue(graph.equals(PathAbilityCircuits.graph(p,PATH)),"Invalid preset mutated graph");
        PathAbilityCircuits.configurePreset(p,PATH,"n0",2);for(int i=0;i<4;i++)signal(p,1);
        h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)<0,"Five-count preserved old progress");
        signal(p,1);h.assertTrue(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)==2,"Five-count did not fire");h.succeed();
    }
    @GameTest(template="empty") public static void chosenThresholdRatioAndCapacityExecuteWithoutRaisingSharedLimits(GameTestHelper h) {
        var p=player(h);rule(p,PathAbilityRule.Trigger.HIT);p.setHealth(p.getMaxHealth()*.4f);
        var original=chain(PathAbilityDesign.Kind.HEALTH,PathAbilityDesign.Kind.BELOW,PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL);
        PathAbilityCircuits.save(p,PATH,original);PathAbilityCircuits.configurePreset(p,PATH,"n1",1);float before=p.getHealth();signal(p,5);
        near(h,before,p.getHealth(),"25% threshold behaved like 50%");
        PathAbilityCircuits.configurePreset(p,PATH,"n1",2);PathAbilityCircuits.configurePreset(p,PATH,"n3",1);signal(p,5);
        near(h,before+.5,p.getHealth(),"Selected 10% ratio or 75% threshold ignored");
        var state=p.getData(SrpsPathData.CIRCUIT_STATE);double budget=state.allowance(PathRewards.time(p));
        PathAbilityCircuits.configurePreset(p,PATH,"n3",2);near(h,budget,state.allowance(PathRewards.time(p)),"Parameter edit refreshed cooldown");
        PathAbilityCircuits.save(p,PATH,chain(PathAbilityDesign.Kind.BASE_VALUE,PathAbilityDesign.Kind.STORE,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL));
        PathAbilityCircuits.configurePreset(p,PATH,"n1",1);
        h.assertTrue(PathAbilityCircuits.graph(p,PATH).nodes().get(1).setting()==1,"One-point capacity was not saved");h.succeed();
    }
    @GameTest(template="empty") public static void fiveInterfacesCannotMultiplyOneDamageEvent(GameTestHelper h) {
        var p=player(h);var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int root=0;root<5;root++) {
            PathDetectorTalents.configureRule(p,PATH,root,new PathAbilityRule(PathAbilityRule.Trigger.HIT,List.of()));String previous="root."+root;
            int i=0;for(var kind:List.of(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL)) {
                var node=PathAbilityDesign.Node.module("r"+root+"n"+i++,kind,0,0);nodes.add(node);edges.add(new PathAbilityDesign.Edge(previous,node.id()));previous=node.id();
            }
        }
        PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(nodes,edges));float before=p.getHealth();signal(p,10000);
        near(h,before+2,p.getHealth(),"Five interfaces duplicated the source event");h.succeed();
    }
    @GameTest(template="empty") public static void nodeParameterControlPreviewsWithoutSubmitting(GameTestHelper h) {
        var node=PathAbilityDesign.Node.module("control",PathAbilityDesign.Kind.COUNT,0,0);var selected=new java.util.concurrent.atomic.AtomicInteger(-1);
        var element=net.luoshu.srps.neoforge.ui.PathAbilityNodeSettings.create(node,PATH,selected::set);
        var slider=element.select("#graph-slider-control",com.lowdragmc.lowdraglib2.gui.ui.elements.Slider.class).findFirst().orElseThrow();
        near(h,0,slider.getValue(),"Default slider adjustment incorrect");
        slider.setValue(-50f);h.assertTrue(selected.get()==-1,"Preview submitted before confirmation");
        h.assertTrue(element.select("#graph-setting-confirm-control").findFirst().isPresent(),"Parameter confirmation missing");h.succeed();
    }
    @GameTest(template="empty") public static void passiveRecoveryPaysEnergyAndSharesEquipmentQuota(GameTestHelper h) {
        var p=player(h);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.ARMOR_REPAIR,9);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.WEAPON_REPAIR,9);
        PathDetectorTalents.install(p,PATH,0,AffixType.ARMOR_REPAIR,9);PathDetectorTalents.install(p,PATH,1,AffixType.WEAPON_REPAIR,9);
        var sword=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_SWORD);sword.setDamageValue(1000);p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,sword);
        var chest=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE);chest.setDamageValue(400);p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,chest);
        PathData.setImaginaryEnergy(p,0);p.setSprinting(true);PathDetectorTalents.tick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(p));p.setSprinting(false);
        for(int i=0;i<10;i++)recoveryPulse(p);
        h.assertTrue(sword.getDamageValue()+chest.getDamageValue()==1400,"Zero-energy passive repair was free");
        PathData.setImaginaryEnergy(p,2);recoveryPulse(p);
        h.assertTrue(sword.getDamageValue()+chest.getDamageValue()==1399,"Two equipment types did not share one repair point");
        near(h,0,PathData.getImaginaryEnergy(p),"Passive repair energy cost incorrect");h.succeed();
    }
    private static void recoveryPulse(ServerPlayer p) {
        var r=p.getData(SrpsPathData.TALENT_RUNTIME);
        p.setData(SrpsPathData.TALENT_RUNTIME,new PathTalentRuntime(r.sprintUntil(),r.defenseUntil(),r.blockedDamage(),Map.of(PATH,PathRewards.time(p)),r.foodRemainders(),r.repairs(),r.untils()));
        PathTalentEffects.pulse(p);
    }
}
