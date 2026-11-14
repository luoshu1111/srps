package net.luoshu.srps.neoforge.ui.tree;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;

import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.progression.PathLeveling;
import net.luoshu.srps.neoforge.system.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.system.path.general.PathType;

import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class PathSkillTreeMenu {
    private PathSkillTreeMenu() {}
    private static ResourceLocation id(PathType path) { return path.resourceId().withPath("skill_tree_"+path.resourceId().getPath()); }
    public static void register() {
        for (var path : PathType.enabledValues()) PlayerUIMenuType.register(id(path), player -> uiPlayer -> create(uiPlayer, path));
    }
    public static void open(ServerPlayer player, PathType path) {
        path.requireEnabled();
        if (!PathData.get(player).selection().unlocked().contains(path)) throw Texts.error("srps.path_skill_tree_menu.text_6");
        PathUiSupport.open(player, id(path));
    }
    public static ModularUI create(Player player, PathType path) {
        path.requireEnabled();
        var root = new UIElement().setId("skill-tree-shell");
        var message = new net.minecraft.network.chat.Component[] {Texts.component("srps.path_skill_tree_menu.text_5")};
        var title = new Label().setText(Texts.component("srps.path_skill_tree_menu.text_4", path.displayName()));
        title.addClass("tree-heading");
        var info = new Label();
        info.addClass("tree-summary");
        info.bind(DataBindingBuilder.componentS2C(() -> Texts.component("srps.path_skill_tree_menu.text_3", PathData.getLevel(player, path), PathUiSupport.points(PathData.getPathExp(player, path)))).build());
        var tools = new UIElement().addClass("tree-toolbar");
        var back = PathUiSupport.action(player, "srps.path_skill_tree_menu.text_2", target -> PathMenu.open(target, path), message);
        back.setId("skill-tree-back");
        if(player.level().isClientSide()) {
            net.luoshu.srps.neoforge.client.ui.PathPageTransition.back(back,path,"tree");
            net.luoshu.srps.neoforge.client.ui.PathPageTransition.destination(root,path,"tree");
        }
        var upgrade = PathUiSupport.action(player, "srps.path_skill_tree_menu.text_1", target -> {
            if (!PathData.get(target).selection().unlocked().contains(path)) throw Texts.error("srps.path_selection.text_2");
            PathLeveling.upgrade(target, path);
        }, message);
        upgrade.setId("skill-tree-upgrade");
        var abilities=PathUiSupport.action(player,"srps.path_menu.text_1",target -> PathAbilityMenu.open(target,path),message);
        abilities.setId("skill-tree-ability-editor");abilities.addClass("ability-navigation");
        tools.addChildren(back, upgrade, abilities);
        PathUiSupport.enabled(tools,upgrade,() -> PathData.get(player).selection().unlocked().contains(path)
            && PathData.getLevel(player,path)<PathProgress.MAX_LEVEL);
        PathUiSupport.enabled(tools,abilities,() -> PathData.get(player).selection().unlocked().contains(path));
        var status = new Label();
        status.addClass("menu-status");
        status.bind(DataBindingBuilder.componentS2C(() -> Texts.component(message[0])).build());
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
        return PathSkillTreeUI.create(player,path,path.definition().milestones().stream().map(node -> new PathSkillTreeUI.Node(node.level(),node.title(),node.description())).toList());
    }
}

