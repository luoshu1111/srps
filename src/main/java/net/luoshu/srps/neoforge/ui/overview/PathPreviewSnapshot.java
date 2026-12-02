package net.luoshu.srps.neoforge.ui.overview;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeUI;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityCanvas;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.*;
import java.util.List;
import net.minecraft.network.chat.Component;

public final class PathPreviewSnapshot {
    private PathPreviewSnapshot() {}
    public static CompoundTag capture(Player player,PathType path,boolean tree) {
        var tag=new CompoundTag();
        if(player.level().isClientSide())return tag;
        tag.putInt("level",(int)PathData.getLevel(player,path));
        if(tree) {
            var accessories = new CompoundTag();
            player.getData(net.luoshu.srps.neoforge.registry.SrpsPathData.ACCESSORIES)
                .forEach((id, progress) -> accessories.putInt(id.toString(), progress.tier()));
            tag.put("accessories", accessories);
            var branches=new ListTag();
            for(var branch:PathInterfaceGrowthPlan.forPath(path).branches()) {
                var entry=new CompoundTag();entry.putBoolean("owned",PathInterfaceGrowth.owned(player,path,branch.id()));
                entry.putInt("grant",PathInterfaceGrowth.branchGrant(player,path,branch.id()));entry.putInt("amount",PathInterfaceGrowthPlan.forPath(path).amount(branch.id(),PathAbilityConfig.interfaceCapacityLimit()));branches.add(entry);
            }
            tag.put("branches",branches);
            tag.putString("node_unlocks",String.join(";",net.luoshu.srps.neoforge.system.path.general.ability.PathNodeUnlocks.owned(player)));
        } else if(PathAbilitySources.supported(path)) {
            tag.putBoolean("playing_card",PathNodePricing.forPlayer(player,path).playingCard());
            tag.put("graph",PathAbilityDesign.Graph.CODEC.encodeStart(NbtOps.INSTANCE,PathAbilityCircuits.graph(player,path)).getOrThrow());
            tag.putString("next",Component.Serializer.toJson(PathInterfaceGrowth.nextDescription(player,path),player.registryAccess()));
            var slots=new ListTag();
            for(int i=0;i<PathInterfaceGrowth.slotCount(player,path);i++) {
                var slot=new CompoundTag();slot.put("rule",PathAbilityRule.CODEC.encodeStart(NbtOps.INSTANCE,PathAbilitySources.rule(player,path,i)).getOrThrow());
                int capacity=PathInterfaceGrowth.capacity(player,path,i);
                slot.putInt("capacity",capacity);
                slot.putDouble("remaining",PathAbilityCircuits.remaining(player,path,PathAbilityDesign.rootId(i)));slots.add(slot);
            }
            tag.put("slots",slots);
        }
        return tag;
    }
    @OnlyIn(Dist.CLIENT)
    public static void show(UIElement view,Player player,PathType path,boolean tree,CompoundTag data) {
        if(!data.contains("level"))return;
        view.clearAllChildren();
        var canvas=tree?PathSkillTreeUI.create(player,path,List.of(),data):new PathAbilityCanvas(player,path,new Component[]{Component.empty()},data);
        canvas.addClass("path-snapshot-canvas");
        view.addChild(canvas);
    }
}
