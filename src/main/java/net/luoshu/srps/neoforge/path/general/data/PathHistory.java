package net.luoshu.srps.neoforge.path.general.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 仅在服务端保存个人首次记录和能力冷却，死亡后保留。
public record PathHistory(Map<String, Set<String>> discoveries, Map<String, Long> counters) {
    public static final PathHistory EMPTY = new PathHistory(Map.of(), Map.of());
    private static final Codec<Set<String>> IDS = Codec.STRING.listOf().xmap(Set::copyOf, List::copyOf);
    public static final Codec<PathHistory> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.unboundedMap(Codec.STRING, IDS).optionalFieldOf("discoveries", Map.of()).forGetter(PathHistory::discoveries),
        Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("counters", Map.of()).forGetter(PathHistory::counters)
    ).apply(instance, PathHistory::new));

    public PathHistory {
        var copy = new HashMap<String, Set<String>>();
        discoveries.forEach((key, value) -> copy.put(key, Set.copyOf(value)));
        discoveries = Map.copyOf(copy);
        var retainedCounters = new HashMap<>(counters);
        retainedCounters.remove("voracity/bite_ready");
        retainedCounters.remove("propagation/summon_ready");
        counters = Map.copyOf(retainedCounters);
    }

    public boolean contains(String category, String id) {
        return discoveries.getOrDefault(category, Set.of()).contains(id);
    }

    public PathHistory remember(String category, String id) {
        var copy = new HashMap<>(discoveries);
        var values = new HashSet<>(copy.getOrDefault(category, Set.of()));
        values.add(id);
        copy.put(category, values);
        return new PathHistory(copy, counters);
    }

    public long counter(String id) {
        return counters.getOrDefault(id, Long.MIN_VALUE / 2);
    }

    public PathHistory withCounter(String id, long value) {
        var copy = new HashMap<>(counters);
        copy.put(id, value);
        return new PathHistory(discoveries, copy);
    }
}
