package net.luoshu.srps.neoforge.system.path.abundance;

import java.util.ArrayList;
import java.util.List;
import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.nbt.NbtOps;

// 验证侵蚀档位、曲线、延迟结算、存储和增量回血边界。
public final class ErosionChecks {
    public static void run() {
        var particleBudget=new ErosionParticles.Budget();
        check(particleBudget.take(10,3)==3 && particleBudget.take(10,3)==1 && particleBudget.take(10,3)==0,
            "Crowded erosion effects share a per-viewer tick budget");
        check(particleBudget.take(11,3)==3 && new ErosionParticles.Budget().take(11,3)==3,
            "Effect budgets reset each tick and remain independent for different viewers");
        var pursuit=new ErosionPossession.AttackProgress();
        var unreachable=java.util.UUID.randomUUID();var alternative=java.util.UUID.randomUUID();
        pursuit.target(unreachable);
        for(int tick=1;tick<100;tick++) {
            pursuit.tick();check(pursuit.available(unreachable) && !pursuit.decay(),"keep the locked target during its grace period");
        }
        pursuit.tick();check(!pursuit.available(unreachable) && pursuit.available(alternative),"skip an unreachable target after five seconds");
        pursuit.target(alternative);
        for(int tick=101;tick<200;tick++) {pursuit.tick();check(!pursuit.decay(),"switching targets retains the original decay deadline");}
        pursuit.tick();check(pursuit.decay() && !pursuit.available(alternative),"ten seconds without a hit starts decay despite retargeting");
        pursuit.target(null);
        for(int tick=201;tick<=300;tick++) {pursuit.tick();check(pursuit.decay()==(tick%20==0),"no target still loses health once each second");}
        check(pursuit.available(unreachable) && !pursuit.available(alternative),"each skipped target has its own ten second retry delay");
        pursuit.target(unreachable);pursuit.hit();check(!pursuit.decay(),"a successful hit immediately stops decay");
        for(int tick=1;tick<=240;tick++) {
            pursuit.tick();
            if(tick%40==0)pursuit.hit();
            check(pursuit.available(unreachable) && !pursuit.decay(),"regular hits preserve the target and prevent decay");
        }
        pursuit.target(null);
        for(int tick=1;tick<200;tick++) {pursuit.tick();check(!pursuit.decay(),"successful hits restart the full decay grace period");}
        pursuit.tick();check(pursuit.decay(),"decay resumes after another ten seconds without a hit");
        double[] boundaries={0,349.99,350,649.99,650,999.99,1000};int[] cooldowns={1200,1200,600,600,300,300,200};
        for(int i=0;i<boundaries.length;i++)near(net.luoshu.srps.neoforge.system.path.content.CondensationNode.cooldownTicks(new ErosionState(boundaries[i],0)),cooldowns[i]);
        near(net.luoshu.srps.neoforge.system.path.content.CondensationNode.cooldownTicks(new ErosionState(200,0,true)),200);
        var cooldownState=new PathAbilityCircuitState();cooldownState.activate(SrpsPaths.ABUNDANCE);cooldownState.cooldown("summon",100,1200);
        cooldownState.clear();cooldownState.clearPath(SrpsPaths.ABUNDANCE);
        var savedCooldown=PathAbilityCircuitState.CODEC.parse(NbtOps.INSTANCE,PathAbilityCircuitState.CODEC.encodeStart(NbtOps.INSTANCE,cooldownState).getOrThrow()).getOrThrow();
        savedCooldown.activate(SrpsPaths.ABUNDANCE);
        check(!savedCooldown.ready("summon",1299) && savedCooldown.ready("summon",1300) && savedCooldown.ready("other",100),"summon cooldown survives runtime clear and saving with an exact boundary and independent nodes");
        var erosionNumber=new PathAbilityDesign.Node("erosion_number",SrpsAbilityNodes.CURRENT_EROSION,0,0);
        check(erosionNumber.configuration().exclusivePath()==SrpsPaths.ABUNDANCE && erosionNumber.kind().definition().category()==PathGraphNode.Category.NUMBER,"erosion reader is an abundance numeric node");
        check(!erosionNumber.kind().definition().configurable() && !erosionNumber.kind().terminal(),"erosion reader is a fixed registrar");
        check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,erosionNumber).getOrThrow()).getOrThrow().equals(erosionNumber),"erosion reader survives saving");
        var numberFlow=new PathNodeFlow();numberFlow.stores=1;erosionNumber.kind().definition().advance(erosionNumber,numberFlow);
        check(numberFlow.value && numberFlow.stores==0,"fresh erosion number replaces accumulation binding");
        var condensation=new PathAbilityDesign.Node("condensation",SrpsAbilityNodes.CONDENSATION,0,0);
        check(condensation.configuration().exclusivePath()==SrpsPaths.ABUNDANCE,"condensation is abundance exclusive");
        check(condensation.kind().definition().category()==PathGraphNode.Category.ACTION,"condensation belongs to the existing action category");
        check(condensation.affinity(SrpsPaths.TRAILBLAZE)==PathNodeAffinities.Status.INCOMPATIBLE,"condensation rejects other paths");
        for(int tier=1;tier<=5;tier++) {
            var node=condensation.withActionTier(tier);near(node.setting(),tier);near(node.cost(),4+2*(tier-1));
            near(node.kind().definition().tier(node).current(),tier);
            check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,node).getOrThrow()).getOrThrow().equals(node),"summon tiers survive save and load");
        }
        for(int tier:new int[]{0,6}) {
            boolean invalid=false;try {condensation.withActionTier(tier);}catch(IllegalArgumentException expected) {invalid=true;}
            check(invalid,"summon tier bounds are enforced");
        }
        var summonFlow=new PathNodeFlow();condensation.kind().definition().advance(condensation,summonFlow);
        check(summonFlow.target==SrpsAbilityNodes.CONDENSATION && !summonFlow.value,"summons supply entities without overwriting the number");
        check(ErosionParticles.interval(0,false)==0 && ErosionParticles.count(0,false)==0,"zero erosion has no effects");
        check(ErosionParticles.interval(.01,false)==80 && ErosionParticles.interval(349.99,false)==80 && ErosionParticles.count(.01,false)==2,"stage one plays two effects every four seconds");
        check(ErosionParticles.interval(350,false)==80 && ErosionParticles.interval(649.99,false)==80 && ErosionParticles.count(350,false)==4,"stage two plays four effects every four seconds");
        check(ErosionParticles.interval(650,false)==40 && ErosionParticles.interval(999.99,false)==40 && ErosionParticles.count(650,false)==3,"stage three plays three effects every two seconds");
        check(ErosionParticles.interval(1000,false)==20 && ErosionParticles.interval(1,true)==20 && ErosionParticles.count(1,true)==3,"terminal erosion plays three effects each second even after withdrawal");
        double[] mobPoints={0,.01,19.99,20,79.99,80,99.99,100};
        int[] intervals={0,80,80,80,80,40,40,20},counts={0,2,2,4,4,3,3,3};
        for(int i=0;i<mobPoints.length;i++) {
            int stage=MobErosion.stage(mobPoints[i]);
            check(ErosionParticles.interval(stage)==intervals[i] && ErosionParticles.count(stage)==counts[i],"mob Photon timing and counts follow mob thresholds");
        }
        var transfer=new PathAbilityDesign.Node("transfer",SrpsAbilityNodes.EROSION_TRANSFER,0,0);
        near(transfer.setting(),.1);check(transfer.configuration().exclusivePath()==SrpsPaths.ABUNDANCE,"transfer belongs only to abundance");
        check(transfer.affinity(SrpsPaths.TRAILBLAZE)==PathNodeAffinities.Status.INCOMPATIBLE,"transfer rejects other paths");
        double[] ratios={-.4,.1,.2,.4,.6,.8,1,1.2,1.4,1.6};
        for(int tier=1;tier<=10;tier++) {
            var node=transfer.withActionTier(tier);near(node.setting(),ratios[tier-1]);
            check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,node).getOrThrow()).getOrThrow().equals(node),"transfer tiers persist");
            check(node.cost()<=12,"transfer maximum tier fits a mature interface");
        }
        var missing=new PathNodeFlow();boolean rejected=false;
        try {transfer.kind().definition().advance(transfer,missing);}catch(IllegalArgumentException expected) {rejected=true;}
        check(rejected,"transfer requires an entity");
        missing.target=SrpsAbilityNodes.OTHER;transfer.kind().definition().advance(transfer,missing);
        check(missing.value && missing.position && missing.target==SrpsAbilityNodes.EROSION_TRANSFER,"transfer provides number, position and entity");
        near(MobErosion.aggression(19.99,false,false),0);near(MobErosion.aggression(20,false,false),3);
        near(MobErosion.aggression(39.99,false,false),3);near(MobErosion.aggression(39.99,true,false),0);
        near(MobErosion.aggression(40,false,false),1);near(MobErosion.aggression(40,true,false),1);near(MobErosion.aggression(40,false,true),0);
        near(MobErosion.aggression(80,false,false),2);near(MobErosion.aggression(80,true,false),2);
        check(MobErosion.speedModifier(79.99)<0 && MobErosion.speedModifier(80)>0,"80 points reverses the speed penalty");
        var redirected=new ArrayList<Double>();var otherSettlement=new ArrayList<Double>();
        var redirect=new PathParameterSettlement(List.of(SrpsPaths.EROSION),(parameter,points) -> otherSettlement.add(points));
        var sink=redirect.redirect(SrpsPaths.EROSION.id(),() -> redirected::add);
        check(redirect.redirect(SrpsPaths.EROSION.id(),() -> points -> {throw new AssertionError("duplicate redirect");})==sink,"one handler per activation parameter");
        redirect.passed(transfer);redirect.retain();redirect.release();check(redirected.isEmpty(),"redirect waits for delayed branches");
        redirect.passed(transfer);redirect.release();check(redirected.equals(List.of(2.0)) && otherSettlement.isEmpty(),"redirect settles once without also charging original handler");
        var pose=new net.luoshu.srps.neoforge.network.ErosionPossessionSync(0,0,0,179,0);
        var target=new net.luoshu.srps.neoforge.network.ErosionPossessionSync(3,0,0,-179,0);
        var first=pose.interpolate(target,1.0/3);
        near(first.x(),1);check(first.yaw()>179 && first.yaw()<181,"camera crosses the angle boundary by the shortest arc");
        var second=first.interpolate(target,.5);var third=second.interpolate(target,1);
        near(second.x(),2);near(third.x(),3);near(net.minecraft.util.Mth.wrapDegrees(third.yaw()-target.yaw()),0);
        near(third.interpolate(target,1).x(),3);
        near(SrpsPaths.EROSION.sourcePoints(20),0);near(SrpsPaths.EROSION.sourcePoints(100),0);
        var fixed=ErosionState.EMPTY.withLevel(20);near(fixed.points(),6.45);near(fixed.levelBase(),6.45);
        check(fixed.withLevel(20)==fixed,"same level never adds its base twice");
        var raised=fixed.withLevel(50);near(raised.points(),30.04);near(raised.levelBase(),30.04);
        near(ErosionState.EMPTY.withLevel(100).points(),200);
        var maxLevel=ErosionState.EMPTY.withLevel(100);
        near(maxLevel.activePoints(Long.MAX_VALUE),200);
        var resting=new ErosionState(600,20,false,0,0,1,200);
        near(resting.activePoints(19),600);near(resting.activePoints(20),200);near(resting.points(),600);
        var middleEarly=AbundanceErosion.curve(maxLevel.activePoints(0));
        check(middleEarly.attackBonus()>.7 && middleEarly.speedLoss()<.04 && middleEarly.healingLoss()<.07,"max level alone grants the middle of the early stage");
        double priorIncrement=0;
        for(int level=1;level<=100;level++) {
            double increment=AbundanceErosion.fixedBase(level)-AbundanceErosion.fixedBase(level-1);
            check(increment+.011>=priorIncrement,"exponential level increments grow despite rounding to cents");priorIncrement=increment;
        }
        var baseline=new ErosionState(150,0,false,0,0,1,50);
        var rebased=baseline.withLevel(50);near(rebased.points(),130.04);near(rebased.points()-rebased.levelBase(),100);
        check(rebased.withLevel(50)==rebased,"rebalancing the old linear base preserves node accumulation exactly once");
        near(rebased.withLevel(60).points()-rebased.withLevel(60).levelBase(),100);
        var grown=new ArrayList<Double>();
        new PathParameterSettlement(List.of(SrpsPaths.EROSION),100,(parameter,points) -> grown.add(points)).release();
        check(grown.isEmpty(),"level base is never charged as activation workload");
        var heal=new PathAbilityDesign.Node("heal",SrpsAbilityNodes.HEAL,0,0);
        for(int tier=1;tier<=10;tier++)near(AbundanceErosion.contribution(heal.withActionTier(tier)),tier<5?(tier-1)/4.0:tier-4);
        near(AbundanceErosion.contribution(new PathAbilityDesign.Node("constant",SrpsAbilityNodes.CONSTANT,0,0,19)),1);
        var totals=new ArrayList<Double>();
        var settlement=new PathParameterSettlement(List.of(SrpsPaths.EROSION),(parameter,points) -> totals.add(points));
        settlement.passed(heal.withActionTier(8));settlement.retain();settlement.retain();settlement.release();
        check(totals.isEmpty(),"synchronous completion waits for both delayed branches");
        settlement.passed(heal.withActionTier(3));settlement.release();check(totals.isEmpty(),"first delayed branch cannot settle early");
        settlement.passed(heal);settlement.release();near(totals.getFirst(),5.5);
        var state=new PathAbilityCircuitState();var canceled=new ArrayList<Double>();
        var cancellation=new PathParameterSettlement(List.of(SrpsPaths.EROSION),(parameter,points) -> canceled.add(points));
        cancellation.passed(heal);cancellation.retain();cancellation.release();
        state.defer(SrpsPaths.ABUNDANCE,0,100,() -> {},cancellation::release);state.clearPath(SrpsPaths.ABUNDANCE);state.clear();
        check(canceled.equals(List.of(1.0)),"canceling delayed work settles passed nodes exactly once");
        double previousAttack=0,previousSpeed=0,previousHealing=0;
        for(int points=0;points<=1000;points++) {
            var curve=AbundanceErosion.curve(points);
            check(curve.attackBonus()>=previousAttack && curve.speedLoss()>=previousSpeed && curve.healingLoss()>=previousHealing,"curves are monotonic");
            check(curve.attackBonus()<=.85 && curve.speedLoss()<.55 && curve.healingLoss()<.8 && curve.durationTicks()<=800,"finite gameplay bounds");
            previousAttack=curve.attackBonus();previousSpeed=curve.speedLoss();previousHealing=curve.healingLoss();
        }
        var early=AbundanceErosion.curve(50);check(early.attackBonus()>.3 && early.speedLoss()<.001 && early.healingLoss()<.002,"early lifetime erosion is mainly beneficial");
        var late=AbundanceErosion.curve(700);check(late.attackBonus()>.84 && late.speedLoss()>.4 && late.healingLoss()>.6,"sustained overload carries meaningful penalties");
        var fresh=AbundanceErosion.accumulate(ErosionState.EMPTY,13.5,1,100);
        near(fresh.points(),213.5);near(fresh.workload(),13.5);
        near(AbundanceErosion.accumulate(ErosionState.EMPTY.withMultiplier(10),13.5,1,100).points()-200,(fresh.points()-200)*10);
        near(AbundanceErosion.accumulate(ErosionState.EMPTY.withMultiplier(0),13.5,1,100).points(),200);
        near(AbundanceErosion.accumulate(fresh,0,2,100).points(),fresh.points());
        var low=new ErosionState(200,0,false,0,0,1,AbundanceErosion.fixedBase(20));
        var high=new ErosionState(200,0,false,0,0,1,200);
        near(AbundanceErosion.accumulate(low,13.5,1,20).points(),AbundanceErosion.accumulate(high,13.5,1,100).points());
        check(fresh.workloadAt(1201)<fresh.workload(),"recent workload recovers while lifetime points remain");
        var busy=new ErosionState(200,0,false,100000,0,1,200);
        near(AbundanceErosion.accumulate(busy,13.5,1,100).points(),fresh.points());
        near(AbundanceErosion.accumulate(ErosionState.EMPTY,13.5,12000,100).points(),fresh.points());
        var crossing=AbundanceErosion.accumulate(new ErosionState(349,0,false,0,0,1,200),2,1,100);
        near(crossing.points(),351);
        var paused=AbundanceErosion.accumulate(new ErosionState(500,0,false,0,0,0,200),13.5,1,100);
        near(paused.points(),500);
        for(double raw:new double[]{1,2,13.5}) {
            var accumulated=ErosionState.EMPTY;int casts=0;
            while(!accumulated.terminal()) {casts++;accumulated=AbundanceErosion.accumulate(accumulated,raw,casts*200L,100);}
            check(casts==(int)Math.ceil(800/raw),"normal use reaches terminal after its node count without a rate threshold");
            System.out.printf(java.util.Locale.ROOT,"Normal use %.2f node points per cast: terminal after %d casts%n",raw,casts);
        }
        for(long level:new long[]{20,50,100}) {
            var progress=ErosionState.EMPTY;int casts=0;
            while(!progress.terminal()) {casts++;progress=AbundanceErosion.accumulate(progress,13.5,casts*200L,level);}
            check(casts==(int)Math.ceil((1000-AbundanceErosion.fixedBase(level))/13.5),"only the exponential level base changes the required node count");
        }
        var fiveInterfaces=ErosionState.EMPTY;int ticks=0;
        while(!fiveInterfaces.terminal() && ticks<200) {
            ticks++;
            for(int root=0;root<5;root++)fiveInterfaces=AbundanceErosion.accumulate(fiveInterfaces,(ticks-1)%20==0?2:1,ticks,100);
        }
        check(fiveInterfaces.terminal() && ticks==152,"five interfaces are counted directly even during frequent triggers");
        near(AbundanceErosion.accumulate(ErosionState.EMPTY,Double.MAX_VALUE,1,100).points(),1000);
        var saved=new ErosionState(14.5,600);
        check(ErosionState.CODEC.parse(NbtOps.INSTANCE,ErosionState.CODEC.encodeStart(NbtOps.INSTANCE,saved).getOrThrow()).getOrThrow().equals(saved),"erosion round trips through NBT");
        check(saved.at(600)==saved && saved.activePoints(599)==14.5 && saved.activePoints(600)==0,"only active effects expire, lifetime points remain");
        var legacy=new net.minecraft.nbt.CompoundTag();legacy.putDouble("points",150);legacy.putLong("expires",600);legacy.putDouble("workload",36000);
        var migrated=ErosionState.CODEC.parse(NbtOps.INSTANCE,legacy).getOrThrow().withLevel(100);
        near(migrated.points(),350);near(migrated.levelBase(),200);near(migrated.workload(),0);
        check(migrated.withLevel(100)==migrated,"legacy points acquire the fixed base once, without converting old trigger pressure into node overload");
        var terminal=new ErosionState(1000,1,true,3600,1,10,200);
        check(terminal.at(Long.MAX_VALUE)==terminal && terminal.remaining(1000)==Long.MAX_VALUE,"terminal erosion never expires");
        check(ErosionState.CODEC.parse(NbtOps.INSTANCE,ErosionState.CODEC.encodeStart(NbtOps.INSTANCE,terminal).getOrThrow()).getOrThrow().equals(terminal),"terminal state survives saving");
        near(AbundanceErosion.healthAfter(10,6,20,80),6);near(AbundanceErosion.healthAfter(0,20,20,80),20);
        near(AbundanceErosion.healthAfter(10,1000,20,80),10+10*(1-AbundanceErosion.curve(80).healingLoss()));
        near(AbundanceErosion.healthAfter(10,12,20,0),12);
        for(double points:new double[]{1,10,50,100,200,350,650,900}) {
            var curve=AbundanceErosion.curve(points);
            System.out.printf(java.util.Locale.ROOT,"Erosion %.1f: attack +%.2f%%, speed -%.2f%%, healing -%.2f%%, %.2fs%n",
                points,curve.attackBonus()*100,curve.speedLoss()*100,curve.healingLoss()*100,curve.durationTicks()/20.0);
        }
    }
    private static void near(double actual,double expected) {check(Math.abs(actual-expected)<.00001,"Expected "+expected+", got "+actual);}
    private static void check(boolean value,String message) {if(!value)throw new AssertionError(message);}
}
