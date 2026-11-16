package net.luoshu.srps.neoforge.block.entity;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.luoshu.srps.neoforge.registry.SrpsBlocks;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals;

public final class AmberCrystalBlockEntity extends BlockEntity {
    public UUID id=UUID.randomUUID(),owner;
    public long expires;
    public boolean grown,retained;
    public CompoundTag growth=new CompoundTag(),algorithm=new CompoundTag();
    public AmberCrystalBlockEntity(BlockPos pos,BlockState state) {super(SrpsBlocks.AMBER_CRYSTAL_ENTITY.get(),pos,state);}
    @Override public void onLoad() {super.onLoad();if(level instanceof net.minecraft.server.level.ServerLevel server)AmberCrystals.register(server,this);}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.saveAdditional(tag,provider);tag.putUUID("crystal_id",id);if(owner!=null)tag.putUUID("owner",owner);
        tag.putLong("expires",expires);
        tag.putBoolean("retained",retained);tag.putBoolean("grown",grown);tag.put("growth",growth.copy());tag.put("algorithm",algorithm.copy());
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider provider) {
        super.loadAdditional(tag,provider);if(tag.hasUUID("crystal_id"))id=tag.getUUID("crystal_id");owner=tag.hasUUID("owner")?tag.getUUID("owner"):null;
        expires=tag.getLong("expires");
        retained=tag.getBoolean("retained");grown=tag.getBoolean("grown");growth=tag.getCompound("growth").copy();algorithm=tag.getCompound("algorithm").copy();
    }
}
