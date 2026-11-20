package net.luoshu.srps.neoforge.ui.ability;

import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule.Trigger;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import java.util.function.BiPredicate;
import java.util.stream.Stream;

public final class AbilityParameterFeedback {
    public record Parameter(String label,boolean available,boolean optional,boolean provided,boolean stacked) {
        public Parameter(String label,boolean available,boolean optional,boolean provided) {this(label,available,optional,provided,false);}
        public Parameter(String label,boolean available,boolean optional) {this(label,available,optional,false);}
        public String status() {return available?"valid":optional || provided?"optional":"missing";}
    }
    public record Parameters(List<Parameter> provided,List<Parameter> required) {}
    private AbilityParameterFeedback() {}

    public static List<Parameter> parameters(boolean available,String... labels) {
        return Arrays.stream(labels).map(label -> new Parameter(label,available,false)).toList();
    }
    public static List<Parameter> providedParameters(boolean used,String... labels) {
        return Arrays.stream(labels).map(label -> new Parameter(label,used,false,true)).toList();
    }
    public static Parameters evaluate(PathAbilityDesign.Graph graph,String source,Trigger<?> trigger,PathAbilityDesign.Node node,boolean energy) {
        return evaluate(graph,source,trigger,node,energy,null);
    }
    public static Parameters evaluate(PathAbilityDesign.Graph graph,String source,Trigger<?> trigger,PathAbilityDesign.Node node,boolean energy,PathType path) {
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
        var state=new PathNodeFlow(trigger.pathParameters(path));
        var prefix=new ArrayList<PathAbilityDesign.Node>();
        for(var step:steps) {
            prefix.add(step);
            try {
                if(!connected)break;
                if(path!=null) {step.configuration().validateAvailable(path);step.kind().definition().validateParameters(step,state.parameters);}
                step.kind().definition().validateOrigin(trigger);
                step.kind().definition().validateSource(step,state,trigger);
                state.advance(step);
            } catch(IllegalArgumentException invalid) {connected=false;state=new PathNodeFlow();break;}
        }
        var required=new ArrayList<>(node.kind().definition().requirements(node,state,trigger,connected,energy).stream()
            .map(p -> new Parameter(p.label(),p.available(),p.optional())).toList());
        if(node.kind().definition().imaginaryEnergyExclusive())required.add(new Parameter("srps.node.imaginary_energy.source",connected && trigger.imaginaryEnergy(),false));
        required.addAll(pathRequirements(path,node,connected && trigger.available(path),state));
        prefix.add(node);
        boolean available=connected && required.stream().allMatch(p -> p.available() || p.optional()) && valid(prefix,trigger,path);
        var provided=parameters(available,node.kind().definition().provided(node).toArray(String[]::new));
        boolean installed=graph.nodes().stream().anyMatch(currentNode -> currentNode.id().equals(node.id()) && currentNode.kind().equals(node.kind()) && currentNode.configuration().equals(node.configuration()))
            && graph.edges().stream().anyMatch(edge -> edge.to().equals(node.id()) && edge.from().equals(source));
        return new Parameters(provided.stream().map(parameter -> new Parameter(parameter.label(),
            available && installed && usedDownstream(graph,node.id(),parameter.label(),prefix,trigger,path),false,true,
            node.kind().definition().stacks(node,parameter.label()))).toList(),List.copyOf(required));
    }
    public static boolean usesTrigger(PathAbilityDesign.Graph graph,String source,Trigger<?> trigger) {
        return trigger!=SrpsTriggers.NONE && usedDownstream(graph,source,"srps.parameter.flow",List.of(),trigger,null);
    }
    public static List<Parameter> triggerParameters(PathAbilityDesign.Graph graph,String source,PathAbilityRule rule,boolean installed) {
        return triggerParameters(graph,source,rule,installed,null);
    }
    public static List<Parameter> pathRequirements(PathType path,PathAbilityDesign.Node node,boolean available) {
        return pathRequirements(path,node,available,new PathNodeFlow(path==null?List.of():path.definition().parameters()));
    }
    private static List<Parameter> pathRequirements(PathType path,PathAbilityDesign.Node node,boolean available,PathNodeFlow flow) {
        if(path==null || !node.configuration().available(path))return List.of();
        var ambient = node.kind().definition().showsAmbientPathParameters()
            ? Stream.concat(path.definition().parameters().stream(),flow.parameters.stream())
            : Stream.<net.luoshu.srps.neoforge.system.path.general.PathDefinition.Parameter>empty();
        return Stream.concat(ambient,
            node.kind().definition().requiredPathParameters(node).stream()).distinct()
            .map(parameter -> new Parameter(parameter.label(),available && flow.parameters.stream().anyMatch(p -> p.id().equals(parameter.id())),false)).toList();
    }
    public static List<Parameter> triggerParameters(PathAbilityDesign.Graph graph,String source,PathAbilityRule rule,boolean installed,PathType path) {
        var trigger=rule.trigger();var provided=new ArrayList<Parameter>();
        provided.addAll(providedParameters(installed && trigger!=SrpsTriggers.NONE && (!rule.modifiers().isEmpty() || usedDownstream(graph,source,"srps.parameter.flow",List.of(),trigger,path)),"srps.parameter.flow"));
        for(var parameter:trigger.outputs())provided.addAll(providedParameters(installed && usesSourceParameter(graph,source,trigger,path,
            (node,flow) -> node.kind().definition().consumesTriggerParameter(node,flow,parameter),List.of(),
            new PathNodeFlow(trigger.pathParameters(path))),parameter.label()));
        for(var parameter:trigger.pathParameters(path)) {
            boolean used=installed && (rule.modifiers().stream().anyMatch(condition -> condition.configuration().available(path))
                || usesSourceParameter(graph,source,trigger,path,(node,flow) -> true,List.of(),
                    new PathNodeFlow(trigger.pathParameters(path))));
            provided.addAll(providedParameters(used,parameter.label()));
        }
        return List.copyOf(provided);
    }
    private static boolean usesSourceParameter(PathAbilityDesign.Graph graph,String source,Trigger<?> trigger,PathType path,
        BiPredicate<PathAbilityDesign.Node,PathNodeFlow> consumes,
        List<PathAbilityDesign.Node> prefix,PathNodeFlow flow) {
        for(var edge:graph.edges())if(edge.from().equals(source)) {
            var child=graph.nodes().stream().filter(node -> node.id().equals(edge.to())).findFirst().orElse(null);
            if(child==null || prefix.stream().anyMatch(node -> node.id().equals(child.id())))continue;
            if(path!=null && !child.configuration().available(path))continue;
            var steps=new ArrayList<>(prefix);steps.add(child);
            if(!valid(steps,trigger,path))continue;
            var definition=child.kind().definition();
            if(consumes.test(child,flow))return true;
            var next=flow.copy();next.advance(child);
            if(usesSourceParameter(graph,child.id(),trigger,path,consumes,steps,next))return true;
        }
        return false;
    }
    private static boolean usedDownstream(PathAbilityDesign.Graph graph,String source,String parameter,List<PathAbilityDesign.Node> prefix,Trigger<?> trigger,PathType path) {
        var flow=new PathNodeFlow(trigger.pathParameters(path));
        for(var node:prefix)flow.advance(node);
        for(var edge:graph.edges())if(edge.from().equals(source)) {
            var child=graph.nodes().stream().filter(node -> node.id().equals(edge.to())).findFirst().orElse(null);
            if(child==null || prefix.stream().anyMatch(node -> node.id().equals(child.id())))continue;
            var steps=new ArrayList<>(prefix);steps.add(child);
            if(!valid(steps,trigger,path))continue;
            if(flow.parameters.stream().anyMatch(p -> p.label().equals(parameter)))return true;
            if(child.kind().definition().consumes(child,flow,parameter))return true;
            if(child.kind().definition().overwrites(child,parameter))continue;
            if(usedDownstream(graph,child.id(),parameter,steps,trigger,path))return true;
        }
        return false;
    }
    private static boolean valid(List<PathAbilityDesign.Node> steps,Trigger<?> trigger,PathType path) {
        var flow=new PathNodeFlow(trigger.pathParameters(path));
        try {
            for(var node:steps) {
                if(path!=null) {node.configuration().validateAvailable(path);node.kind().definition().validateParameters(node,flow.parameters);}
                node.kind().definition().validateOrigin(trigger);
                node.kind().definition().validateSource(node,flow,trigger);
                if(node.kind().terminal() && node.kind().definition().requirements(node,flow,trigger,true,true).stream().anyMatch(p -> !p.available() && !p.optional()))return false;
                flow.advance(node);
            }
            return true;
        } catch(IllegalArgumentException invalid) {return false;}
    }
}
