package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.layout.LayoutProperties;
import com.mojang.authlib.GameProfile;
import dev.vfyjxf.taffy.style.TaffyDisplay;
import java.util.ArrayList;
import java.util.UUID;
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeMenu;
import net.minecraft.core.registries.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.StringDecomposer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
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

    private static TaffyDisplay nodeDisplay(UIElement tree, String selector) {
        var node = tree.select(selector).findFirst().orElseThrow();
        return node.getParent().getLayout().getInline(LayoutProperties.DISPLAY);
    }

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
    public static void gunmuRequiresWornItem(GameTestHelper helper) {
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "GunmuTest"));
        var item = PathAccessory.GUNMU.get();
        var path = SrpsPaths.ERUDITION;
        PathData.set(player, PathData.get(player).withSelection(PathData.get(player).selection().unlock(path).select(path)));
        PathData.setLevel(player, path, item.nodeLevel);
        PathData.setPathExp(player, path, 10);
        item.purchase(player, 0);
        helper.assertTrue(item.progress(player).tier() == 0, "gunmu_cannot_be_purchased");
        player.getInventory().setItem(0, item.getDefaultInstance());
        player.getInventory().tick();
        helper.assertTrue(item.progress(player).tier() == 1 && item.equippedStrength(player) == 0, "gunmu_pickup_inactive");
        item.equip(player, 0);
        helper.assertTrue(item.equippedStrength(player) == 1, "gunmu_active_in_erudition_slot");
        var chat = ChatType.bind(ChatType.CHAT, player);
        var alias = new StringBuilder();
        StringDecomposer.iterateFormatted(chat.name(), Style.EMPTY, (index, style, codePoint) -> {
            helper.assertTrue(style.isObfuscated() && style.getColor() != null
                && style.getColor().getValue() == ChatFormatting.RED.getColor(), "gunmu_red_obfuscated_alias");
            alias.appendCodePoint(codePoint);
            return true;
        });
        helper.assertTrue(alias.toString().equals("gunmu"), "gunmu_alias");
        var body = Component.literal("body");
        helper.assertTrue(chat.decorate(body).getString().endsWith(body.getString())
            && !chat.decorate(body).getString().contains(player.getGameProfile().getName()), "gunmu_chat_display");
        item.setStrength(player, 0);
        var slot = PathAccessory.slot(player, 0).orElseThrow();
        helper.assertTrue(slot.getStackInSlot(0).is(item) && slot.getStackInSlot(0).getOrDefault(PathAccessory.INTENSITY, -1) == 0
            && ChatType.bind(ChatType.CHAT, player).name().equals(player.getDisplayName()), "gunmu_disabled_while_equipped");
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        var saved = PathAccessory.Progress.CODEC.encodeStart(ops, item.progress(player)).getOrThrow();
        helper.assertTrue(PathAccessory.Progress.CODEC.parse(ops, saved).getOrThrow().equals(new PathAccessory.Progress(1, 0)),
            "gunmu_disabled_state_saved");
        PathAccessory.choose(player, 0, path, PathAccessory.EMPTY);
        item.equip(player, 0);
        helper.assertTrue(slot.getStackInSlot(0).getOrDefault(PathAccessory.INTENSITY, -1) == 0, "gunmu_stays_off_on_equip");
        item.setStrength(player, 1);
        helper.assertTrue(slot.getStackInSlot(0).getOrDefault(PathAccessory.INTENSITY, -1) == 1
            && ChatType.bind(ChatType.CHAT, player).name().equals(chat.name()), "gunmu_enabled_again");
        PathAccessory.choose(player, 0, path, PathAccessory.EMPTY);
        helper.assertTrue(ChatType.bind(ChatType.CHAT, player).name().equals(player.getDisplayName()), "gunmu_restores_sender");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void accessoryProgression(GameTestHelper helper) {
        var notifications = new ArrayList<Component>();
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "AccessoryTest")) {
            @Override public void sendSystemMessage(Component message) { notifications.add(message); }
        };
        var item = PathAccessory.WIND_PLUME.get();
        var pass = PathAccessory.STAR_RAIL_PASS.get();
        var path = item.path;
        PathData.set(player, PathData.get(player).withSelection(PathData.get(player).selection().unlock(path).select(path)));
        PathData.setPathExp(player, path, 12);
        var tree = PathSkillTreeMenu.create(player, path).ui.rootElement;
        helper.assertTrue(nodeDisplay(tree, "#tree-accessory-srps-wind_plume") == TaffyDisplay.FLEX,
            "special_pass_visible_before_acquisition");
        helper.assertTrue(nodeDisplay(tree, "#tree-accessory-srps-star_rail_pass") == TaffyDisplay.NONE,
            "pass_hidden_before_acquisition");
        PathData.setLevel(player, path, item.nodeLevel);
        pass.purchase(player, 0);
        pass.equip(player, 0);
        helper.assertTrue(!pass.equipped(player, 0) && pass.progress(player).tier() == 0, "pass_requires_item");
        player.getInventory().setItem(0, item.getDefaultInstance());
        player.getInventory().tick();
        var specialPassStack = player.getInventory().removeItemNoUpdate(0);
        helper.assertTrue(specialPassStack.is(item) && item.progress(player).tier() == 0,
            "special_pass_pickup_keeps_item_locked");
        item.purchase(player, 0);
        helper.assertTrue(item.progress(player).tier() == 1 && PathData.getPathExp(player, path) == 11,
            "special_pass_first_tier_costs_one_point");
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
        helper.assertTrue(item.progress(player).tier() == 10 && PathData.getPathExp(player, path) == 2, "ten_paid_tiers");
        var heldTick = new PlayerTickEvent.Post(player);
        var stacked = pass.getDefaultInstance().copyWithCount(2);
        player.containerMenu.setCarried(stacked);
        PathAccessory.checkCarried(heldTick);
        PathAccessory.checkCarried(heldTick);
        helper.assertTrue(stacked.getCount() == 1 && pass.progress(player).tier() == 1 && notifications.size() == 2
            && notifications.getLast().getString().contains(pass.getDescription().getString()), "cursor_unlock_consumes_one_pass");
        tree = PathSkillTreeMenu.create(player, path).ui.rootElement;
        helper.assertTrue(nodeDisplay(tree, "#tree-accessory-srps-star_rail_pass") == TaffyDisplay.FLEX,
            "pass_visible_after_acquisition");
        for (int strength : new int[]{10, 4, 1}) {
            item.setStrength(player, strength);
            tick.run();
            helper.assertTrue(Math.abs(player.getAttributeValue(movement) - base * (1 + strength / 10.0)) < 0.00001,
                "speed_tracks_selected_tier");
        }
        var other = (PathAccessory) BuiltInRegistries.ITEM.get(POINT_ITEM);
        var pointItem = other.getDefaultInstance();
        player.containerMenu.setCarried(pointItem);
        PathAccessory.checkCarried(heldTick);
        helper.assertTrue(pointItem.getCount() == 1 && other.progress(player).tier() == 0, "point_item_requires_purchase");
        other.purchase(player, 0);
        other.purchase(player, 0);
        PathAccessory.checkCarried(heldTick);
        helper.assertTrue(other.progress(player).tier() == 1 && PathData.getPathExp(player, path) == 1
            && pointItem.getCount() == 1 && notifications.size() == 3,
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
