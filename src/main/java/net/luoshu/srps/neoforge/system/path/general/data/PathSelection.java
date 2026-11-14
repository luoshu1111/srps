package net.luoshu.srps.neoforge.system.path.general.data;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.PathType;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public record PathSelection(Set<PathType> unlocked, Optional<PathType> primary) {
    public static final PathSelection EMPTY = new PathSelection(Set.of(), Optional.empty());
    public static final Codec<PathSelection> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        PathType.CODEC.listOf().optionalFieldOf("unlocked", List.of()).forGetter(value -> List.copyOf(value.unlocked)),
        PathType.CODEC.optionalFieldOf("primary").forGetter(PathSelection::primary)
    ).apply(instance, (paths, primary) -> new PathSelection(Set.copyOf(paths), primary)));

    public PathSelection {
        unlocked = Set.copyOf(unlocked);
        primary = primary.filter(unlocked::contains);
    }

    public PathSelection unlock(PathType path) {
        var copy = new HashSet<>(unlocked);
        copy.add(path);
        return new PathSelection(copy, primary);
    }

    public PathSelection select(PathType path) {
        if (!unlocked.contains(path)) throw Texts.error("srps.path_selection.text_2");
        return new PathSelection(unlocked, Optional.of(path));
    }

    public PathSelection abandon(PathType path) {
        if (primary.isEmpty() || primary.get() != path) throw Texts.error("srps.path_selection.text_1");
        return new PathSelection(unlocked, Optional.empty());
    }

    public double multiplier(PathType path) {
        return primary.filter(PathType::enabled).map(value -> value == path ? 1.5 : 0.5).orElse(1.0);
    }
}
