package net.luoshu.srps.neoforge.path.general.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.codec.StreamCodec;
import io.netty.buffer.ByteBuf;
import java.math.BigDecimal;

// 命途点数余额与独立等级，消费命途点数不会降低等级。
public record PathProgress(double pathExp, long level) {
    public static final PathProgress EMPTY = new PathProgress(0, 0);
    public static final long MAX_LEVEL = 100;
    public static final double MAX_PATH_EXP = Integer.MAX_VALUE;

    private static final Codec<Double> POINTS_CODEC = Codec.DOUBLE.validate(value ->
        Double.isFinite(value) && value >= 0 && value <= MAX_PATH_EXP ? DataResult.success(value)
            : DataResult.error(() -> "path_exp is outside the supported range"));

    public static final Codec<PathProgress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        POINTS_CODEC.fieldOf("path_exp").forGetter(PathProgress::pathExp),
        Codec.LONG.validate(value -> value >= 0 && value <= 46340 ? DataResult.success(value)
            : DataResult.error(() -> "level is outside the supported range"))
            .xmap(value -> Math.min(value, MAX_LEVEL), value -> value).optionalFieldOf("level", 0L).forGetter(PathProgress::level)
    ).apply(instance, PathProgress::new));

    public static final StreamCodec<ByteBuf, PathProgress> STREAM_CODEC =
        new StreamCodec<>() {
            @Override
            public PathProgress decode(ByteBuf buffer) { return new PathProgress(buffer.readDouble(), buffer.readLong()); }
            @Override
            public void encode(ByteBuf buffer, PathProgress progress) { buffer.writeDouble(progress.pathExp()); buffer.writeLong(progress.level()); }
        };

    public PathProgress(double pathExp) { this(pathExp, 0); }

    public PathProgress {
        if (!Double.isFinite(pathExp) || pathExp < 0 || pathExp > MAX_PATH_EXP) {
            throw new IllegalArgumentException("path_exp is outside the supported range");
        }
        if (level < 0 || level > MAX_LEVEL) throw new IllegalArgumentException("level is outside the supported range");
    }

    public PathProgress withLevel(long level) { return new PathProgress(pathExp, level); }

    public PathProgress add(double amount) {
        if (!Double.isFinite(amount)) throw new IllegalArgumentException("amount must be finite");
        return new PathProgress(BigDecimal.valueOf(pathExp).add(BigDecimal.valueOf(amount)).doubleValue(), level);
    }

    public static PathProgress fromLevel(long level) {
        if (level < 0 || level > MAX_LEVEL) {
            throw new IllegalArgumentException("level is outside the supported range");
        }
        return new PathProgress(0, level);
    }
}
