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
        var value=new PathAbilityDesign.Node("value",Kind.EVENT_VALUE,0,0);
        check(!AbilityParameterFeedback.evaluate(empty,null,Trigger.HIT,value,true).required().getFirst().available(),"disconnected input is missing");
        check(!AbilityParameterFeedback.evaluate(empty,"root.0",Trigger.MOVE,value,true).required().getFirst().available(),"movement cannot supply damage");
        check(AbilityParameterFeedback.evaluate(empty,"root.0",Trigger.HIT,value,true).provided().getFirst().available(),"damage trigger supplies event value");
        var graph=chain(Kind.EVENT_VALUE,Kind.RATIO,Kind.SELF);
        var heal=new PathAbilityDesign.Node("result",Kind.HEAL,0,0);
        var ready=AbilityParameterFeedback.evaluate(graph,"n2",Trigger.HIT,heal,true);
        check(ready.required().stream().allMatch(AbilityParameterFeedback.Parameter::available),"valid upstream inputs are green");
        check(ready.provided().stream().allMatch(AbilityParameterFeedback.Parameter::available),"valid result supplies output");
        check(!AbilityParameterFeedback.evaluate(graph,"n2",Trigger.HIT,heal,false).required().getLast().available(),"empty energy is red");
        var harm=new PathAbilityDesign.Node("result",Kind.HARM,0,0);
        check(!AbilityParameterFeedback.evaluate(graph,"n2",Trigger.HIT,harm,true).required().get(1).available(),"self is not a legal harm target");
        var raw=AbilityParameterFeedback.evaluate(chain(Kind.EVENT_VALUE,Kind.SELF),"n1",Trigger.HIT,heal,true);
        check(!raw.required().getFirst().available(),"raw number is not an effect number");
        var afterAction=AbilityParameterFeedback.evaluate(chain(Kind.EVENT_VALUE,Kind.RATIO,Kind.SELF,Kind.HEAL),"n3",Trigger.HIT,heal,true);
        check(afterAction.required().getFirst().available() && !afterAction.required().get(1).available(),"actions retain number and consume targets");
        var motion=new PathAbilityDesign.Node("result",Kind.MOTION,0,0);
        check(!AbilityParameterFeedback.evaluate(graph,"n2",Trigger.HIT,motion,true).required().get(1).available(),"motion needs explicit direction");
        var direction=new PathAbilityDesign.Node("direction",Kind.DIRECTION,0,0);
        check(!AbilityParameterFeedback.evaluate(empty,"root.0",Trigger.HIT,direction,true).required().getFirst().available(),"movement direction needs movement trigger");
        check(AbilityParameterFeedback.evaluate(empty,"root.0",Trigger.HIT,direction.withPreset(1),true).required().getFirst().available(),"look direction accepts damage trigger");
        var invalid=AbilityParameterFeedback.evaluate(chain(Kind.EVENT_VALUE,Kind.RATIO),"n1",Trigger.MOVE,heal,true);
        check(!invalid.required().getFirst().available(),"invalid upstream source cannot supply a number");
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
