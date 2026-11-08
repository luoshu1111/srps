package net.luoshu.srps.neoforge.path.propagation;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

// 将卵位置和遗传数据保存在维度存档，母体离开后仍可孵化。
public final class EggInheritanceStore extends SavedData {
    public record Brood(InheritedGenes genes,boolean extra) {}
    private final Map<Long,Brood> eggs=new HashMap<>();
    public static EggInheritanceStore get(ServerLevel level) {return level.getDataStorage().computeIfAbsent(new Factory<>(EggInheritanceStore::new,EggInheritanceStore::load),"srps_egg_inheritance");}
    public Brood get(BlockPos pos) {return eggs.get(pos.asLong());}
    public void put(BlockPos pos,InheritedGenes genes,boolean extra) {eggs.put(pos.asLong(),new Brood(genes,extra));setDirty();}
    public void remove(BlockPos pos) {if(eggs.remove(pos.asLong())!=null)setDirty();}
    public static EggInheritanceStore load(CompoundTag tag,HolderLookup.Provider provider) {
        var data=new EggInheritanceStore();
        for(var value:tag.getList("eggs",Tag.TAG_COMPOUND)) {
            var entry=(CompoundTag)value;var genes=InheritedGenes.CODEC.parse(NbtOps.INSTANCE,entry.get("genes")).result().orElse(InheritedGenes.EMPTY);
            data.eggs.put(entry.getLong("pos"),new Brood(genes,entry.getBoolean("extra")));
        }
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider provider) {
        var values=new ListTag();
        eggs.forEach((pos,brood) -> {var entry=new CompoundTag();entry.putLong("pos",pos);entry.putBoolean("extra",brood.extra());entry.put("genes",InheritedGenes.CODEC.encodeStart(NbtOps.INSTANCE,brood.genes()).getOrThrow());values.add(entry);});
        tag.put("eggs",values);return tag;
    }
}
