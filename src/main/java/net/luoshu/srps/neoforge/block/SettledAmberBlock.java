package net.luoshu.srps.neoforge.block;

import net.luoshu.srps.neoforge.system.path.preservation.SettledAmber;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public final class SettledAmberBlock extends Block {
    public SettledAmberBlock(Properties properties) {super(properties);}

    @Override protected int getLightBlock(BlockState state,BlockGetter level,BlockPos pos) {return 0;}
    @Override protected boolean propagatesSkylightDown(BlockState state,BlockGetter level,BlockPos pos) {return true;}
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean piston) {
        super.onPlace(state,level,pos,old,piston);
        if(level instanceof ServerLevel server && !SettledAmber.contains(server,pos))level.scheduleTick(pos,this,1);
    }
    @Override protected BlockState updateShape(BlockState state,Direction side,BlockState neighbor,LevelAccessor level,BlockPos pos,BlockPos at) {
        if(side==Direction.DOWN && !TransfiguredBlockEntity.inertSupport(neighbor,level,at))level.scheduleTick(pos,this,1);
        return super.updateShape(state,side,neighbor,level,pos,at);
    }
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        SettledAmber.checkSupport(level,pos);
    }
    @Override protected void onRemove(BlockState before,Level level,BlockPos pos,BlockState after,boolean piston) {
        if(level instanceof ServerLevel server && !after.is(this))SettledAmber.forget(server,pos);
        super.onRemove(before,level,pos,after,piston);
    }
}
