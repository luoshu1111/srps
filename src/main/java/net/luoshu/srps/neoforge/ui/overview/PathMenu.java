package net.luoshu.srps.neoforge.ui.overview;

import net.minecraft.network.chat.ComponentUtils;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu;
import net.luoshu.srps.neoforge.ui.common.*;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeMenu;
import net.luoshu.srps.neoforge.registry.SrpsPaths;

import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.progression.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;

import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import net.luoshu.srps.neoforge.client.ui.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import java.util.*;
import net.luoshu.srps.neoforge.ui.energy.ImaginaryEnergyMenu;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.*;
import net.neoforged.api.distmarker.*;

public final class PathMenu {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("srps", "paths");
    private static final Map<PathType, String> INTRODUCTIONS = Map.of(
        SrpsPaths.TRAILBLAZE, "srps.path_menu.introduction.trailblaze",
        SrpsPaths.ERUDITION, "srps.path_menu.introduction.erudition",
        SrpsPaths.ABUNDANCE, "srps.path_menu.introduction.abundance",
        SrpsPaths.PRESERVATION, "srps.path_menu.introduction.preservation"
    );
    private static final Map<PathType, String> WARNINGS = Map.of(
        SrpsPaths.ABUNDANCE, "srps.path_menu.text_6",
        SrpsPaths.ELATION, "srps.path_menu.warning.elation"
    );
    private PathMenu() {}
    public static void register() {
        PlayerUIMenuType.register(ID, player -> PathMenu::create);
        for (var path : PathType.enabledValues()) PlayerUIMenuType.register(detailId(path), player -> uiPlayer -> create(uiPlayer, path));
        PathSkillTreeMenu.register();
        PathAbilityMenu.register();
        ImaginaryEnergyMenu.register();
    }
    private static ResourceLocation detailId(PathType path) { return path.resourceId().withPath("path_"+path.resourceId().getPath()); }
    public static void open(ServerPlayer player, PathType path) {
        path.requireEnabled(); PathUiSupport.open(player, detailId(path)); }
    public static void open(ServerPlayer player) { PathUiSupport.open(player, ID); }
    public static ModularUI create(Player player) { return create(player, null); }
    public static ModularUI create(Player player, PathType path) {
        if (path != null) path.requireEnabled();
        var root = new UIElement().setId("paths-shell");
        Component[] message = {Texts.component("")};
        root.addChild(path == null ? overview(player, message, root) : page(player, path, message));
        var status=new Label(); status.addClass("menu-status");
        if (path == null) status.addClass("path-selection-summary");
        status.bind(DataBindingBuilder.componentS2C(() -> Texts.component(path == null ? selectionSummary(player) : message[0])).build());
        root.addChild(status);
        if(player.level().isClientSide()) {
            if(path==null)PathVisuals.galaxySpace(root);
            AbilityNodeTooltip.install(root,PathMenu::pathTooltip);
            if(path!=null)PathPageTransition.destination(root,path,"detail");
        }
        return path == null ? PathUiSupport.finish(root, player,
            MainPageNavigation.create(player, false, message))
            : PathUiSupport.finish(root, player);
    }
    private static Component selectionSummary(Player player) {
        var selection = PathData.get(player).selection();
        var unlocked = new ArrayList<String>();
        var locked = new ArrayList<String>();
        for (var path : PathType.enabledValues()) {
            (selection.unlocked().contains(path) ? unlocked : locked).add(path.displayName());
        }
        return Texts.component("srps.path_menu.text_24", selection.primary().filter(PathType::enabled).map(PathType::displayName).orElse("srps.path_menu.text_23"), (unlocked.isEmpty() ? "srps.path_menu.text_23" : Texts.list(",", unlocked)), (locked.isEmpty() ? "srps.path_menu.text_23" : Texts.list(",", locked)));
    }
    @OnlyIn(Dist.CLIENT)
    private static AbilityNodeTooltip.Content pathTooltip(UIElement element) {
        if(!element.hasClass("path-card"))return null;
        var path=PathType.enabledValues().stream().filter(value -> element.getId().equals("path-card-"+value.elementId())).findFirst().orElse(null);
        if(path==null)return null;
        String title=path.displayName(),copy="srps.path_menu.text_22";
        if(Screen.hasControlDown()) {
            title="srps.path_menu.text_21";
            copy=ComponentUtils.formatList(PathPointSources.entries(path),Component.literal("\n")).getString()+"\n"+PathPointSources.note(path);
        } else if(Screen.hasShiftDown()) {
            title="srps.path_menu.text_20";
            copy=Texts.format("srps.path_menu.text_19", PathUnlocks.condition(path));
        }
        return new AbilityNodeTooltip.Content(title,copy,List.of(),List.of(),List.of());
    }
    private static UIElement overview(Player player, Component[] message, UIElement root) {
        var overview = new UIElement().addClass("overview");
        overview.addChild(new UIElement().addClass("page-heading-row").addChild(new Label().setText(Texts.component("srps.path_menu.text_18")).addClass("page-heading")));
        var orbit = new UIElement().addClass("constellation").addClass("tooltip-icon-list");
        var center = new UIElement().addClass("constellation-center");
        center.addChild(new Label().setText(Texts.component("srps.path_menu.text_17")).addClass("center-heading"));
        var primary=new Label(); primary.addClass("muted");
        primary.bind(DataBindingBuilder.componentS2C(() -> Texts.component(PathData.get(player).selection().primary().filter(PathType::enabled).map(p -> Texts.component("srps.path_menu.text_16", p.displayName())).orElseGet(() -> Texts.component("srps.path_menu.text_15")))).build());
        center.addChild(primary);
        var energy = new Label().setText(Texts.component("srps.path_menu.text_14")).addClass("micro");
        center.addChild(energy);
        orbit.addChild(center);
        var cards = player.level().isClientSide() ? PathGalaxy.cardLayer() : new UIElement();
        cards.addClass("constellation-cards");
        cards.setAllowHitTest(false);
        orbit.addChild(cards);
        for (var path : PathType.enabledValues()) {
            var card = PathUiSupport.action(player, "", target -> open(target, path), message);
            card.setId("path-card-"+path.elementId()); card.addClass("path-card"); card.removeChild(card.text);
            var marker = new UIElement().addClass("path-marker");
            var logo = new UIElement().addClass("path-logo");
            marker.addChild(logo);
            var state = PathUiSupport.state(player,path);
            var label = new Label().setText(path.displayName()).addClass("path-name");
            card.addChildren(marker,label,state);
            cards.addChild(card);
            if (player.level().isClientSide()) {
                PathConstellationTransition.bind(card,path,false);
                PathVisuals.emblem(marker, state::getValue);
                logo.getStyle().backgroundTexture(PathVisuals.logo(path,"galaxy_logo"));
                logo.getStyle().color(state.getValue()==0?0xFF626973:0xFFFFFFFF);
                state.registerValueListener(value -> logo.getStyle().color(value==0?0xFF626973:0xFFFFFFFF));
            }
        }
        var rotation = new Button();rotation.removeChild(rotation.text);
        rotation.setId("galaxy-rotation");rotation.addClass("galaxy-rotation").addClass("path-icon-action").addClass("path-return-action").addClass("transition-with-text");
        overview.addChild(orbit);
        root.addChild(rotation);
        if(player.level().isClientSide()) PathVisuals.orbit(orbit,cards,rotation);
        return overview;
    }
    private static UIElement page(Player player, PathType path, Component[] message) {
        var page=new UIElement().addClass("path-page").setId("path-page-"+path.elementId());
        page.addChild(new UIElement().addClass("page-heading-row").addChild(new Label().setText(Texts.component("srps.path_menu.format_1", path.displayName(), path.getSerializedName().toUpperCase(Locale.ROOT))).addClass("page-heading")));
        var body=new UIElement().addClass("dossier-body");
        var dossier=new UIElement().addClass("dossier");
        var portrait=new UIElement().addClass("path-portrait");
        var logo=new UIElement().addClass("portrait-logo");
        var state=PathUiSupport.state(player,path);
        portrait.addChildren(logo,state);
        var stateLabel=new Label(); stateLabel.addClass("muted");
        stateLabel.bind(DataBindingBuilder.componentS2C(() -> Texts.component(PathData.get(player).selection().primary().filter(path::equals).isPresent()?"srps.path_menu.text_13":PathData.get(player).selection().unlocked().contains(path)?"srps.path_menu.text_12":"srps.path_menu.text_11")).build());
        var level=new Label(); level.addClass("stat-value");
        level.bind(DataBindingBuilder.componentS2C(() -> Texts.component("srps.path_menu.text_10", PathData.getLevel(player,path))).build());
        var points=new Label();
        points.addClass("dossier-points");
        points.bind(DataBindingBuilder.componentS2C(() -> Texts.component("srps.path_menu.text_9", PathUiSupport.points(PathData.getPathExp(player,path)))).build());
        var cost=new Label(); cost.addClass("muted");
        cost.bind(DataBindingBuilder.componentS2C(() -> PathData.getLevel(player,path)<100?Texts.component("srps.path_menu.text_8", PathLeveling.nextCost(PathData.getLevel(player,path))):Texts.component("srps.path_detail_actions.text_13")).build());
        var information=new UIElement().addClass("path-information-actions").addClass("tooltip-icon-list");
        information.addChild(informationButton(player,false,INTRODUCTIONS.getOrDefault(path,"srps.path_menu.text_7")));
        var warning=WARNINGS.get(path);
        if(warning!=null)information.addChild(informationButton(player,true,warning));
        dossier.addChildren(portrait,stateLabel,level,points,cost,information);
        var actions=new UIElement().addClass("path-preview-workspace");
        var top=new UIElement().addClass("path-preview-top");
        var abilities=preview(player,path,false,message);
        var skills=preview(player,path,true,message);
        top.addChildren(abilities,PathDetailActions.create(player,path,page,message));
        actions.addChildren(top,skills);
        body.addChildren(dossier,actions);page.addChild(body);
        if(player.level().isClientSide()) {
            logo.getStyle().backgroundTexture(PathVisuals.logo(path)); PathVisuals.emblem(portrait,state::getValue);
            PathVisuals.frame(dossier,false);
        }
        return page;
    }
    private static Button informationButton(Player player,boolean warning,String copy) {
        var button=new Button();button.removeChild(button.text);
        button.setId(warning?"path-warning":"path-introduction");button.addClass("path-icon-action");
        if(warning)button.addClass("danger-action").addClass("path-warning-action");
        button.style(s -> s.tooltips(Texts.component(warning?"srps.path_menu.text_5":"srps.path_menu.text_4"),Texts.component(copy)));
        if(player.level().isClientSide())PathVisuals.actionIcon(button,warning?"warning":"information",() -> 0);
        return button;
    }
    private static UIElement preview(Player player,PathType path,boolean tree,Component[] message) {
        var button=PathUiSupport.action(player,"",target -> {
            if(tree)PathSkillTreeMenu.open(target,path);else PathAbilityMenu.open(target,path);
        },message);
        button.setId((tree?"open-skill-tree-":"open-ability-editor-")+path.elementId());
        button.addClass("path-preview");button.addClass(tree?"path-tree-preview":"path-graph-preview");button.removeChild(button.text);
        var label=new Label().setText(tree?"srps.path_menu.text_3":"srps.path_menu.text_2").addClass("path-preview-heading");label.setAllowHitTest(false);
        var view=new UIElement().addClass("path-preview-view");view.setAllowHitTest(false);
        button.addChildren(label,view);
        int[] capturedLevel={(int)PathData.getLevel(player,path)};
        var snapshot=new CompoundTag[]{PathPreviewSnapshot.capture(player,path,tree)};
        var value=new BindableValue<Tag>(new CompoundTag());value.setDisplay(false);
        value.bind(DataBindingBuilder.tagS2C(() -> {
            int level=(int)PathData.getLevel(player,path);
            if(level!=capturedLevel[0]) {capturedLevel[0]=level;snapshot[0]=PathPreviewSnapshot.capture(player,path,tree);}
            return snapshot[0];
        }).onRemoteSyncReceived(tag -> {
            if(player.level().isClientSide() && tag instanceof CompoundTag data)
                PathPreviewSnapshot.show(view,player,path,tree,data);
        }).build());
        button.addChild(value);
        PathUiSupport.enabled(button,button,() -> PathData.get(player).selection().unlocked().contains(path));
        button.style(style -> style.tooltips(Texts.component(tree?"srps.path_ability_menu.text_4":"srps.path_menu.text_1")));
        if(player.level().isClientSide()) {
            PathVisuals.frame(button,false);
            PathPageTransition.preview(button,path,tree?"tree":"graph");
        }
        return button;
    }

}

