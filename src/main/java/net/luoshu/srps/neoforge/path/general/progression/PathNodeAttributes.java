package net.luoshu.srps.neoforge.path.general.progression;

import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.talent.PathDetectorTalents;
import net.luoshu.srps.neoforge.path.general.progression.PathGrowth;
import net.luoshu.srps.neoforge.path.general.PathType;

import net.luoshu.srps.neoforge.initial.SrpsAttributes;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

// 按命途独立刷新属性修饰符，重登和重生时重建等级加成。
@EventBusSubscriber(modid = "srps")
public final class PathNodeAttributes {
    private PathNodeAttributes() {}

    public static void refresh(ServerPlayer player) {
        var state = PathData.get(player);
        var active = PathGrowth.activePaths(state.selection());
        for (var path : PathType.values()) {
            var bonus = active.contains(path) ? PathGrowth.total(path, state.progress(path).level()) : PathGrowth.NONE;
            var id = ResourceLocation.fromNamespaceAndPath("srps", "path_growth/" + path.getSerializedName());
            update(player, Attributes.MAX_HEALTH, id, bonus.health());
            update(player, SrpsAttributes.ATTACK, id, bonus.attack());
            update(player, SrpsAttributes.DEFENSE, id, bonus.defense());
            update(player, SrpsAttributes.ENERGY_RECOVERY, id, bonus.recovery());
        }
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
        net.luoshu.srps.neoforge.path.preservation.PreservationTalents.refresh(player);
        PathDetectorTalents.refresh(player);
    }

    private static void update(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, double amount) {
        var instance = player.getAttribute(attribute);
        if (instance == null) return;
        var previous = instance.getModifier(id);
        if (previous != null && previous.amount() == amount && previous.operation() == AttributeModifier.Operation.ADD_VALUE) return;
        if (previous != null) instance.removeModifier(id);
        if (amount != 0) instance.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) refresh(player);
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) refresh(player);
    }

    @SubscribeEvent
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) refresh(player);
    }
}
