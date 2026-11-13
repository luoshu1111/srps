package net.luoshu.srps.neoforge.system.path.abundance;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

// 持久化侵蚀点数与服务端到期时刻，不依赖状态效果。
public record ErosionState(double points,long expires) {
    public static final double MAX_POINTS=1000;
    public static final ErosionState EMPTY=new ErosionState(0,0);
    public static final Codec<ErosionState> CODEC=RecordCodecBuilder.create(instance -> instance.group(
        Codec.doubleRange(0,MAX_POINTS).validate(value -> Double.isFinite(value)?com.mojang.serialization.DataResult.success(value)
            :com.mojang.serialization.DataResult.error(() -> "侵蚀点数必须有限")).fieldOf("points").forGetter(ErosionState::points),
        Codec.LONG.validate(value -> value>=0?com.mojang.serialization.DataResult.success(value)
            :com.mojang.serialization.DataResult.error(() -> "侵蚀到期时间不能为负")).fieldOf("expires").forGetter(ErosionState::expires)
    ).apply(instance,ErosionState::new));
    public ErosionState {
        if(!Double.isFinite(points) || points<0 || points>MAX_POINTS || expires<0)throw new IllegalArgumentException("侵蚀状态无效");
    }
    public ErosionState at(long now) {return expires<=now || points==0?EMPTY:this;}
    public long remaining(long now) {return Math.max(0,expires-now);}
}
