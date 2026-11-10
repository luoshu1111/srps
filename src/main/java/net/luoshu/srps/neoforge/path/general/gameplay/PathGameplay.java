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
        for(var path:net.luoshu.srps.neoforge.path.general.PathType.ENABLED)switch(path) {
            case DESTRUCTION -> DestructionRewards.register(bus);
            case HUNT -> HuntRewards.register(bus);
            case PRESERVATION -> PreservationRewards.register(bus);
            case ABUNDANCE -> AbundanceRewards.register(bus);
            case NIHILITY -> NihilityRewards.register(bus);
            case ELATION -> ElationRewards.register(bus);
            case VORACITY -> VoracityRewards.register(bus);
            case TRAILBLAZE -> TrailblazeRewards.register(bus);
            case PROPAGATION -> PropagationRewards.register(bus);
        }
        if(net.luoshu.srps.neoforge.path.general.PathType.HUNT.enabled() || net.luoshu.srps.neoforge.path.general.PathType.PRESERVATION.enabled()) {
            bus.addListener(RaidVictoryTracking::observe);
            bus.addListener(RaidVictoryTracking::tick);
            bus.addListener(RaidVictoryTracking::stopped);
        }
    }
}
