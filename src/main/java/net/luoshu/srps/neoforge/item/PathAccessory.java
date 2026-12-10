package net.luoshu.srps.neoforge.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsAttributes;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.data.PathProgress;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.registries.*;
import top.theillusivec4.curios.api.*;
import top.theillusivec4.curios.api.type.capability.ICurioItem;
import top.theillusivec4.curios.api.type.inventory.*;

public class PathAccessory extends Item implements ICurioItem {
    public static final ResourceLocation EMPTY = ResourceLocation.withDefaultNamespace("air");
    public static final String SLOT = "srps_path";
    public static final int TIER_COST = 1;
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("srps");
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, "srps");
    public static final DeferredHolder<DataComponentType<?>,DataComponentType<Integer>> INTENSITY =
        COMPONENTS.registerComponentType("accessory_intensity", b -> b.persistent(Codec.intRange(0, 100)));
    public static final DeferredItem<PathAccessory> WIND_PLUME = ITEMS.register("wind_plume", () ->
        new PathAccessory(SrpsPaths.TRAILBLAZE, 10, true, 10) {
            @Override public Component effect(int strength) {
                return Texts.component("srps.accessory.speed", strength * 10);
            }
            @Override protected Multimap<Holder<Attribute>, AttributeModifier> modifiers(ResourceLocation id, int strength) {
                return ImmutableMultimap.of(Attributes.MOVEMENT_SPEED, new AttributeModifier(id,
                    strength / 10.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        });

    public static final DeferredItem<PathAccessory> STAR_RAIL_PASS = ITEMS.register("star_rail_pass", () ->
        new PathAccessory(SrpsPaths.TRAILBLAZE, 10, false, 3) {
            @Override public Component effect(int strength) {
                return Texts.component("srps.accessory.motion_speed", strength * 10);
            }
        });

    public static final DeferredItem<PathAccessory> RETURNING_ARROWHEAD = ITEMS.register("returning_arrowhead", () ->
        new PathAccessory(SrpsPaths.HUNT, 20, false, 5) {
            @Override protected int tierPrice(int tier) {
                return tier == 1 ? 0 : 5 << (tier - 2);
            }
        });

    public static final DeferredItem<PathAccessory> ELATION_PLAYING_CARD = ITEMS.register("elation_playing_card", () ->
        new PathAccessory(SrpsPaths.ELATION, 20, false, 1));

    public static final DeferredItem<PathAccessory> GUNMU = ITEMS.register("gunmu", Gunmu::new);

    public static final DeferredItem<PathAccessory> AMBER_SHIELD = ITEMS.register("amber_shield", () ->
        new PathAccessory(SrpsPaths.PRESERVATION, 10, true, 10) {
            private int defenseBonus(int strength) { return strength * 10; }

            @Override public Component effect(int strength) {
                return Texts.component("item.srps.amber_shield.effect", defenseBonus(strength));
            }
            @Override protected Multimap<Holder<Attribute>, AttributeModifier> modifiers(ResourceLocation id, int strength) {
                return ImmutableMultimap.of(SrpsAttributes.DEFENSE, new AttributeModifier(id,
                    defenseBonus(strength), AttributeModifier.Operation.ADD_VALUE));
            }
        });

    public static final DeferredItem<PathAccessory> UNKNOWN_LEAF = ITEMS.register("unknown_leaf", () ->
        new PathAccessory(SrpsPaths.ABUNDANCE, 40, true, 5));

    public record Progress(int tier, int strength) {
        public static final Progress LOCKED = new Progress(0, 0);
        public static final Codec<Progress> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(1, 100).fieldOf("tier").forGetter(Progress::tier),
            Codec.intRange(0, 100).fieldOf("strength").forGetter(Progress::strength)
        ).apply(i, (tier, strength) -> new Progress(tier, Math.min(tier, strength))));
    }

    public final PathType path;
    public final int nodeLevel;
    public final boolean pointUnlock;
    public final int maxTier;

    public PathAccessory(PathType path, int nodeLevel, boolean pointUnlock, int maxTier) {
        super(new Properties().stacksTo(1));
        if (nodeLevel < 1 || nodeLevel > PathProgress.MAX_LEVEL || maxTier < 1 || maxTier > 100)
            throw new IllegalArgumentException();
        this.path = java.util.Objects.requireNonNull(path);
        this.nodeLevel = nodeLevel;
        this.pointUnlock = pointUnlock;
        this.maxTier = maxTier;
    }

    public static List<PathAccessory> registered() {
        return BuiltInRegistries.ITEM.stream()
            .filter(PathAccessory.class::isInstance).map(PathAccessory.class::cast)
            .sorted(Comparator.comparing(PathAccessory::id)).toList();
    }

    public ResourceLocation id() { return BuiltInRegistries.ITEM.getKey(this); }
    public boolean hasEffectSwitch() { return this == GUNMU.get(); }
    public Component effect(int strength) { return Texts.component(getDescriptionId() + ".effect", strength); }
    protected Multimap<Holder<Attribute>, AttributeModifier> modifiers(ResourceLocation id, int strength) {
        return ImmutableMultimap.of();
    }
    public Progress progress(Player player) {
        return player.getData(SrpsPathData.ACCESSORIES).getOrDefault(id(), Progress.LOCKED);
    }
    private void store(ServerPlayer player, Progress progress) {
        var updated = new HashMap<>(player.getData(SrpsPathData.ACCESSORIES));
        var previous = updated.put(id(), progress);
        player.setData(SrpsPathData.ACCESSORIES, Map.copyOf(updated));
        if (previous == null || previous.tier == 0)
            player.sendSystemMessage(Texts.component("srps.accessory.unlocked", getDescription()));
    }
    @Override public void inventoryTick(ItemStack stack, Level level, Entity owner, int slot, boolean selected) {
        if (slot >= 0 && owner instanceof ServerPlayer player) handleHeldStack(player, stack);
    }
    private void handleHeldStack(ServerPlayer player, ItemStack stack) {
        if (stack.has(INTENSITY)) {
            stack.setCount(0);
            return;
        }
        if (pointUnlock || stack.isEmpty() || progress(player).tier > 0) return;
        store(player, new Progress(1, 1));
        stack.shrink(1);
    }
    public static void checkCarried(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            refreshEquipment(player);
            var carried = player.containerMenu.getCarried();
            if (carried.getItem() instanceof PathAccessory item) item.handleHeldStack(player, carried);
        }
    }
    protected int tierPrice(int tier) { return TIER_COST; }
    public int upgradeCost(int current, int target) {
        int cost = 0;
        for (int tier = current + 1; tier <= target; tier++) cost += tierPrice(tier);
        return cost;
    }
    public boolean canPurchaseTo(Player player, int target) {
        int tier = progress(player).tier;
        return player.isAlive() && !player.isSpectator() && (tier > 0 || pointUnlock) && tier < target && target <= maxTier
            && PathData.get(player).selection().unlocked().contains(path) && PathData.getLevel(player, path) >= nodeLevel
            && PathData.getPathExp(player, path) >= upgradeCost(tier, target);
    }
    public void purchase(ServerPlayer player, int expectedTier) {
        if (progress(player).tier == expectedTier) purchaseTo(player, expectedTier + 1);
    }
    public void purchaseTo(ServerPlayer player, int target) {
        var current = progress(player);
        if (!canPurchaseTo(player, target)) return;
        PathData.addPathExp(player, path, -upgradeCost(current.tier, target));
        store(player, new Progress(target, Math.max(1, current.strength)));
    }
    public static Optional<IDynamicStackHandler> slot(Player player, int index) {
        return stacks(player).filter(h -> index >= 0 && index < h.getSlots()
            && index < h.getActiveStates().size() && h.getActiveStates().get(index)).map(ICurioStacksHandler::getStacks);
    }
    private static Optional<ICurioStacksHandler> stacks(Player player) {
        return CuriosApi.getCuriosInventory(player).flatMap(inv -> inv.getStacksHandler(SLOT));
    }
    public boolean equipped(Player player, int index) {
        return slot(player, index).map(h -> h.getStackInSlot(index).is(this)).orElse(false);
    }
    public int equippedStrength(Player player) {
        if (primary(player) != path) return 0;
        int index = selections(player,path).indexOf(id());
        return index >= 0 && equipped(player,index) ? progress(player).strength() : 0;
    }
    public static PathType primary(Player player) {
        return PathData.get(player).selection().primary().filter(PathType::enabled).orElse(null);
    }
    public static final Codec<List<ResourceLocation>> SLOT_LIST_CODEC = ResourceLocation.CODEC.listOf().xmap(slots -> {
        var unique = new ArrayList<ResourceLocation>(slots.size());
        var seen = new HashSet<ResourceLocation>();
        for (var id : slots) unique.add(seen.add(id) ? id : EMPTY);
        return List.copyOf(unique);
    }, slots -> slots);

    public static int slotCount(Player player) {
        return stacks(player).map(ICurioStacksHandler::getSlots).orElse(0);
    }
    public static List<ResourceLocation> selections(Player player, PathType path) {
        if (path == null || !player.hasData(SrpsPathData.ACCESSORY_LOADOUTS)) return List.of();
        return player.getData(SrpsPathData.ACCESSORY_LOADOUTS).getOrDefault(path.resourceId(),List.of());
    }
    private static void remember(Map<ResourceLocation,List<ResourceLocation>> profiles, PathType path, int index, ResourceLocation id) {
        var slots = new ArrayList<>(profiles.getOrDefault(path.resourceId(), List.of()));
        if (!id.equals(EMPTY)) java.util.Collections.replaceAll(slots,id,EMPTY);
        while (slots.size() <= index) slots.add(EMPTY);
        slots.set(index, id);
        while (!slots.isEmpty() && slots.getLast().equals(EMPTY)) slots.removeLast();
        if (slots.isEmpty()) profiles.remove(path.resourceId());
        else profiles.put(path.resourceId(), List.copyOf(slots));
    }
    private static Map<ResourceLocation,List<ResourceLocation>> profiles(ServerPlayer player, IDynamicStackHandler handler) {
        if (!player.hasData(SrpsPathData.ACCESSORY_LOADOUTS)) {
            var imported = new HashMap<ResourceLocation,List<ResourceLocation>>();
            for (int i = 0; i < handler.getSlots(); i++) {
                var stack = handler.getStackInSlot(i);
                if (stack.getItem() instanceof PathAccessory item && item.progress(player).tier > 0
                    && !imported.getOrDefault(item.path.resourceId(),List.of()).contains(item.id()))
                    remember(imported,item.path,i,item.id());
            }
            player.setData(SrpsPathData.ACCESSORY_LOADOUTS,Map.copyOf(imported));
        }
        return player.getData(SrpsPathData.ACCESSORY_LOADOUTS);
    }
    private static PathAccessory eligible(ServerPlayer player, PathType path, ResourceLocation id) {
        return !EMPTY.equals(id) && BuiltInRegistries.ITEM.get(id) instanceof PathAccessory item
            && item.path == path && item.progress(player).tier > 0 ? item : null;
    }
    private ItemStack equippedStack(int strength) {
        var stack = getDefaultInstance();
        stack.set(INTENSITY,strength);
        return stack;
    }
    public static void refreshEquipment(ServerPlayer player) {
        if (!player.hasData(SrpsPathData.ACCESSORIES) && !player.hasData(SrpsPathData.ACCESSORY_LOADOUTS)) return;
        var handler = stacks(player).map(ICurioStacksHandler::getStacks).orElse(null);
        if (handler == null) return;
        var profiles = profiles(player,handler);
        var path = primary(player);
        var choices = path == null ? List.<ResourceLocation>of() : profiles.getOrDefault(path.resourceId(),List.of());
        for (int i = 0; i < handler.getSlots(); i++) {
            var previous = handler.getStackInSlot(i);
            if (!previous.isEmpty() && !(previous.getItem() instanceof PathAccessory)) continue;
            var id = i < choices.size() ? choices.get(i) : EMPTY;
            var item = eligible(player,path,id);
            if (item == null) {
                if (!previous.isEmpty()) handler.setStackInSlot(i,ItemStack.EMPTY);
                continue;
            }
            int strength = item.progress(player).strength;
            if (previous.is(item) && previous.getOrDefault(INTENSITY,-1) == strength) continue;
            var stack = item.equippedStack(strength);
            if (handler.isItemValid(i,stack)) handler.setStackInSlot(i,stack);
            else if (!previous.isEmpty()) handler.setStackInSlot(i,ItemStack.EMPTY);
        }
    }
    public static void choose(ServerPlayer player, int index, PathType path, ResourceLocation id) {
        if (path == null || primary(player) != path || !player.isAlive() || player.isSpectator()) return;
        var handler = slot(player,index).orElse(null);
        if (handler == null) return;
        var previous = handler.getStackInSlot(index);
        if (!previous.isEmpty() && !(previous.getItem() instanceof PathAccessory)) return;
        var loadouts = profiles(player,handler);
        var chosen = ItemStack.EMPTY;
        if (!id.equals(EMPTY)) {
            int existing = loadouts.getOrDefault(path.resourceId(),List.of()).indexOf(id);
            if (existing >= 0 && existing < handler.getSlots()) return;
            var item = eligible(player,path,id);
            if (item == null) return;
            chosen = item.equippedStack(item.progress(player).strength);
            if (!handler.isItemValid(index,chosen)) return;
        }
        var updated = new HashMap<>(loadouts);
        remember(updated,path,index,id);
        player.setData(SrpsPathData.ACCESSORY_LOADOUTS,Map.copyOf(updated));
        handler.setStackInSlot(index,chosen);
    }
    public void equip(ServerPlayer player, int index) { choose(player,index,path,id()); }
    public void setStrength(ServerPlayer player, int strength) {
        var current = progress(player);
        if (!player.isAlive() || player.isSpectator() || primary(player) != path || current.tier == 0
            || strength < (hasEffectSwitch() ? 0 : 1) || strength > Math.min(maxTier, current.tier)
            || strength == current.strength) return;
        store(player, new Progress(current.tier, strength));
        refreshEquipment(player);
    }
    @Override public boolean canEquip(SlotContext ctx, ItemStack stack) {
        if (!SLOT.equals(ctx.identifier()) || ctx.cosmetic() || !stack.has(INTENSITY)
            || !(ctx.entity() instanceof Player player) || primary(player) != path) return false;
        var progress = progress(player);
        int existing = selections(player,path).indexOf(id());
        return progress.tier > 0 && stack.get(INTENSITY) == progress.strength
            && (existing < 0 || existing == ctx.index() || existing >= slotCount(player));
    }
    @Override public boolean canUnequip(SlotContext ctx, ItemStack stack) { return false; }
    @Override public Multimap<Holder<Attribute>, AttributeModifier> getAttributeModifiers(SlotContext ctx, ResourceLocation id, ItemStack stack) {
        return SLOT.equals(ctx.identifier()) && !ctx.cosmetic() && stack.has(INTENSITY)
            ? modifiers(id, Math.clamp(stack.get(INTENSITY), 1, maxTier)) : ImmutableMultimap.of();
    }
}
