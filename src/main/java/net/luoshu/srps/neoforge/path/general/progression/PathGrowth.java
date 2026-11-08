package net.luoshu.srps.neoforge.path.general.progression;

import net.luoshu.srps.neoforge.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.path.general.data.PathSelection;
import net.luoshu.srps.neoforge.path.general.data.PathState;
import net.luoshu.srps.neoforge.path.general.PathType;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 统一九命途节点分配、等级奖励和当前生效命途的成长计算。
public final class PathGrowth {
    public enum Stat {
        HEALTH("生命上限 +2（1颗心）", new Bonus(2, 0, 0, 0, 0)),
        ATTACK("攻击力 +40", new Bonus(0, 40, 0, 0, 0)),
        DEFENSE("防御力 +100", new Bonus(0, 0, 100, 0, 0)),
        CAPACITY("虚数能上限 +30", new Bonus(0, 0, 0, 30, 0)),
        RECOVERY("虚数能恢复 +0.3/秒", new Bonus(0, 0, 0, 0, 3));

        private final String description;
        private final Bonus bonus;
        Stat(String description, Bonus bonus) { this.description = description; this.bonus = bonus; }
        public String description() { return description; }
        public Bonus bonus() { return bonus; }
    }

    public record Bonus(int health, int attack, int defense, int capacity, int recoveryTenths) {
        public double recovery() { return recoveryTenths / 10.0; }
        public Bonus add(Bonus other) {
            return new Bonus(health + other.health, attack + other.attack, defense + other.defense,
                capacity + other.capacity, recoveryTenths + other.recoveryTenths);
        }
    }

    public static final Bonus NONE = new Bonus(0, 0, 0, 0, 0);
    private static final Map<PathType, List<Stat>> NODES = createNodes();
    private static final Map<PathType, List<Bonus>> TOTALS = createTotals();

    private PathGrowth() {}

    private static Map<PathType, List<Stat>> createNodes() {
        var nodes = new EnumMap<PathType, List<Stat>>(PathType.class);
        for (var path : PathType.values()) {
            int[] weights = switch (path) {
                case DESTRUCTION -> new int[] {30, 45, 15, 0, 0};
                case HUNT -> new int[] {15, 60, 0, 0, 15};
                case ABUNDANCE -> new int[] {45, 0, 0, 0, 45};
                case NIHILITY -> new int[] {0, 0, 0, 75, 15};
                case PRESERVATION -> new int[] {10, 0, 60, 20, 0};
                case ELATION -> new int[] {0, 0, 0, 15, 75};
                case VORACITY -> new int[] {45, 30, 0, 15, 0};
                case PROPAGATION -> new int[] {50, 0, 20, 20, 0};
                case TRAILBLAZE -> new int[] {30, 20, 20, 0, 20};
            };
            int[] scores = new int[weights.length];
            var sequence = new java.util.ArrayList<Stat>(90);
            for (int index = 0; index < 90; index++) {
                int selected = -1;
                for (int stat = 0; stat < weights.length; stat++) {
                    scores[stat] += weights[stat];
                    if (weights[stat] > 0 && (selected < 0 || scores[stat] > scores[selected])) selected = stat;
                }
                scores[selected] -= 90;
                sequence.add(Stat.values()[selected]);
            }
            nodes.put(path, List.copyOf(sequence));
        }
        return Map.copyOf(nodes);
    }

    public static Stat smallNode(PathType path, int level) {
        if (level < 1 || level > PathProgress.MAX_LEVEL || level % 10 == 0)
            throw new IllegalArgumentException("此等级不是普通属性节点");
        return NODES.get(path).get(level - level / 10 - 1);
    }

    public static Bonus node(PathType path, int level) {
        if (level < 1 || level > PathProgress.MAX_LEVEL) throw new IllegalArgumentException("节点等级超出范围");
        return level % 10 == 0 ? NONE : smallNode(path, level).bonus();
    }

    public static Bonus total(PathType path, long level) {
        if (level < 0 || level > PathProgress.MAX_LEVEL) throw new IllegalArgumentException("命途等级超出范围");
        return TOTALS.get(path).get((int) level);
    }

    private static Map<PathType, List<Bonus>> createTotals() {
        var totals = new EnumMap<PathType, List<Bonus>>(PathType.class);
        for (var path : PathType.values()) {
            var levels = new java.util.ArrayList<Bonus>();
            levels.add(NONE);
            for (int level = 1; level <= PathProgress.MAX_LEVEL; level++)
                levels.add(levels.getLast().add(node(path, level)));
            totals.put(path, List.copyOf(levels));
        }
        return Map.copyOf(totals);
    }

    public static Set<PathType> activePaths(PathSelection selection) {
        return selection.primary().filter(PathType::enabled).map(Set::of).orElseGet(Set::of);
    }

    public static boolean isActive(PathState state, PathType path) {
        return activePaths(state.selection()).contains(path);
    }

    public static double energyBonus(Map<PathType, PathProgress> paths, PathSelection selection) {
        return activePaths(selection).stream().mapToInt(path -> total(path,
            paths.getOrDefault(path, PathProgress.EMPTY).level()).capacity()).sum();
    }
}
