package net.luoshu.srps.neoforge.path.general.ability;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Objects;
import net.minecraft.util.StringRepresentable;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.minecraft.world.entity.player.Player;

// 保存接口触发器与共用判定节点的参数。
public record PathAbilityRule(Trigger trigger,List<Condition> modifiers) {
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
    public record Condition(PathAbilityDesign.Kind kind,int preset) {
        public static final List<PathAbilityDesign.Kind> AVAILABLE=PathAbilityDesign.Kind.AVAILABLE.stream().filter(PathAbilityDesign.Kind::judgment).toList();
        public static final Codec<Condition> CODEC=RecordCodecBuilder.create(i -> i.group(
            PathAbilityDesign.Kind.CODEC.validate(kind -> kind.judgment()?com.mojang.serialization.DataResult.success(kind)
                :com.mojang.serialization.DataResult.error(() -> "此节点不是判定节点")).fieldOf("kind").forGetter(Condition::kind),
            Codec.intRange(0,1).fieldOf("preset").forGetter(Condition::preset)
        ).apply(i,Condition::new));
        public Condition {
            Objects.requireNonNull(kind);
            if(!kind.judgment())throw new IllegalArgumentException("此节点不是判定节点");
            new PathAbilityDesign.Node("condition",kind,0,0,preset);
        }
        public Condition(PathAbilityDesign.Kind kind) {this(kind,0);}
        public PathAbilityDesign.Node node() {return new PathAbilityDesign.Node("condition",kind,0,0,preset);}
        public String displayName() {return node().label();}
        public boolean matches(boolean state) {return preset==0?state:!state;}
        public boolean matches(Player player) {
            return matches(switch(kind) {
                case SNEAKING -> player.isShiftKeyDown();
                case SPRINTING -> player.isSprinting();
                case JUMPING -> PathAbilityMovement.jumping(player);
                default -> throw new IllegalArgumentException("此节点不是判定节点");
            });
        }
    }
    public static final PathAbilityRule DEFAULT=new PathAbilityRule(Trigger.NONE,List.of());
    public static final Codec<PathAbilityRule> CODEC=RecordCodecBuilder.create(i -> i.group(
        Trigger.CODEC.fieldOf("trigger").forGetter(PathAbilityRule::trigger),
        Condition.CODEC.sizeLimitedListOf(3).fieldOf("modifiers").forGetter(PathAbilityRule::modifiers)
    ).apply(i,PathAbilityRule::new));
    public PathAbilityRule {
        Objects.requireNonNull(trigger);modifiers=List.copyOf(modifiers);
        if(modifiers.size()>3 || modifiers.stream().map(Condition::kind).distinct().count()!=modifiers.size())
            throw new IllegalArgumentException("每条分支至多三个不重复判定");
        if(trigger==Trigger.NONE && !modifiers.isEmpty())throw new IllegalArgumentException("请先选择触发器");
    }
    public boolean matches(Player player) {return modifiers.stream().allMatch(m -> m.matches(player));}
    public PathAbilityRule withCondition(Condition condition) {
        var next=new java.util.ArrayList<>(modifiers);
        for(int i=0;i<next.size();i++)if(next.get(i).kind()==condition.kind()) {
            next.set(i,condition);return new PathAbilityRule(trigger,next);
        }
        next.add(condition);return new PathAbilityRule(trigger,next);
    }
    public void validateAvailable(PathType path) {
        validateAvailable();
        if(trigger!=Trigger.NONE && !trigger.available(path))throw new IllegalArgumentException("此触发器属于其他命途");
    }
    public void validateAvailable() {
        if(!equals(DEFAULT) && (!Trigger.AVAILABLE.contains(trigger) || modifiers.stream().anyMatch(c -> !Condition.AVAILABLE.contains(c.kind()))))
            throw new IllegalArgumentException("触发器或条件尚未开放");
    }
    public String summary() {
        return trigger.displayName()+(modifiers.isEmpty()?" · 无条件":" → "+String.join(" + ",modifiers.stream().map(Condition::displayName).toList()));
    }
}
