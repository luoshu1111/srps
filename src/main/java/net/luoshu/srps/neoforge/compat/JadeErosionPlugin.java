package net.luoshu.srps.neoforge.compat;

import net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion;
import net.luoshu.srps.neoforge.system.path.abundance.MobErosion;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

// Jade 可选兼容通过服务端同步玩家与生物的魔阴身阶段，不依赖客户端持有目标侵蚀数据。
@WailaPlugin
public final class JadeErosionPlugin implements IWailaPlugin,IEntityComponentProvider,IServerDataProvider<EntityAccessor> {
    private static final ResourceLocation ID=ResourceLocation.parse("srps:erosion");
    private static final String STAGE="srps:erosion_stage";
    @Override public void register(IWailaCommonRegistration registration) {registration.registerEntityDataProvider(this,LivingEntity.class);}
    @Override public void registerClient(IWailaClientRegistration registration) {registration.registerEntityComponent(this,LivingEntity.class);}
    @Override public ResourceLocation getUid() {return ID;}
    @Override public void appendServerData(CompoundTag data,EntityAccessor accessor) {
        int stage=0;
        if(accessor.getEntity() instanceof ServerPlayer player) {
            var state=AbundanceErosion.snapshot(player);stage=AbundanceErosion.stage(state.points(),state.terminal());
        } else if(accessor.getEntity() instanceof LivingEntity living)stage=MobErosion.stage(MobErosion.points(living));
        data.putInt(STAGE,stage);
    }
    @Override public void appendTooltip(ITooltip tooltip,EntityAccessor accessor,IPluginConfig config) {
        int stage=accessor.getServerData().getInt(STAGE);
        if(stage<1 || stage>4)return;
        int color=switch(stage) {case 1 -> 0x55FF55;case 2 -> 0xFFFF55;case 3 -> 0xFF9900;default -> 0xFF5555;};
        var name=Component.translatable("srps.erosion.stage."+stage).withColor(color);
        tooltip.add(Component.translatable("srps.erosion.status",name));
    }
}
