package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;

// 验证类型注册、参数边界和当前图编解码，不启动游戏。
public final class PathNodeRegistrationChecks {
    private record Allocation(double first,double second) {
        private static final Codec<Double> FRACTION=Codec.doubleRange(0,1).validate(value -> Double.isFinite(value)
            ?com.mojang.serialization.DataResult.success(value):com.mojang.serialization.DataResult.error(() -> "Non-finite fraction"));
        private static final Codec<Allocation> CODEC=RecordCodecBuilder.create(i -> i.group(
            FRACTION.fieldOf("first").forGetter(Allocation::first),FRACTION.fieldOf("second").forGetter(Allocation::second)
        ).apply(i,Allocation::new));
    }

    private PathNodeRegistrationChecks() {}

    public static void run() {
        waitChecks();
        graphLimitChecks();
        blockChecks();
        blockRangeChecks();
        var healthRule=new PathAbilityRule(SrpsTriggers.HEALTH_CHANGE,List.of());
        healthRule.validateAvailable(SrpsPaths.ABUNDANCE);
        healthRule.validateAvailable(SrpsPaths.ERUDITION);
        for(var path:PathType.values())if(path!=SrpsPaths.ABUNDANCE && path!=SrpsPaths.ERUDITION)rejects(() -> healthRule.validateAvailable(path));
        check(PathAbilityRule.CODEC.parse(JsonOps.INSTANCE,PathAbilityRule.CODEC.encodeStart(JsonOps.INSTANCE,healthRule).getOrThrow()).getOrThrow().equals(healthRule),"health direction roundtrip");
        var negative=new PathAbilityRule(SrpsTriggers.HEALTH_CHANGE.instantiate(PathAbilityRule.ChangeDirection.NEGATIVE),List.of());
        rejects(() -> negative.validateAvailable(SrpsPaths.ABUNDANCE));
        check(PathAbilityRule.ChangeDirection.NEGATIVE.matches(-2) && !PathAbilityRule.ChangeDirection.NEGATIVE.matches(2),"direction contract supports negative changes separately from availability");
        for(double delta:new double[]{0,-1,Double.NaN,Double.POSITIVE_INFINITY})
            check(!healthRule.source().accepts(delta),"positive lock rejects nonpositive or nonfinite changes");
        check(healthRule.source().accepts(.25),"positive lock accepts actual fractional health increase");

        for(var owner:PathType.values()) {
            var owned=new PathNodeType<>(ResourceLocation.parse("test:owned"),PathNodeType.Role.RESULT,PathType.CODEC,
                SrpsPaths.TRAILBLAZE,List.of(),List.of(),owner);
            var ownershipRegistry=new PathNodeRegistry();ownershipRegistry.register(owned);ownershipRegistry.freeze();
            for(var parameter:PathType.values()) {
                var instance=owned.instantiate(parameter);
                var encoded=ownershipRegistry.codec().encodeStart(JsonOps.INSTANCE,instance).getOrThrow();
                var decoded=ownershipRegistry.codec().parse(JsonOps.INSTANCE,encoded).getOrThrow();
                check(decoded.exclusivePath()==owner,"every parameter preserves its type's registered ownership");
                for(var candidate:PathType.values()) {
                    if(candidate==owner || candidate==SrpsPaths.ERUDITION)decoded.validateAvailable(candidate);
                    else rejects(() -> decoded.validateAvailable(candidate));
                }
            }
        }
        var input=new PathNodeType.Port("amount",PathNodeType.ValueType.NUMBER,false);
        var outputs=new ArrayList<>(List.of(new PathNodeType.Port("first",PathNodeType.ValueType.NUMBER,false),
            new PathNodeType.Port("second",PathNodeType.ValueType.NUMBER,false)));
        var allocator=new PathNodeType<>(ResourceLocation.parse("test:allocate"),PathNodeType.Role.REGISTRAR,
            Allocation.CODEC,new Allocation(.5,.5),List.of(input),outputs);
        outputs.clear();
        check(allocator.outputs().size()==2,"type must own its port list");
        check(allocator.accepts("amount",allocator,"first"),"numeric ports connect by name and type");
        check(!allocator.accepts("missing",allocator,"first"),"missing port rejected");
        var result=new PathNodeType<>(ResourceLocation.parse("test:result"),PathNodeType.Role.RESULT,Codec.BOOL,true,
            List.of(new PathNodeType.Port("enabled",PathNodeType.ValueType.BOOLEAN,false)),List.of(),SrpsPaths.TRAILBLAZE);
        check(allocator.instantiate().exclusivePath()==null,"unconfigured types are common");
        check(result.instantiate().exclusivePath()==SrpsPaths.TRAILBLAZE,"registration declares ownership without Kind");
        result.instantiate().validateAvailable(SrpsPaths.TRAILBLAZE);
        rejects(() -> result.instantiate().validateAvailable(SrpsPaths.HUNT));
        check(result.instantiate(false).exclusivePath()==SrpsPaths.TRAILBLAZE,"all branches share type ownership");
        rejects(() -> result.instantiate(false).validateAvailable(SrpsPaths.HUNT));
        check(!result.accepts("enabled",allocator,"second"),"number does not implicitly become boolean");
        rejects(() -> new PathNodeType<>(ResourceLocation.parse("test:invalid"),PathNodeType.Role.REGISTRAR,
            Allocation.CODEC,new Allocation(2,0),List.of(),List.of()));
        rejects(() -> new PathNodeType<>(ResourceLocation.parse("test:invalid"),PathNodeType.Role.REGISTRAR,
            Allocation.CODEC,new Allocation(.5,.5),List.of(input,input),List.of()));
        rejects(() -> allocator.instantiate(new Allocation(Double.NaN,.5)));
        rejects(() -> allocator.instantiate(new Allocation(Double.POSITIVE_INFINITY,.5)));
        rejects(() -> allocator.instantiate(new Allocation(-.1,.5)));
        var registry=new PathNodeRegistry();registry.register(allocator);registry.register(result);
        rejects(() -> registry.register(allocator));
        var earlyCodec=registry.codec();
        var unqualified=registry.register(new PathNodeType<>(ResourceLocation.parse("minecraft:unqualified"),PathNodeType.Role.RESULT,Codec.BOOL,true,List.of(),List.of()));
        check(earlyCodec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"unqualified\"}")).getOrThrow().equals(unqualified.instantiate()),"node codec retains ResourceLocation namespace semantics and observes later registration");
        registry.freeze();registry.freeze();rejects(() -> registry.register(result));
        var codec=registry.codec();
        var exclusive=result.instantiate();
        var restored=codec.parse(JsonOps.INSTANCE,codec.encodeStart(JsonOps.INSTANCE,exclusive).getOrThrow()).getOrThrow();
        check(restored.exclusivePath()==SrpsPaths.TRAILBLAZE,"decoded instance uses registered ownership");
        rejects(() -> restored.validateAvailable(SrpsPaths.HUNT));
        var configured=allocator.instantiate(new Allocation(.25,.75));
        check(codec.parse(JsonOps.INSTANCE,codec.encodeStart(JsonOps.INSTANCE,configured).getOrThrow()).getOrThrow().equals(configured),"custom type round trip without Kind enum");
        check(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"test:allocate\"}")).getOrThrow().equals(allocator.instantiate()),"default parameters lower entry cost");
        check(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"test:missing\"}")).error().isPresent(),"unknown type cannot fall back");
        check(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"test:allocate\",\"parameters\":{\"first\":2,\"second\":0}}")).error().isPresent(),"malformed explicit parameters cannot fall back");
        var imposter=new PathNodeType<>(allocator.id(),PathNodeType.Role.REGISTRAR,Allocation.CODEC,allocator.defaults(),allocator.inputs(),allocator.outputs());
        check(codec.encodeStart(JsonOps.INSTANCE,imposter.instantiate()).error().isPresent(),"same id does not authorize a foreign definition");
        rejects(() -> new PathAbilityDesign.Node("node",SrpsAbilityNodes.RATIO,0,0,configured));
        graphChecks();
        judgmentChecks();
        System.out.println("Node registration checks passed: typed ports, defaults, bounds, frozen registry, JSON/NBT/network and current graph validation.");
    }

    private static void waitChecks() {
        var kind=SrpsAbilityNodes.WAIT_TRIGGER;
        var definition=(net.luoshu.srps.neoforge.system.path.content.WaitTriggerNode)kind.definition();
        var node=new PathAbilityDesign.Node("wait",kind,0,0);
        check(node.setting()==1,"wait defaults to one second");
        for(int seconds=1;seconds<=5;seconds++) {
            var configured=definition.configure(node,seconds);
            var encoded=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,configured).getOrThrow();
            check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow().equals(configured),"wait duration roundtrip");
        }
        rejects(() -> definition.configure(node,0));rejects(() -> definition.configure(node,6));
        check(definition.provided(node).equals(List.of("触发")),"wait provides trigger");
        var state=new PathAbilityCircuitState();int[] calls={0};
        state.defer(SrpsPaths.TRAILBLAZE,0,100,() -> {
            check(!state.sourceReady(SrpsPaths.TRAILBLAZE,0,100),"source blocked before continuation executes");
            calls[0]++;
            state.defer(SrpsPaths.TRAILBLAZE,0,120,() -> calls[0]++);
        });
        state.resume(99);check(calls[0]==0,"wait never resumes early");
        state.resume(100);check(calls[0]==1,"wait resumes once at deadline");
        check(!state.sourceReady(SrpsPaths.TRAILBLAZE,0,119) && state.sourceReady(SrpsPaths.TRAILBLAZE,0,120),"source cooldown lasts exactly twenty ticks");
        check(state.sourceReady(SrpsPaths.TRAILBLAZE,1,100) && state.sourceReady(SrpsPaths.ABUNDANCE,0,100),"cooldown isolates source and path");
        state.resume(119);check(calls[0]==1,"chained wait preserves its own deadline");
        state.resume(120);check(calls[0]==2 && !state.sourceReady(SrpsPaths.TRAILBLAZE,0,139),"chained wait extends cooldown");
        state.defer(SrpsPaths.TRAILBLAZE,0,140,() -> calls[0]++);
        state.defer(SrpsPaths.ABUNDANCE,0,140,() -> calls[0]++);
        state.clearPath(SrpsPaths.TRAILBLAZE);state.resume(140);
        check(calls[0]==3,"path cleanup cancels only its pending work");
        for(int i=0;i<128;i++)check(state.defer(SrpsPaths.TRAILBLAZE,0,200,() -> calls[0]++),"bounded queue accepts capacity");
        check(!state.defer(SrpsPaths.TRAILBLAZE,0,200,() -> calls[0]++),"bounded queue rejects overflow");
        state.clear();state.resume(200);check(calls[0]==3,"runtime reset cancels all pending work");
    }

    private static void blockChecks() {
        var transfigure=new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0);
        var transfigureDefinition=transfigure.kind().definition();
        rejects(() -> transfigureDefinition.validateSource(transfigure,new PathNodeFlow(),SrpsTriggers.HIT));
        transfigureDefinition.validateSource(transfigure,new PathNodeFlow(),SrpsTriggers.BLOCK_INTERACT);
        var suppliedBlock=new PathNodeFlow();suppliedBlock.block=true;
        transfigureDefinition.validateSource(transfigure,suppliedBlock,SrpsTriggers.HIT);
        transfigureDefinition.advance(transfigure,suppliedBlock);
        check(suppliedBlock.target==SrpsAbilityNodes.TRANSFIGURE,"transfigure provides its entity to downstream actions");
        check(transfigureDefinition.requirements(transfigure,new PathNodeFlow(),SrpsTriggers.BLOCK_INTERACT,true,true).stream()
            .anyMatch(p -> p.label().equals("数字") && p.optional()),"duration is optional");
        check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,transfigure).getOrThrow()).getOrThrow().equals(transfigure),"transfigure NBT roundtrip");
        check(net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks.durationTicks(1)==20
            && net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks.durationTicks(.01)==1,"seconds convert to ticks without truncating positive durations");
        for(double invalid:new double[]{0,-1,Double.NaN,Double.POSITIVE_INFINITY,Double.MAX_VALUE})
            check(net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks.durationTicks(invalid)==0,"invalid durations cannot mutate blocks");
        var blockDefinition=(net.luoshu.srps.neoforge.system.path.content.EntityBlockNode)SrpsAbilityNodes.ENTITY_BLOCK.definition();
        var blockNode=new PathAbilityDesign.Node("entity_block",SrpsAbilityNodes.ENTITY_BLOCK,0,0);
        var defaultBlockFlow=new PathNodeFlow();blockDefinition.advance(blockNode,defaultBlockFlow);
        check(defaultBlockFlow.target==SrpsAbilityNodes.SELF && defaultBlockFlow.position && defaultBlockFlow.block,"entity block defaults to self and provides both values");
        check(blockDefinition.type().inputs().getFirst().optional() && blockDefinition.requirements(blockNode,new PathNodeFlow(),SrpsTriggers.HIT,true,true).get(1).optional(),"entity block input and feedback are optional");
        var blockFlow=new PathNodeFlow();blockFlow.target=SrpsAbilityNodes.SELF;blockDefinition.advance(blockNode,blockFlow);
        check(blockFlow.position && blockFlow.block,"entity block provides both values");
        for(var mode:net.luoshu.srps.neoforge.system.path.content.EntityBlockNode.Mode.values()) {
            var configured=blockDefinition.configure(blockNode,mode);
            var json=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,configured).getOrThrow();
            check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow().equals(configured),"entity block side roundtrip");
            var snapshot=new PathAbilityPresets.Snapshot(new PathAbilityDesign.Graph(List.of(configured),List.of()),java.util.Collections.nCopies(5,PathAbilityRule.DEFAULT));
            check(PathAbilityPresets.unshare(SrpsPaths.TRAILBLAZE,PathAbilityPresets.share(SrpsPaths.TRAILBLAZE,snapshot)).equals(snapshot),"entity block side share roundtrip");
        }
        var exact=new PathPositionParameter(new net.minecraft.world.phys.Vec3(-1.25,64.75,3.5),java.util.Optional.empty());
        rejects(() -> new PathPositionParameter(new net.minecraft.world.phys.Vec3(Double.NaN,0,0),java.util.Optional.empty()));
        var exactFrame=PathAbilityExecution.Frame.empty().withPosition(exact).withValue(2.0).withFilters(1);
        check(exactFrame.position()==exact,"precise position survives other field updates");
        var positionDefinition=(net.luoshu.srps.neoforge.system.path.content.EntityPositionNode)SrpsAbilityNodes.ENTITY_POSITION.definition();
        var filterDefinition=(net.luoshu.srps.neoforge.system.path.content.EntityTypeFilterNode)SrpsAbilityNodes.ENTITY_TYPE_FILTER.definition();
        for(var configured:List.of(positionDefinition.configure(new PathAbilityDesign.Node("position",SrpsAbilityNodes.ENTITY_POSITION,0,0),true),
            filterDefinition.configure(new PathAbilityDesign.Node("filter",SrpsAbilityNodes.ENTITY_TYPE_FILTER,0,0),2))) {
            check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,configured).getOrThrow()).getOrThrow().equals(configured),"new node options survive NBT");
            var snapshot=new PathAbilityPresets.Snapshot(new PathAbilityDesign.Graph(List.of(configured),List.of()),java.util.Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.BLOCK_BREAK,List.of())));
            check(PathAbilityPresets.unshare(SrpsPaths.TRAILBLAZE,PathAbilityPresets.share(SrpsPaths.TRAILBLAZE,snapshot)).equals(snapshot),"new nodes and block triggers survive sharing");
        }
        rejects(() -> filterDefinition.configure(new PathAbilityDesign.Node("filter",SrpsAbilityNodes.ENTITY_TYPE_FILTER,0,0),3));
        var pos=new net.minecraft.core.BlockPos.MutableBlockPos(-3,64,9);
        var block=new PathBlockParameter(pos);
        pos.set(1,2,3);
        check(block.pos().equals(new net.minecraft.core.BlockPos(-3,64,9)) && block.owner().isEmpty(),"block position is a snapshot with optional ownership");
        var frame=PathAbilityExecution.Frame.empty().withValue(2.0);
        var branch=frame.withBlock(block);
        check(branch.position().pos().equals(net.minecraft.world.phys.Vec3.atCenterOf(block.pos())),"block provides center position");
        check(frame.block()==null && branch.block()==block && branch.value().equals(frame.value()),"assigning a block isolates branches and preserves other parameters");
        var constant=new PathAbilityDesign.Node("block_constant",SrpsAbilityNodes.CONSTANT,0,0);
        var ratio=new PathAbilityDesign.Node("block_ratio",SrpsAbilityNodes.RATIO,0,0);
        var output=ratio.execute(null,constant.execute(null,branch));
        check(output.block()==block && output.value()!=null,"block survives multiple existing nodes");
        check(branch.withBlock(null).block()==null && branch.block()==block,"clearing a block does not change sibling frames");
        var targets=new ArrayList<net.minecraft.world.entity.Entity>();
        var updated=branch.withTargets(targets).withDirection(new net.minecraft.world.phys.Vec3(0,1,0)).withCharge("stored").withFilters(7).withValue(5.0);
        check(updated.block()==block && updated.value()==5.0 && updated.direction().y==1 && updated.charge().equals("stored") && updated.filters()==7,
            "field updates preserve block and previous updates");
        check(branch.value()==2.0 && branch.direction().equals(net.minecraft.world.phys.Vec3.ZERO) && branch.charge()==null && branch.filters()==0,
            "field updates never mutate the source branch");
        targets.add(null);
        check(updated.targets().isEmpty(),"frame snapshots caller-owned target lists");
        try {updated.targets().add(null);throw new AssertionError("mutable frame targets");}
        catch(UnsupportedOperationException expected) {}
        check(updated.withValue(null).value()==null && updated.withCharge(null).charge()==null,"nullable parameters can be explicitly cleared");
        var flow=new PathNodeFlow();flow.block=true;
        var copied=flow.copy();copied.block=false;
        check(flow.block && !copied.block,"block availability is copied independently for each branch");
        var type=new PathNodeType<>(ResourceLocation.parse("test:block"),PathNodeType.Role.REGISTRAR,Codec.BOOL,true,
            List.of(new PathNodeType.Port("position",PathNodeType.ValueType.BLOCK,false)),
            List.of(new PathNodeType.Port("block",PathNodeType.ValueType.BLOCK,false),new PathNodeType.Port("direction",PathNodeType.ValueType.VECTOR,false)));
        check(type.accepts("position",type,"block") && !type.accepts("position",type,"direction"),"block ports do not accept direction vectors");
    }

    private static void blockRangeChecks() {
        var definition=(net.luoshu.srps.neoforge.system.path.content.BlockRangeNode)SrpsAbilityNodes.BLOCK_RANGE.definition();
        var node=new PathAbilityDesign.Node("block_range",SrpsAbilityNodes.BLOCK_RANGE,0,0);
        check(node.setting()==3 && node.cost()==3,"block range defaults to three blocks and three cost");
        for(double radius:new double[]{.01,1,3,7.5,8}) {
            var configured=definition.configure(node,radius);
            var encoded=PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,configured).getOrThrow();
            check(PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow().equals(configured),"block range radius survives NBT");
            var snapshot=new PathAbilityPresets.Snapshot(new PathAbilityDesign.Graph(List.of(configured),List.of()),java.util.Collections.nCopies(5,PathAbilityRule.DEFAULT));
            check(PathAbilityPresets.unshare(SrpsPaths.TRAILBLAZE,PathAbilityPresets.share(SrpsPaths.TRAILBLAZE,snapshot)).equals(snapshot),"block range radius survives sharing");
        }
        for(double invalid:new double[]{0,-1,8.01,Double.NaN,Double.POSITIVE_INFINITY}) {
            rejects(() -> definition.configure(node,invalid));
            var json=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,node).getOrThrow().getAsJsonObject();json.addProperty("radius",invalid);
            check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,json).error().isPresent(),"invalid saved block radius rejected");
        }
        check(definition.configure(node,.01).cost()==1.5 && definition.configure(node,8.0).cost()==8,"block range uses bounded parameter cost");
        var flow=new PathNodeFlow();
        rejects(() -> definition.validateSource(node,flow,SrpsTriggers.HIT));
        definition.validateSource(node,flow,SrpsTriggers.BLOCK_INTERACT);
        check(definition.requirements(node,flow,SrpsTriggers.BLOCK_INTERACT,true,true).get(1).available(),"block event supplies required position");
        check(!definition.requirements(node,flow,SrpsTriggers.HIT,true,true).get(1).available(),"missing position is visible");
        flow.position=true;definition.validateSource(node,flow,SrpsTriggers.HIT);definition.advance(node,flow);
        check(flow.block && flow.position && !definition.overwrites(node,"位置") && definition.overwrites(node,"方块") && definition.consumes(node,"位置"),"block range reads and preserves center while replacing blocks");
        SrpsAbilityNodes.TRANSFIGURE.definition().validateSource(new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0),flow,SrpsTriggers.HIT);
        var center=new net.minecraft.core.BlockPos(-3,64,9);
        var input=PathAbilityExecution.Frame.empty().withBlock(new PathBlockParameter(center)).withValue(2.0).withFilters(7).withCharge("stored");
        var frames=new ArrayList<PathAbilityExecution.Frame>();
        net.luoshu.srps.neoforge.system.path.content.BlockRangeNode.select(input,8,pos -> true).forEach(frames::add);
        var positions=frames.stream().map(frame -> frame.block().pos()).collect(java.util.stream.Collectors.toSet());
        check(frames.size()==2109 && positions.size()==2109,"maximum radius outputs the entire sphere without duplicate mutable positions");
        check(positions.contains(center.offset(8,0,0)) && !positions.contains(center.offset(8,1,0)),"sphere includes boundary and excludes outside corners");
        var direction=new PathAbilityDesign.Node("toward_center",SrpsAbilityNodes.DIRECTION,0,0).withPreset(6);
        for(var frame:frames) {
            check(frame.position()==input.position(),"every output retains the same range center and owner");
            var origin=net.minecraft.world.phys.Vec3.atCenterOf(frame.block().pos());
            check(direction.execute(null,frame).motionDirection().resolve(origin).equals(input.position().pos().subtract(origin)),"downstream direction points from each block toward the range center");
            check(frame.value()==2 && frame.filters()==7 && frame.charge().equals("stored") && frame.block().owner().isEmpty(),"output preserves upstream context");
        }
        check(input.block().pos().equals(center),"selection does not mutate the source frame");
        var filtered=new ArrayList<PathAbilityExecution.Frame>();
        net.luoshu.srps.neoforge.system.path.content.BlockRangeNode.select(input,1,pos -> !pos.equals(center)).forEach(filtered::add);
        check(filtered.size()==6,"unavailable blocks are skipped without dropping neighbors");
        check(!net.luoshu.srps.neoforge.system.path.content.BlockRangeNode.select(PathAbilityExecution.Frame.empty(),8,pos -> true).iterator().hasNext(),"missing position produces no blocks");
        var precise=input.withPosition(new PathPositionParameter(new net.minecraft.world.phys.Vec3(-2,64.5,9.5),java.util.Optional.empty()));
        var fractional=new ArrayList<PathAbilityExecution.Frame>();
        net.luoshu.srps.neoforge.system.path.content.BlockRangeNode.select(precise,.5,pos -> true).forEach(fractional::add);
        check(fractional.size()==2,"selection respects precise input position and fractional radius");
        check(fractional.stream().allMatch(frame -> frame.position()==precise.position()),"fractional input center survives every iteration without snapping to blocks");
        var buffer=Unpooled.buffer();
        try {
            var codec=ByteBufCodecs.fromCodec(PathAbilityDesign.Node.CODEC);var configured=definition.configure(node,7.5);
            codec.encode(buffer,configured);check(codec.decode(buffer).equals(configured) && !buffer.isReadable(),"block range network roundtrip");
        } finally {buffer.release();}
    }

    private static void judgmentChecks() {
        for(var kind:PathAbilityRule.Condition.availableTypes())for(int preset=0;preset<kind.presets().size();preset++) {
            var condition=new PathAbilityRule.Condition(kind,preset);var node=condition.node();
            check(kind.definition().type().role()==PathNodeType.Role.MODIFIER,"judgments use the shared registered modifier type");
            check(condition.matches(true)==(preset==0) && condition.matches(false)==(preset!=0),"positive and negative state judgments");
            check(PathAbilityRule.Condition.CODEC.parse(JsonOps.INSTANCE,PathAbilityRule.Condition.CODEC.encodeStart(JsonOps.INSTANCE,condition).getOrThrow()).getOrThrow().equals(condition),"judgment parameters round trip");
            check(node.cost(SrpsPaths.TRAILBLAZE)==1,"graph judgments have one fee at either parameter");
            var graph=new PathAbilityDesign.Graph(List.of(node,new PathAbilityDesign.Node("heal",SrpsAbilityNodes.HEAL,0,0)),
                List.of(new PathAbilityDesign.Edge("root.0",node.id()),new PathAbilityDesign.Edge(node.id(),"heal")));
            check(graph.compile(1).size()==1 && PathAbilityCircuits.descendantsCost(graph,SrpsPaths.TRAILBLAZE,"root.0")==node.cost(SrpsPaths.TRAILBLAZE)+graph.nodes().getLast().cost(SrpsPaths.TRAILBLAZE),"judgments pass flow and enter graph budget");
            var rule=new PathAbilityRule(SrpsTriggers.MOVE,List.of(condition));
            var snapshot=new PathAbilityPresets.Snapshot(graph,java.util.Collections.nCopies(5,rule));
            check(PathAbilityPresets.unshare(SrpsPaths.TRAILBLAZE,PathAbilityPresets.share(SrpsPaths.TRAILBLAZE,snapshot)).equals(snapshot),"shared node and condition parameters survive sharing");
        }
        for(String json:List.of("{\"kind\":\"low_health\",\"preset\":0}","{\"kind\":\"heal\",\"preset\":0}","{\"kind\":\"sprinting\",\"preset\":2}","{\"kind\":\"jumping\",\"preset\":-1}"))
            check(PathAbilityRule.Condition.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseString(json)).error().isPresent(),"invalid or retired judgment rejected");
        rejects(() -> new PathAbilityRule.Condition(SrpsAbilityNodes.HEAL));
        rejects(() -> new PathAbilityRule.Condition(SrpsAbilityNodes.JUMPING,2));
    }

    private static void graphChecks() {
        var codec=SrpsAbilityNodes.REGISTRY.codec();
        check(SrpsAbilityNodes.REGISTRY.types().size()==PathAbilityDesign.Kind.availableTypes().size(),"only enabled kinds registered");
        for(var kind:PathAbilityDesign.Kind.values()) {
            if(!(kind.definition() instanceof net.luoshu.srps.neoforge.system.path.content.BuiltinGraphNode)) {
                var node=new PathAbilityDesign.Node("roundtrip",kind,53,-19);
                check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,node).getOrThrow()).getOrThrow().equals(node),"registered node uses independent parameters");
                continue;
            }
            var presets=new ArrayList<Integer>();presets.add(0);
            for(int i=1;i<kind.presets().size();i++)presets.add(i);
            if(kind==SrpsAbilityNodes.CONSTANT)for(int i=1;i<PathAbilityDesign.Node.MAX_CONSTANT;i++)presets.add(i);
            if(kind.terminal())for(int i=1;i<(kind==SrpsAbilityNodes.MOTION?2:1)*PathAbilityDesign.Node.MAX_ACTION_TIER;i++)presets.add(i);
            if(!kind.presets().isEmpty() && !kind.discrete())presets.addAll(List.of(1000,1100,kind.maximumPreset()));
            for(int preset:presets) {
                var node=new PathAbilityDesign.Node("roundtrip",kind,53,-19,preset);
                var adapted=node.configuration();
                var restored=new PathAbilityDesign.Node(node.id(),kind,node.x(),node.y(),codec.parse(NbtOps.INSTANCE,codec.encodeStart(NbtOps.INSTANCE,adapted).getOrThrow()).getOrThrow());
                check(restored.kind()==node.kind() && restored.preset()==node.preset() && restored.id().equals(node.id()) && restored.x()==node.x() && restored.y()==node.y(),"active settings and placement: "+kind);
                check(restored.setting()==node.setting() && restored.cost()==node.cost(),"settings and cost preserved");
                var json=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,node).getOrThrow().getAsJsonObject();
                check(json.get("kind").getAsString().equals(kind.getSerializedName()) && json.keySet().equals(kind==SrpsAbilityNodes.RANGE?java.util.Set.of("id","kind","x","y","preset","range"):java.util.Set.of("id","kind","x","y","preset")),"save retains kind id");
                check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow().equals(node),"JSON round trip");
            }
            check(kind.terminal()==List.of(SrpsAbilityNodes.HEAL,SrpsAbilityNodes.HARM,SrpsAbilityNodes.MOTION,SrpsAbilityNodes.SUPPORT).contains(kind),"result classification preserves route emission");
        }
        check(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"srps:heal\",\"parameters\":{\"preset\":10}}")).error().isPresent(),"kind-specific preset validation");
        check(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"srps:constant\",\"parameters\":{\"preset\":20}}")).error().isPresent(),"constant above twenty is rejected");
        check(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"srps:read\",\"parameters\":{\"preset\":3}}")).error().isPresent(),"constant is no longer a read option");
        check(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"type\":\"srps:affix\"}")).error().isPresent(),"removed type rejected");
        check(PathAbilityDesign.Kind.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseString("\"base_value\"")).error().isPresent(),"removed kind rejected");
        var customRange=new PathAbilityDesign.Node("range_custom",SrpsAbilityNodes.RANGE,0,0,0).withRange(new PathAbilityDesign.RangeSettings(7.5,true,false));
        var customJson=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,customRange).getOrThrow();
        check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,customJson).getOrThrow().equals(customRange),"range settings roundtrip");
        var oversizedRange=customJson.deepCopy().getAsJsonObject();oversizedRange.getAsJsonObject("range").addProperty("radius",32.5);
        var limitedRange=PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,oversizedRange).getOrThrow();
        check(limitedRange.range().equals(new PathAbilityDesign.RangeSettings(8,true,false)),"saved oversized radius is capped while preserving options");
        var customType=customRange.configuration();
        check(new PathAbilityDesign.Node("range_custom",SrpsAbilityNodes.RANGE,0,0,codec.parse(JsonOps.INSTANCE,codec.encodeStart(JsonOps.INSTANCE,customType).getOrThrow()).getOrThrow()).equals(customRange),"range registration roundtrip");
        var customSnapshot=new PathAbilityPresets.Snapshot(new PathAbilityDesign.Graph(List.of(customRange),List.of()),java.util.Collections.nCopies(5,PathAbilityRule.DEFAULT));
        check(PathAbilityPresets.unshare(SrpsPaths.TRAILBLAZE,PathAbilityPresets.share(SrpsPaths.TRAILBLAZE,customSnapshot)).equals(customSnapshot),"range share roundtrip");
        var buffer=Unpooled.buffer();
        try {
            var stream=ByteBufCodecs.fromCodec(codec);var node=PathAbilityDesign.Node.module("n",SrpsAbilityNodes.RATIO,0,0).withPreset(1250).configuration();
            stream.encode(buffer,node);check(stream.decode(buffer).equals(node) && !buffer.isReadable(),"registered network round trip");
        } finally {buffer.release();}
        var kinds=List.of(SrpsAbilityNodes.EVENT_VALUE,SrpsAbilityNodes.RATIO,SrpsAbilityNodes.SELF,SrpsAbilityNodes.HEAL,SrpsAbilityNodes.SELF,SrpsAbilityNodes.HEAL);
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<kinds.size();i++) {
            nodes.add(PathAbilityDesign.Node.module("n"+i,kinds.get(i),0,0));
            edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"n"+(i-1),"n"+i));
        }
        var graph=new PathAbilityDesign.Graph(nodes,edges);
        check(graph.compile(1).size()==2,"result can continue to downstream result");
        var snapshot=new PathAbilityPresets.Snapshot(graph,java.util.Collections.nCopies(5,PathAbilityRule.DEFAULT));
        check(PathAbilityPresets.unshare(SrpsPaths.TRAILBLAZE,PathAbilityPresets.share(SrpsPaths.TRAILBLAZE,snapshot)).equals(snapshot),"current share round trip");
        try {
            var example=PathAbilityPresets.unshare(SrpsPaths.TRAILBLAZE,java.nio.file.Files.readString(java.nio.file.Path.of("docs/for-human/presets/trailblaze-comfort.txt")).trim());
            check(!example.graph().compile(5).isEmpty() && example.graph().nodes().stream().anyMatch(n -> n.kind()==SrpsAbilityNodes.CONSTANT),"bundled movement example uses the standalone constant");
        }catch(java.io.IOException error) {throw new AssertionError(error);}
        rejects(() -> new PathAbilityDesign.Graph(List.of(nodes.getFirst()),List.of(new PathAbilityDesign.Edge("n0","n0"))).compile(1));
    }

    private static void graphLimitChecks() {
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<73;i++) {
            nodes.add(new PathAbilityDesign.Node("limit."+i,SrpsAbilityNodes.CONSTANT,0,0));
            edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"limit."+(i-1),"limit."+i));
        }
        var empty=PathAbilityDesign.Graph.EMPTY;
        var doubled=new PathAbilityDesign.Graph(nodes.subList(0,48),edges.subList(0,48));
        int nodeLimit=net.luoshu.srps.neoforge.config.PathAbilityConfig.nodeLimit();
        int edgeLimit=net.luoshu.srps.neoforge.config.PathAbilityConfig.edgeLimit();
        check(nodeLimit==48 && edgeLimit==64,"default graph limits double to 48 nodes and 64 edges");
        doubled.validateSize(empty,nodeLimit,edgeLimit);
        rejects(() -> new PathAbilityDesign.Graph(nodes.subList(0,49),List.of()).validateSize(empty,nodeLimit,edgeLimit));
        var expanded=new PathAbilityDesign.Graph(nodes.subList(0,72),edges.subList(0,64));
        expanded.validateSize(empty,72,64);
        rejects(() -> new PathAbilityDesign.Graph(nodes.subList(0,72),edges.subList(0,65)).validateSize(empty,72,64));
        var encoded=PathAbilityDesign.Graph.CODEC.encodeStart(NbtOps.INSTANCE,expanded).getOrThrow();
        var decoded=PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow();
        check(decoded.equals(expanded),"larger saved graph loads independently of current configured limit");
        decoded.validateSize(expanded,24,32);
        doubled.validateSize(expanded,24,32);
        rejects(() -> new PathAbilityDesign.Graph(nodes,edges).validateSize(expanded,24,32));
        var codec=ByteBufCodecs.fromCodec(PathAbilityDesign.Graph.CODEC);var buffer=Unpooled.buffer();
        try {codec.encode(buffer,expanded);check(codec.decode(buffer).equals(expanded),"expanded graph network round trip");}
        finally {buffer.release();}
    }
    private static void check(boolean passed,String message) {if(!passed)throw new AssertionError(message);}
    private static void rejects(Runnable action) {
        try {action.run();}catch(IllegalArgumentException | IllegalStateException expected) {return;}
        throw new AssertionError("Expected registration failure");
    }
}
