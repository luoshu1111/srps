package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import java.util.*;
import java.util.function.Predicate;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.registry.SrpsPaths;

public final class PathNodeAffinities {
    public enum Status {
        GOOD("srps.path_node_affinities.text_5",-1),POOR("srps.path_node_affinities.text_4",0xFFD36B),CONFLICT("srps.path_node_affinities.text_3",0xFF6464),INCOMPATIBLE("srps.path_node_affinities.text_2",0xFF6464);
        private final String label;
        private final int color;
        Status(String label,int color) {this.label=label;this.color=color;}
        public String label() {return label;}
        public int color() {return color;}
        public double extraPercent() {return switch(this) {case POOR -> PathAbilityConfig.mismatchPercent();case CONFLICT -> PathAbilityConfig.conflictPercent();default -> 0;};}
    }
    private record Rule(String concept,Status status,Predicate<PathAbilityDesign.Node> matches) {}
    private static final Map<PathType,List<Rule>> RULES=new LinkedHashMap<>();
    private PathNodeAffinities() {}
    public static AutoCloseable register(PathType path,String concept,Predicate<PathAbilityDesign.Node> matches) {
        return register(path,concept,Status.GOOD,matches);
    }
    public static synchronized AutoCloseable register(PathType path,String concept,Status status,Predicate<PathAbilityDesign.Node> matches) {
        Objects.requireNonNull(path);Objects.requireNonNull(status);Objects.requireNonNull(matches);
        if(concept==null || concept.isBlank())throw Texts.error("srps.path_node_affinities.text_1");
        var rule=new Rule(concept,status,matches);
        RULES.computeIfAbsent(path,key -> new ArrayList<>()).add(rule);
        return () -> {synchronized(PathNodeAffinities.class) {RULES.get(path).remove(rule);}};
    }
    public static synchronized Status status(PathAbilityDesign.Node node,PathType path) {
        if(path==null)return Status.GOOD;
        var owner=node.configuration().exclusivePath();
        if(!path.acceptsNodesFrom(owner))return Status.INCOMPATIBLE;
        if(owner!=null && owner!=path)return path==SrpsPaths.ERUDITION?Status.POOR:Status.CONFLICT;
        var rules=RULES.get(path);
        var fallback=node.kind().definition().affinityPaths(node).contains(path)?Status.GOOD:path.definition().defaultAffinity();
        if(rules==null || rules.isEmpty())return fallback;
        return rules.stream().filter(rule -> rule.matches().test(node)).map(Rule::status)
            .max(Comparator.comparingInt(Status::ordinal)).orElse(fallback);
    }
    public static synchronized Set<PathType> paths(PathAbilityDesign.Node node) {
        var result=new LinkedHashSet<>(node.kind().definition().affinityPaths(node));
        RULES.forEach((path,rules) -> {if(!rules.isEmpty() && status(node,path)==Status.GOOD)result.add(path);});
        result.removeIf(path -> status(node,path)!=Status.GOOD);
        return Collections.unmodifiableSet(result);
    }
    public static double cost(PathAbilityDesign.Node node,PathType path) {
        return configuredCost(nodeForCost(node,path),path);
    }
    public static PathAbilityDesign.Node nodeForCost(PathAbilityDesign.Node node,PathType path) {
        return path==SrpsPaths.ELATION?node.kind().definition().midpointNumbers(node):node;
    }
    static double configuredCost(PathAbilityDesign.Node node,PathType path) {
        double extra=node.parameterExtraCost(),adjusted=node.cost()-extra,base=node.defaultCost(),penalty=status(node,path).extraPercent()/100;
        return Math.round((adjusted+Math.max(base,adjusted)*penalty+extra)*100)/100.0;
    }
}
