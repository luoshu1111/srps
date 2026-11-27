package net.luoshu.srps.neoforge.system.path.general.data;

import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.progression.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth;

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
            throw new IllegalStateException("srps.path_data.text_2");
        }
        if (entity.getServer() == null || !entity.getServer().isSameThread()) {
            throw new IllegalStateException("srps.path_data.text_1");
        }
        progress = PathUnlocks.apply(progress);
        var previous=get(entity);
        entity.setData(SrpsPathData.PROGRESS, progress);
        if (entity instanceof ServerPlayer player && changedGrowth(previous,progress)) {
            if (!previous.selection().primary().equals(progress.selection().primary()))
                net.luoshu.srps.neoforge.item.PathAccessory.refreshEquipment(player);
            PathInterfaceGrowth.reconcile(player);
            PathNodeAttributes.refresh(player);
        }
    }
    private static boolean changedGrowth(PathState previous,PathState current) {
        if(!previous.selection().equals(current.selection()))return true;
        for(var entry:current.paths().entrySet())
            if(entry.getValue().level()!=previous.progress(entry.getKey()).level())return true;
        return false;
    }
}
