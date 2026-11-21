package net.luoshu.srps.neoforge.entity.misc;

import java.util.function.Predicate;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;

public final class SectionContents {
    private SectionContents() {}
    public static boolean mayContain(Level level,AABB box,int padding,Predicate<BlockState> predicate) {
        int minY=Math.max(level.getMinSection(),(Mth.floor(box.minY-1e-7)-padding)>>4);
        int maxY=Math.min(level.getMaxSection()-1,(Mth.floor(box.maxY+1e-7)+padding)>>4);
        for(int x=(Mth.floor(box.minX-1e-7)-padding)>>4;x<=(Mth.floor(box.maxX+1e-7)+padding)>>4;x++)
            for(int z=(Mth.floor(box.minZ-1e-7)-padding)>>4;z<=(Mth.floor(box.maxZ+1e-7)+padding)>>4;z++) {
                var access=level.getChunkForCollisions(x,z);
                if(access==null)continue;
                if(!(access instanceof LevelChunk chunk))return true;
                for(int y=minY;y<=maxY;y++) {
                    var section=chunk.getSection(level.getSectionIndexFromSectionY(y));
                    if(!section.hasOnlyAir() && section.maybeHas(predicate))return true;
                }
            }
        return false;
    }
}
