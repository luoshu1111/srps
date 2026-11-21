package net.luoshu.srps.neoforge.system.path.general.gameplay;

import java.util.*;
import java.util.function.BooleanSupplier;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

public final class PathTasks {
    private static final Queue<Runnable> TASKS = new ArrayDeque<>();
    private static BlockRewards pendingRewards;
    private PathTasks() {}

    public static void later(Runnable action) {
        pendingRewards=null;
        TASKS.add(action);
    }

    private record Reward(ServerPlayer player,PathType path,double points,BooleanSupplier accepted) {}
    private static final class BlockRewards extends ArrayList<Reward> implements Runnable {
        @Override public void run() {
            record Source(ServerPlayer player,PathType path,double points) {}
            var counts=new LinkedHashMap<Source,Integer>();
            for(var reward:this)if(reward.accepted().getAsBoolean())
                counts.merge(new Source(reward.player(),reward.path(),reward.points()),1,Integer::sum);
            counts.forEach((source,count) -> PathRewards.grant(source.player(),source.path(),java.math.BigDecimal.valueOf(source.points()).multiply(java.math.BigDecimal.valueOf(count)).doubleValue()));
        }
    }
    public static void blockReward(ServerPlayer player,PathType path,double points,BooleanSupplier accepted) {
        if(pendingRewards==null) {pendingRewards=new BlockRewards();TASKS.add(pendingRewards);}
        pendingRewards.add(new Reward(player,path,points,accepted));
    }

    public static void tick(ServerTickEvent.Post event) {
        pendingRewards=null;
        int count = TASKS.size();
        for (int i = 0; i < count; i++) TASKS.remove().run();
    }

    public static void stopped(ServerStoppedEvent event) {
        pendingRewards=null;
        TASKS.clear();
    }
}
