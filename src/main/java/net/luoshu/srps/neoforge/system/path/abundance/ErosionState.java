package net.luoshu.srps.neoforge.system.path.abundance;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record ErosionState(double points,long expires,boolean terminal,double workload,long updated,double multiplier,double levelBase) {
    public static final double MAX_POINTS=1000;
    public static final double MAX_LEVEL_BASE=200;
    public static final double MAX_WORKLOAD=1e9;
    public static final double MAX_MULTIPLIER=1e6;
    public static final ErosionState EMPTY=new ErosionState(0,0);
    private static Codec<Double> finite(double max) {
        return Codec.doubleRange(0,max).validate(value -> Double.isFinite(value)?com.mojang.serialization.DataResult.success(value)
            :com.mojang.serialization.DataResult.error(() -> "srps.erosion_state.text_4"));
    }
    private static final Codec<Long> TIME=Codec.LONG.validate(value -> value>=0?com.mojang.serialization.DataResult.success(value)
        :com.mojang.serialization.DataResult.error(() -> "srps.erosion_state.text_3"));
    public static final Codec<ErosionState> CODEC=RecordCodecBuilder.create(instance -> instance.group(
        finite(MAX_POINTS).fieldOf("points").forGetter(ErosionState::points),
        TIME.fieldOf("expires").forGetter(ErosionState::expires),
        Codec.BOOL.optionalFieldOf("terminal",false).forGetter(ErosionState::terminal),
        finite(MAX_WORKLOAD).optionalFieldOf("workload",0.0).forGetter(ErosionState::workload),
        TIME.optionalFieldOf("updated",0L).forGetter(ErosionState::updated),
        finite(MAX_MULTIPLIER).optionalFieldOf("multiplier",1.0).forGetter(ErosionState::multiplier),
        finite(MAX_LEVEL_BASE).optionalFieldOf("level_base").forGetter(state -> java.util.Optional.of(state.levelBase()))
    ).apply(instance,(points,expires,terminal,workload,updated,multiplier,base) ->
        new ErosionState(points,expires,terminal,base.isPresent()?workload:0,updated,multiplier,base.orElse(0.0))));
    public ErosionState {
        if(!Double.isFinite(points) || points<0 || points>MAX_POINTS || expires<0 || !Double.isFinite(workload)
            || workload<0 || workload>MAX_WORKLOAD || updated<0 || !Double.isFinite(multiplier) || multiplier<0 || multiplier>MAX_MULTIPLIER || !Double.isFinite(levelBase) || levelBase<0 || levelBase>MAX_LEVEL_BASE)
            throw Texts.error("srps.erosion_state.text_2");
        if(terminal && points==0)throw Texts.error("srps.erosion_state.text_1");
    }
    public ErosionState(double points,long expires,boolean terminal,double workload,long updated,double multiplier) {this(points,expires,terminal,workload,updated,multiplier,0);}
    public ErosionState(double points,long expires) {this(points,expires,false);}
    public ErosionState(double points,long expires,boolean terminal) {this(points,expires,terminal,0,0,1);}
    public ErosionState withLevel(long level) {
        double base=AbundanceErosion.fixedBase(level);
        if(base==levelBase)return this;
        double total=Math.min(MAX_POINTS,points+base-levelBase);
        return new ErosionState(total,expires,terminal || total>=MAX_POINTS,workload,updated,multiplier,base);
    }
    public ErosionState at(long now) {return this;}
    public double activePoints(long now) {return terminal || expires>now?points:levelBase;}
    public double workloadAt(long now) {return workload*Math.exp(-Math.max(0,now-updated)/1200.0);}
    public long remaining(long now) {return terminal?Long.MAX_VALUE:Math.max(0,expires-now);}
    public ErosionState withMultiplier(double value) {return new ErosionState(points,expires,terminal,workload,updated,value,levelBase);}
}
