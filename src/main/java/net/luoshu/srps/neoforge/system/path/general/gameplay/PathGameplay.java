package net.luoshu.srps.neoforge.system.path.general.gameplay;

import net.luoshu.srps.neoforge.system.path.propagation.*;
import net.luoshu.srps.neoforge.system.path.voracity.*;
import net.neoforged.bus.api.IEventBus;

// 集中注册各命途自己的奖励类及公共成功状态核对。
public final class PathGameplay {
    private PathGameplay() {}
    public static void register(IEventBus bus) {
        bus.addListener(PathTasks::tick);
        bus.addListener(PathTasks::stopped);
        for(var path:net.luoshu.srps.neoforge.system.path.general.PathType.enabledValues())path.definition().events().accept(bus);
        if(net.luoshu.srps.neoforge.registry.SrpsPaths.HUNT.enabled() || net.luoshu.srps.neoforge.registry.SrpsPaths.PRESERVATION.enabled()) {
            bus.addListener(RaidVictoryTracking::observe);
            bus.addListener(RaidVictoryTracking::tick);
            bus.addListener(RaidVictoryTracking::stopped);
        }
    }
}
