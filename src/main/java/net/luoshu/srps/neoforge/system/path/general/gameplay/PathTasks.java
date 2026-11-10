package net.luoshu.srps.neoforge.system.path.general.gameplay;

import java.util.ArrayDeque;
import java.util.Queue;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

// 在服务端本刻结束后核对可取消事件的最终结果。
public final class PathTasks {
    private static final Queue<Runnable> TASKS = new ArrayDeque<>();
    private PathTasks() {}

    public static void later(Runnable action) {
        TASKS.add(action);
    }

    public static void tick(ServerTickEvent.Post event) {
        int count = TASKS.size();
        for (int i = 0; i < count; i++) TASKS.remove().run();
    }

    public static void stopped(ServerStoppedEvent event) {
        TASKS.clear();
    }
}
