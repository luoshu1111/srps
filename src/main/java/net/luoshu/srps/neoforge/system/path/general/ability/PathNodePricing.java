package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.item.PathAccessory;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.world.entity.player.Player;

public record PathNodePricing(PathType path, long level, boolean playingCard) {
    public static PathNodePricing forPlayer(Player player, PathType path) {
        boolean equipped = path == SrpsPaths.ELATION && PathAccessory.ELATION_PLAYING_CARD.get().equippedStrength(player) > 0;
        return new PathNodePricing(path, PathData.getLevel(player, path), equipped);
    }

    public PathAbilityDesign.Node nodeForCost(PathAbilityDesign.Node node) {
        return path == SrpsPaths.ELATION ? node.kind().definition().fixedNumbers(node, playingCard ? 3 : 2) : node;
    }
}
