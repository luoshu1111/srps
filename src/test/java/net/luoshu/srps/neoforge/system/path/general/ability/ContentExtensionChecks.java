package net.luoshu.srps.neoforge.system.path.general.ability;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import io.netty.buffer.Unpooled;
import java.util.*;
import net.luoshu.srps.neoforge.client.ui.PathThemes;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.system.path.general.*;
import net.luoshu.srps.neoforge.system.path.general.data.*;
import net.luoshu.srps.neoforge.system.path.general.progression.*;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// 用正式注册接口验证新内容贯通图模型、参数、校验、分发和持久化。
public final class ContentExtensionChecks {
    private static final PathDefinition.Parameter FLAG=new PathDefinition.Parameter(ResourceLocation.parse("extension:flag"),"测试标记");
    private record Amount(int value) {
        static final MapCodec<Amount> FIELDS=Codec.intRange(1,9).fieldOf("amount").xmap(Amount::new,Amount::value);
    }
    private static class ExampleNode extends PathGraphNode<Amount> {
        ExampleNode(String id,PathType owner,PathNodeType.Role role) {
            super(new PathNodeType<>(ResourceLocation.parse(id),role,Amount.FIELDS.codec(),new Amount(2),
                List.of(new PathNodeType.Port("in",PathNodeType.ValueType.FLOW,false)),
                List.of(new PathNodeType.Port("next",PathNodeType.ValueType.FLOW,false)),owner),
                Amount.FIELDS,"测试节点","类型参数贯通",role==PathNodeType.Role.RESULT?Category.ACTION:Category.JUDGMENT);
        }
        @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.value=true;}
        @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("数字");}
        @Override public boolean stacks(PathAbilityDesign.Node node,String parameter) {return parameter.equals("数字");}
        @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
            return input.withValue((input.value()==null?0:input.value())+parameters(node).value());
        }
        @Override public boolean judgment() {return type().role()==PathNodeType.Role.MODIFIER;}
        @Override public boolean matches(Player player,PathAbilityDesign.Node node) {return parameters(node).value()>3;}
        @Override public boolean matches(Player player,PathAbilityDesign.Node node,List<PathDefinition.Parameter> parameters) {
            return parameters.stream().anyMatch(parameter -> parameter.id().equals(FLAG.id())) && matches(player,node);
        }
        @Override public double cost(PathAbilityDesign.Node node) {return parameters(node).value();}
        @Override public String parameterText(PathAbilityDesign.Node node) {return "参数 "+parameters(node).value();}
        @Override public List<Control> controls(PathAbilityDesign.Node node) {
            return List.of(new NumberControl("example-amount",1,9,1,n -> parameters(n).value(),
                (n,value) -> configure(n,new Amount(Math.round(value))),new float[]{1,9},new String[]{"1","9"}));
        }
    }
    public static void run() {
        var icon=ResourceLocation.parse("extension:textures/path_logo/example.png");
        var parameters=new ArrayList<>(List.of(FLAG,new PathDefinition.Parameter(ResourceLocation.parse("extension:unused"),"未使用标记")));
        var path=PathType.register("extension:example",new PathDefinition("测试命途",icon,true,true,List.of(90,0,0,0,0),true,
            List.of("测试解锁"),List.of("测试点数"),List.of(new PathDefinition.Milestone(20,"测试接口","测试")),bus -> {},
            Optional.of(new PathDefinition.Palette(0x123456,0x789ABC,0xDEF012)),PathNodeAffinities.Status.GOOD,parameters));
        parameters.clear();
        check(path.definition().parameters().size()==2,"path parameter declarations are defensive snapshots");
        rejects(() -> PathType.register("extension:bad",new PathDefinition("重复参数",icon,true,true,List.of(90,0,0,0,0),true,
            List.of(),List.of(),List.of(),bus -> {},Optional.empty(),PathNodeAffinities.Status.GOOD,
            List.of(FLAG,new PathDefinition.Parameter(FLAG.id(),"另一个名称")))));
        rejects(() -> PathType.byId("extension:bad"));
        check(path.resourceId().equals(ResourceLocation.parse("extension:example")),"menu resources retain namespace");
        check(path.elementId().equals("extension-3a-example") && !path.elementId().equals(ContentRegistry.elementId("extension-3a-example")),"UI identities escape namespace without collision");
        check(PathType.enabledValues().contains(path) && PathAbilitySources.supported(path),"registered path is available");
        check(path.definition().icon().equals(icon) && PathThemes.forPath(path).first()==0x123456,"independent icon and palette");
        check(PathThemes.forPath(SrpsPaths.ABUNDANCE).equals(new PathDefinition.Palette(0x7B7B01,0xCBC004,0xFFEEA9)),"abundance uses its configured palette");
        check(SrpsPaths.HUNT.definition().palette().isEmpty(),"missing colors stay reserved");
        check(PathGrowth.total(path,100).health()==180,"growth derives from newly registered path");
        var state=PathUnlocks.apply(PathState.EMPTY.withProgress(path,new PathProgress(625,20)));
        check(state.selection().unlocked().contains(path),"generic unlock discovers new path");
        var trigger=PathAbilityRule.Trigger.register(new PathAbilityRule.Trigger<>("extension:change","测试变动",path,
            List.of(new PathAbilityRule.Trigger.Parameter("event_value","数值",PathNodeType.ValueType.NUMBER)),"测试触发器",List.of(),
            Codec.intRange(-1,1),-1,p -> p!=0,(p,value) -> Double.isFinite(value) && p*value>0));
        var baseRule=new PathAbilityRule(trigger.instantiate(-1),List.of());baseRule.validateAvailable(path);
        check(baseRule.source().accepts(-2) && !baseRule.source().accepts(2),"typed trigger dispatch predicate");
        rejects(() -> baseRule.validateAvailable(SrpsPaths.TRAILBLAZE));
        rejects(() -> new PathAbilityRule(trigger.instantiate(0),List.of()).validateAvailable(path));
        var definition=new ExampleNode("extension:amount",path,PathNodeType.Role.RESULT);
        var kind=PathAbilityDesign.Kind.register(definition);
        var conditionKind=PathAbilityDesign.Kind.register(new ExampleNode("extension:gate",path,PathNodeType.Role.MODIFIER));
        var node=definition.configure(new PathAbilityDesign.Node("example",kind,40,50),new Amount(7));
        var conditionDefinition=(ExampleNode)conditionKind.definition();
        var condition=new PathAbilityRule.Condition(conditionDefinition.configure(new PathAbilityDesign.Node("gate",conditionKind,0,0),new Amount(6)));
        var rule=baseRule.withCondition(condition);rule.validateAvailable(path);
        baseRule.validateAvailable(SrpsPaths.ERUDITION);node.configuration().validateAvailable(SrpsPaths.ERUDITION);
        rejects(() -> rule.validateAvailable(SrpsPaths.ERUDITION));
        check(node.affinity(SrpsPaths.ERUDITION)==PathNodeAffinities.Status.CONFLICT && condition.node().affinity(SrpsPaths.ERUDITION)==PathNodeAffinities.Status.CONFLICT,
            "erudition accepts future exclusive nodes and triggers without overriding conflict with category affinity");
        check(rule.matches(null) && PathAbilityRule.Condition.availableTypes().contains(conditionKind),"typed judgments use the shared catalog");
        check(rule.matches(null,path) && !rule.matches(null,SrpsPaths.ABUNDANCE),"interface judgments receive only the legal source path parameters");
        var graph=new PathAbilityDesign.Graph(List.of(node),List.of(new PathAbilityDesign.Edge("root.0",node.id())));
        var sourceParameters=net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.triggerParameters(graph,"root.0",baseRule,true,path);
        check(sourceParameters.get(sourceParameters.size()-2).available() && sourceParameters.getLast().available(),"extension nodes require every registered path parameter without opting in");
        var conditionParameters=net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.triggerParameters(PathAbilityDesign.Graph.EMPTY,"root.0",rule,true,path);
        check(conditionParameters.get(conditionParameters.size()-2).available() && conditionParameters.getLast().available(),"interface conditions require every registered path parameter");
        check(net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.triggerParameters(graph,"root.0",baseRule,false,path).stream()
            .noneMatch(net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.Parameter::available),"uninstalled extension source remains gray");
        check(SrpsTriggers.HIT.pathParameters(path).equals(path.definition().parameters()) && trigger.pathParameters(SrpsPaths.ABUNDANCE).isEmpty(),"generic sources inherit current path and exclusive sources cannot cross paths");
        check(graph.compile(1).getFirst().output().equals(node) && PathAbilityCircuits.descendantsCost(graph,path,"root.0")==7,"registered output compiles and contributes its cost");
        check(definition.consumes(node,new PathNodeFlow(),"数字"),"extension stacking declaration consumes upstream without changing consumers");
        check(net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.evaluate(graph,"root.0",trigger,node,true).provided().getFirst().stacked(),
            "extension stacking declaration reaches shared tooltip feedback without a node-specific branch");
        check(PathAbilityCircuits.descendantsCost(graph,"root.0")==7,"generic graph cost needs no selected path");
        node.configuration().validateAvailable(path);rejects(() -> node.configuration().validateAvailable(SrpsPaths.ABUNDANCE));
        var control=(PathGraphNode.NumberControl)definition.controls(node).getFirst();
        var edited=control.update().apply(node,5f);
        check(definition.parameters(edited).value()==5 && definition.parameterText(edited).equals("参数 5"),"parameter UI consumes definition callbacks");
        check(node.relocated("copy",10,20).configuration().equals(node.configuration()),"layout and copy retain typed parameters");
        var block=new PathBlockParameter(new net.minecraft.core.BlockPos(4,65,-2));
        var input=PathAbilityExecution.Frame.empty().withValue(3.0).withBlock(block).withDirection(new Vec3(1,0,0)).withCharge("stored").withFilters(3);
        var output=node.execute(null,input);
        check(output.value()==10 && output.targets().isEmpty(),"shared runtime dispatch executes new node");
        check(output.block()==block && output.direction().equals(input.direction()) && output.charge().equals("stored") && output.filters()==3,
            "extension updates its own value without knowing other frame parameters");
        check(input.value()==3.0,"extension leaves sibling input unchanged");
        roundtrip(PathAbilityDesign.Graph.CODEC,graph);roundtrip(PathAbilityRule.CODEC,rule);roundtrip(PathState.CODEC,state);
        check(PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseString("{\"id\":\"bad\",\"kind\":\"extension:amount\",\"x\":0,\"y\":0,\"amount\":99}")).error().isPresent(),"invalid custom parameters fail decoding");
        rejects(() -> definition.configure(node,new Amount(99)));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,rule);
        var snapshot=new PathAbilityPresets.Snapshot(graph,rules);
        check(PathAbilityPresets.unshare(path,PathAbilityPresets.share(path,snapshot)).equals(snapshot),"sharing preserves custom content");
        var buffer=Unpooled.buffer();
        try {
            var sources=PathAbilitySourceConfig.EMPTY.with(path,rules);
            PathAbilitySourceConfig.STREAM_CODEC.encode(buffer,sources);
            check(PathAbilitySourceConfig.STREAM_CODEC.decode(buffer).equals(sources),"custom trigger and condition sync");
            PathState.STREAM_CODEC.encode(buffer,state);check(PathState.STREAM_CODEC.decode(buffer).equals(state),"custom path sync");
            PathAbilityDesign.STREAM_CODEC.encode(buffer,new PathAbilityDesign(Map.of(path,graph)));
            check(PathAbilityDesign.STREAM_CODEC.decode(buffer).paths().get(path).equals(graph) && !buffer.isReadable(),"custom graph sync");
        } finally {buffer.release();}
        int count=PathAbilityDesign.Kind.values().length;
        rejects(() -> PathAbilityDesign.Kind.register("extension:alias",definition));
        check(PathAbilityDesign.Kind.values().length==count,"duplicate type failure is atomic");
        rejects(() -> PathType.register("extension:example",path.definition()));
        rejects(() -> PathType.register("srps:trailblaze",path.definition()));
        rejects(() -> PathAbilityRule.Trigger.register(trigger));
        rejects(() -> PathType.byId("extension:missing"));
        PathType.REGISTRY.freeze();PathAbilityRule.Trigger.REGISTRY.freeze();PathAbilityDesign.Kind.REGISTRY.freeze();PathAbilityDesign.Kind.TYPES.freeze();
        rejects(() -> PathType.register("extension:late",path.definition()));
        rejects(() -> PathAbilityDesign.Kind.register(new ExampleNode("extension:late",path,PathNodeType.Role.RESULT)));
        check(new PathAbilityRule(SrpsTriggers.HEALTH_CHANGE,List.of()).source().accepts(1),"existing source survives registry freeze");
        System.out.println("Extension checks passed: new path, typed trigger, judgment and node without consumer edits; compile, controls, dispatch, save, network and sharing.");
    }
    private static <T> void roundtrip(Codec<T> codec,T value) {
        check(codec.parse(NbtOps.INSTANCE,codec.encodeStart(NbtOps.INSTANCE,value).getOrThrow()).getOrThrow().equals(value),"NBT roundtrip");
    }
    private static void rejects(Runnable action) {
        try {action.run();} catch(IllegalArgumentException | IllegalStateException expected) {return;}
        throw new AssertionError("Invalid registration or parameters accepted");
    }
    private static void check(boolean value,String message) {if(!value)throw new AssertionError(message);}
}
