package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.system.path.general.ability.PathNodeType;
import com.mojang.serialization.Codec;
import java.util.List;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule.Trigger;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityRule.ChangeDirection;

public final class SrpsTriggers {
    private SrpsTriggers() {}
    public static void bootstrap() {}
    public static final Trigger<Boolean> NONE=none();
    public static final Trigger<Boolean> HIT=hit();
    public static final Trigger<Boolean> MARKED_HIT=basic("hit_marked_entity","srps.hunt.hit",SrpsPaths.HUNT,"srps.hunt.stacks","srps.parameter.entities","srps.hunt.hit.summary",List.of("srps.hunt.hit.example"));
    public static final Trigger<Boolean> HURT=hurt();
    public static final Trigger<Boolean> MOVE=move();
    public static final Trigger<ChangeDirection> HEALTH_CHANGE=healthChange();
    public static final Trigger<Boolean> BLOCK_INTERACT=block("block_interact","srps.srps_triggers.text_26","srps.srps_triggers.text_25",List.of("srps.trigger.block_interact.usage","srps.trigger.block_interact.example"));
    public static final Trigger<Boolean> BLOCK_BREAK=block("block_break","srps.srps_triggers.text_24","srps.srps_triggers.text_23",List.of("srps.trigger.block_break.usage","srps.trigger.block_break.example"));
    public static final Trigger<Boolean> BLOCK_PLACE=block("block_place","srps.srps_triggers.text_22","srps.srps_triggers.text_21",List.of("srps.trigger.block_place.usage","srps.trigger.block_place.example"));

    public static final Trigger<Boolean> ENTITY_DEATH=Trigger.register(new Trigger<>("entity_death","srps.trigger.entity_death.name",SrpsPaths.ELATION,
        List.of(new Trigger.Parameter("event_value","srps.trigger.entity_death.count",PathNodeType.ValueType.NUMBER),
            new Trigger.Parameter("event_entity","srps.trigger.entity_death.entity",PathNodeType.ValueType.ENTITY)),
        "srps.trigger.entity_death.summary",List.of("srps.trigger.entity_death.usage","srps.trigger.entity_death.example"),
        Codec.BOOL,false,p -> !p,(p,v) -> v==1));

    public static final Trigger<Boolean> IMAGINARY_ENERGY_HIT=Trigger.register(new Trigger<>("imaginary_energy_hit",
        "srps.trigger.imaginary_energy_hit.name",null,List.of(
            new Trigger.Parameter("position","srps.parameter.position",PathNodeType.ValueType.POSITION),
            new Trigger.Parameter("event_entity","srps.trigger.imaginary_energy_hit.entity",PathNodeType.ValueType.ENTITY),
            Trigger.Parameter.IMAGINARY_ENERGY),
        "srps.trigger.imaginary_energy_hit.summary",
        List.of("srps.trigger.imaginary_energy_hit.usage","srps.trigger.imaginary_energy_hit.example"),
        Codec.BOOL.optionalFieldOf("parameters",false),false,p -> !p,(p,value) -> Double.isFinite(value) && value>=0,
        new Trigger.Group("imaginary_energy_hit","srps.trigger.imaginary_energy_hit.name"),false,Trigger.Origin.IMAGINARY_ENERGY));

    private static Trigger<Boolean> block(String id,String label,String summary,List<String> details) {
        return Trigger.register(new Trigger<>(id,label,null,List.of(new Trigger.Parameter("position","srps.parameter.position",PathNodeType.ValueType.POSITION),
            new Trigger.Parameter("block","srps.parameter.block",PathNodeType.ValueType.BLOCK)),summary,details,Codec.BOOL.optionalFieldOf("parameters",false),false,p -> !p,(p,v) -> v==1,new Trigger.Group("block","srps.parameter.block")));
    }

    private static Trigger<Boolean> basic(String id,String label,PathType owner,String value,String entity,String summary,List<String> details) {
        return Trigger.register(new Trigger<>(id,label,owner,value==null?List.of():List.of(new Trigger.Parameter("event_value",value,PathNodeType.ValueType.NUMBER),new Trigger.Parameter("event_entity",entity,PathNodeType.ValueType.ENTITY)),summary,details,Codec.BOOL,false,p -> !p,(p,v) -> Double.isFinite(v) && v>0));
    }
    private static Trigger<Boolean> none() {return basic("none","srps.srps_triggers.text_20",null,null,null,"srps.srps_triggers.text_19",List.of());}
    private static Trigger<Boolean> hit() {return basic("hit","srps.srps_triggers.text_18",null,"srps.srps_triggers.text_15","srps.srps_triggers.text_14","srps.srps_triggers.text_17",List.of("srps.trigger.hit.usage","srps.trigger.hit.example"));}
    private static Trigger<Boolean> hurt() {return basic("hurt","srps.srps_triggers.text_16",null,"srps.srps_triggers.text_15","srps.srps_triggers.text_14","srps.srps_triggers.text_13",List.of("srps.trigger.hurt.usage","srps.trigger.hurt.example"));}
    private static Trigger<Boolean> move() {return Trigger.register(new Trigger<>("move","srps.srps_triggers.text_11",SrpsPaths.TRAILBLAZE,List.of(new Trigger.Parameter("motion_speed","srps.srps_triggers.text_10",PathNodeType.ValueType.NUMBER),new Trigger.Parameter("motion_direction","srps.srps_triggers.text_9",PathNodeType.ValueType.VECTOR)),"srps.srps_triggers.text_8",List.of("srps.trigger.move.usage","srps.trigger.move.example"),Codec.BOOL,false,p -> !p,(p,v) -> Double.isFinite(v) && v>0));}
    private static Trigger<ChangeDirection> healthChange() {
        return Trigger.register(new Trigger<>("health_change","srps.srps_paths.text_73",SrpsPaths.ABUNDANCE,List.of(new Trigger.Parameter("event_value","srps.srps_triggers.text_4",PathNodeType.ValueType.NUMBER),new Trigger.Parameter("event_entity","srps.parameter.entities",PathNodeType.ValueType.ENTITY)),"srps.srps_triggers.text_3",
            List.of("srps.trigger.health_change.usage","srps.trigger.health_change.example"),ChangeDirection.CODEC.optionalFieldOf("change_direction",ChangeDirection.POSITIVE),ChangeDirection.POSITIVE,
            direction -> direction==ChangeDirection.POSITIVE,ChangeDirection::matches));
    }
}
