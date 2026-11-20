package net.luoshu.srps.neoforge.system.path.preservation;

import java.util.*;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks;
import net.luoshu.srps.neoforge.system.path.general.ability.PathShapeParameter;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public final class LegacyAmberFixture {
    private LegacyAmberFixture() {}
    public static List<AmberCrystalBlockEntity> create(ServerPlayer player,Vec3 origin,PathShapeParameter shape,int requested) {
        return create(player,origin,shape,requested,3);
    }
    public static List<AmberCrystalBlockEntity> create(ServerPlayer player,Vec3 origin,PathShapeParameter shape,int requested,double seconds) {
        long ticks=TransfiguredBlocks.durationTicks(seconds);if(ticks==0)return List.of();
        long now=player.level().getGameTime(),expires=ticks>Long.MAX_VALUE-now?Long.MAX_VALUE:now+ticks;
        if(!AmberCrystals.valid(player,BlockPos.containing(origin)))return List.of();
        int capacity=AmberCrystals.capacity(PathData.getLevel(player,SrpsPaths.PRESERVATION));
        int planned=Math.min(Math.max(0,requested),capacity);
        int count=planned;
        var created=new ArrayList<AmberCrystalBlockEntity>();var center=BlockPos.containing(origin);
        if(count<1)return List.of();
        var batch=UUID.randomUUID();
        for(var offset:shape.offsets(planned)) {
            if(created.size()>=count)break;
            var pos=center.offset(offset);
            if(!AmberCrystals.placeable(player,pos))continue;
            var crystal=place(player,pos,expires);
            if(crystal!=null) {
                crystal.algorithm=AmberCrystalGrowth.algorithm(batch,shape,planned,0,offset);crystal.setChanged();created.add(crystal);
            }
        }
        return List.copyOf(created);
    }
    private static AmberCrystalBlockEntity place(ServerPlayer player,BlockPos pos,long expires) {
        var level=player.serverLevel();if(!level.setBlock(pos,SrpsBlocks.AMBER_CRYSTAL.get().defaultBlockState(),3))return null;
        if(!(level.getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal))return null;
        crystal.owner=player.getUUID();crystal.expires=expires;
        crystal.setChanged();AmberCrystals.register(level,crystal);return crystal;
    }
}
