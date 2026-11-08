package net.luoshu.srps.neoforge.path.general.data;

import net.luoshu.srps.neoforge.path.general.progression.PathGrowth;
import net.luoshu.srps.neoforge.path.general.PathType;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.network.codec.StreamCodec;

// 保存九命途独立进度、通用虚数能及技能树开启状态。
public record PathState(Map<PathType, PathProgress> paths, double imaginaryEnergy,
                        double baseMaxImaginaryEnergy, PathSelection selection) {
    public static final double DEFAULT_MAX_IMAGINARY_ENERGY = 500;
    public static final PathState EMPTY = new PathState(Map.of(), 0, DEFAULT_MAX_IMAGINARY_ENERGY, PathSelection.EMPTY);

    private static final Codec<Double> ENERGY_CODEC = Codec.DOUBLE.validate(value ->
        Double.isFinite(value) && value >= 0 ? DataResult.success(value)
            : DataResult.error(() -> "Imaginary energy must be finite and non-negative"));

    private static final Codec<PathState> CURRENT_CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.unboundedMap(PathType.CODEC, PathProgress.CODEC).fieldOf("paths").forGetter(PathState::paths),
        ENERGY_CODEC.optionalFieldOf("imaginary_energy", 0.0).forGetter(PathState::imaginaryEnergy),
        ENERGY_CODEC.optionalFieldOf("max_imaginary_energy", DEFAULT_MAX_IMAGINARY_ENERGY)
            .forGetter(PathState::baseMaxImaginaryEnergy),
        PathSelection.CODEC.optionalFieldOf("selection", PathSelection.EMPTY).forGetter(PathState::selection)
    ).apply(instance, PathState::new));

    public static final Codec<PathState> CODEC = Codec.either(CURRENT_CODEC, PathProgress.CODEC).xmap(
        value -> value.map(state -> state, progress -> EMPTY), Either::left);

    public static final StreamCodec<ByteBuf, PathState> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public PathState decode(ByteBuf buffer) {
            var paths = new EnumMap<PathType, PathProgress>(PathType.class);
            for (PathType path : PathType.values()) {
                paths.put(path, PathProgress.STREAM_CODEC.decode(buffer));
            }
            double energy = buffer.readDouble();
            double maximum = buffer.readDouble();
            int mask = buffer.readInt();
            int main = buffer.readInt();
            var unlocked = new java.util.HashSet<PathType>();
            for (PathType path : PathType.values()) {
                if ((mask & (1 << path.ordinal())) != 0) unlocked.add(path);
            }
            if (main < -1 || main >= PathType.values().length) throw new IllegalArgumentException("Invalid primary path");
            return new PathState(paths, energy, maximum, new PathSelection(unlocked,
                main == -1 ? Optional.empty() : Optional.of(PathType.values()[main])));
        }

        @Override
        public void encode(ByteBuf buffer, PathState state) {
            for (PathType path : PathType.values()) {
                PathProgress.STREAM_CODEC.encode(buffer, state.progress(path));
            }
            buffer.writeDouble(state.imaginaryEnergy);
            buffer.writeDouble(state.baseMaxImaginaryEnergy);
            int mask = 0;
            for (PathType path : state.selection.unlocked()) mask |= 1 << path.ordinal();
            buffer.writeInt(mask);
            buffer.writeInt(state.selection.primary().map(PathType::ordinal).orElse(-1));
        }
    };

    public PathState {
        Objects.requireNonNull(paths);
        Objects.requireNonNull(selection);
        validateEnergy(imaginaryEnergy);
        validateEnergy(baseMaxImaginaryEnergy);
        var copy = new EnumMap<PathType, PathProgress>(PathType.class);
        for (PathType path : PathType.values()) {
            copy.put(path, Objects.requireNonNull(paths.getOrDefault(path, PathProgress.EMPTY)));
        }
        paths = Collections.unmodifiableMap(copy);
        imaginaryEnergy = Math.min(imaginaryEnergy, baseMaxImaginaryEnergy + PathGrowth.energyBonus(paths, selection));
    }

    public PathProgress progress(PathType path) {
        return paths.get(Objects.requireNonNull(path));
    }

    public PathState withProgress(PathType path, PathProgress progress) {
        var copy = new EnumMap<>(paths);
        copy.put(Objects.requireNonNull(path), Objects.requireNonNull(progress));
        return new PathState(copy, imaginaryEnergy, baseMaxImaginaryEnergy, selection);
    }

    public PathState withImaginaryEnergy(double amount) {
        validateEnergy(amount);
        if (amount > maxImaginaryEnergy()) {
            throw new IllegalArgumentException("Imaginary energy exceeds its maximum");
        }
        return new PathState(paths, amount, baseMaxImaginaryEnergy, selection);
    }

    public PathState withMaxImaginaryEnergy(double maximum) {
        return new PathState(paths, imaginaryEnergy, maximum, selection);
    }

    public PathState withSelection(PathSelection value) {
        return new PathState(paths, imaginaryEnergy, baseMaxImaginaryEnergy, value);
    }

    public double maxImaginaryEnergy() {
        return baseMaxImaginaryEnergy + PathGrowth.energyBonus(paths, selection);
    }

    private static void validateEnergy(double value) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException("Imaginary energy must be finite and non-negative");
        }
    }
}
