package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.system.path.general.ability.PathNodeType;
import com.mojang.serialization.Codec;
import java.util.List;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule.Trigger;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule.ChangeDirection;

// 注册触发器归属、事件参数、说明与独立的配置约束。
public final class SrpsTriggers {
    private SrpsTriggers() {}
    public static void bootstrap() {}
    public static final Trigger<Boolean> NONE=none();
    public static final Trigger<Boolean> HIT=hit();
    public static final Trigger<Boolean> HURT=hurt();
    public static final Trigger<Boolean> MOVE=move();
    public static final Trigger<ChangeDirection> HEALTH_CHANGE=healthChange();
    public static final Trigger<Boolean> BLOCK_INTERACT=block("block_interact","方块互动","主手右键方块时触发");
    public static final Trigger<Boolean> BLOCK_BREAK=block("block_break","方块破坏","破坏方块时触发");
    public static final Trigger<Boolean> BLOCK_PLACE=block("block_place","方块放置","放置方块时触发");

    private static Trigger<Boolean> block(String id,String label,String summary) {
        return Trigger.register(new Trigger<>(id,label,null,List.of(new Trigger.Parameter("position","位置",PathNodeType.ValueType.POSITION),
            new Trigger.Parameter("block","方块",PathNodeType.ValueType.BLOCK)),summary,List.of(),Codec.BOOL.optionalFieldOf("parameters",false),false,p -> !p,(p,v) -> v==1,new Trigger.Group("block","方块")));
    }

    private static Trigger<Boolean> basic(String id,String label,PathType owner,String value,String entity,String summary,List<String> details) {
        return Trigger.register(new Trigger<>(id,label,owner,value==null?List.of():List.of(new Trigger.Parameter("event_value",value,PathNodeType.ValueType.NUMBER),new Trigger.Parameter("event_entity",entity,PathNodeType.ValueType.ENTITY)),summary,details,Codec.BOOL,false,p -> !p,(p,v) -> Double.isFinite(v) && v>0));
    }
    private static Trigger<Boolean> none() {return basic("none","选择触发器",null,null,null,"点击选择触发器",List.of());}
    private static Trigger<Boolean> hit() {return basic("hit","造成伤害后",null,"伤害","对方","造成实际伤害后触发",List.of());}
    private static Trigger<Boolean> hurt() {return basic("hurt","受到伤害后",null,"伤害","对方","受到实际伤害后触发",List.of("伤害来源是生物时提供对方"));}
    private static Trigger<Boolean> move() {return Trigger.register(new Trigger<>("move","移动",SrpsPaths.TRAILBLAZE,List.of(new Trigger.Parameter("motion_speed","运动速度",PathNodeType.ValueType.NUMBER),new Trigger.Parameter("motion_direction","运动方向",PathNodeType.ValueType.VECTOR)),"实际移动时触发，每刻合并一次",List.of("开拓专属","步行、击退、下落、滑翔和乘坐均可触发","传送、原地转向和受阻不触发"),Codec.BOOL,false,p -> !p,(p,v) -> Double.isFinite(v) && v>0));}
    private static Trigger<ChangeDirection> healthChange() {
        return Trigger.register(new Trigger<>("health_change","血量变动",SrpsPaths.ABUNDANCE,List.of(new Trigger.Parameter("event_value","变动数值",PathNodeType.ValueType.NUMBER),new Trigger.Parameter("event_entity","任何生物",PathNodeType.ValueType.ENTITY)),"自身血量实际增加后触发，方向锁定正向",
            List.of("丰饶专属","任何生物为自身，数值为实际血量增量"),ChangeDirection.CODEC.optionalFieldOf("change_direction",ChangeDirection.POSITIVE),ChangeDirection.POSITIVE,
            direction -> direction==ChangeDirection.POSITIVE,ChangeDirection::matches));
    }
}
