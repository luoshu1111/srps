package net.luoshu.srps.neoforge.ui.ability;

import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule.Trigger;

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
    public static Parameters evaluate(PathAbilityDesign.Graph graph,String source,Trigger<?> trigger,PathAbilityDesign.Node node,boolean energy) {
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
        boolean connected=current!=null && trigger!=SrpsTriggers.NONE;
        var state=new net.luoshu.srps.neoforge.system.path.general.ability.PathNodeFlow();
        var prefix=new ArrayList<PathAbilityDesign.Node>();
        for(var step:steps) {
            prefix.add(step);
            try {
                if(!connected)break;
                step.kind().definition().validateSource(step,state,trigger);
                step.kind().definition().advance(step,state);
            } catch(IllegalArgumentException invalid) {connected=false;state=new net.luoshu.srps.neoforge.system.path.general.ability.PathNodeFlow();break;}
        }
        var required=node.kind().definition().requirements(node,state,trigger,connected,energy).stream()
            .map(p -> new Parameter(p.label(),p.available(),p.optional())).toList();
        prefix.add(node);
        boolean available=connected && required.stream().allMatch(p -> p.available() || p.optional()) && valid(prefix,trigger);
        var provided=parameters(available,node.kind().definition().provided(node).toArray(String[]::new));
        boolean installed=graph.nodes().stream().anyMatch(currentNode -> currentNode.id().equals(node.id()) && currentNode.kind().equals(node.kind()) && currentNode.configuration().equals(node.configuration()))
            && graph.edges().stream().anyMatch(edge -> edge.to().equals(node.id()) && edge.from().equals(source));
        return new Parameters(provided.stream().map(parameter -> new Parameter(parameter.label(),
            available && installed && usedDownstream(graph,node.id(),parameter.label(),prefix,trigger),false,true)).toList(),List.copyOf(required));
    }
    public static boolean usesTrigger(PathAbilityDesign.Graph graph,String source,Trigger<?> trigger) {
        return trigger!=SrpsTriggers.NONE && usedDownstream(graph,source,"触发",List.of(),trigger);
    }
    private static boolean usedDownstream(PathAbilityDesign.Graph graph,String source,String parameter,List<PathAbilityDesign.Node> prefix,Trigger<?> trigger) {
        for(var edge:graph.edges())if(edge.from().equals(source)) {
            var child=graph.nodes().stream().filter(node -> node.id().equals(edge.to())).findFirst().orElse(null);
            if(child==null || prefix.size()>=8 || prefix.stream().anyMatch(node -> node.id().equals(child.id())))continue;
            var steps=new ArrayList<>(prefix);steps.add(child);
            if(!valid(steps,trigger))continue;
            if(child.kind().definition().consumes(child,parameter))return true;
            if(child.kind().definition().overwrites(child,parameter))continue;
            if(usedDownstream(graph,child.id(),parameter,steps,trigger))return true;
        }
        return false;
    }
    private static boolean valid(List<PathAbilityDesign.Node> steps,Trigger<?> trigger) {
        var flow=new net.luoshu.srps.neoforge.system.path.general.ability.PathNodeFlow();
        try {
            for(var node:steps) {
                node.kind().definition().validateSource(node,flow,trigger);
                if(node.kind().terminal() && node.kind().definition().requirements(node,flow,trigger,true,true).stream().anyMatch(p -> !p.available() && !p.optional()))return false;
                node.kind().definition().advance(node,flow);
            }
            return true;
        } catch(IllegalArgumentException invalid) {return false;}
    }
}
