package net.luoshu.srps.neoforge.entity.misc;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

public final class AmberFormationIndex {
    private final Map<Long,Set<AmberCrystalEntity>> chunks=new HashMap<>();

    record Area(int minX,int minZ,int maxX,int maxZ) {
        Area(AABB box) {
            this(Mth.floor(box.minX)>>4,Mth.floor(box.minZ)>>4,Mth.floor(box.maxX)>>4,Mth.floor(box.maxZ)>>4);
        }
    }

    void update(AmberCrystalEntity entity,Area before,Area after) {
        if(Objects.equals(before,after))return;
        if(before!=null)for(int x=before.minX;x<=before.maxX;x++)for(int z=before.minZ;z<=before.maxZ;z++) {
            long key=ChunkPos.asLong(x,z);
            var bucket=chunks.get(key);
            bucket.remove(entity);
            if(bucket.isEmpty())chunks.remove(key);
        }
        if(after!=null)for(int x=after.minX;x<=after.maxX;x++)for(int z=after.minZ;z<=after.maxZ;z++)
            chunks.computeIfAbsent(ChunkPos.asLong(x,z),key -> new HashSet<>()).add(entity);
    }

    Set<AmberCrystalEntity> at(BlockPos pos) {
        return chunks.getOrDefault(ChunkPos.asLong(pos.getX()>>4,pos.getZ()>>4),Set.of());
    }

    Collection<AmberCrystalEntity> near(AABB box) {
        if(chunks.isEmpty())return List.of();
        var area=new Area(box);
        if(area.minX==area.maxX && area.minZ==area.maxZ)
            return chunks.getOrDefault(ChunkPos.asLong(area.minX,area.minZ),Set.of());
        var found=new HashSet<AmberCrystalEntity>();
        for(int x=area.minX;x<=area.maxX;x++)for(int z=area.minZ;z<=area.maxZ;z++) {
            var bucket=chunks.get(ChunkPos.asLong(x,z));
            if(bucket!=null)found.addAll(bucket);
        }
        return found;
    }
}
