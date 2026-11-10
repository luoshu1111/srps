package net.luoshu.srps.neoforge.path.general.ability;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import net.minecraft.util.StringRepresentable;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.minecraft.world.entity.player.Player;

// 定义技能分支触发器、条件修饰器与效果兼容规则。
public record PathAbilityRule(Trigger trigger,List<Modifier> modifiers) {
    public enum Trigger implements StringRepresentable {
        NONE("none","选择触发器"), HIT("hit","造成伤害后"), HURT("hurt","受到伤害后"), MOVE("move","移动");
        public static final List<Trigger> AVAILABLE=List.of(HIT,HURT,MOVE);
        public static final Codec<Trigger> CODEC=StringRepresentable.fromEnum(Trigger::values);
        private final String id,name;
        Trigger(String id,String name) {this.id=id;this.name=name;}
        @Override public String getSerializedName() {return id;}
        public String displayName() {return name;}
        public PathType exclusivePath() {return this==MOVE?PathType.TRAILBLAZE:null;}
        public boolean available(PathType path) {return AVAILABLE.contains(this) && (exclusivePath()==null || exclusivePath()==path);}
    }
    public enum Modifier implements StringRepresentable {
        SNEAKING("sneaking","下蹲"), LOW_HEALTH("low_health","生命≤50%");
        public static final List<Modifier> AVAILABLE=List.of(SNEAKING,LOW_HEALTH);
        public static final Codec<Modifier> CODEC=StringRepresentable.fromEnum(Modifier::values);
        private final String id,name;
        Modifier(String id,String name) {this.id=id;this.name=name;}
        @Override public String getSerializedName() {return id;}
        public String displayName() {return name;}
        public boolean matches(Player player) {
            return switch(this) {
                case SNEAKING -> player.isShiftKeyDown();
                case LOW_HEALTH -> player.getHealth()<=player.getMaxHealth()*.5f;
            };
        }
    }
    public static final PathAbilityRule DEFAULT=new PathAbilityRule(Trigger.NONE,List.of());
    public static final Codec<PathAbilityRule> CODEC=RecordCodecBuilder.create(i -> i.group(
        Trigger.CODEC.fieldOf("trigger").forGetter(PathAbilityRule::trigger),
        Modifier.CODEC.sizeLimitedListOf(2).fieldOf("modifiers").forGetter(PathAbilityRule::modifiers)
    ).apply(i,PathAbilityRule::new));
    public PathAbilityRule {
        Objects.requireNonNull(trigger);modifiers=List.copyOf(modifiers);
        if(modifiers.size()>2 || new HashSet<>(modifiers).size()!=modifiers.size())
            throw new IllegalArgumentException("每条分支至多两个不重复修饰器");
        if(trigger==Trigger.NONE && !modifiers.isEmpty())throw new IllegalArgumentException("请先选择触发器");
    }
    public boolean matches(Player player) {return modifiers.stream().allMatch(m -> m.matches(player));}
    public void validateAvailable(PathType path) {
        validateAvailable();
        if(trigger!=Trigger.NONE && !trigger.available(path))throw new IllegalArgumentException("此触发器属于其他命途");
    }
    public void validateAvailable() {
        if(!equals(DEFAULT) && (!Trigger.AVAILABLE.contains(trigger) || !Modifier.AVAILABLE.containsAll(modifiers)))
            throw new IllegalArgumentException("触发器或条件尚未开放");
    }
    public PathAbilityRule toggle(Modifier modifier) {
        var copy=new java.util.ArrayList<>(modifiers);
        if(!copy.remove(modifier))copy.add(modifier);
        return new PathAbilityRule(trigger,copy);
    }
    public String summary() {
        return trigger.displayName()+(modifiers.isEmpty()?" · 无条件":" → "+String.join(" + ",modifiers.stream().map(Modifier::displayName).toList()));
    }
}
