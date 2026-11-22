package net.luoshu.srps.neoforge.ui.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeMenu;

import net.luoshu.srps.neoforge.system.path.general.ability.*;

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
import net.luoshu.srps.neoforge.client.ui.PathPageTransition;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import net.luoshu.srps.neoforge.registry.SrpsPathData;

public final class PathAbilityMenu {
    private record Editing(PathType path,PathAbilityPresets.Snapshot initial) {}
    private static final java.util.Map<ServerPlayer,Editing> EDITING=new java.util.WeakHashMap<>();
    public static void closed(net.neoforged.neoforge.event.entity.player.PlayerContainerEvent.Close event) {
        if(!(event.getEntity() instanceof ServerPlayer player)
            || !(event.getContainer() instanceof com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu menu)
            || menu.getModularUI().select("#ability-shell").findAny().isEmpty())return;
        var editing=EDITING.remove(player);
        if(editing!=null && player.isAlive() && !PathData.get(player).selection().primary().filter(editing.path()::equals).isPresent()
            && !editing.initial().equals(PathAbilityPresets.capture(player,editing.path())))
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                new net.luoshu.srps.neoforge.network.InactivePathNoticePayload(editing.path()));
    }
    private static final String FIRST_WIRE_COMPLETE="srps:first_wire_complete";

    private static boolean needsFirstWireGuide(ServerPlayer player,PathType path) {
        var data=player.getPersistentData();
        var persisted=data.getCompound(Player.PERSISTED_NBT_TAG);
        if(persisted.getBoolean(FIRST_WIRE_COMPLETE))return false;
        var designs=player.getData(SrpsPathData.ABILITY_DESIGNS);
        if(designs.paths().values().stream().flatMap(graph -> graph.edges().stream()).anyMatch(edge -> edge.from().startsWith("root."))) {
            persisted.putBoolean(FIRST_WIRE_COMPLETE,true);
            data.put(Player.PERSISTED_NBT_TAG,persisted);
            return false;
        }
        var owned=PathNodeUnlocks.owned(player);
        return !owned.isEmpty() && PathAbilitySources.supported(path) && PathInterfaceGrowth.slotCount(player,path)>0
            && PathNodeUnlocks.plans().stream().anyMatch(plan -> plan.branches().getFirst().ownedBy(owned)
                && !plan.kind().judgment() && plan.initial().configuration().available(path));
    }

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
        if(player instanceof ServerPlayer server) {
            PathAbilityEditHistory.begin(server,path);
            EDITING.put(server,new Editing(path,PathAbilityPresets.capture(player,path)));
        }
        Component[] message={Texts.component(PathInterfaceGrowth.slotCount(player,path)>0
            ?"srps.path_ability_menu.text_8":"srps.path_ability_sources.text_1")};
        var header=new UIElement().addClass("tree-header");
        header.addChild(new Label().setText(Texts.component("srps.path_ability_menu.text_7", path.displayName())).addClass("tree-heading"));
        var info=new Label();info.addClass("tree-summary");
        info.bind(DataBindingBuilder.componentS2C(() -> Texts.component("srps.path_ability_menu.text_6", PathData.getLevel(player,path), PathUiSupport.points(PathData.getPathExp(player,path)))).build());
        header.addChild(info);
        var tools=new UIElement().addClass("ability-toolbar").addClass("tooltip-icon-list");
        var back=PathUiSupport.action(player,"srps.path_ability_menu.text_5",p -> PathMenu.open(p,path),message);
        EditorIcon.BACK.apply(back,back.text.getText());back.setId("ability-back");tools.addChild(back);
        if(player.level().isClientSide()) {
            PathPageTransition.back(back,path,"graph");
            PathPageTransition.destination(root,path,"graph");
        }
        var skills=PathUiSupport.action(player,"srps.path_ability_menu.text_4",p -> PathSkillTreeMenu.open(p,path),message);
        EditorIcon.UPGRADE.apply(skills,skills.text.getText());
        skills.setId("ability-skill-tree");tools.addChild(skills);
        PathUiSupport.enabled(tools,skills,() -> PathData.get(player).selection().unlocked().contains(path));
        root.addChildren(header,tools);
        {
            var canvas=new PathAbilityCanvas(player,path,message);
            var nodes=EditorIcon.ADD.button("srps.path_ability_menu.text_3").setOnClick(e -> {if(e.button==0)canvas.openNodePalette();});nodes.setId("ability-add-node");
            nodes.addClass("primary-action");
            nodes.setActive(canvas.canAddNode());
            tools.addEventListener(UIEvents.TICK,e -> nodes.setActive(canvas.canAddNode()));
            tools.addChild(nodes);
            var guide=new BindableValue<Boolean>(false);
            guide.setId("first-wire-guide");
            guide.setAllowHitTest(false);guide.setDisplay(false);
            guide.registerValueListener(visible -> guide.setDisplay(Boolean.TRUE.equals(visible)));
            guide.bind(DataBindingBuilder.boolS2C(() -> player instanceof ServerPlayer server && needsFirstWireGuide(server,path)).build());
            root.addChild(guide);
            if(player.level().isClientSide())
                PathVisuals.firstWireGuide(guide,() -> canvas.firstWireTarget(nodes));
            tools.addChild(new UIElement().addClass("ability-toolbar-spacer"));
            var reset=EditorIcon.RECENTER.button("srps.path_ability_menu.text_2").setOnClick(e -> {if(e.button==0)canvas.resetView();});reset.setId("ability-reset-view");tools.addChild(reset);
            var collapse=EditorIcon.COLLAPSE.button("srps.path_ability_menu.text_1").setOnClick(e -> {if(e.button==0)canvas.collapseAll();});
            collapse.setId("ability-collapse");collapse.setActive(PathAbilitySources.supported(path));tools.addChild(collapse);
            tools.addChild(PathAbilityPresetUI.create(player,path,message,root));
            root.addChild(canvas);
            canvas.attachNodeTooltips(root);
        }
        var status=new Label();status.setId("ability-status");status.addClass("ability-status");
        status.bind(DataBindingBuilder.componentS2C(() -> Texts.component("srps.path_ability_menu.format_1", message[0], player.getData(SrpsPathData.CIRCUIT_STATE).status())).build());root.addChild(status);
        return PathUiSupport.finish(root,player);
    }
}
