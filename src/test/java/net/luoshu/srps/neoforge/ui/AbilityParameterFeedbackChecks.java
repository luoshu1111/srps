package net.luoshu.srps.neoforge.ui;

import net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback;

import java.util.ArrayList;
import net.luoshu.srps.neoforge.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.path.general.ability.PathAbilityDesign.Kind;
import net.luoshu.srps.neoforge.path.general.ability.PathAbilityRule.Trigger;

// 验证悬浮参数的来源、合法性和三色状态。
public final class AbilityParameterFeedbackChecks {
    public static void run() {
        check(new AbilityParameterFeedback.Parameter("数字",true,true).status().equals("valid"),"present optional input is green");
        check(new AbilityParameterFeedback.Parameter("数字",false,false).status().equals("missing"),"missing required input is red");
        check(new AbilityParameterFeedback.Parameter("数字",false,true).status().equals("optional"),"missing optional input is gray");
        var empty=PathAbilityDesign.Graph.EMPTY;
        for(var kind:java.util.List.of(Kind.SNEAKING,Kind.SPRINTING,Kind.JUMPING)) {
            var judgment=feedback(chain(kind,Kind.HEAL),0,Trigger.MOVE);
            check(judgment.required().getFirst().available() && judgment.provided().getFirst().available(),"judgments consume and provide flow");
            check(judgment.provided().getFirst().label().equals("触发"),"judgments do not invent numeric output");
            check(feedback(chain(Kind.CONSTANT,kind,Kind.HEAL),0,Trigger.HIT).provided().getFirst().available(),"judgments preserve upstream numbers");
        }
        for(var trigger:java.util.List.of(Trigger.HIT,Trigger.HURT,Trigger.MOVE)) {
            var constant=feedback(chain(Kind.CONSTANT,Kind.HEAL),0,trigger);
            check(constant.required().getFirst().label().equals("触发") && constant.required().getFirst().available(),"Constant only requires a trigger");
            check(constant.provided().getFirst().available(),"Constant provides a number for every trigger");
        }
        var value=new PathAbilityDesign.Node("value",Kind.EVENT_VALUE,0,0);
        check(!AbilityParameterFeedback.evaluate(empty,null,Trigger.HIT,value,true).required().getFirst().available(),"disconnected input is missing");
        check(!AbilityParameterFeedback.evaluate(empty,"root.0",Trigger.MOVE,value,true).required().getFirst().available(),"movement cannot supply damage");
        check(AbilityParameterFeedback.evaluate(empty,"root.0",Trigger.HIT,value,true).required().getFirst().available(),"damage trigger supplies event value");
        check(AbilityParameterFeedback.evaluate(empty,"root.0",Trigger.HIT,value,true).provided().getFirst().status().equals("optional"),"uninstalled output is gray even with legal input");
        var graph=chain(Kind.EVENT_VALUE,Kind.RATIO,Kind.SELF);
        var heal=new PathAbilityDesign.Node("result",Kind.HEAL,0,0);
        var ready=AbilityParameterFeedback.evaluate(graph,"n2",Trigger.HIT,heal,true);
        check(ready.required().stream().allMatch(AbilityParameterFeedback.Parameter::available),"valid upstream inputs are green");
        check(ready.provided().stream().allMatch(p -> p.status().equals("optional") && !p.optional()),"unused output is gray without an optional label");
        check(!AbilityParameterFeedback.evaluate(graph,"n2",Trigger.HIT,heal,false).required().getLast().available(),"empty energy is red");
        var harm=new PathAbilityDesign.Node("result",Kind.HARM,0,0);
        check(!AbilityParameterFeedback.evaluate(graph,"n2",Trigger.HIT,harm,true).required().get(1).available(),"self is not a legal harm target");
        var raw=AbilityParameterFeedback.evaluate(chain(Kind.EVENT_VALUE,Kind.SELF),"n1",Trigger.HIT,heal,true);
        check(raw.required().getFirst().available(),"raw number overrides the action default");
        var defaults=AbilityParameterFeedback.evaluate(empty,"root.0",Trigger.HIT,heal,true);
        check(defaults.required().getFirst().optional() && defaults.required().get(1).optional(),"number and target can use initial parameters");
        check(defaults.required().stream().allMatch(p -> p.available() || p.optional()),"missing optional parameters do not block an action");
        var afterAction=AbilityParameterFeedback.evaluate(chain(Kind.EVENT_VALUE,Kind.RATIO,Kind.SELF,Kind.HEAL),"n3",Trigger.HIT,heal,true);
        check(afterAction.required().getFirst().available() && !afterAction.required().get(1).available(),"actions retain number and consume targets");
        var motion=new PathAbilityDesign.Node("result",Kind.MOTION,0,0);
        check(!AbilityParameterFeedback.evaluate(graph,"n2",Trigger.HIT,motion,true).required().get(1).available(),"motion needs explicit direction");
        var direction=new PathAbilityDesign.Node("direction",Kind.DIRECTION,0,0);
        check(!AbilityParameterFeedback.evaluate(empty,"root.0",Trigger.HIT,direction,true).required().getFirst().available(),"movement direction needs movement trigger");
        check(AbilityParameterFeedback.evaluate(empty,"root.0",Trigger.HIT,direction.withPreset(1),true).required().getFirst().available(),"look direction accepts damage trigger");
        var invalid=AbilityParameterFeedback.evaluate(chain(Kind.EVENT_VALUE,Kind.RATIO),"n1",Trigger.MOVE,heal,true);
        check(!invalid.required().getFirst().available(),"invalid upstream source cannot supply a number");
        var flowOnly=feedback(chain(Kind.HEAL,Kind.COUNT),0,Trigger.MOVE);
        check(flowOnly.provided().getFirst().available() && flowOnly.provided().get(1).status().equals("optional"),"flow use does not mark the action number as used");
        check(feedback(chain(Kind.READ,Kind.COUNT,Kind.HEAL),0,Trigger.MOVE).provided().getFirst().available(),"number use passes through a non-consuming node");
        check(feedback(chain(Kind.HEAL,Kind.COUNT,Kind.HEAL),0,Trigger.MOVE).provided().stream().allMatch(AbilityParameterFeedback.Parameter::available),"later action uses both flow and actual number");
        check(feedback(chain(Kind.SELF,Kind.HEAL),0,Trigger.MOVE).provided().getFirst().available(),"healing consumes explicit target");
        check(!feedback(chain(Kind.SELF,Kind.HARM),0,Trigger.MOVE).provided().getFirst().available(),"invalid downstream target stays gray");
        check(!feedback(chain(Kind.READ,Kind.HARM),0,Trigger.MOVE).provided().getFirst().available(),"missing default opponent cannot consume output");
        var overwritten=chain(Kind.DIRECTION,Kind.DIRECTION,Kind.SELF,Kind.MOTION);
        check(!feedback(overwritten,0,Trigger.MOVE).provided().getFirst().available(),"overwritten direction is not used");
        check(feedback(overwritten,1,Trigger.MOVE).provided().getFirst().available(),"replacement direction is used by motion");
        check(!feedback(chain(Kind.READ),0,Trigger.MOVE).provided().getFirst().available(),"installed output without downstream use is gray");
        var branching=chain(Kind.READ,Kind.COUNT,Kind.HEAL);
        branching=new PathAbilityDesign.Graph(branching.nodes(),java.util.List.of(new PathAbilityDesign.Edge("root.0","n0"),new PathAbilityDesign.Edge("n0","n1"),new PathAbilityDesign.Edge("n0","n2")));
        check(feedback(branching,0,Trigger.MOVE).provided().getFirst().available(),"any consuming branch makes the provided number green");
        check(!feedback(chain(Kind.READ,Kind.HEAL),0,Trigger.HIT).provided().getFirst().available(),"invalid provider cannot show used output");
        check(!AbilityParameterFeedback.providedParameters(false,"触发").getFirst().optional(),"unused condition output is not labeled optional");
        check(!AbilityParameterFeedback.usesTrigger(empty,"root.0",Trigger.MOVE),"condition with no downstream use is gray");
        check(AbilityParameterFeedback.usesTrigger(chain(Kind.HEAL),"root.0",Trigger.MOVE),"condition supplies trigger to a connected action");
        check(AbilityParameterFeedback.parameters(true,"触发").getFirst().status().equals("valid"),"trigger providers retain their status");
    }
    private static AbilityParameterFeedback.Parameters feedback(PathAbilityDesign.Graph graph,int index,Trigger trigger) {
        var node=graph.nodes().get(index);
        var source=graph.edges().stream().filter(edge -> edge.to().equals(node.id())).map(PathAbilityDesign.Edge::from).findFirst().orElse(null);
        return AbilityParameterFeedback.evaluate(graph,source,trigger,node,true);
    }
    private static PathAbilityDesign.Graph chain(Kind... kinds) {
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<kinds.length;i++) {
            nodes.add(new PathAbilityDesign.Node("n"+i,kinds[i],0,0));
            edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"n"+(i-1),"n"+i));
        }
        return new PathAbilityDesign.Graph(nodes,edges);
    }
    private static void check(boolean value,String message) {if(!value)throw new AssertionError(message);}
}
