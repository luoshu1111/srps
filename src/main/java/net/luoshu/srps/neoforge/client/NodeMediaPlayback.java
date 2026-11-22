package net.luoshu.srps.neoforge.client;

import com.google.gson.*;
import java.util.*;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.minecraft.client.particle.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.tags.FluidTags;
import com.mojang.serialization.JsonOps;
import net.luoshu.srps.neoforge.system.path.content.*;
import net.luoshu.srps.neoforge.system.path.general.ability.PathGraphNode.ResourceValue;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.BlockPositionSource;
import net.minecraft.world.phys.Vec3;

public final class NodeMediaPlayback {
    private record Active(Particle particle, long until, boolean remote) {}
    private static final List<Active> active = new ArrayList<>();
    private static final Map<Integer,SoundInstance> tracks = new HashMap<>();
    private static SoundInstance preview;
    private static Screen previewScreen;
    private static long previewEnd;
    private static ClientLevel world;
    private static long window;
    private static int remoteParticles,remoteSounds;
    private NodeMediaPlayback() {}

    public static void tick() {
        var mc = Minecraft.getInstance();
        var sounds = mc.getSoundManager();
        if (preview != null && (mc.level != world || mc.screen != previewScreen
            || Util.getMillis() >= previewEnd || !sounds.isActive(preview))) {
            sounds.stop(preview);
            preview = null;
            previewScreen = null;
        }
        if (mc.level != world) {
            active.clear();
            tracks.values().forEach(sounds::stop);
            tracks.clear();
            world = mc.level;
            window = Long.MIN_VALUE;
        }
        if (world == null || mc.player == null) return;
        long now = world.getGameTime();
        if (now < window || window == Long.MIN_VALUE || now - window >= 20) {
            window = now;
            remoteSounds = remoteParticles = 0;
        }
        tracks.entrySet().removeIf(entry -> {
            if (entry.getKey() != mc.player.getId() && !PathUiConfig.OTHER_PLAYER_AUDIO.get()) {
                sounds.stop(entry.getValue());
                return true;
            }
            return !sounds.isActive(entry.getValue());
        });
        active.removeIf(entry -> {
            if (now >= entry.until || entry.remote && !PathUiConfig.OTHER_PLAYER_PARTICLES.get()) entry.particle.remove();
            return !entry.particle.isAlive();
        });
    }

