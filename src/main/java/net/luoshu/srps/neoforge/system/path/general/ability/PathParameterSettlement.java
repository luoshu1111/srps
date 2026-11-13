package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import net.luoshu.srps.neoforge.system.path.general.PathDefinition;

// 每次接口激活独立累计参数，所有同步与延迟分支结束后仅结算一次。
public final class PathParameterSettlement {
    private final List<PathDefinition.Parameter> parameters;
    private final double[] totals;
    private final BiConsumer<PathDefinition.Parameter,Double> finish;
    private int pending=1;
    public PathParameterSettlement(List<PathDefinition.Parameter> parameters,BiConsumer<PathDefinition.Parameter,Double> finish) {
        this(parameters,0,finish);
    }
    public PathParameterSettlement(List<PathDefinition.Parameter> parameters,long level,BiConsumer<PathDefinition.Parameter,Double> finish) {
        this.parameters=List.copyOf(parameters);this.finish=Objects.requireNonNull(finish);totals=new double[parameters.size()];
        for(int i=0;i<totals.length;i++)totals[i]=parameters.get(i).sourcePoints(level);
    }
    public void passed(PathAbilityDesign.Node node) {
        if(pending==0)throw new IllegalStateException("接口已经结算");
        for(int i=0;i<totals.length;i++) {
            double points=parameters.get(i).contribution().applyAsDouble(node);
            if(!Double.isFinite(points) || points<0 || !Double.isFinite(totals[i]+points))throw new IllegalArgumentException("节点参数点数无效");
            totals[i]+=points;
        }
    }
    public void retain() {if(pending==0)throw new IllegalStateException("接口已经结算");pending++;}
    public void release() {
        if(pending==0)throw new IllegalStateException("接口重复结算");
        if(--pending==0)for(int i=0;i<totals.length;i++)if(totals[i]>0)finish.accept(parameters.get(i),totals[i]);
    }
}
