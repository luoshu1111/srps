package net.luoshu.srps.neoforge.system.path.hunt;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathTasks;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

// 巡猎命途独立处理敌对击杀、反击、BOSS和袭击胜利。
public final class HuntRewards {
    private HuntRewards() {}
    public static void register(IEventBus bus) { bus.addListener(EventPriority.LOWEST, HuntRewards::death); }
    private static void death(LivingDeathEvent event) {
        var victim = event.getEntity();
        ServerPlayer player = PathRewards.killer(victim, event.getSource());
        if (player == null) return;
        boolean retaliate = player.getLastHurtByMob() == victim;
        boolean hostile = victim instanceof Enemy;
        boolean boss = victim.getType().is(Tags.EntityTypes.BOSSES);
        double bossPoints = Math.min(100, victim.getMaxHealth() * 0.1 + victim.getArmorValue() * 0.5);
        PathTasks.later(() -> {
            if (event.isCanceled() || victim.isAlive()) return;
            if (hostile) PathRewards.grant(player, SrpsPaths.HUNT, 1);
            if (retaliate) PathRewards.grant(player, SrpsPaths.HUNT, 2);
            if (boss) PathRewards.grant(player, SrpsPaths.HUNT, bossPoints, 100);
            if (hostile || retaliate) PathRewards.unlock(player, SrpsPaths.HUNT);
        });
    }
    public static void raidWon(ServerPlayer player, String id) {
        if (PathRewards.first(player, "hunt/raids", id)) PathRewards.grant(player, SrpsPaths.HUNT, 200);
    }
}
