package net.luoshu.srps.neoforge.system.path.preservation;

import java.util.*;
import java.util.function.Consumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.luoshu.srps.neoforge.network.AmberCoatingSync;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.content.TransfiguredBlocks;
import net.luoshu.srps.neoforge.system.path.general.ability.PathBlockParameter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = "srps")
public final class AmberCoating {
    public record Layer(int tier, long expires) {}
    private record Group(ChunkPos chunk, Layer layer) {}
    private static final class Targets {
        final Set<Integer> entities = new LinkedHashSet<>();
        final Set<BlockPos> blocks = new LinkedHashSet<>();
    }
    private static final ResourceLocation MODIFIER = ResourceLocation.parse("srps:amber_coating");
    private final Map<Integer, Layer> entities = new HashMap<>();
    private final Long2ObjectOpenHashMap<Map<BlockPos, Layer>> chunks = new Long2ObjectOpenHashMap<>();
    private final NavigableMap<Long, Targets> expirations = new TreeMap<>();
    private final Targets changed = new Targets();
    private long geometryVersion;

    public static double bonus(int tier) {return 0.375 * tier;}
    public static AmberCoating existing(Level level) {return level.getExistingDataOrNull(SrpsPathData.AMBER_COATING);}
    public Set<Integer> entityIds() {return entities.keySet();}
    public Map<Long, Map<BlockPos, Layer>> chunks() {return chunks;}
    public long geometryVersion() {return geometryVersion;}
    public boolean covers(BlockPos pos) {return block(pos) != null;}

    private static double speedPenalty(int tier) {return Math.min(1, tier * 0.225);}
    private static int tier(Entity entity) {
        var store = existing(entity.level());
        var layer = store == null ? null : store.entities.get(entity.getId());
        return layer == null || layer.expires() <= entity.level().getGameTime() ? 0 : layer.tier();
    }
    public static boolean locked(Entity entity) {return tier(entity) > 4;}
    public static boolean blocksDestination(Entity entity, double x, double y, double z) {
        return locked(entity) && (x != entity.getX() || z != entity.getZ() || y > entity.getY());
    }
    public static Vec3 restrictVelocity(Entity entity, Vec3 motion) {
        return locked(entity) ? downward(motion) : motion;
    }
    private static Vec3 downward(Vec3 motion) {
        if (motion.x == 0 && motion.z == 0 && motion.y <= 0) return motion;
        return motion.y < 0 ? new Vec3(0, motion.y, 0) : Vec3.ZERO;
    }
    public static Vec3 restrictMovement(Entity entity, Vec3 motion) {
        int tier = tier(entity);
        if (tier > 4) return downward(motion);
        if (tier == 0 || entity instanceof LivingEntity) return motion;
        double speed = 1 - speedPenalty(tier);
        return motion.multiply(speed, 1, speed);
    }
    private Layer block(BlockPos pos) {
        var cells = chunks.get(ChunkPos.asLong(pos));
        return cells == null ? null : cells.get(pos);
    }
    public static float hardness(Level level, BlockPos pos, float base) {
        var store = existing(level);
        var layer = store == null ? null : store.block(pos);
        return layer != null && layer.expires() > level.getGameTime() ? (float)(base * (1 + bonus(layer.tier()))) : base;
    }
    public static void blockChanged(Level level, BlockPos pos, boolean replaced) {
        var store = existing(level);
        if (store == null) return;
        if (replaced) store.removeBlock(pos);
        else if (store.covers(pos)) store.geometryVersion++;
    }
    private void removeBlock(BlockPos pos) {
        long chunk = ChunkPos.asLong(pos);
        var cells = chunks.get(chunk);
        var previous = cells == null ? null : cells.remove(pos);
        if (previous != null) {
            forgetDeadline(previous, batch -> batch.blocks.remove(pos));
            geometryVersion++;
            if (cells.isEmpty()) chunks.remove(chunk);
        }
    }

