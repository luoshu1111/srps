package net.luoshu.srps.neoforge.system.path.general.progression;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.data.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;
import net.luoshu.srps.neoforge.system.path.general.ability.PathTierPurchases;

public final class PathLeveling {
    private PathLeveling() {}
    public record Target(int level) implements PathTierPurchases.Target {
        public Target {
            if(level<1 || level>PathProgress.MAX_LEVEL)throw Texts.error("srps.path_leveling.invalid_target");
        }
        public boolean available(Player player,PathType path) {
            var state=PathData.get(player);
            var progress=state.progress(path);
            return path.enabled() && state.selection().unlocked().contains(path) && progress.level()<level
                && progress.pathExp()>=costTo(progress.level(),level);
        }
        public void purchase(ServerPlayer player,PathType path) {
            if(!available(player,path))throw Texts.error("srps.node_unlock.purchase_unavailable");
            var state=PathData.get(player);
            PathData.set(player,state.withProgress(path,upgradeTo(state.progress(path),level)));
        }
        public Component label() {return Texts.component("srps.path_leveling.reached",level);}
    }
    public static long costTo(long current,long target) {
        if(current<0 || target<=current || target>PathProgress.MAX_LEVEL)throw Texts.error("srps.path_leveling.invalid_target");
        return target*target-current*current;
    }
    public static long nextCost(long level) {
        if(level<0 || level>=PathProgress.MAX_LEVEL)throw Texts.error("srps.path_leveling.text_2");
        return costTo(level,level+1);
    }
    public static PathProgress upgradeTo(PathProgress progress,long target) {
        long cost=costTo(progress.level(),target);
        if(progress.pathExp()<cost)throw Texts.error("srps.path_leveling.text_1",target,cost,progress.pathExp());
        return progress.add(-cost).withLevel(target);
    }
    public static PathProgress upgrade(PathProgress progress) {
        if(progress.level()>=PathProgress.MAX_LEVEL)throw Texts.error("srps.path_leveling.text_2");
        return upgradeTo(progress,progress.level()+1);
    }
    public static void upgrade(ServerPlayer player, PathType path) {
        path.requireEnabled();
        PathData.set(player, PathData.get(player).withProgress(path, upgrade(PathData.get(player).progress(path))));
    }
}
