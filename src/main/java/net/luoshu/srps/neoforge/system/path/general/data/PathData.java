package net.luoshu.srps.neoforge.system.path.general.data;

import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.progression.PathNodeAttributes;
import net.luoshu.srps.neoforge.system.path.general.progression.PathUnlocks;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

// 访问实体命途数据，并在服务端修改后同步客户端。
public final class PathData {
    private PathData() {}

    public static PathState get(Entity entity) {
        return entity.getData(SrpsPathData.PROGRESS);
    }

    public static double getPathExp(Entity entity, PathType path) {
        return get(entity).progress(path).pathExp();
    }

    public static long getLevel(Entity entity, PathType path) {
        return get(entity).progress(path).level();
    }

    public static void setPathExp(Entity entity, PathType path, double points) {
        path.requireEnabled();
        set(entity, get(entity).withProgress(path, new PathProgress(points, getLevel(entity, path))));
    }

    public static void addPathExp(Entity entity, PathType path, double amount) {
        path.requireEnabled();
        set(entity, get(entity).withProgress(path, get(entity).progress(path).add(amount)));
    }

    public static void setLevel(Entity entity, PathType path, long level) {
        path.requireEnabled();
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
        entity.setData(SrpsPathData.PROGRESS, progress);
        if (entity instanceof ServerPlayer player) {
            net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth.reconcile(player);
            PathNodeAttributes.refresh(player);
        }
    }
}
