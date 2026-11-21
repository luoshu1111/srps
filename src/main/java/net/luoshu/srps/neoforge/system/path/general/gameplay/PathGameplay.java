package net.luoshu.srps.neoforge.system.path.general.gameplay;

import net.luoshu.srps.neoforge.system.path.propagation.*;
import net.luoshu.srps.neoforge.system.path.voracity.*;
import net.neoforged.bus.api.IEventBus;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.PathType;

public final class PathGameplay {
    private PathGameplay() {}
    public static void register(IEventBus bus) {
        bus.addListener(PathTasks::tick);
        bus.addListener(PathTasks::stopped);
        bus.addListener(DailyPathRewards::tick);
        for(var path:PathType.enabledValues())path.definition().events().accept(bus);
        if(SrpsPaths.HUNT.enabled() || SrpsPaths.PRESERVATION.enabled()) {
            bus.addListener(RaidVictoryTracking::observe);
            bus.addListener(RaidVictoryTracking::tick);
            bus.addListener(RaidVictoryTracking::stopped);
        }
    }
}
