package net.luoshu.srps.neoforge.ui.overview;

import net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeMenu;
import net.luoshu.srps.neoforge.registry.SrpsPaths;

import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.progression.PathLeveling;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.progression.PathUnlocks;

import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

// 命途星系与独立档案页，所有资源操作由服务端校验。
public final class PathMenu {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("srps", "paths");
    private PathMenu() {}
    public static void register() {
        PlayerUIMenuType.register(ID, player -> PathMenu::create);
        for (var path : PathType.enabledValues()) PlayerUIMenuType.register(detailId(path), player -> uiPlayer -> create(uiPlayer, path));
        PathSkillTreeMenu.register();
        PathAbilityMenu.register();
    }
    private static ResourceLocation detailId(PathType path) { return path.resourceId().withPath("path_"+path.resourceId().getPath()); }
    public static void open(ServerPlayer player, PathType path) {
        path.requireEnabled(); PathUiSupport.open(player, detailId(path)); }
    public static void open(ServerPlayer player) { PathUiSupport.open(player, ID); }
    public static ModularUI create(Player player) { return create(player, null); }
    public static ModularUI create(Player player, PathType path) {
        if (path != null) path.requireEnabled();
        var root = new UIElement().setId("paths-shell");
        String[] message = {""};
        root.addChild(path == null ? overview(player, message, root) : page(player, path, message));
        var status=new Label(); status.addClass("menu-status");
        if (path == null) status.addClass("path-selection-summary");
        status.bind(DataBindingBuilder.componentS2C(() -> Component.literal(path == null ? selectionSummary(player) : message[0])).build());
        root.addChild(status);
        if(player.level().isClientSide()) {
            if(path==null)PathVisuals.galaxySpace(root);
            net.luoshu.srps.neoforge.client.ui.AbilityNodeTooltip.install(root,PathMenu::pathTooltip);
            if(path!=null)net.luoshu.srps.neoforge.client.ui.PathPageTransition.destination(root,path,"detail");
        }
        return PathUiSupport.finish(root, player);
    }
    private static String selectionSummary(Player player) {
        var selection = PathData.get(player).selection();
        var unlocked = new java.util.ArrayList<String>();
        var locked = new java.util.ArrayList<String>();
        for (var path : PathType.enabledValues()) {
            (selection.unlocked().contains(path) ? unlocked : locked).add(path.displayName());
        }
        return "已选主命途：" + selection.primary().filter(PathType::enabled).map(PathType::displayName).orElse("无")
            + "\n已解锁命途：" + (unlocked.isEmpty() ? "无" : String.join(",", unlocked))
            + "\n未解锁命途：" + (locked.isEmpty() ? "无" : String.join(",", locked));
    }
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static net.luoshu.srps.neoforge.client.ui.AbilityNodeTooltip.Content pathTooltip(UIElement element) {
        if(!element.hasClass("path-card"))return null;
        var path=PathType.enabledValues().stream().filter(value -> element.getId().equals("path-card-"+value.elementId())).findFirst().orElse(null);
        if(path==null)return null;
        String title=path.displayName(),copy="按住 Shift 查看解锁条件\n按住 Ctrl 查看点数获取";
        if(net.minecraft.client.gui.screens.Screen.hasControlDown()) {
            title="命途点数获取";
            copy=String.join("\n",PathPointSources.entries(path))+"\n"+PathPointSources.note(path);
        } else if(net.minecraft.client.gui.screens.Screen.hasShiftDown()) {
            title="解锁条件";
            copy="满足任意一项\n"+PathUnlocks.condition(path)+"\n达标自动开启，不消耗命途点数。";
        }
        return new net.luoshu.srps.neoforge.client.ui.AbilityNodeTooltip.Content(title,copy,java.util.List.of(),java.util.List.of(),java.util.List.of());
    }
    private static UIElement overview(Player player, String[] message, UIElement root) {
        var overview = new UIElement().addClass("overview");
        overview.addChild(new UIElement().addClass("page-heading-row").addChild(new Label().setText("命途星系  /  PATH GALAXY").addClass("page-heading")));
        var orbit = new UIElement().addClass("constellation").addClass("tooltip-icon-list");
        var center = new UIElement().addClass("constellation-center");
        center.addChild(new Label().setText("命途交汇").addClass("center-heading"));
        var primary=new Label(); primary.addClass("muted");
        primary.bind(DataBindingBuilder.componentS2C(() -> Component.literal(PathData.get(player).selection().primary().filter(PathType::enabled).map(p -> "主命途 · "+p.displayName()).orElse("尚未选择主命途"))).build());
        center.addChild(primary);
        var energy = new Label().setText("选择图标查看档案").addClass("micro");
        center.addChild(energy);
        orbit.addChild(center);
        for (var path : PathType.enabledValues()) {
            var card = PathUiSupport.action(player, "", target -> open(target, path), message);
            card.setId("path-card-"+path.elementId()); card.addClass("path-card"); card.removeChild(card.text);
            var marker = new UIElement().addClass("path-marker");
            var logo = new UIElement().addClass("path-logo");
            marker.addChild(logo);
            var state = PathUiSupport.state(player,path);
            var label = new Label().setText(path.displayName()).addClass("path-name");
            card.addChildren(marker,label,state);
            orbit.addChild(card);
            if (player.level().isClientSide()) {
                net.luoshu.srps.neoforge.client.ui.PathConstellationTransition.bind(card,path,false);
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
        if(player.level().isClientSide()) PathVisuals.orbit(orbit,rotation);
        return overview;
    }
    private static UIElement page(Player player, PathType path, String[] message) {
        var page=new UIElement().addClass("path-page").setId("path-page-"+path.elementId());
        page.addChild(new UIElement().addClass("page-heading-row").addChild(new Label().setText(path.displayName()+"  /  "+path.getSerializedName().toUpperCase(java.util.Locale.ROOT)).addClass("page-heading")));
        var body=new UIElement().addClass("dossier-body");
        var dossier=new UIElement().addClass("dossier");
        var portrait=new UIElement().addClass("path-portrait");
        var logo=new UIElement().addClass("portrait-logo");
        var state=PathUiSupport.state(player,path);
        portrait.addChildren(logo,state);
        var stateLabel=new Label(); stateLabel.addClass("muted");
        stateLabel.bind(DataBindingBuilder.componentS2C(() -> Component.literal(PathData.get(player).selection().primary().filter(path::equals).isPresent()?"当前主命途":PathData.get(player).selection().unlocked().contains(path)?"命途已开启":"命途尚未开启")).build());
        var level=new Label(); level.addClass("stat-value");
        level.bind(DataBindingBuilder.componentS2C(() -> Component.literal("等级  "+PathData.getLevel(player,path)+" / 100")).build());
        var points=new Label();
        points.addClass("dossier-points");
        points.bind(DataBindingBuilder.componentS2C(() -> Component.literal("命途点数  "+PathUiSupport.points(PathData.getPathExp(player,path)))).build());
        var cost=new Label(); cost.addClass("muted");
        cost.bind(DataBindingBuilder.componentS2C(() -> Component.literal(PathData.getLevel(player,path)<100?"下级消耗  "+PathLeveling.nextCost(PathData.getLevel(player,path)):"已达最高等级")).build());
        var information=new UIElement().addClass("path-information-actions").addClass("tooltip-icon-list");
        information.addChild(informationButton(player,false,"别着急还没写。"));
        if(path==SrpsPaths.ABUNDANCE)information.addChild(informationButton(player,true,
            "如果您不幸累计了1000侵蚀点数，进入魔阴身状态，届时您的游戏操作将会被托管，会非常影响您的游戏体验，请酌情分配和分摊侵蚀进度。我们非常不推荐您无视风险长时间无限制的使用该命途。"));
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
        button.style(s -> s.tooltips(Component.literal(warning?"命途警告":"命途介绍"),Component.literal(copy)));
        if(player.level().isClientSide())PathVisuals.actionIcon(button,warning?"warning":"information",() -> 0);
        return button;
    }
    private static UIElement preview(Player player,PathType path,boolean tree,String[] message) {
        var button=PathUiSupport.action(player,"",target -> {
            if(tree)PathSkillTreeMenu.open(target,path);else PathAbilityMenu.open(target,path);
        },message);
        button.setId((tree?"open-skill-tree-":"open-ability-editor-")+path.elementId());
        button.addClass("path-preview");button.addClass(tree?"path-tree-preview":"path-graph-preview");button.removeChild(button.text);
        var label=new Label().setText(tree?"技能树":"命途节点").addClass("path-preview-heading");label.setAllowHitTest(false);
        var view=new UIElement().addClass("path-preview-view");view.setAllowHitTest(false);
        button.addChildren(label,view);
        int[] capturedLevel={(int)PathData.getLevel(player,path)};
        var snapshot=new net.minecraft.nbt.CompoundTag[]{PathPreviewSnapshot.capture(player,path,tree)};
        var value=new BindableValue<net.minecraft.nbt.Tag>(new net.minecraft.nbt.CompoundTag());value.setDisplay(false);
        value.bind(DataBindingBuilder.tagS2C(() -> {
            int level=(int)PathData.getLevel(player,path);
            if(level!=capturedLevel[0]) {capturedLevel[0]=level;snapshot[0]=PathPreviewSnapshot.capture(player,path,tree);}
            return snapshot[0];
        }).onRemoteSyncReceived(tag -> {
            if(player.level().isClientSide() && tag instanceof net.minecraft.nbt.CompoundTag data)
                PathPreviewSnapshot.show(view,player,path,tree,data);
        }).build());
        button.addChild(value);
        PathUiSupport.enabled(button,button,() -> PathData.get(player).selection().unlocked().contains(path));
        button.style(style -> style.tooltips(Component.literal(tree?"升级和技能树解锁":"命途能力编辑")));
        if(player.level().isClientSide()) {
            PathVisuals.frame(button,false);
            net.luoshu.srps.neoforge.client.ui.PathPageTransition.preview(button,path,tree?"tree":"graph");
        }
        return button;
    }

}

