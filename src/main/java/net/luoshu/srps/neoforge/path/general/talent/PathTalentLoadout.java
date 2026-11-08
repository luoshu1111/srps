package net.luoshu.srps.neoforge.path.general.talent;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.minecraft.network.codec.StreamCodec;

// 保存逐词条解锁与五槽配置，并迁移旧版单词条存档。
public record PathTalentLoadout(Map<PathType,Entry> paths) {
    public record Slot(AffixType affix,int tier,PathAbilityRule rule) {
        public static final Slot EMPTY=new Slot(AffixType.SPEED,-1);
        public static final Codec<Slot> CODEC=RecordCodecBuilder.create(i -> i.group(
            AffixType.CODEC.fieldOf("affix").forGetter(Slot::affix),
            Codec.intRange(-1,9).fieldOf("tier").forGetter(Slot::tier),
            PathAbilityRule.CODEC.optionalFieldOf("rule",PathAbilityRule.DEFAULT).forGetter(Slot::rule)
        ).apply(i,Slot::new));
        public Slot(AffixType affix,int tier) {this(affix,tier,PathAbilityRule.DEFAULT);}
        public Slot {Objects.requireNonNull(affix);Objects.requireNonNull(rule);rule.validate(affix);if(tier< -1 || tier>9)throw new IllegalArgumentException("Invalid affix tier");}
        public boolean isEmpty() {return tier<0;}
    }
    public record Entry(Map<AffixType,Integer> unlockedAffixes,List<Slot> connections,AffixType primary,boolean legacy) {
        private static final Codec<Entry> CURRENT_CODEC=RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(AffixType.CODEC,Codec.intRange(0,9)).fieldOf("unlocked_affixes").forGetter(Entry::unlockedAffixes),
            Slot.CODEC.listOf().fieldOf("connections").forGetter(Entry::connections)
        ).apply(i,(tiers,slots) -> new Entry(tiers,slots,AffixType.SPEED,false)));
        private static final Codec<Entry> LEGACY_CODEC=RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0,8).fieldOf("unlocked").forGetter(Entry::unlocked),
            Codec.intRange(-1,8).listOf().fieldOf("slots").forGetter(Entry::slots)
        ).apply(i,Entry::new));
        public static final Codec<Entry> CODEC=Codec.either(CURRENT_CODEC,LEGACY_CODEC).xmap(
            value -> value.map(v -> v,v -> v),Either::left);
        public Entry {
            Objects.requireNonNull(primary);
            unlockedAffixes=Map.copyOf(unlockedAffixes);connections=List.copyOf(connections);
            if(connections.size()!=5 || unlockedAffixes.values().stream().anyMatch(v -> v<0 || v>9))
                throw new IllegalArgumentException("Invalid talent loadout");
            for(var slot:connections)if(!slot.isEmpty() && slot.tier()>unlockedAffixes.getOrDefault(slot.affix(),-1))
                throw new IllegalArgumentException("Installed affix is not unlocked");
        }
        public Entry(int unlocked,List<Integer> slots) {
            this(Map.of(AffixType.SPEED,unlocked),slots.stream().map(t -> new Slot(AffixType.SPEED,t)).toList(),AffixType.SPEED,true);
        }
        public int unlocked() {return unlockedAffixes.getOrDefault(primary,0);}
        public List<Integer> slots() {return connections.stream().map(s -> s.affix()==primary?s.tier():-1).toList();}
        public Entry withSlot(int index,int tier) {return withSlot(index,tier<0?Slot.EMPTY:new Slot(primary,tier));}
        public Entry withSlot(int index,Slot slot) {
            var copy=new ArrayList<>(connections);copy.set(index,slot);return new Entry(unlockedAffixes,copy,primary,false);
        }
        public Entry withUnlocked(AffixType affix,int tier) {
            var copy=new EnumMap<AffixType,Integer>(AffixType.class);copy.putAll(unlockedAffixes);copy.put(affix,tier);
            return new Entry(copy,connections,primary,false);
        }
        private Entry forPath(PathType path) {
            var base=PathTalentRules.baseAffix(path);
            var tiers=new EnumMap<AffixType,Integer>(AffixType.class);
            if(legacy)tiers.put(base,unlocked());else tiers.putAll(unlockedAffixes);
            for(var affix:PathTalentRules.specialtyAffixes(path))tiers.putIfAbsent(affix,0);
            return new Entry(tiers,legacy?connections.stream().map(s -> s.isEmpty()?Slot.EMPTY:new Slot(base,s.tier())).toList():connections,base,false);
        }
    }
    public static final Entry EMPTY_ENTRY=new Entry(0,List.of(-1,-1,-1,-1,-1));
    private static final Map<PathType,Entry> EMPTY_ENTRIES=emptyEntries();
    public static final PathTalentLoadout EMPTY=new PathTalentLoadout(Map.of());
    public static final Codec<PathTalentLoadout> CODEC=Codec.unboundedMap(PathType.CODEC,Entry.CODEC).xmap(PathTalentLoadout::new,PathTalentLoadout::paths);
    public static final StreamCodec<ByteBuf,PathTalentLoadout> STREAM_CODEC=new StreamCodec<>() {
        @Override public PathTalentLoadout decode(ByteBuf buffer) {
            var values=new EnumMap<PathType,Entry>(PathType.class);
            for(var path:PathType.values()) {
                var tiers=new EnumMap<AffixType,Integer>(AffixType.class);
                for(var affix:AffixType.values()) {int tier=buffer.readInt();if(tier>=0)tiers.put(affix,tier);else if(tier!= -1)throw new IllegalArgumentException("Invalid unlocked tier");}
                var slots=new ArrayList<Slot>();
                for(int i=0;i<5;i++) {
                    int id=buffer.readInt(),tier=buffer.readInt();
                    if(id<0 || id>=AffixType.values().length)throw new IllegalArgumentException("Invalid affix id");
                    int triggerId=buffer.readInt(),count=buffer.readInt();
                    if(triggerId<0 || triggerId>=PathAbilityRule.Trigger.values().length || count<0 || count>3)
                        throw new IllegalArgumentException("Invalid ability rule");
                    var modifiers=new ArrayList<PathAbilityRule.Modifier>();
                    for(int j=0;j<count;j++) {
                        int modifierId=buffer.readInt();
                        if(modifierId<0 || modifierId>=PathAbilityRule.Modifier.values().length)throw new IllegalArgumentException("Invalid ability modifier");
                        modifiers.add(PathAbilityRule.Modifier.values()[modifierId]);
                    }
                    slots.add(new Slot(AffixType.values()[id],tier,new PathAbilityRule(PathAbilityRule.Trigger.values()[triggerId],modifiers)));
                }
                values.put(path,new Entry(tiers,slots,AffixType.SPEED,false));
            }
            return new PathTalentLoadout(values);
        }
        @Override public void encode(ByteBuf buffer,PathTalentLoadout value) {
            for(var path:PathType.values()) {
                var entry=value.entry(path);
                for(var affix:AffixType.values())buffer.writeInt(entry.unlockedAffixes().getOrDefault(affix,-1));
                for(var slot:entry.connections()) {
                    buffer.writeInt(slot.affix().ordinal());buffer.writeInt(slot.tier());
                    buffer.writeInt(slot.rule().trigger().ordinal());buffer.writeInt(slot.rule().modifiers().size());
                    for(var modifier:slot.rule().modifiers())buffer.writeInt(modifier.ordinal());
                }
            }
        }
    };
    public PathTalentLoadout {
        var copy=new EnumMap<PathType,Entry>(PathType.class);
        paths.forEach((path,entry) -> copy.put(path,entry.forPath(path)));paths=Map.copyOf(copy);
    }
    private static Map<PathType,Entry> emptyEntries() {
        var entries=new EnumMap<PathType,Entry>(PathType.class);
        for(var path:PathType.values())entries.put(path,new Entry(Map.of(),List.of(Slot.EMPTY,Slot.EMPTY,Slot.EMPTY,Slot.EMPTY,Slot.EMPTY),AffixType.SPEED,false).forPath(path));
        return Map.copyOf(entries);
    }
    public Entry entry(PathType path) {return paths.getOrDefault(path,EMPTY_ENTRIES.get(path));}
    public PathTalentLoadout with(PathType path,Entry entry) {
        var copy=new EnumMap<PathType,Entry>(PathType.class);copy.putAll(paths);copy.put(path,entry);return new PathTalentLoadout(copy);
    }
}
