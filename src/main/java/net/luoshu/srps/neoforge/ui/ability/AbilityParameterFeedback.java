package net.luoshu.srps.neoforge.ui.ability;

import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.PathDefinition;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule.Trigger;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import java.util.function.BiPredicate;
import net.minecraft.resources.ResourceLocation;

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
        boolean connected=current!=null && trigger!=SrpsTriggers.NONE && (path==null || trigger.available(path));
        var state=new PathNodeFlow(trigger,path);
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
        var definition=node.kind().definition();
        var required=new ArrayList<>(definition.requirements(node,state,trigger,connected,energy).stream()
            .map(p -> new Parameter(p.label(),p.available(),p.optional())).toList());
        required.addAll(pathRequirements(path,node,connected,state.parameters));
        prefix.add(node);
        boolean installed=connected && graph.nodes().stream().anyMatch(currentNode -> currentNode.id().equals(node.id()) && currentNode.configuration().equals(node.configuration()))
            && graph.edges().contains(new PathAbilityDesign.Edge(source,node.id()));
        boolean canProvide=installed && required.stream().allMatch(p -> p.available() || p.optional()) && valid(prefix,trigger,path);
        var provided=definition.provided(node).stream().map(label -> new Parameter(label,
            canProvide && usedDownstream(graph,node.id(),label,prefix,trigger,path),false,true,definition.stacks(node,label))).toList();
        return new Parameters(provided,List.copyOf(required));
    }
    public static boolean usesTrigger(PathAbilityDesign.Graph graph,String source,Trigger<?> trigger) {
        return trigger!=SrpsTriggers.NONE && usedDownstream(graph,source,"srps.parameter.flow",List.of(),trigger,null);
    }
    public static List<Parameter> triggerParameters(PathAbilityDesign.Graph graph,String source,PathAbilityRule rule,boolean installed) {
        return triggerParameters(graph,source,rule,installed,null);
    }
    public static List<Parameter> pathRequirements(PathType path,PathAbilityDesign.Node node,boolean available) {
        return pathRequirements(path,node,available,List.of());
    }
    private static List<Parameter> pathRequirements(PathType path,PathAbilityDesign.Node node,boolean connected,List<PathDefinition.Parameter> upstream) {
        if(path==null)return List.of();
        var definition=node.kind().definition();
        var own=path.definition().parameters();
        var required=definition.requiredPathParameters(node);
        if(own.isEmpty() && upstream.isEmpty() && required.isEmpty())return List.of();
        var supplied=new LinkedHashMap<ResourceLocation,Parameter>();
        for(var parameter:own)supplied.put(parameter.id(),new Parameter(parameter.label(),true,false));
        for(var parameter:upstream)supplied.putIfAbsent(parameter.id(),new Parameter(parameter.label(),connected,false));
        var rows=definition.showsAmbientPathParameters()?supplied:new LinkedHashMap<ResourceLocation,Parameter>();
        for(var parameter:required) {
            var input=supplied.get(parameter.id());
            rows.putIfAbsent(parameter.id(),new Parameter(parameter.label(),input!=null && input.available(),false));
        }
        return List.copyOf(rows.values());
    }
    public static List<Parameter> triggerParameters(PathAbilityDesign.Graph graph,String source,PathAbilityRule rule,boolean installed,PathType path) {
        var trigger=rule.trigger();var provided=new ArrayList<Parameter>();
        installed=installed && (path==null || trigger.available(path));
        provided.addAll(providedParameters(installed && trigger!=SrpsTriggers.NONE && (!rule.modifiers().isEmpty() || usedDownstream(graph,source,"srps.parameter.flow",List.of(),trigger,path)),"srps.parameter.flow"));
        for(var parameter:trigger.outputs())provided.addAll(providedParameters(installed && usesSourceParameter(graph,source,trigger,path,
            (node,flow) -> node.kind().definition().usesTriggerParameter(node,flow,trigger,parameter),List.of(),
            new PathNodeFlow(trigger,path)),parameter.label()));
        for(var parameter:trigger.pathParameters(path)) {
            boolean used=installed && (rule.modifiers().stream().anyMatch(condition -> condition.configuration().available(path))
                || usesSourceParameter(graph,source,trigger,path,(node,flow) -> true,List.of(),
                    new PathNodeFlow(trigger,path)));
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
        var flow=new PathNodeFlow(trigger,path);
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
        var flow=new PathNodeFlow(trigger,path);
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
