package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.UUID;
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.core.registries.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.registries.RegisterEvent;

@GameTestHolder("srps_ui")
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = "srps", bus = EventBusSubscriber.Bus.MOD)
public final class PathAccessoryGameTests {
    private static final ResourceLocation POINT_ITEM = ResourceLocation.parse("srps_ui:point_accessory");

    static void expandSlots(net.minecraft.world.entity.player.Player player) {
        var handler = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player)
            .flatMap(inv -> inv.getStacksHandler(PathAccessory.SLOT)).orElseThrow();
        handler.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
            ResourceLocation.parse("srps_ui:expanded_slots"), 2, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        handler.update();
    }

    @SubscribeEvent public static void registerFixture(RegisterEvent event) {
        for (String name : java.util.List.of("amber_charm","silver_charm"))
            event.register(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("srps_ui",name),
                () -> new PathAccessory(SrpsPaths.ABUNDANCE,10,false,1));
        event.register(Registries.ITEM, POINT_ITEM, () -> new PathAccessory(SrpsPaths.TRAILBLAZE, 10, true, 2));
    }

    @GameTest(template = "empty")
    public static void accessoryProgression(GameTestHelper helper) {
        var notifications = new ArrayList<Component>();
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "AccessoryTest")) {
            @Override public void sendSystemMessage(Component message) { notifications.add(message); }
        };
        var item = PathAccessory.WIND_PLUME.get();
        var path = item.path;
        PathData.set(player, PathData.get(player).withSelection(PathData.get(player).selection().unlock(path).select(path)));
        PathData.setPathExp(player, path, 12);
        PathData.setLevel(player, path, item.nodeLevel);
        item.purchase(player, 0);
        item.equip(player, 0);
        helper.assertTrue(!item.equipped(player, 0) && item.progress(player).tier() == 0, "external_accessory_requires_item");
        for (int i = 0; i < 2; i++) {
            var token = item.getDefaultInstance();
            player.getInventory().setItem(0, token);
            player.getInventory().tick();
            helper.assertTrue(token.isEmpty(), "accessory_consumed");
        }
        helper.assertTrue(notifications.size() == 1 && notifications.getFirst().getString().contains(item.getDescription().getString()),
            "one_named_unlock_message");
        PathData.setLevel(player, path, item.nodeLevel - 1);
        item.purchase(player, 1);
        helper.assertTrue(item.progress(player).tier() == 1, "upgrade_requires_level");
        PathData.setLevel(player, path, item.nodeLevel);
        item.setStrength(player, 10);
        helper.assertTrue(item.progress(player).strength() == 1, "strength_requires_tier");
        var movement = net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED;
        double base = player.getAttributeValue(movement);
        item.equip(player, 0);
        Runnable tick = () -> net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
            new net.neoforged.neoforge.event.tick.EntityTickEvent.Post(player));
        tick.run();
        helper.assertTrue(item.equipped(player, 0) && Math.abs(player.getAttributeValue(movement) - base * 1.1) < 0.00001,
            "curios_equipped_and_speed_applied");
        for (int tier = 1; tier < 10; tier++) {
            item.purchase(player, tier);
            item.purchase(player, tier);
        }
        item.purchase(player, 10);
        helper.assertTrue(item.progress(player).tier() == 10 && PathData.getPathExp(player, path) == 3, "nine_paid_upgrades");
        for (int strength : new int[]{10, 4, 1}) {
            item.setStrength(player, strength);
            tick.run();
            helper.assertTrue(Math.abs(player.getAttributeValue(movement) - base * (1 + strength / 10.0)) < 0.00001,
                "speed_tracks_selected_tier");
        }
        var other = (PathAccessory) BuiltInRegistries.ITEM.get(POINT_ITEM);
        other.purchase(player, 0);
        other.purchase(player, 0);
        helper.assertTrue(other.progress(player).tier() == 1 && PathData.getPathExp(player, path) == 2,
            "point_unlock_charged_once");
        var inventory = new top.theillusivec4.curios.common.inventory.container.CuriosContainer(7, player.getInventory());
        player.containerMenu = inventory;
        int slot = inventory.slots.stream().filter(net.luoshu.srps.neoforge.network.AccessoryPayloads::pathSlot)
            .findFirst().orElseThrow().index;
        new net.luoshu.srps.neoforge.network.AccessoryPayloads.Equip(6, slot, 0, path.resourceId(), other.id()).apply(player);
        helper.assertTrue(item.equipped(player, 0), "stale_accessory_window");
        new net.luoshu.srps.neoforge.network.AccessoryPayloads.Equip(7, slot, 0, path.resourceId(), other.id()).apply(player);
        tick.run();
        helper.assertTrue(other.equipped(player, 0) && !item.equipped(player, 0)
            && Math.abs(player.getAttributeValue(movement) - base) < 0.00001, "replacement_removes_previous_effect");
        item.setStrength(player, 7);
        item.equip(player, 0);
        tick.run();
        helper.assertTrue(item.equipped(player, 0) && Math.abs(player.getAttributeValue(movement) - base * 1.7) < 0.00001,
            "replacing_restores_selected_strength");
        expandSlots(player);
        new net.luoshu.srps.neoforge.network.AccessoryPayloads.Equip(7, slot, 2, path.resourceId(), other.id()).apply(player);
        helper.assertTrue(item.equipped(player, 0) && !other.equipped(player, 2), "stale_curios_page_index");
        item.equip(player, 2);
        other.equip(player, 1);
        item.equip(player, 1);
        item.setStrength(player, 4);
        tick.run();
        helper.assertTrue(item.equipped(player, 0) && other.equipped(player, 1) && !item.equipped(player, 2)
            && Math.abs(player.getAttributeValue(movement)-base*1.4)<.00001, "duplicate_equip_preserves_both_slots_and_effect");
        var handler = PathAccessory.slot(player, 2).orElseThrow();
        handler.setStackInSlot(2,handler.getStackInSlot(0).copy());
        var oldSlots = java.util.List.of(item.id(),other.id(),item.id());
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        var saved = net.minecraft.resources.ResourceLocation.CODEC.listOf().encodeStart(ops,oldSlots).getOrThrow();
        helper.assertTrue(PathAccessory.SLOT_LIST_CODEC.parse(ops,saved).getOrThrow()
            .equals(java.util.List.of(item.id(),other.id(),PathAccessory.EMPTY)), "saved_duplicates_leave_slot_positions_intact");
        player.removeData(net.luoshu.srps.neoforge.registry.SrpsPathData.ACCESSORY_LOADOUTS);
        var abundance = SrpsPaths.ABUNDANCE;
        PathData.set(player,PathData.get(player).withSelection(PathData.get(player).selection().unlock(abundance).select(abundance)));
        tick.run();
        new net.luoshu.srps.neoforge.network.AccessoryPayloads.Equip(7, slot, 0, path.resourceId(), PathAccessory.EMPTY).apply(player);
        item.equip(player,0);
        helper.assertTrue(!item.equipped(player,0) && Math.abs(player.getAttributeValue(movement)-base)<.00001,"inactive_loadout_effect");
        PathData.set(player,PathData.get(player).withSelection(PathData.get(player).selection().select(path)));
        tick.run();
        helper.assertTrue(item.equipped(player,0) && other.equipped(player,1) && !item.equipped(player,2)
            && Math.abs(player.getAttributeValue(movement)-base*1.4)<.00001,"legacy_loadout_restored");
        PathAccessory.choose(player,0,path,PathAccessory.EMPTY);
        item.equip(player,2);
        PathData.set(player,PathData.get(player).withSelection(PathData.get(player).selection().abandon(path)));
        tick.run();
        helper.assertTrue(!item.equipped(player,2) && Math.abs(player.getAttributeValue(movement)-base)<.00001,"no_primary_effect");
        PathData.set(player,PathData.get(player).withSelection(PathData.get(player).selection().select(path)));
        helper.assertTrue(!item.equipped(player,0) && item.equipped(player,2),"empty_slot_restored");
        helper.succeed();
    }
}
