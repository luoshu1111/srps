package net.luoshu.srps.neoforge.ui.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeMenu;

import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilitySources;

import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class PathAbilityMenu {
    private PathAbilityMenu() {}
    private static ResourceLocation id(PathType path) {return path.resourceId().withPath("ability_"+path.resourceId().getPath());}
    public static void register() {
        for(var path:PathType.enabledValues())PlayerUIMenuType.register(id(path),holder -> player -> create(player,path));
    }
    public static void open(ServerPlayer player,PathType path) {
        path.requireEnabled();
        if(!PathData.get(player).selection().unlocked().contains(path))throw Texts.error("srps.path_ability_menu.text_9");
        PathUiSupport.open(player,id(path));
    }
    public static ModularUI create(Player player,PathType path) {
        path.requireEnabled();
        var root=new UIElement().setId("ability-shell");
        if(player instanceof ServerPlayer server)net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityEditHistory.begin(server,path);
        net.minecraft.network.chat.Component[] message={Texts.component("srps.path_ability_menu.text_8")};
        var header=new UIElement().addClass("tree-header");
        header.addChild(new Label().setText(Texts.component("srps.path_ability_menu.text_7", path.displayName())).addClass("tree-heading"));
        var info=new Label();info.addClass("tree-summary");
        info.bind(DataBindingBuilder.componentS2C(() -> Texts.component("srps.path_ability_menu.text_6", PathData.getLevel(player,path), PathUiSupport.points(PathData.getPathExp(player,path)))).build());
        header.addChild(info);
        var tools=new UIElement().addClass("ability-toolbar");
        var back=PathUiSupport.action(player,"srps.path_ability_menu.text_5",p -> PathMenu.open(p,path),message);back.setId("ability-back");tools.addChild(back);
        if(player.level().isClientSide()) {
            net.luoshu.srps.neoforge.client.ui.PathPageTransition.back(back,path,"graph");
            net.luoshu.srps.neoforge.client.ui.PathPageTransition.destination(root,path,"graph");
        }
        var skills=PathUiSupport.action(player,"srps.path_ability_menu.text_4",p -> PathSkillTreeMenu.open(p,path),message);
        skills.setId("ability-skill-tree");tools.addChild(skills);
        PathUiSupport.enabled(tools,skills,() -> PathData.get(player).selection().unlocked().contains(path));
        root.addChildren(header,tools);
        {
            var canvas=new PathAbilityCanvas(player,path,message);
            var nodes=new Button().setText(Texts.component("srps.path_ability_menu.text_3")).setOnClick(e -> {if(e.button==0)canvas.openNodePalette();});nodes.setId("ability-add-node");
            nodes.setActive(PathAbilitySources.supported(path));tools.addChild(nodes);
            tools.addChild(new UIElement().addClass("ability-toolbar-spacer"));
            var reset=new Button().setText(Texts.component("srps.path_ability_menu.text_2")).setOnClick(e -> {if(e.button==0)canvas.resetView();});reset.setId("ability-reset-view");tools.addChild(reset);
            var collapse=new Button().setText(Texts.component("srps.path_ability_menu.text_1")).setOnClick(e -> {if(e.button==0)canvas.collapseAll();});
            collapse.setId("ability-collapse");collapse.setActive(PathAbilitySources.supported(path));tools.addChild(collapse);
            tools.addChild(PathAbilityPresetUI.create(player,path,message,root));
            root.addChildren(canvas,canvas.hint());
            canvas.attachNodeTooltips(root);
        }
        var status=new Label();status.setId("ability-status");status.addClass("ability-status");
        status.bind(DataBindingBuilder.componentS2C(() -> Texts.component("srps.path_ability_menu.format_1", message[0], player.getData(net.luoshu.srps.neoforge.registry.SrpsPathData.CIRCUIT_STATE).status())).build());root.addChild(status);
        return PathUiSupport.finish(root,player);
    }
}
