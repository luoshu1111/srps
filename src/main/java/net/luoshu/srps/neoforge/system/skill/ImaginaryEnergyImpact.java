package net.luoshu.srps.neoforge.system.skill;


import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.registry.SrpsBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

public record ImaginaryEnergyImpact(ResourceKey<Level> dimension, BlockPos cell, Vec3 facing, boolean amber, boolean entityHit, BoxScan boxScan) {
    public ImaginaryEnergyImpact(ResourceKey<Level> dimension,BlockPos cell,Vec3 facing,boolean amber,boolean entityHit) {
        this(dimension,cell,facing,amber,entityHit,null);
    }

    public static ImaginaryEnergyImpact capture(ServerPlayer player,Vec3 end,Entity target,BlockHitResult block) {
        return capture(player,end,target,block,null);
    }

    public static boolean isAmber(BlockState state) {
        return state.is(SrpsBlocks.AMBER_CRYSTAL.get()) || state.is(SrpsBlocks.SETTLED_AMBER.get());
    }

    public static ImaginaryEnergyImpact capture(ServerPlayer player, Vec3 end, Entity target, BlockHitResult block, BoxScan scan) {
        boolean amber = target instanceof TransfiguredBlockEntity carried && isAmber(carried.getBlockState());
        BlockPos cell = amber ? target.blockPosition() : BlockPos.containing(end);
        if (block != null) {
            amber = isAmber(player.level().getBlockState(block.getBlockPos()));
            cell = amber ? block.getBlockPos() : block.getBlockPos().relative(block.getDirection());
        }
        return new ImaginaryEnergyImpact(player.level().dimension(), cell, player.getLookAngle(), amber, target != null, scan);
    }
}
