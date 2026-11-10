package net.luoshu.srps.neoforge.ui.tree;

import net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;

import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.progression.PathLeveling;
import net.luoshu.srps.neoforge.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.path.general.PathType;

import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

// 每条命途的技能树独立打开菜单，并返回原命途档案。
public final class PathSkillTreeMenu {
    private PathSkillTreeMenu() {}
    private static ResourceLocation id(PathType path) { return ResourceLocation.fromNamespaceAndPath("srps", "skill_tree_" + path.getSerializedName()); }
    public static void register() {
        for (var path : PathType.ENABLED) PlayerUIMenuType.register(id(path), player -> uiPlayer -> create(uiPlayer, path));
    }
    public static void open(ServerPlayer player, PathType path) {
        path.requireEnabled();
        if (!PathData.get(player).selection().unlocked().contains(path)) throw new IllegalArgumentException("此命途尚未开启，无法打开技能树");
        PlayerUIMenuType.openUI(player, id(path));
    }
    public static ModularUI create(Player player, PathType path) {
        path.requireEnabled();
        var root = new UIElement().setId("skill-tree-shell");
        var message = new String[] {"分支按顺序解锁；连线请进入能力编辑。"};
        var title = new Label().setText(path.displayName() + " · 升级和技能树解锁");
        title.addClass("tree-heading");
        var info = new Label();
        info.addClass("tree-summary");
        info.bind(DataBindingBuilder.componentS2C(() -> Component.literal("等级 " + PathData.getLevel(player, path)
            + "/100\n命途点数 " + PathData.getPathExp(player, path))).build());
        var tools = new UIElement().addClass("tree-toolbar");
        var back = PathUiSupport.action(player, "返回命途菜单", target -> PathMenu.open(target, path), message);
        back.setId("skill-tree-back");
        var upgrade = PathUiSupport.action(player, "提升等级", target -> {
            if (!PathData.get(target).selection().unlocked().contains(path)) throw new IllegalArgumentException("此命途尚未开启");
            PathLeveling.upgrade(target, path);
        }, message);
        upgrade.setId("skill-tree-upgrade");
        var abilities=PathUiSupport.action(player,"命途能力编辑",target -> PathAbilityMenu.open(target,path),message);
        abilities.setId("skill-tree-ability-editor");abilities.addClass("ability-navigation");
        tools.addChildren(back, upgrade, abilities);
        PathUiSupport.enabled(tools,upgrade,() -> PathData.get(player).selection().unlocked().contains(path)
            && PathData.getLevel(player,path)<PathProgress.MAX_LEVEL);
        PathUiSupport.enabled(tools,abilities,() -> PathData.get(player).selection().unlocked().contains(path));
        var status = new Label();
        status.addClass("menu-status");
        status.bind(DataBindingBuilder.componentS2C(() -> Component.literal(message[0])).build());
        var header=new UIElement().addClass("tree-header");header.addChild(title);
        var workspace=tree(player,path);
        var sidebar=new UIElement().addClass("tree-sidebar");
        var details=new ScrollerView();details.addClass("tree-sidebar-details");
        details.scrollerStyle(s -> s.mode(com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode.VERTICAL)
            .verticalScrollDisplay(com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay.AUTO)
            .horizontalScrollDisplay(com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay.NEVER).scrollerViewStyle(3));
        details.viewContainer.layout(l -> l.widthPercent(100).gapAll(6));
        details.viewPort.layout(l -> l.paddingAll(0));
        if(player.level().isClientSide())details.viewPort.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {});
        details.viewContainer.addChild(info);
        var hints=new UIElement().addClass("tree-sidebar-hints");
        for(var child:java.util.List.copyOf(workspace.getChildren())) {
            if(child.hasClass("node-inspector")) {workspace.removeChild(child);details.viewContainer.addChild(child);}
            else if(child.hasClass("branch-feedback")) {workspace.removeChild(child);hints.addChild(child);}
        }
        hints.addChild(status);
        sidebar.addChildren(tools,details,hints);
        var body=new UIElement().addClass("tree-body");body.addChildren(sidebar,workspace);
        root.addChildren(header,body);
        return PathUiSupport.finish(root, player);
    }
    private static UIElement tree(Player player, PathType path) {
        return switch (path) {
            case DESTRUCTION -> net.luoshu.srps.neoforge.path.destruction.DestructionSkillTreeUI.create(player);
            case HUNT -> net.luoshu.srps.neoforge.path.hunt.HuntSkillTreeUI.create(player);
            case ABUNDANCE -> net.luoshu.srps.neoforge.path.abundance.AbundanceSkillTreeUI.create(player);
            case NIHILITY -> net.luoshu.srps.neoforge.path.nihility.NihilitySkillTreeUI.create(player);
            case PRESERVATION -> net.luoshu.srps.neoforge.path.preservation.PreservationSkillTreeUI.create(player);
            case ELATION -> net.luoshu.srps.neoforge.path.elation.ElationSkillTreeUI.create(player);
            case VORACITY -> net.luoshu.srps.neoforge.path.voracity.VoracitySkillTreeUI.create(player);
            case PROPAGATION -> net.luoshu.srps.neoforge.path.propagation.PropagationSkillTreeUI.create(player);
            case TRAILBLAZE -> net.luoshu.srps.neoforge.path.trailblaze.TrailblazeSkillTreeUI.create(player);
        };
    }
}

