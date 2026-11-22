package net.luoshu.srps.neoforge.system.path.trailblaze;

import java.util.*;
import net.luoshu.srps.neoforge.block.entity.TeleportAnchorBlockEntity;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.ability.PathPositionParameter;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.*;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.registries.*;

@EventBusSubscriber(modid="srps")
public final class TeleportAnchors extends SavedData {
    public static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE,"srps");
    public static final DeferredHolder<DataComponentType<?>,DataComponentType<UUID>> ID =
        COMPONENTS.registerComponentType("anchor_id", builder -> builder.persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC));
    private static final Factory<TeleportAnchors> FACTORY = new Factory<>(TeleportAnchors::new, TeleportAnchors::load, null);
    private static final TicketController DROP_TICKETS = new TicketController(ResourceLocation.parse("srps:teleport_anchor"));
    private static final String TICKET_CHUNK = "srps_anchor_chunk";
    private final Map<UUID, Location> locations = new HashMap<>();
    private record Location(ResourceKey<Level> level, Vec3 pos, UUID entity) {}

    public static void registerTickets(RegisterTicketControllersEvent event) {
        event.register(DROP_TICKETS);
    }

    private static TeleportAnchors index(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY,"srps_teleport_anchors");
    }

    public static UUID bind(ServerPlayer player, int slot, ItemStack expected) {
        var inventory = player.getInventory();
        if (slot < 0 || slot >= inventory.getContainerSize()) return null;
        var stack = inventory.getItem(slot);
        if (stack != expected || !stack.is(SrpsBlocks.TELEPORT_ANCHOR.get().asItem())) return null;
        UUID id = stack.get(ID);
        if (id == null) {
            id = UUID.randomUUID();
            stack.set(ID, id);
            inventory.setChanged();
        }
        var bindings = player.getData(SrpsPathData.BOUND_ANCHORS);
        if (!bindings.contains(id)) {
            var updated = new HashSet<>(bindings);
            updated.add(id);
            player.setData(SrpsPathData.BOUND_ANCHORS, Set.copyOf(updated));
        }
        return id;
    }

    public static void placed(ServerLevel level, TeleportAnchorBlockEntity anchor) {
        var id = anchor.components().get(ID.get());
        if (id != null) index(level).put(id, new Location(level.dimension(), anchor.getBlockPos().getCenter(), null));
    }

    public static void removed(ServerLevel level, TeleportAnchorBlockEntity anchor) {
        var id = anchor.components().get(ID.get());
        if (id == null) return;
        var data = index(level);
        if (data.locations.remove(id, new Location(level.dimension(), anchor.getBlockPos().getCenter(), null))) data.setDirty();
    }

    private void put(UUID id, Location location) {
        if (!location.equals(locations.put(id, location))) setDirty();
    }

    public static void track(ItemEntity item) {
        if (!(item.level() instanceof ServerLevel level)) return;
        var id = item.getItem().get(ID);
        if (id == null) return;
        if (!item.getPersistentData().hasUUID("srps_anchor")) item.getPersistentData().putUUID("srps_anchor", id);
        index(level).put(id, new Location(level.dimension(), item.position(), item.getUUID()));
    }

    @SubscribeEvent public static void joined(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ItemEntity item)
            || !item.getItem().is(SrpsBlocks.TELEPORT_ANCHOR.asItem())) return;
        item.setUnlimitedLifetime();
        track(item);
        var server = level.getServer();
        server.tell(new TickTask(server.getTickCount(), () -> {
            if (item.isAddedToLevel() && item.isAlive()) keepDropLoaded(level,item);
        }));
    }

    @SubscribeEvent public static void moved(EntityEvent.EnteringSection event) {
        if (event.didChunkChange() && event.getEntity() instanceof ItemEntity item && item.level() instanceof ServerLevel level
            && item.getItem().is(SrpsBlocks.TELEPORT_ANCHOR.asItem())) keepDropLoaded(level,item);
    }

    private static void keepDropLoaded(ServerLevel level, ItemEntity item) {
        var current = item.chunkPosition();
        var data = item.getPersistentData();
        DROP_TICKETS.forceChunk(level,item,current.x,current.z,true,true);
        if (data.contains(TICKET_CHUNK) && data.getLong(TICKET_CHUNK) != current.toLong()) releaseDrop(level,item);
        data.putLong(TICKET_CHUNK,current.toLong());
    }

    private static void releaseDrop(ServerLevel level, ItemEntity item) {
        var data = item.getPersistentData();
        var chunk = new ChunkPos(data.getLong(TICKET_CHUNK));
        DROP_TICKETS.forceChunk(level,item,chunk.x,chunk.z,false,true);
        data.remove(TICKET_CHUNK);
    }

    @SubscribeEvent public static void left(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ItemEntity item)
            || item.getRemovalReason() == null) return;
        if (item.getRemovalReason() == Entity.RemovalReason.UNLOADED_TO_CHUNK) {
            if (item.getPersistentData().hasUUID("srps_anchor")) track(item);
            return;
        }
        if (item.getPersistentData().contains(TICKET_CHUNK)) releaseDrop(level,item);
        if (!item.getPersistentData().hasUUID("srps_anchor")) return;
        var data = index(level);
        var id = item.getPersistentData().getUUID("srps_anchor");
        var location = data.locations.get(id);
        if (location != null && level.dimension().equals(location.level()) && item.getUUID().equals(location.entity())) {
            data.locations.remove(id);
            data.setDirty();
        }
    }

    public static PathPositionParameter resolve(ServerPlayer player, UUID id) {
        if (!player.getData(SrpsPathData.BOUND_ANCHORS).contains(id)) return null;
        if (carries(player,id)) return new PathPositionParameter(player.position(),Optional.of(player));
        for (var other : player.server.getPlayerList().getPlayers()) {
            if (other != player && carries(other,id)) return new PathPositionParameter(other.position(),Optional.of(other));
        }
        var location = index(player.serverLevel()).locations.get(id);
        if (location == null) return null;
        var level = player.server.getLevel(location.level());
        if (level == null) return null;
        var cell = BlockPos.containing(location.pos());
        if (location.entity() != null) {
            var entity = level.getEntity(location.entity());
            if (entity instanceof ItemEntity item && item.isAlive() && id.equals(item.getItem().get(ID)))
                return new PathPositionParameter(item.position(),Optional.of(item));
            if (level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(cell))) return null;
        } else if (level.hasChunkAt(cell) && (!(level.getBlockEntity(cell) instanceof TeleportAnchorBlockEntity anchor)
            || !id.equals(anchor.components().get(ID.get())))) return null;
        return new PathPositionParameter(location.pos(), Optional.empty(), Optional.of(location.level()));
    }

    private static boolean carries(ServerPlayer player, UUID id) {
        var inventory = player.getInventory();
        for (int slot=0; slot<inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (stack.is(SrpsBlocks.TELEPORT_ANCHOR.get().asItem()) && id.equals(stack.get(ID))) return true;
        }
        return false;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        var entries = new ListTag();
        locations.forEach((id, location) -> {
            var entry = new CompoundTag();
            entry.putUUID("id",id);
            entry.putString("dimension",location.level().location().toString());
            entry.putDouble("x",location.pos().x);
            entry.putDouble("y",location.pos().y);
            entry.putDouble("z",location.pos().z);
            if (location.entity()!=null) entry.putUUID("entity",location.entity());
            entries.add(entry);
        });
        tag.put("anchors",entries);
        return tag;
    }

    private static TeleportAnchors load(CompoundTag tag, HolderLookup.Provider provider) {
        var data = new TeleportAnchors();
        var entries = tag.getList("anchors",Tag.TAG_COMPOUND);
        for (int i=0;i<entries.size();i++) {
            var entry = entries.getCompound(i);
            var dimension = ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse(entry.getString("dimension")));
            var pos = new Vec3(entry.getDouble("x"),entry.getDouble("y"),entry.getDouble("z"));
            data.locations.put(entry.getUUID("id"),new Location(dimension,pos,entry.hasUUID("entity") ? entry.getUUID("entity") : null));
        }
        return data;
    }
}