    public static boolean apply(ServerPlayer player, List<Entity> offered, PathBlockParameter blocks, int tier) {
        return apply(player, offered, blocks, tier, 0);
    }
    public static boolean apply(ServerPlayer player, List<Entity> offered, PathBlockParameter blocks, int tier, double extraSeconds) {
        if (tier < 1 || tier > 8 || player.isSpectator()) return false;
        var level = player.serverLevel();
        long duration = TransfiguredBlocks.durationTicks(5 + extraSeconds);
        long now = level.getGameTime();
        if (duration == 0 || duration > Long.MAX_VALUE - now) return false;
        var store = level.getData(SrpsPathData.AMBER_COATING);
        var layer = new Layer(tier, now + duration);
        var targets = new LinkedHashSet<>(offered);
        boolean affected = false;
        if (blocks != null) {
            targets.addAll(blocks.entities());
            for (var pos : blocks.positions()) {
                if (!TransfiguredBlocks.accessible(player, pos)) continue;
                var state = level.getBlockState(pos);
                if (state.isAir() || state.liquid() || state.getDestroySpeed(level, pos) < 0) continue;
                store.putBlock(pos, layer);
                store.changed.blocks.add(pos);
                affected = true;
            }
            if (affected || !blocks.entities().isEmpty()) blocks.confirmGeneration();
        }
        for (var target : targets) {
            if (target.level() != level || !target.isAlive() || target.isSpectator()) continue;
            if (target != player && target instanceof ServerPlayer other && (other.getAbilities().invulnerable
                || !level.getServer().isPvpAllowed() || !player.canHarmPlayer(other))) continue;
            var old = store.putEntity(target.getId(), layer);
            if (old == null || old.tier() != tier) modifiers(target, tier);
            if (tier > 4) {
                target.stopRiding();
                target.setDeltaMovement(downward(target.getDeltaMovement()));
                target.hurtMarked = true;
            }
            store.changed.entities.add(target.getId());
            affected = true;
        }
        return affected;
    }
    private void putBlock(BlockPos pos, Layer layer) {
        var previous = chunks.computeIfAbsent(ChunkPos.asLong(pos), k -> new HashMap<>()).put(pos, layer);
        if (previous == null) geometryVersion++;
        else if (previous.expires() != layer.expires()) forgetDeadline(previous, batch -> batch.blocks.remove(pos));
        expirations.computeIfAbsent(layer.expires(), k -> new Targets()).blocks.add(pos);
    }
    private Layer putEntity(int id, Layer layer) {
        var previous = entities.put(id, layer);
        if (previous != null && previous.expires() != layer.expires()) forgetDeadline(previous, batch -> batch.entities.remove(id));
        expirations.computeIfAbsent(layer.expires(), k -> new Targets()).entities.add(id);
        return previous;
    }
    private void forgetDeadline(Layer layer, Consumer<Targets> remove) {
        var batch = expirations.get(layer.expires());
        if (batch == null) return;
        remove.accept(batch);
        if (batch.entities.isEmpty() && batch.blocks.isEmpty()) expirations.remove(layer.expires());
    }
    private static void modifiers(Entity target, int tier) {
        if (!(target instanceof LivingEntity living)) return;
        modifier(living, SrpsAttributes.DEFENSE, bonus(tier));
        modifier(living, Attributes.ARMOR, bonus(tier));
        modifier(living, Attributes.MOVEMENT_SPEED, -speedPenalty(tier));
    }
    private static void modifier(LivingEntity entity, Holder<Attribute> attribute, double amount) {
        var instance = entity.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(MODIFIER);
        if (amount != 0) instance.addTransientModifier(new AttributeModifier(MODIFIER, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    public static void receive(Level level, AmberCoatingSync packet) {
        if (packet.expires() <= level.getGameTime()) return;
        var store = level.getData(SrpsPathData.AMBER_COATING);
        var layer = new Layer(packet.tier(), packet.expires());
        for (int id : packet.entities()) {
            store.putEntity(id, layer);
            var entity = level.getEntity(id);
            if (entity != null && layer.tier() > 4) entity.setDeltaMovement(downward(entity.getDeltaMovement()));
        }
        for (var pos : packet.blocks()) store.putBlock(pos, layer);
    }
    @SubscribeEvent public static void tick(LevelTickEvent.Post event) {
        var level = event.getLevel();
        var store = existing(level);
        if (store == null) return;
        while (!store.expirations.isEmpty() && store.expirations.firstKey() <= level.getGameTime()) {
            var batch = store.expirations.pollFirstEntry();
            for (int id : batch.getValue().entities) {
                var layer = store.entities.get(id);
                if (layer != null && layer.expires() == batch.getKey()) {
                    store.entities.remove(id);
                    if (!level.isClientSide) modifiers(level.getEntity(id), 0);
                }
            }
            for (var pos : batch.getValue().blocks) {
                var layer = store.block(pos);
                if (layer != null && layer.expires() == batch.getKey()) store.removeBlock(pos);
            }
        }
        if (level instanceof ServerLevel server) store.flush(server);
        if (store.expirations.isEmpty()) level.removeData(SrpsPathData.AMBER_COATING);
    }
    private void flush(ServerLevel level) {
        if (changed.blocks.isEmpty() && changed.entities.isEmpty()) return;
        var groups = new HashMap<Group, Targets>();
        for (var pos : changed.blocks) {
            var layer = block(pos);
            if (layer != null) groups.computeIfAbsent(new Group(new ChunkPos(pos), layer), k -> new Targets()).blocks.add(pos);
        }
        for (int id : changed.entities) {
            var entity = level.getEntity(id);
            var layer = entities.get(id);
            if (entity != null && layer != null)
                groups.computeIfAbsent(new Group(entity.chunkPosition(), layer), k -> new Targets()).entities.add(id);
        }
        changed.blocks.clear();
        changed.entities.clear();
        groups.forEach((group, targets) -> send(level, group.layer(), targets,
            packet -> PacketDistributor.sendToPlayersTrackingChunk(level, group.chunk(), packet)));
    }
    private static void send(ServerLevel level, Layer layer, Targets targets, Consumer<AmberCoatingSync> send) {
        var ids = List.copyOf(targets.entities);
        var cells = List.copyOf(targets.blocks);
        for (int i = 0; i < Math.max(ids.size(), cells.size()); i += AmberCoatingSync.LIMIT) {
            int end = i + AmberCoatingSync.LIMIT;
            send.accept(new AmberCoatingSync(level.dimension(), layer.tier(), layer.expires(),
                ids.subList(Math.min(i, ids.size()), Math.min(end, ids.size())),
                cells.subList(Math.min(i, cells.size()), Math.min(end, cells.size()))));
        }
    }
    @SubscribeEvent public static void tracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var store = existing(player.level());
        var id = event.getTarget().getId();
        var layer = store == null ? null : store.entities.get(id);
        if (layer != null) PacketDistributor.sendToPlayer(player, new AmberCoatingSync(player.level().dimension(),
            layer.tier(), layer.expires(), List.of(id), List.of()));
    }
    @SubscribeEvent public static void watch(ChunkWatchEvent.Sent event) {
        var store = existing(event.getLevel());
        var cells = store == null ? null : store.chunks.get(event.getPos().toLong());
        if (cells == null) return;
        var groups = new HashMap<Layer, Targets>();
        cells.forEach((pos, layer) -> groups.computeIfAbsent(layer, k -> new Targets()).blocks.add(pos));
        groups.forEach((layer, targets) -> send(event.getLevel(), layer, targets,
            packet -> PacketDistributor.sendToPlayer(event.getPlayer(), packet)));
    }
    @SubscribeEvent public static void chunkUnload(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof Level level) {
            var store = existing(level);
            var cells = store == null ? null : store.chunks.remove(event.getChunk().getPos().toLong());
            if (cells != null) {
                cells.forEach((pos, layer) -> store.forgetDeadline(layer, batch -> batch.blocks.remove(pos)));
                store.geometryVersion++;
            }
        }
    }
    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        var store = existing(event.getLevel());
        var entity = event.getEntity();
        var previous = store == null ? null : store.entities.remove(entity.getId());
        if (previous != null) {
            store.forgetDeadline(previous, batch -> batch.entities.remove(entity.getId()));
            if (!event.getLevel().isClientSide) modifiers(entity, 0);
        }
    }
    @SubscribeEvent public static void mount(EntityMountEvent event) {
        if (event.isMounting() && locked(event.getEntityMounting())) event.setCanceled(true);
    }
    @SubscribeEvent public static void teleport(EntityTeleportEvent event) {
        if (blocksDestination(event.getEntity(), event.getTargetX(), event.getTargetY(), event.getTargetZ())) event.setCanceled(true);
    }
    @SubscribeEvent public static void travel(EntityTravelToDimensionEvent event) {
        if (locked(event.getEntity())) event.setCanceled(true);
    }
}
