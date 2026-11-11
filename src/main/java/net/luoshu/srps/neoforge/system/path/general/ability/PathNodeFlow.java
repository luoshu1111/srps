package net.luoshu.srps.neoforge.system.path.general.ability;

// 路线编译与参数反馈共用的逐节点数据流状态。
public final class PathNodeFlow {
    public boolean value,ratio,direction,block,position,positionalDirection;
    public PathAbilityDesign.Kind target;
    public int stores;
    public PathNodeFlow copy() {
        var copy=new PathNodeFlow();copy.value=value;copy.ratio=ratio;copy.direction=direction;copy.block=block;copy.position=position;copy.positionalDirection=positionalDirection;copy.target=target;copy.stores=stores;return copy;
    }
}
