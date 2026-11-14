package net.luoshu.srps.neoforge.system.path.general.progression;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.system.path.general.data.PathSelection;
import net.luoshu.srps.neoforge.system.path.general.data.PathState;
import net.luoshu.srps.neoforge.system.path.general.PathType;

import java.util.List;
import java.util.Map;
import java.util.Set;

public final class PathGrowth {
    public enum Stat {
        HEALTH("srps.path_growth.text_8", new Bonus(2, 0, 0, 0, 0)),
        ATTACK("srps.path_growth.text_7", new Bonus(0, 40, 0, 0, 0)),
        DEFENSE("srps.path_growth.text_6", new Bonus(0, 0, 100, 0, 0)),
        CAPACITY("srps.path_growth.text_5", new Bonus(0, 0, 0, 30, 0)),
        RECOVERY("srps.path_growth.text_4", new Bonus(0, 0, 0, 0, 3));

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
    private static final Map<PathType, List<Stat>> NODES = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<PathType, List<Bonus>> TOTALS = new java.util.concurrent.ConcurrentHashMap<>();

    private PathGrowth() {}

    private static List<Stat> createNodes(PathType path) {
            int[] weights = path.definition().growthWeights().stream().mapToInt(Integer::intValue).toArray();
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
        return List.copyOf(sequence);
    }

    public static Stat smallNode(PathType path, int level) {
        if (level < 1 || level > PathProgress.MAX_LEVEL || level % 10 == 0)
            throw Texts.error("srps.path_growth.text_3");
        return NODES.computeIfAbsent(path,PathGrowth::createNodes).get(level - level / 10 - 1);
    }

    public static Bonus node(PathType path, int level) {
        if (level < 1 || level > PathProgress.MAX_LEVEL) throw Texts.error("srps.path_growth.text_2");
        return level % 10 == 0 ? NONE : smallNode(path, level).bonus();
    }

    public static Bonus total(PathType path, long level) {
        if (level < 0 || level > PathProgress.MAX_LEVEL) throw Texts.error("srps.path_growth.text_1");
        return TOTALS.computeIfAbsent(path,PathGrowth::createTotals).get((int) level);
    }

    private static List<Bonus> createTotals(PathType path) {
            var levels = new java.util.ArrayList<Bonus>();
            levels.add(NONE);
            for (int level = 1; level <= PathProgress.MAX_LEVEL; level++)
                levels.add(levels.getLast().add(node(path, level)));
        return List.copyOf(levels);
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