    public static void music(int source, PlayMusicNode.Settings settings, Vec3 point) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        boolean remote = source != mc.player.getId();
        if (remote && (!PathUiConfig.OTHER_PLAYER_AUDIO.get() || point.distanceToSqr(mc.player.position()) > 16 * 16)) return;
        tick();
        if (remote && (remoteSounds >= 8 || tracks.size() >= 8 && !tracks.containsKey(source))) return;
        if (remote) remoteSounds++;
        var manager = mc.getSoundManager();
        if (manager.getSoundEvent(settings.sound()) == null) return;
        var previous = tracks.remove(source);
        if (previous != null) manager.stop(previous);
        if (settings.volume() == 0) return;
        var sound = sound(settings, remote ? point : Vec3.ZERO, !remote);
        manager.play(sound);
        tracks.put(source,sound);
    }

    public static void preview(PlayMusicNode.Settings settings) {
        var mc = Minecraft.getInstance();
        var sounds = mc.getSoundManager();
        if (preview != null) sounds.stop(preview);
        preview = null;
        previewScreen = null;
        if (mc.screen == null || settings.volume() == 0 || sounds.getSoundEvent(settings.sound()) == null) return;
        preview = sound(settings, Vec3.ZERO, true);
        previewScreen = mc.screen;
        previewEnd = Util.getMillis() + 5000;
        sounds.play(preview);
    }

    private static SoundInstance sound(PlayMusicNode.Settings settings, Vec3 point, boolean relative) {
        return new SimpleSoundInstance(settings.sound(), SoundSource.RECORDS, settings.volume() / 100f, settings.pitch() / 100f,
            SoundInstance.createUnseededRandom(), false, 0, relative ? SoundInstance.Attenuation.NONE : SoundInstance.Attenuation.LINEAR,
            point.x, point.y, point.z, relative);
    }

    public static ParticleOptions options(ResourceValue resource, BlockPos origin) {
        var level = Minecraft.getInstance().level;
        var type = BuiltInRegistries.PARTICLE_TYPE.get(resource.id());
        if (level == null || type == null || resource.options().length() > 1024) return null;
        if (resource.options().isBlank()) {
            if (type instanceof SimpleParticleType simple) return simple;
            if (type == ParticleTypes.DUST) return DustParticleOptions.REDSTONE;
            if (type == ParticleTypes.DUST_COLOR_TRANSITION) return DustColorTransitionOptions.SCULK_TO_REDSTONE;
            if (type == ParticleTypes.ENTITY_EFFECT) return ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, -1);
            if (type == ParticleTypes.ITEM) return new ItemParticleOption(ParticleTypes.ITEM, new ItemStack(Items.DIAMOND));
            if (type == ParticleTypes.VIBRATION) return new VibrationParticleOption(new BlockPositionSource(origin.above(2)), 20);
            if (type == ParticleTypes.SHRIEK) return new ShriekParticleOption(0);
            if (type == ParticleTypes.SCULK_CHARGE) return new SculkChargeParticleOptions(0);
            for (var block : java.util.List.of(ParticleTypes.BLOCK, ParticleTypes.BLOCK_MARKER, ParticleTypes.FALLING_DUST, ParticleTypes.DUST_PILLAR))
                if (type == block) return new BlockParticleOption(block, Blocks.STONE.defaultBlockState());
        }
        try {
            var fields = resource.options().isBlank() ? new JsonObject() : JsonParser.parseString(resource.options());
            if (!fields.isJsonObject()) return null;
            return type.codec().codec().parse(level.registryAccess().createSerializationContext(JsonOps.INSTANCE), fields).result().orElse(null);
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    public static void particles(int source, PlaceParticleNode.Settings settings, List<Vec3> positions) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || positions.isEmpty() || positions.size() > settings.count()) return;
        boolean remote = source != mc.player.getId();
        if (remote && !PathUiConfig.OTHER_PLAYER_PARTICLES.get()) return;
        tick();
        var nearby = positions.stream().filter(pos -> pos.distanceToSqr(mc.player.position()) <= 64 * 64).toList();
        if (nearby.isEmpty() || remote && remoteParticles + nearby.size() > 40) return;
        long occupied = active.stream().filter(entry -> entry.remote == remote).count();
        if (occupied + nearby.size() > 200) return;
        if (remote) remoteParticles += nearby.size();
        var data = options(settings.particle(), BlockPos.containing(nearby.getFirst()));
        if (data == null) return;
        for (var point : nearby) {
            double x = point.x, y = point.y, z = point.z;
            Particle particle;
            if ((data == ParticleTypes.BUBBLE_COLUMN_UP || data == ParticleTypes.BUBBLE || data == ParticleTypes.CURRENT_DOWN)
                && !mc.level.getFluidState(BlockPos.containing(x,y,z)).is(FluidTags.WATER)) {
                particle = new AirBubble(mc.level,x,y,z,data == ParticleTypes.CURRENT_DOWN);
                mc.particleEngine.add(particle);
            } else {
                particle = mc.particleEngine.createParticle(data,x,y,z,0,0,0);
            }
            if (particle != null) {
                particle.scale(settings.size() / 100f);
                int ticks = particle instanceof NoRenderParticle ? Math.clamp(particle.getLifetime(),1,settings.ticks()) : settings.ticks();
                particle.setLifetime(ticks);
                active.add(new Active(particle,mc.level.getGameTime() + ticks,remote));
            }
        }
    }

    private static final class AirBubble extends TextureSheetParticle {
        AirBubble(ClientLevel level,double x,double y,double z,boolean falling) {
            super(level,x,y,z);
            yd = falling ? -.035 : .035;
            friction = 1;
            hasPhysics = false;
            var atlas = (TextureAtlas)Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
            setSprite(atlas.getSprite(ResourceLocation.withDefaultNamespace("bubble")));
        }
        @Override public ParticleRenderType getRenderType() { return ParticleRenderType.PARTICLE_SHEET_OPAQUE; }
    }
}
