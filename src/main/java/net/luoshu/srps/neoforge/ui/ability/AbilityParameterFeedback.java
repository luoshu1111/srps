package net.luoshu.srps.neoforge.ui.ability;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.luoshu.srps.neoforge.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.path.general.ability.PathAbilityRule.Trigger;

// 根据当前连线的合法输入生成悬浮参数状态。
public final class AbilityParameterFeedback {
    public record Parameter(String label,boolean available,boolean optional,boolean provided) {
        public Parameter(String label,boolean available,boolean optional) {this(label,available,optional,false);}
        public String status() {return available?"valid":optional || provided?"optional":"missing";}
    }
    public record Parameters(List<Parameter> provided,List<Parameter> required) {}
    private AbilityParameterFeedback() {}

    public static List<Parameter> parameters(boolean available,String... labels) {
        return java.util.Arrays.stream(labels).map(label -> new Parameter(label,available,false)).toList();
    }
    public static List<Parameter> providedParameters(boolean used,String... labels) {
        return java.util.Arrays.stream(labels).map(label -> new Parameter(label,used,false,true)).toList();
    }
    public static Parameters evaluate(PathAbilityDesign.Graph graph,String source,Trigger trigger,PathAbilityDesign.Node node,boolean energy) {
        var steps=new ArrayList<PathAbilityDesign.Node>();var seen=new HashSet<String>();
        String current=source;
        while(current!=null && !current.matches("root\\.[0-4]")) {
            if(!seen.add(current) || current.equals(node.id())) {current=null;break;}
            String id=current;
            var parent=graph.nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElse(null);
            if(parent==null) {current=null;break;}
            steps.addFirst(parent);
            current=graph.edges().stream().filter(e -> e.to().equals(id)).map(PathAbilityDesign.Edge::from).findFirst().orElse(null);
        }
        boolean flow=current!=null && trigger!=Trigger.NONE,value=false,ratio=false,direction=false;
        PathAbilityDesign.Kind target=null;
        var prefix=new ArrayList<PathAbilityDesign.Node>();
        for(var step:steps) {
            prefix.add(step);
            if(!flow || !valid(prefix,trigger)) {flow=false;value=false;ratio=false;direction=false;target=null;break;}
            switch(step.kind()) {
                case EVENT_VALUE,READ,CONSTANT -> value=true;
                case RATIO -> ratio=true;
                case DIRECTION -> direction=true;
                case SELF,OTHER,RANGE -> target=step.kind();
                case HEAL,HARM,MOTION,SUPPORT -> {value=true;ratio=true;target=null;}
                default -> {}
            }
        }
        var required=new ArrayList<Parameter>();
        switch(node.kind()) {
            case COUNT,SELF,CONSTANT,SNEAKING,SPRINTING,JUMPING -> required.add(new Parameter("触发",flow,false));
            case RANGE -> {required.add(new Parameter("触发",flow,false));if(node.range().eventCenter())required.add(new Parameter("对方",flow && (trigger==Trigger.HIT || trigger==Trigger.HURT),false));}
            case READ -> required.add(new Parameter(node.preset()==0?"运动速度":"触发",flow && (node.preset()!=0 || trigger==Trigger.MOVE),false));
            case DIRECTION -> {
                boolean movement=node.preset()!=1 && node.preset()!=3 && node.preset()!=4;
                required.add(new Parameter(movement?"运动方向":"触发",flow && (!movement || trigger==Trigger.MOVE),false));
            }
            case OTHER -> {required.add(new Parameter("触发",flow,false));required.add(new Parameter("对方",flow && (trigger==Trigger.HIT || trigger==Trigger.HURT),false));}
            case EVENT_VALUE -> required.add(new Parameter("伤害",flow && (trigger==Trigger.HIT || trigger==Trigger.HURT),false));
            case RATIO -> required.add(new Parameter("数字",value && !ratio,false));
            case STORE -> required.add(new Parameter("数字",value && ratio,false));
            case FILTER -> {
                required.add(new Parameter("实体集合",target!=null,false));
                if(node.preset()==0)required.add(new Parameter("运动轨迹",flow && trigger==Trigger.MOVE,false));
            }
            case HEAL,HARM,MOTION,SUPPORT -> {
                required.add(new Parameter("数字",value,true));
                if(node.kind()==PathAbilityDesign.Kind.MOTION)required.add(new Parameter("方向",direction,false));
                required.add(new Parameter("实体集合",target!=null && (node.kind()!=PathAbilityDesign.Kind.HARM || target!=PathAbilityDesign.Kind.SELF),true));
                if(target==null && node.initialTarget()==PathAbilityDesign.Kind.OTHER)
                    required.add(new Parameter("对方",flow && (trigger==Trigger.HIT || trigger==Trigger.HURT),false));
                required.add(new Parameter("虚数能",energy,false));
            }
        }
        prefix.add(node);
        boolean available=flow && required.stream().allMatch(p -> p.available() || p.optional()) && valid(prefix,trigger);
        var provided=switch(node.kind()) {
            case COUNT,SNEAKING,SPRINTING,JUMPING -> parameters(available,"触发");
            case SELF,OTHER,RANGE,FILTER -> parameters(available,"实体集合");
            case DIRECTION -> parameters(available,"方向");
            case HEAL,HARM,MOTION,SUPPORT -> parameters(available,"触发","实际效果数字");
            default -> parameters(available,"数字");
        };
        boolean installed=graph.nodes().contains(node) && graph.edges().stream().anyMatch(edge -> edge.to().equals(node.id()) && edge.from().equals(source));
        return new Parameters(provided.stream().map(parameter -> new Parameter(parameter.label(),
            available && installed && usedDownstream(graph,node.id(),parameter.label(),prefix,trigger),false,true)).toList(),List.copyOf(required));
    }
    public static boolean usesTrigger(PathAbilityDesign.Graph graph,String source,Trigger trigger) {
        return trigger!=Trigger.NONE && usedDownstream(graph,source,"触发",List.of(),trigger);
    }
    private static boolean usedDownstream(PathAbilityDesign.Graph graph,String source,String parameter,List<PathAbilityDesign.Node> prefix,Trigger trigger) {
        for(var edge:graph.edges())if(edge.from().equals(source)) {
            var child=graph.nodes().stream().filter(node -> node.id().equals(edge.to())).findFirst().orElse(null);
            if(child==null || prefix.size()>=8 || prefix.stream().anyMatch(node -> node.id().equals(child.id())))continue;
            var steps=new ArrayList<>(prefix);steps.add(child);
            if(!valid(steps,trigger))continue;
            boolean used=switch(parameter) {
                case "触发" -> true;
                case "数字","实际效果数字" -> child.kind()==PathAbilityDesign.Kind.RATIO || child.kind()==PathAbilityDesign.Kind.STORE || child.kind().terminal();
                case "实体集合" -> child.kind()==PathAbilityDesign.Kind.FILTER || child.kind().terminal();
                case "方向" -> child.kind()==PathAbilityDesign.Kind.MOTION;
                default -> false;
            };
            if(used)return true;
            if(parameter.equals("方向") && child.kind()==PathAbilityDesign.Kind.DIRECTION)continue;
            if(usedDownstream(graph,child.id(),parameter,steps,trigger))return true;
        }
        return false;
    }
    private static boolean valid(List<PathAbilityDesign.Node> steps,Trigger trigger) {
        try {PathAbilityDesign.Graph.validateRoute(steps);}
        catch(IllegalArgumentException invalid) {return false;}
        boolean target=false;
        for(var step:steps) {
            if(step.kind()==PathAbilityDesign.Kind.SELF || step.kind()==PathAbilityDesign.Kind.OTHER || step.kind()==PathAbilityDesign.Kind.RANGE)target=true;
            if(step.kind()==PathAbilityDesign.Kind.HARM && !target && trigger!=Trigger.HIT && trigger!=Trigger.HURT)return false;
            if(step.kind().terminal())target=false;
            if((step.kind()==PathAbilityDesign.Kind.EVENT_VALUE || step.kind()==PathAbilityDesign.Kind.OTHER || step.kind()==PathAbilityDesign.Kind.RANGE && step.range().eventCenter())
                && trigger!=Trigger.HIT && trigger!=Trigger.HURT)return false;
            if((step.kind()==PathAbilityDesign.Kind.READ && step.preset()==0
                || step.kind()==PathAbilityDesign.Kind.DIRECTION && step.preset()!=1 && step.preset()!=3 && step.preset()!=4
                || step.kind()==PathAbilityDesign.Kind.FILTER && step.preset()==0) && trigger!=Trigger.MOVE)return false;
        }
        return true;
    }
}
