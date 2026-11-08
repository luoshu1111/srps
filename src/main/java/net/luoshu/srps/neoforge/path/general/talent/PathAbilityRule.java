package net.luoshu.srps.neoforge.path.general.talent;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.player.Player;

// 定义技能分支触发器、条件修饰器与效果兼容规则。
public record PathAbilityRule(Trigger trigger,List<Modifier> modifiers) {
    public enum Trigger implements StringRepresentable {
        PATH("path","命途检测"), SPRINT("sprint","疾跑"), HIT("hit","造成伤害后"), HURT("hurt","受到伤害后");
        public static final Codec<Trigger> CODEC=StringRepresentable.fromEnum(Trigger::values);
        private final String id,name;
        Trigger(String id,String name) {this.id=id;this.name=name;}
        @Override public String getSerializedName() {return id;}
        public String displayName() {return name;}
    }
    public enum Modifier implements StringRepresentable {
        SNEAKING("sneaking","下蹲"), LOW_HEALTH("low_health","生命≤50%"),
        GROUNDED("grounded","地面"), AIRBORNE("airborne","空中"),
        IN_WATER("in_water","水中"), DRY("dry","离水");
        public static final Codec<Modifier> CODEC=StringRepresentable.fromEnum(Modifier::values);
        private final String id,name;
        Modifier(String id,String name) {this.id=id;this.name=name;}
        @Override public String getSerializedName() {return id;}
        public String displayName() {return name;}
        public boolean matches(Player player) {
            return switch(this) {
                case SNEAKING -> player.isShiftKeyDown();
                case LOW_HEALTH -> player.getHealth()<=player.getMaxHealth()*.5f;
                case GROUNDED -> player.onGround();
                case AIRBORNE -> !player.onGround();
                case IN_WATER -> player.isInWater();
                case DRY -> !player.isInWater();
            };
        }
    }
    public static final PathAbilityRule DEFAULT=new PathAbilityRule(Trigger.PATH,List.of());
    public static final Codec<PathAbilityRule> CODEC=RecordCodecBuilder.create(i -> i.group(
        Trigger.CODEC.optionalFieldOf("trigger",Trigger.PATH).forGetter(PathAbilityRule::trigger),
        Modifier.CODEC.sizeLimitedListOf(3).optionalFieldOf("modifiers",List.of()).forGetter(PathAbilityRule::modifiers)
    ).apply(i,PathAbilityRule::new));
    public PathAbilityRule {
        Objects.requireNonNull(trigger);modifiers=List.copyOf(modifiers);
        if(modifiers.size()>3 || new HashSet<>(modifiers).size()!=modifiers.size())
            throw new IllegalArgumentException("每条分支至多三个不重复修饰器");
        if(modifiers.contains(Modifier.GROUNDED) && modifiers.contains(Modifier.AIRBORNE)
            || modifiers.contains(Modifier.IN_WATER) && modifiers.contains(Modifier.DRY)
            || trigger==Trigger.SPRINT && modifiers.contains(Modifier.SNEAKING))
            throw new IllegalArgumentException("修饰器条件互斥，无法连接");
    }
    public void validate(AffixType affix) {
        if(affix.exclusive() && !equals(DEFAULT))
            throw new IllegalArgumentException("专有词条依赖命途机制，仅支持原始命途检测且不附加修饰器");
    }
    public boolean matches(Player player) {return modifiers.stream().allMatch(m -> m.matches(player));}
    public PathAbilityRule toggle(Modifier modifier) {
        var copy=new java.util.ArrayList<>(modifiers);
        if(!copy.remove(modifier))copy.add(modifier);
        return new PathAbilityRule(trigger,copy);
    }
    public String summary() {
        return trigger.displayName()+(modifiers.isEmpty()?" · 无条件":" → "+String.join(" + ",modifiers.stream().map(Modifier::displayName).toList()));
    }
}
