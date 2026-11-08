package net.luoshu.srps.neoforge.path.general.data;

import net.luoshu.srps.neoforge.path.general.talent.PathTalentLoadout;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentRuntime;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentDurations;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.progression.PathUnlocks;

import java.util.function.Supplier;
import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// 访问实体命途数据，并在服务端修改后同步客户端。
public final class PathData {
    private static final DeferredRegister<AttachmentType<?>> TYPES =
        DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, SrpsNeoForge.MOD_ID);

    public static final Supplier<AttachmentType<PathState>> PROGRESS = TYPES.register("path_progress",
        () -> AttachmentType.builder(() -> PathState.EMPTY)
            .serialize(PathState.CODEC)
            .copyOnDeath()
            .sync(PathState.STREAM_CODEC)
            .build());

    public static final Supplier<AttachmentType<PathHistory>> HISTORY = TYPES.register("path_history",
        () -> AttachmentType.builder(() -> PathHistory.EMPTY).serialize(PathHistory.CODEC).copyOnDeath().build());

    public static final Supplier<AttachmentType<PathTalentLoadout>> TALENTS = TYPES.register("path_talents",
        () -> AttachmentType.builder(() -> PathTalentLoadout.EMPTY).serialize(PathTalentLoadout.CODEC)
            .copyOnDeath().sync(PathTalentLoadout.STREAM_CODEC).build());

    public static final Supplier<AttachmentType<PathTalentRuntime>> TALENT_RUNTIME = TYPES.register("path_talent_runtime",
        () -> AttachmentType.builder(() -> PathTalentRuntime.EMPTY).build());

    public static final Supplier<AttachmentType<net.luoshu.srps.neoforge.path.hunt.HuntMarkView>> HUNT_MARKS = TYPES.register("hunt_marks",
        () -> AttachmentType.builder(() -> net.luoshu.srps.neoforge.path.hunt.HuntMarkView.EMPTY)
            .sync(net.luoshu.srps.neoforge.path.hunt.HuntMarkView.STREAM_CODEC).build());

    public static final Supplier<AttachmentType<PathTalentDurations>> TALENT_DURATIONS = TYPES.register("path_talent_durations",
        () -> AttachmentType.builder(() -> PathTalentDurations.EMPTY).serialize(PathTalentDurations.CODEC)
            .copyOnDeath().sync(PathTalentDurations.STREAM_CODEC).build());

    private PathData() {}

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }

    public static PathState get(Entity entity) {
        return entity.getData(PROGRESS);
    }

    public static double getPathExp(Entity entity, PathType path) {
        return get(entity).progress(path).pathExp();
    }

    public static long getLevel(Entity entity, PathType path) {
        return get(entity).progress(path).level();
    }

    public static void setPathExp(Entity entity, PathType path, double points) {
        set(entity, get(entity).withProgress(path, new PathProgress(points, getLevel(entity, path))));
    }

    public static void addPathExp(Entity entity, PathType path, double amount) {
        set(entity, get(entity).withProgress(path, get(entity).progress(path).add(amount)));
    }

    public static void setLevel(Entity entity, PathType path, long level) {
        set(entity, get(entity).withProgress(path, get(entity).progress(path).withLevel(level)));
    }

    public static double getImaginaryEnergy(Entity entity) {
        return get(entity).imaginaryEnergy();
    }

    public static double getMaxImaginaryEnergy(Entity entity) {
        return get(entity).maxImaginaryEnergy();
    }

    public static void setImaginaryEnergy(Entity entity, double amount) {
        set(entity, get(entity).withImaginaryEnergy(amount));
    }

    public static void addImaginaryEnergy(Entity entity, double amount) {
        setImaginaryEnergy(entity, getImaginaryEnergy(entity) + amount);
    }

    public static void setMaxImaginaryEnergy(Entity entity, double maximum) {
        set(entity, get(entity).withMaxImaginaryEnergy(maximum));
    }

    public static void set(Entity entity, PathState progress) {
        if (entity.level().isClientSide()) {
            throw new IllegalStateException("Modify path progress on the server, not the client");
        }
        if (entity.getServer() == null || !entity.getServer().isSameThread()) {
            throw new IllegalStateException("Modify path progress on the server game thread");
        }
        progress = PathUnlocks.apply(progress);
        entity.setData(PROGRESS, progress);
        if (entity instanceof net.minecraft.server.level.ServerPlayer player)
            net.luoshu.srps.neoforge.player.PathNodeAttributes.refresh(player);
    }
}
