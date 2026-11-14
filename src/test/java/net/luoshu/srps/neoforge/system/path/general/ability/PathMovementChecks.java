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
    private static void erudition() {
        var path=net.luoshu.srps.neoforge.registry.SrpsPaths.ERUDITION;
        check(PathAbilitySources.supported(path) && path.definition().growthWeights().equals(List.of(18,18,18,18,18)),"erudition opens with balanced growth");
        for(var kind:PathAbilityDesign.Kind.availableTypes())for(var candidate:kind.definition().paletteVariants(node(kind))) {
            candidate.configuration().validateAvailable(path);
            var expected=candidate.configuration().exclusivePath()!=null && candidate.configuration().exclusivePath()!=path?PathNodeAffinities.Status.CONFLICT:switch(kind.definition().category()) {
                case NUMBER,OPERATOR,JUDGMENT -> PathNodeAffinities.Status.GOOD;
                default -> PathNodeAffinities.Status.POOR;
            };
            check(candidate.affinity(path)==expected,"erudition category and exclusive priority: "+kind);
            double extra=candidate.parameterExtraCost(),adjusted=candidate.cost()-extra;
            double expectedCost=Math.round((adjusted+Math.max(candidate.defaultCost(),adjusted)*expected.extraPercent()/100+extra)*100)/100.0;
            check(candidate.cost(path)==expectedCost,"erudition uses shared affinity cost");
        }
        for(var trigger:PathAbilityRule.Trigger.availableTypes()) {
            var rule=new PathAbilityRule(trigger,List.of());rule.validateAvailable(path);
            check(trigger.pathParameters(path).isEmpty(),"borrowed trigger does not inherit erosion");
        }
        check(!net.luoshu.srps.neoforge.registry.SrpsTriggers.NONE.available(path),"empty source remains unavailable");
        rejects(() -> new PathAbilityRule(net.luoshu.srps.neoforge.registry.SrpsTriggers.HEALTH_CHANGE.instantiate(PathAbilityRule.ChangeDirection.NEGATIVE),List.of()).validateAvailable(path));
        var state=net.luoshu.srps.neoforge.system.path.general.progression.PathUnlocks.apply(
            net.luoshu.srps.neoforge.system.path.general.data.PathState.EMPTY.withProgress(path,new net.luoshu.srps.neoforge.system.path.general.data.PathProgress(625,20)));
        check(!PathAbilitySources.eligible(state,path),"secondary erudition cannot trigger");
        var active=state.withSelection(state.selection().select(path));
        check(PathAbilitySources.eligible(active,path),"primary erudition can trigger");
        check(!PathAbilitySources.eligible(active.withProgress(path,new net.luoshu.srps.neoforge.system.path.general.data.PathProgress(625,19)),path),"primary still needs level twenty");
        var codec=net.luoshu.srps.neoforge.system.path.general.data.PathState.CODEC;
        check(codec.parse(net.minecraft.nbt.NbtOps.INSTANCE,codec.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,active).getOrThrow()).getOrThrow().equals(active),"erudition state roundtrip");
        var target=node(SELF);var heal=node(HEAL);
        var graph=new PathAbilityDesign.Graph(List.of(target,heal),List.of(new PathAbilityDesign.Edge("root.0",target.id()),new PathAbilityDesign.Edge(target.id(),heal.id())));
        var feedback=net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.evaluate(graph,target.id(),SrpsTriggers.HEALTH_CHANGE,heal,true,path);
        check(feedback.required().stream().anyMatch(p -> p.label().equals("侵蚀") && !p.available() && !p.optional()),"borrowed heal requires erosion");
        var generator=node(EX_NIHILO);
        var generatedFlow=new PathNodeFlow();generatedFlow.advance(generator);
        check(!generatedFlow.value && generatedFlow.parameters.equals(List.of(net.luoshu.srps.neoforge.registry.SrpsPaths.EROSION)),"ex nihilo provides only erosion");
        rejects(() -> PathAbilityDesign.Graph.validateRoute(List.of(generator,node(RATIO),node(STORE))));
        generatedFlow.value=true;generatedFlow.stores=2;generatedFlow.advance(generator);
        check(generatedFlow.value && generatedFlow.stores==2,"ex nihilo preserves upstream number and accumulation binding");
        PathAbilityDesign.Graph.validateRoute(List.of(node(CONSTANT),generator,node(RATIO),node(STORE)));
        var reader=node(CURRENT_EROSION);
        rejects(() -> reader.kind().definition().validateParameters(reader,List.of()));
        reader.kind().definition().validateParameters(reader,generatedFlow.parameters);
        PathAbilityDesign.Graph.validateRoute(List.of(generator,reader,node(RATIO),node(STORE)));
        check(generator.kind().definition().type().outputs().stream().noneMatch(port -> port.type()==PathNodeType.ValueType.NUMBER),"ex nihilo has no numerical output port");
        graph=new PathAbilityDesign.Graph(List.of(generator,target,heal),List.of(new PathAbilityDesign.Edge("root.0",generator.id()),new PathAbilityDesign.Edge(generator.id(),target.id()),new PathAbilityDesign.Edge(target.id(),heal.id())));
        feedback=net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.evaluate(graph,target.id(),SrpsTriggers.HEALTH_CHANGE,heal,true,path);
        check(feedback.required().stream().allMatch(p -> p.available() || p.optional()),"generated erosion satisfies foreign heal");
        var generated=net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.evaluate(graph,"root.0",SrpsTriggers.HEALTH_CHANGE,generator,true,path);
        check(generated.provided().stream().anyMatch(p -> p.label().equals("侵蚀") && p.available()),"erosion output is used by downstream nodes");
        check(generated.provided().stream().noneMatch(p -> p.label().equals("数字")),"ex nihilo tooltip has no number output");
        check(generator.configuration().exclusivePath()==path && generator.affinity(path)==PathNodeAffinities.Status.GOOD,"own processing node remains good");
        var empty=PathAbilityExecution.Frame.empty();var supplied=empty.provideParameters(List.of(net.luoshu.srps.neoforge.registry.SrpsPaths.EROSION));
        check(generator.kind().definition().execute(null,generator,empty)==empty,"ex nihilo does not create a runtime number");
        var charged=supplied.withValue(7.125).withCharge("stored");
        check(generator.kind().definition().execute(null,generator,charged)==charged,"ex nihilo preserves the full runtime input");
        check(empty.pathParameters().isEmpty() && supplied.withValue(3.0).withTargets(List.of()).withFilters(1).withCharge("x").withDirection(Vec3.ZERO).withPosition(null).withBlock(null).pathParameters().equals(supplied.pathParameters()),"parameters survive frame transformations without leaking to siblings");
        var totals=new ArrayList<Double>();var settlement=new PathParameterSettlement(List.of(),(parameter,amount) -> totals.add(amount));
        settlement.passed(target,List.of());settlement.passed(generator,List.of());settlement.passed(target,supplied.pathParameters());
        settlement.passed(heal,supplied.provideParameters(supplied.pathParameters()).pathParameters());settlement.passed(target,List.of());settlement.release();
        check(totals.equals(List.of(2.0)),"only nodes after generation count, with no sibling leak or duplicate parameter");
    }
    public static void run() {
        erudition();
        positionDirections();
        parameterReplacement();
        portDisconnection();
        var phase=node(IGNORE_COLLISION);
        check(phase.kind().definition().category()==PathGraphNode.Category.ACTION,"ignore collision is an action");
        check(phase.configuration().exclusivePath()==net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE,"ignore collision belongs to trailblaze");
        PathAbilityDesign.Graph.validateRoute(List.of(phase));
        check(phase.initialTarget()==SELF && phase.kind().definition().type().inputs().getFirst().optional(),"ignore collision accepts an optional entity and defaults to self");
        PathAbilityDesign.Graph.validateRoute(List.of(node(SELF),phase,node(SUPPORT)));
        check(PathAbilityDesign.Node.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,
            PathAbilityDesign.Node.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,phase).getOrThrow()).getOrThrow().equals(phase),"ignore collision roundtrip");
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
        PathAbilityDesign.Graph.validateRoute(List.of(node(CONSTANT),node(READ)));
        rejects(() -> node(RANGE).withPreset(1201));
        var motion=node(MOTION);
        check(motion.setting()==1 && motion.withPreset(1).setting()==1,"existing movement modes retain default strength");
        for(int mode=0;mode<2;mode++)for(int tier=1;tier<=PathAbilityDesign.Node.MAX_ACTION_TIER;tier++) {
            var configured=motion.withMotion(mode,tier);
            check(configured.configuration().exclusivePath()==net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE,"all motion modes and tiers share trailblaze ownership");
            check(configured.motionMode()==mode && configured.actionTier()==tier,"mode and tier are independent");
            for(var candidatePath:net.luoshu.srps.neoforge.system.path.general.PathType.values()) {
                var heal=node(HEAL).withActionTier(tier);
                check(heal.configuration().exclusivePath()==net.luoshu.srps.neoforge.registry.SrpsPaths.ABUNDANCE,"healing belongs to abundance at every tier");
                if(candidatePath==net.luoshu.srps.neoforge.registry.SrpsPaths.ABUNDANCE || candidatePath==net.luoshu.srps.neoforge.registry.SrpsPaths.ERUDITION)heal.configuration().validateAvailable(candidatePath);
                else rejects(() -> heal.configuration().validateAvailable(candidatePath));
                if(candidatePath==net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE || candidatePath==net.luoshu.srps.neoforge.registry.SrpsPaths.ERUDITION) {
                    configured.configuration().validateAvailable(candidatePath);
                    node(SUPPORT).withActionTier(tier).configuration().validateAvailable(candidatePath);
                } else {
                    rejects(() -> configured.configuration().validateAvailable(candidatePath));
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
        check(PathNodeAffinities.Status.POOR.extraPercent()==30,"poor affinity adds thirty percent");
        check(PathNodeAffinities.Status.CONFLICT.extraPercent()==80,"conflict affinity adds eighty percent");
        try(var affinity=PathNodeAffinities.register(path,"tier-check",PathNodeAffinities.Status.CONFLICT,n -> n.kind()==MOTION)) {
            check(Math.abs(motion.withMotion(1,9).cost(path)-11.83)<1e-8,"tier fee is not multiplied by affinity penalty");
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
        var shared=new PathAbilityCircuitState();
        var abundance=net.luoshu.srps.neoforge.registry.SrpsPaths.ABUNDANCE;
        var trailblaze=net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE;
        shared.activate(abundance);shared.accumulate("same",2,10);shared.cooldown("same",10);
        check(!shared.count("same",2),"first abundance count waits");
        shared.activate(trailblaze);
        check(shared.charge("same",10)==0 && shared.ready("same",10) && !shared.count("same",2),"paths isolate identical node IDs");
        shared.accumulate("same",5,10);
        shared.activate(abundance);
        check(shared.charge("same",10)==2 && !shared.ready("same",10) && shared.count("same",2),"other path events preserve runtime state");
        shared.clearPath(trailblaze);
        check(shared.charge("same",10)==2,"editing another path preserves charge");
        var encoded=PathAbilityCircuitState.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,shared).getOrThrow();
        var restored=PathAbilityCircuitState.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,encoded).getOrThrow();
        restored.activate(abundance);check(!restored.ready("same",10),"path cooldown survives reload");
        restored.activate(trailblaze);check(restored.ready("same",10),"reloaded cooldown stays isolated");
        shared.activate(trailblaze);
        check(shared.charge("same",10)==0 && !shared.count("same",2),"editing clears only changed path");
        var segment=new PathAbilityMovement.Segment(new AABB(0,0,0,1,2,1),new Vec3(4,0,0));
        check(PathAbilityMovement.intersects(segment,new AABB(2,0,0,3,2,1)),"fast movement detects crossed entity");
        check(!PathAbilityMovement.intersects(segment,new AABB(2,0,2,3,2,3)),"nearby entity is not a collision");
        var diagonal=new PathAbilityMovement.Segment(new AABB(0,0,0,1,1,1),new Vec3(4,0,4));
        check(!PathAbilityMovement.intersects(diagonal,new AABB(0,0,3,1,1,4)),"swept AABB alone is insufficient");
        check(!PathAbilityMovement.finite(new Vec3(Double.NaN,0,0)),"reject non-finite movement");
        var impulse=new PathMovementSync.Impulse(.01,0,-.02);
        var downward=new PathMovementSync.Impulse(0,-2,0,true);
        check(downward.apply(new Vec3(0,-.424,0)).equals(new Vec3(0,-2,0)),"set downward velocity uses absolute client target");
        check(downward.apply(new Vec3(0,4,0)).equals(new Vec3(0,-2,0)),"set downward velocity cancels upward flight");
        check(impulse.then(downward).equals(downward),"later assignment replaces earlier impulse");
        check(downward.then(new PathMovementSync.Impulse(0,.5,0)).apply(new Vec3(0,4,0)).equals(new Vec3(0,-1.5,0)),"impulse after assignment adds to assigned velocity");
        var current=new Vec3(-.2,-.0784,.1);
        check(impulse.apply(current).distanceTo(new Vec3(-.19,-.0784,.08))<1e-10,"relative impulse preserves gravity and newer controls");
        check(Math.abs(new PathMovementSync.Impulse(.1,0,0).apply(new Vec3(1.99,0,0)).length()-2.09)<1e-10,"client does not cap impulses");
        check(new PathMovementSync.Impulse(.1,0,0).apply(new Vec3(3,0,0)).equals(new Vec3(3.1,0,0)),"do not erase faster vanilla flight or knockback");
        var buffer=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),net.minecraft.core.RegistryAccess.EMPTY);
        try {
            PathMovementSync.Impulse.CODEC.encode(buffer,impulse);
            check(PathMovementSync.Impulse.CODEC.decode(buffer).equals(impulse),"relative impulse network roundtrip");
            PathMovementSync.Impulse.CODEC.encode(buffer,downward);
            check(PathMovementSync.Impulse.CODEC.decode(buffer).equals(downward),"absolute velocity network roundtrip");
        } finally {buffer.release();}
        rejects(() -> new PathMovementSync.Impulse(Double.NaN,0,0));
        check(new PathMovementSync.Impulse(20,20,0).apply(Vec3.ZERO).equals(new Vec3(20,20,0)),"large impulse is not truncated");
        check(node(READ).affinity(net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE)==PathNodeAffinities.Status.GOOD,"speed has movement affinity");
        check(node(READ).withPreset(1).affinity(net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE)==PathNodeAffinities.Status.POOR,"health is not movement affinity");
        for(var kind:List.of(DIRECTION,SNEAKING,SPRINTING,JUMPING,FILTER))
            check(node(kind).affinity(abundance)==PathNodeAffinities.Status.POOR,"abundance movement affinity is poor");
        check(node(READ).affinity(abundance)==PathNodeAffinities.Status.POOR,"abundance speed reading is poor");
        check(node(READ).withPreset(1).affinity(abundance)==PathNodeAffinities.Status.GOOD,"health reading retains good affinity");
        for(var kind:List.of(RATIO,COUNT,STORE,CONSTANT)) {
            var math=node(kind);
            check(math.affinity(abundance)==PathNodeAffinities.Status.POOR,"abundance mathematics affinity is poor");
            check(Math.abs(math.cost(abundance)-Math.round(math.cost()*1.3*100)/100.0)<1e-8,"default mathematics fee adds thirty percent");
        }
        check(node(EVENT_VALUE).affinity(abundance)==PathNodeAffinities.Status.GOOD,"event input retains good affinity");
        check(node(MOTION).withPreset(1).affinity(abundance)==PathNodeAffinities.Status.INCOMPATIBLE,"motion setting mode retains exclusive ownership");
        for(var kind:List.of(MOTION,SUPPORT))
            check(node(kind).affinity(abundance)==PathNodeAffinities.Status.INCOMPATIBLE,"exclusive movement overrides poor affinity");
        check(node(HEAL).affinity(trailblaze)==PathNodeAffinities.Status.INCOMPATIBLE,"foreign exclusive node cannot show good affinity");
        check(node(HEAL).affinity(abundance)==PathNodeAffinities.Status.GOOD,"owner retains good affinity");
        check(PathNodeAffinities.Status.INCOMPATIBLE.color()==0xFF6464,"incompatible affinity is red");
        System.out.println("Movement checks passed: compositions, parameter bounds, swept contacts and independent cooldowns.");
    }
    private static void positionDirections() {
        var destination=node(DIRECTION).withPreset(6);
        var horizontal=node(DIRECTION).withPreset(2);
        var reverse=node(DIRECTION).withPreset(5);
        var definition=DIRECTION.definition();
        var flow=new PathNodeFlow();
        rejects(() -> definition.validateSource(destination,flow,SrpsTriggers.HIT));
        definition.validateSource(destination,flow,SrpsTriggers.BLOCK_INTERACT);
        definition.advance(destination,flow);
        definition.validateSource(reverse,flow,SrpsTriggers.HIT);
        definition.validateSource(horizontal,flow,SrpsTriggers.HIT);
        check(flow.copy().positionalDirection,"branches retain positional direction validation");
        definition.advance(horizontal,flow);definition.advance(reverse,flow);
        check(flow.positionalDirection,"horizontal and reverse preserve positional direction");
        definition.advance(node(DIRECTION).withPreset(1),flow);
        check(!flow.positionalDirection,"explicit look direction replaces positional direction");
        definition.validateSource(reverse,flow,SrpsTriggers.HIT);
        definition.advance(reverse,flow);
        check(flow.direction && !flow.positionalDirection,"reversing fixed direction does not make it positional");
        rejects(() -> definition.validateSource(reverse,new PathNodeFlow(),SrpsTriggers.HIT));
        definition.validateSource(reverse,new PathNodeFlow(),SrpsTriggers.MOVE);
        rejects(() -> definition.validateSource(horizontal,flow,SrpsTriggers.HIT));
        var center=new Vec3(10,6,10);
        var input=PathAbilityExecution.Frame.empty().withPosition(new PathPositionParameter(center,Optional.empty()));
        check(destination.execute(null,PathAbilityExecution.Frame.empty())==null,"missing position does not invent a direction");
        var toward=destination.execute(null,input);
        var radialReverse=reverse.execute(null,toward);
        check(radialReverse.motionDirection().resolve(new Vec3(8,4,10)).distanceTo(new Vec3(-2,-2,0))<1e-10,"reverse stacks directly on target position direction");
        check(radialReverse.position().equals(input.position()),"reverse preserves the upstream position parameter");
        var fixed=input.withDirection(new Vec3(0,1,0)).withValue(3.0);
        var fixedReverse=reverse.execute(null,fixed);
        check(fixedReverse.direction().distanceTo(new Vec3(0,-1,0))<1e-10 && fixedReverse.value()==3.0,"reverse stacks on fixed direction and preserves other parameters");
        check(reverse.execute(null,fixedReverse).direction().equals(fixed.direction()) && fixed.direction().y==1,"two fixed reversals cancel without mutating sibling frames");
        check(!input.hasDirection() && !node(CONSTANT).execute(null,input).hasDirection(),"ordinary nodes preserve missing direction for movement fallback");
        check(reverse.execute(null,input.withDirection(Vec3.ZERO)).hasDirection(),"explicit zero direction remains provided rather than using movement fallback");
        check(toward.motionDirection().resolve(new Vec3(8,4,10)).equals(new Vec3(2,2,0)),"west target moves east and up");
        check(toward.motionDirection().resolve(new Vec3(12,4,10)).equals(new Vec3(-2,2,0)),"east target moves west and up");
        check(toward.motionDirection().resolve(center).lengthSqr()==0,"coincident target has no direction");
        var away=reverse.execute(null,horizontal.execute(null,toward));
        check(away.motionDirection().resolve(new Vec3(8,4,10)).distanceTo(new Vec3(-2,0,0))<1e-10,"horizontal repulsion points away from center");
        check(away.motionDirection().resolve(new Vec3(10,4,10)).lengthSqr()==0,"horizontal coincident target has no direction");
        check(reverse.execute(null,away).motionDirection().resolve(new Vec3(8,4,10)).equals(new Vec3(2,0,0)),"two reversals cancel");
        check(toward.motionDirection().resolve(new Vec3(8,4,10)).equals(new Vec3(2,2,0)),"sibling transformations do not mutate the original");
        check(node(CONSTANT).execute(null,away).motionDirection().equals(away.motionDirection()),"ordinary nodes preserve positional directions");
        check(away.withPosition(new PathPositionParameter(Vec3.ZERO,Optional.empty())).motionDirection().equals(away.motionDirection()),"later position writes do not retarget an existing direction");
        check(!away.withDirection(new Vec3(0,1,0)).motionDirection().positional(),"fixed directions clear positional transforms");
        rejects(() -> PathDirectionParameter.toward(new Vec3(Double.NaN,0,0)));
        for(int preset=0;preset<=6;preset++) {
            var configured=node(DIRECTION).withPreset(preset);
            var json=com.google.gson.JsonParser.parseString("{\"kind\":\"direction\",\"id\":\"direction\",\"x\":0,\"y\":0,\"preset\":"+preset+"}");
            check(PathAbilityDesign.Node.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,json).getOrThrow().equals(configured),"legacy direction fields retain preset identity");
            var encoded=PathAbilityDesign.Node.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,configured).getOrThrow();
            check(encoded.equals(json),"direction writes the existing fields without migration");
            check(configured.cost()==1,"direction modes preserve base cost");
            check(definition.stacks(configured,"方向")== (preset==5) && !definition.stacks(configured,"位置"),"only reverse registers direction stacking");
        }
        rejects(() -> destination.withPreset(7));
        var nodes=List.of(node(ENTITY_POSITION),node(RANGE),destination,horizontal.relocated("horizontal",0,0),reverse.relocated("reverse",0,0),node(MOTION));
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
        var graph=new PathAbilityDesign.Graph(nodes,edges);
        check(graph.compile(1).size()==1,"position and transformed direction compose with range motion");
        var snapshot=new PathAbilityPresets.Snapshot(graph,Collections.nCopies(5,PathAbilityRule.DEFAULT));
        var path=net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE;
        check(PathAbilityPresets.unshare(path,PathAbilityPresets.share(path,snapshot)).equals(snapshot),"position direction survives SRPS2 share");
    }
    private static void parameterReplacement() {
        for(var provider:List.of(CONSTANT,READ,EVENT_VALUE)) {
            var flow=new PathNodeFlow();
            for(var step:List.of(node(CONSTANT),node(RATIO),node(STORE),node(SELF),node(provider)))step.kind().definition().advance(step,flow);
            check(flow.value && flow.stores==0 && flow.target==SELF,"new numbers reset accumulation tracking and preserve targets");
            RATIO.definition().advance(node(RATIO),flow);STORE.definition().advance(node(STORE),flow);
        }
        for(var provider:List.of(SELF,OTHER,RANGE)) {
            var flow=new PathNodeFlow();
            for(var step:List.of(node(CONSTANT),node(SELF),node(provider)))step.kind().definition().advance(step,flow);
            check(flow.target==provider && flow.value,"new target selectors replace targets and preserve numbers");
        }
        rejects(() -> PathAbilityDesign.Graph.validateRoute(List.of(node(OTHER),node(SELF),node(HARM))));
        PathAbilityDesign.Graph.validateRoute(List.of(node(SELF),node(OTHER),node(HARM)));
        rejects(() -> EVENT_VALUE.definition().validateSource(node(EVENT_VALUE),new PathNodeFlow(),SrpsTriggers.MOVE));
        rejects(() -> OTHER.definition().validateSource(node(OTHER),new PathNodeFlow(),SrpsTriggers.BLOCK_PLACE));
        var nodes=List.of(node(CONSTANT).withPreset(19),node(TRANSFIGURE),node(IGNORE_COLLISION),node(DIRECTION).withPreset(1),
            node(CONSTANT).withPreset(2).relocated("replacement",0,0),node(RATIO),node(MOTION));
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        var flow=new PathNodeFlow();
        for(int i=0;i<nodes.size();i++) {
            var step=nodes.get(i);step.kind().definition().validateSource(step,flow,SrpsTriggers.BLOCK_PLACE);step.kind().definition().advance(step,flow);
            edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),step.id()));
        }
        var graph=new PathAbilityDesign.Graph(nodes,edges);
        check(graph.compile(1).size()==3,"transfigure and phasing can use an earlier constant while motion uses a later one");
        var snapshot=new PathAbilityPresets.Snapshot(graph,Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.BLOCK_PLACE,List.of())));
        var path=net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE;
        check(PathAbilityPresets.unshare(path,PathAbilityPresets.share(path,snapshot)).equals(snapshot),"replacement graph survives sharing");
        var block=new PathBlockParameter(new net.minecraft.core.BlockPos(3,4,5));
        var input=PathAbilityExecution.Frame.empty().withBlock(block).withDirection(new Vec3(0,1,0)).withFilters(2).withCharge("old_charge");
        var earlier=node(CONSTANT).withPreset(19).execute(null,input).withCharge("old_charge");
        var later=node(CONSTANT).withPreset(2).execute(null,earlier);
        check(earlier.value()==20 && earlier.charge().equals("old_charge"),"replacement does not mutate upstream or sibling frames");
        check(later.value()==3 && later.charge()==null,"new number replaces value without consuming an unrelated old accumulator");
        check(later.block().equals(block) && later.position().equals(input.position()) && later.motionDirection().equals(input.motionDirection()) && later.filters()==2,
            "number replacement preserves other parameters");
        var scaled=node(RATIO).withPreset(1250).execute(null,later);
        check(Math.abs(scaled.value()-1.5)<1e-8,"ratio uses the replacement number");
        var rescaled=node(RATIO).withPreset(0).execute(null,scaled);
        check(Math.abs(rescaled.value()-.3)<1e-8 && scaled.value()==1.5,"later ratios use the latest result without changing earlier frames");
        PathAbilityDesign.Graph.validateRoute(List.of(node(CONSTANT),node(RATIO),node(RATIO),node(STORE),node(RATIO),node(HEAL)));
        PathAbilityDesign.Graph.validateRoute(List.of(node(CONSTANT),node(HEAL),node(RATIO),node(HEAL)));
        PathAbilityDesign.Graph.validateRoute(List.of(node(CONSTANT),node(STORE),node(HEAL)));
        rejects(() -> PathAbilityDesign.Graph.validateRoute(List.of(node(RATIO))));
        rejects(() -> PathAbilityDesign.Graph.validateRoute(List.of(node(STORE))));
        rejects(() -> PathAbilityDesign.Graph.validateRoute(List.of(node(CONSTANT),node(STORE),node(RATIO),node(STORE))));
        var down=node(DIRECTION).withPreset(4).execute(null,scaled);
        check(down.direction().equals(new Vec3(0,-1,0)) && down.value().equals(scaled.value()),"direction replacement preserves the number");
    }
    private static void portDisconnection() {
        var nodes=List.of(node(CONSTANT),node(COUNT),node(SELF),node(HEAL));
        var edges=List.of(new PathAbilityDesign.Edge("root.0",nodes.get(0).id()),
            new PathAbilityDesign.Edge(nodes.get(0).id(),nodes.get(1).id()),new PathAbilityDesign.Edge(nodes.get(0).id(),nodes.get(2).id()),
            new PathAbilityDesign.Edge(nodes.get(1).id(),nodes.get(3).id()));
        var graph=new PathAbilityDesign.Graph(nodes,edges);
        var input=graph.withoutConnections(nodes.get(1).id(),false);
        var single=graph.withoutConnection(edges.get(1));
        check(single.equals(input),"confirming one highlighted edge preserves the other output branch");
        rejects(() -> single.withoutConnection(edges.get(1)));
        rejects(() -> graph.withoutConnection(new PathAbilityDesign.Edge("root.1",nodes.get(1).id())));
        check(input.nodes().equals(nodes) && input.edges().equals(List.of(edges.get(0),edges.get(2),edges.get(3))),
            "disconnecting an input preserves nodes, sibling wires and downstream wires");
        var output=graph.withoutConnections(nodes.get(0).id(),true);
        check(output.nodes().equals(nodes) && output.edges().equals(List.of(edges.get(0),edges.get(3))),
            "disconnecting an output removes both branches at that port only");
        var root=graph.withoutConnections("root.0",true);
        check(root.nodes().equals(nodes) && root.edges().equals(edges.subList(1,4)),"disconnecting a root port preserves the detached subgraph");
        check(graph.withoutConnections(nodes.get(3).id(),true).equals(graph),"an empty output does not change the graph");
        check(graph.edges().equals(edges),"disconnecting ports preserves the original history snapshot");
        for(var detached:List.of(input,output,root))detached.compile(1);
    }
    private static PathAbilityDesign.Node node(PathAbilityDesign.Kind kind) {return PathAbilityDesign.Node.module(kind.getSerializedName(),kind,0,0);}
    private static void check(boolean success,String message) {if(!success)throw new AssertionError(message);}
    private static void rejects(Runnable action) {
        try {action.run();}catch(IllegalArgumentException expected) {return;}
        throw new AssertionError("Expected invalid movement graph or parameter");
    }
}
