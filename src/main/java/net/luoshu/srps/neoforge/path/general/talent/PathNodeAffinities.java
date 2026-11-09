package net.luoshu.srps.neoforge.path.general.talent;

import java.util.*;
import java.util.function.Predicate;
import net.luoshu.srps.neoforge.path.general.PathType;

// 以可叠加的概念规则扩展节点相性，不允许客户端声明相性来绕过费用。
public final class PathNodeAffinities {
    public enum Status {
        GOOD("良好",0,-1),POOR("不良",1,0xFFD36B),CONFLICT("冲突",2,0xFF6464);
        private final String label;
        private final int penaltyUnits,color;
        Status(String label,int penaltyUnits,int color) {this.label=label;this.penaltyUnits=penaltyUnits;this.color=color;}
        public String label() {return label;}
        public int color() {return color;}
        public double extraPercent() {return penaltyUnits*PathAbilityConfig.mismatchPercent();}
    }
    private record Rule(String concept,Status status,Predicate<PathAbilityDesign.Node> matches) {}
    private static final Map<PathType,List<Rule>> RULES=new EnumMap<>(PathType.class);
    static {
        register(PathType.TRAILBLAZE,"移动",node -> node.kind().trailblaze() || node.kind()==PathAbilityDesign.Kind.DISTANCE
            || node.kind()==PathAbilityDesign.Kind.AFFIX && switch(node.affix()) {
                case LONG_JUMP,CLIMBING,AIR_STEER,SPEED,PHASE_STEP,WATER_WALK,UNDERWATER_SPEED -> true;
                default -> false;
            });
    }
    private PathNodeAffinities() {}
    public static AutoCloseable register(PathType path,String concept,Predicate<PathAbilityDesign.Node> matches) {
        return register(path,concept,Status.GOOD,matches);
    }
    public static synchronized AutoCloseable register(PathType path,String concept,Status status,Predicate<PathAbilityDesign.Node> matches) {
        Objects.requireNonNull(path);Objects.requireNonNull(status);Objects.requireNonNull(matches);
        if(concept==null || concept.isBlank())throw new IllegalArgumentException("相性概念不能为空");
        var rule=new Rule(concept,status,matches);
        RULES.computeIfAbsent(path,key -> new ArrayList<>()).add(rule);
        return () -> {synchronized(PathNodeAffinities.class) {RULES.get(path).remove(rule);}};
    }
    public static synchronized Status status(PathAbilityDesign.Node node,PathType path) {
        var rules=RULES.get(path);
        if(rules==null || rules.isEmpty())return Status.GOOD;
        return rules.stream().filter(rule -> rule.matches().test(node)).map(Rule::status)
            .max(Comparator.comparingInt(Status::ordinal)).orElse(Status.POOR);
    }
    public static synchronized Set<PathType> paths(PathAbilityDesign.Node node) {
        var result=EnumSet.noneOf(PathType.class);
        RULES.forEach((path,rules) -> {if(!rules.isEmpty() && status(node,path)==Status.GOOD)result.add(path);});
        return Collections.unmodifiableSet(result);
    }
    public static double cost(PathAbilityDesign.Node node,PathType path) {
        double tierExtra=node.tierExtraCost(),adjusted=node.cost()-tierExtra,base=node.defaultCost(),penalty=status(node,path).extraPercent()/100;
        return Math.round((adjusted+Math.max(base,adjusted)*penalty+tierExtra)*100)/100.0;
    }
}
