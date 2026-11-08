package net.luoshu.srps.neoforge.path.general.gameplay;

import net.luoshu.srps.neoforge.path.abundance.AbundanceRewards;
import net.luoshu.srps.neoforge.path.destruction.DestructionRewards;
import net.luoshu.srps.neoforge.path.elation.ElationRewards;
import net.luoshu.srps.neoforge.path.hunt.HuntRewards;
import net.luoshu.srps.neoforge.path.nihility.NihilityRewards;
import net.luoshu.srps.neoforge.path.preservation.PreservationRewards;
import net.luoshu.srps.neoforge.path.propagation.*;
import net.luoshu.srps.neoforge.path.trailblaze.TrailblazeRewards;
import net.luoshu.srps.neoforge.path.voracity.*;
import net.neoforged.bus.api.IEventBus;

// 集中注册各命途自己的奖励类及公共成功状态核对。
public final class PathGameplay {
    private PathGameplay() {}
    public static void register(IEventBus bus) {
        bus.addListener(PathTasks::tick);
        bus.addListener(PathTasks::stopped);
        // bus.addListener(RaidVictoryTracking::observe);
        // bus.addListener(RaidVictoryTracking::tick);
        // bus.addListener(RaidVictoryTracking::stopped);
        // DestructionRewards.register(bus);
        // HuntRewards.register(bus);
        // PreservationRewards.register(bus);
        // AbundanceRewards.register(bus);
        // NihilityRewards.register(bus);
        // ElationRewards.register(bus);
        // VoracityRewards.register(bus);
        TrailblazeRewards.register(bus);
        // PropagationRewards.register(bus);
    }
}
