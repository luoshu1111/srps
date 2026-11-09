package net.luoshu.srps.neoforge.ui;

import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.progression.PathLeveling;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.progression.PathUnlocks;

import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.path.nihility.NihilityConversion;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

// 环形命途星图与独立档案页，所有资源操作由服务端校验。
public final class PathMenu {
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("srps", "paths");
    private PathMenu() {}
    public static void register() {
        PlayerUIMenuType.register(ID, player -> PathMenu::create);
        for (var path : PathType.ENABLED) PlayerUIMenuType.register(detailId(path), player -> uiPlayer -> create(uiPlayer, path));
        PathSkillTreeMenu.register();
        PathAbilityMenu.register();
    }
    private static ResourceLocation detailId(PathType path) { return ResourceLocation.fromNamespaceAndPath("srps", "path_" + path.getSerializedName()); }
    public static void open(ServerPlayer player, PathType path) {
        path.requireEnabled(); PlayerUIMenuType.openUI(player, detailId(path)); }
    public static void open(ServerPlayer player) { PlayerUIMenuType.openUI(player, ID); }
    public static ModularUI create(Player player) { return create(player, null); }
    public static ModularUI create(Player player, PathType path) {
        if (path != null) path.requireEnabled();
        var root = new UIElement().setId("paths-shell");
        String[] message = {path == null ? "" : "选择操作 · 升级消耗命途点数，保留已获等级"};
        root.addChild(path == null ? overview(player, message) : page(player, path, message));
        var status=new Label(); status.addClass("menu-status");
        if (path == null) status.addClass("path-selection-summary");
        status.bind(DataBindingBuilder.componentS2C(() -> Component.literal(path == null ? selectionSummary(player) : message[0])).build());
        root.addChild(status);
        return finish(root, player);
    }
    private static String selectionSummary(Player player) {
        var selection = PathData.get(player).selection();
        var unlocked = new java.util.ArrayList<String>();
        var locked = new java.util.ArrayList<String>();
        for (var path : PathType.ENABLED) {
            (selection.unlocked().contains(path) ? unlocked : locked).add(path.displayName());
        }
        return "已选主命途：" + selection.primary().filter(PathType::enabled).map(PathType::displayName).orElse("无")
            + "\n已解锁命途：" + (unlocked.isEmpty() ? "无" : String.join(",", unlocked))
            + "\n未解锁命途：" + (locked.isEmpty() ? "无" : String.join(",", locked));
    }
    static ModularUI finish(UIElement root, Player player) {
        if (player.level().isClientSide()) {
            PathVisuals.frame(root, true);
            net.luoshu.srps.neoforge.client.ui.UiSounds.attach(root);
            root.select("button").forEach(button -> {
                if (!button.getClasses().contains("path-card") && !button.getClasses().contains("level-node") && !button.getClasses().contains("branch-node")
                    && !button.getClasses().contains("ability-port")
                    && !button.getClasses().contains("ability-square")
                    && !button.getClasses().contains("ability-expand") && !button.getClasses().contains("__slider_handle__"))
                    PathVisuals.button(button);
            });
            java.util.List.of(".path-card", "#path-back", "#skill-tree-back", "#ability-back", ".primary-action", ".ability-navigation")
                .stream().flatMap(root::select).distinct().forEach(net.luoshu.srps.neoforge.client.ui.PathCursor::navigation);
        }
        var viewport=new ScrollerView();viewport.setId("path-ui-viewport");
        viewport.scrollerStyle(s -> s.mode(com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode.BOTH)
            .verticalScrollDisplay(com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay.AUTO)
            .horizontalScrollDisplay(com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay.AUTO).scrollerViewStyle(4));
        viewport.viewPort.layout(l -> l.paddingAll(0));
        viewport.viewContainer.layout(l -> l.paddingAll(0));
        viewport.horizontalScroller.addClass("path-ui-scroller");viewport.verticalScroller.addClass("path-ui-scroller");
        viewport.horizontalScroller.layout(l -> l.height(4));viewport.verticalScroller.layout(l -> l.width(4));
        if(player.level().isClientSide())viewport.viewPort.style(s -> s.backgroundTexture(com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture.EMPTY));
        var scaledBounds=new UIElement();scaledBounds.setAllowHitTest(false);
        scaledBounds.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0));
        root.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0));
        scaledBounds.addChild(root);viewport.addScrollViewChild(scaledBounds);
        return ModularUI.of(UI.of(viewport, java.util.List.of(StylesheetManager.INSTANCE.getStylesheetSafe(StylesheetManager.MC),
            StylesheetManager.INSTANCE.getStylesheetSafe(ResourceLocation.fromNamespaceAndPath("srps", "lss/paths.lss")),
            StylesheetManager.INSTANCE.getStylesheetSafe(ResourceLocation.fromNamespaceAndPath("srps", "lss/ability_graph.lss")),
            StylesheetManager.INSTANCE.getStylesheetSafe(ResourceLocation.fromNamespaceAndPath("srps", "lss/path_theme.lss"))),
            size -> {
                float preferred=player.level().isClientSide()?PathUiConfig.SCALE.get().floatValue():1f;
                float availableWidth=Math.max(1,size.getWidth()-16),availableHeight=Math.max(1,size.getHeight()-16);
                float referenceWidth=size.getWidth(),referenceHeight=size.getHeight();
                if(player.level().isClientSide()) {
                    var window=net.minecraft.client.Minecraft.getInstance().getWindow();
                    int referenceScale=window.calculateScale(5,false);
                    referenceWidth=(float)Math.ceil(window.getWidth()/(double)referenceScale);
                    referenceHeight=(float)Math.ceil(window.getHeight()/(double)referenceScale);
                }
                float baseWidth=Math.min(640,Math.max(1,referenceWidth-16)),baseHeight=Math.min(360,Math.max(1,referenceHeight-16));
                float scale=preferred;
                root.layout(l -> l.width(baseWidth).height(baseHeight));
                root.transform(t -> t.pivot(0,0).scale(scale));
                float width=Math.round(baseWidth*scale),height=Math.round(baseHeight*scale);
                var display=width>availableWidth || height>availableHeight
                    ?com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay.AUTO:com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay.NEVER;
                viewport.scrollerStyle(s -> s.horizontalScrollDisplay(display).verticalScrollDisplay(display));
                scaledBounds.layout(l -> l.width(width).height(height));
                viewport.viewContainer.layout(l -> l.width(width).height(height));
                return com.lowdragmc.lowdraglib2.math.Size.of(Math.round(Math.min(availableWidth,width)),Math.round(Math.min(availableHeight,height)));
            }), player);
    }
    private static UIElement overview(Player player, String[] message) {
        var overview = new UIElement().addClass("overview");
        overview.addChild(new Label().setText("命途星图  /  PATH CONSTELLATION").addClass("page-heading"));
        var orbit = new UIElement().addClass("constellation");
        var center = new UIElement().addClass("constellation-center");
        center.addChild(new Label().setText("命途交汇").addClass("center-heading"));
        var primary=new Label(); primary.addClass("muted");
        primary.bind(DataBindingBuilder.componentS2C(() -> Component.literal(PathData.get(player).selection().primary().filter(PathType::enabled).map(p -> "主命途 · "+p.displayName()).orElse("尚未选择主命途"))).build());
        center.addChild(primary);
        var energy = new Label().setText("选择图标查看档案").addClass("micro");
        center.addChild(energy);
        orbit.addChild(center);
        for (var path : PathType.ENABLED) {
            var card = action(player, "", target -> open(target, path), message);
            card.setId("path-card-"+path.getSerializedName()); card.addClass("path-card"); card.removeChild(card.text);
            var marker = new UIElement().addClass("path-marker");
            var logo = new UIElement().addClass("path-logo");
            marker.addChild(logo);
            var state = state(player,path);
            var label = new Label().setText(path.displayName()).addClass("path-name");
            card.addChildren(marker,label,state);
            orbit.addChild(card);
            if (player.level().isClientSide()) {
                PathVisuals.emblem(marker, state::getValue);
                logo.getStyle().backgroundTexture(PathVisuals.logo(path));
                logo.getStyle().color(state.getValue()==0?0xFF626973:0xFFFFFFFF);
                state.registerValueListener(value -> logo.getStyle().color(value==0?0xFF626973:0xFFFFFFFF));
                orbit.addEventListener(UIEvents.LAYOUT_CHANGED,e -> {
                    float w=orbit.getContentWidth(),h=orbit.getContentHeight();
                    float radiusX=Math.min(w*.34f,h*.68f), radiusY=h*.38f;
                    double angle=Math.toRadians(-90+path.ordinal()*40);
                    card.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(w/2+(float)Math.cos(angle)*radiusX-27).top(h/2+(float)Math.sin(angle)*radiusY-23));
                    center.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(w/2-56).top(h/2-20).width(112));
                });
            }
        }
        overview.addChild(orbit);
        if(player.level().isClientSide()) PathVisuals.orbit(orbit);
        return overview;
    }
    static BindableValue<Integer> state(Player player, PathType path) {
        var state=new BindableValue<Integer>(0);state.setDisplay(false);
        state.bind(DataBindingBuilder.intValS2C(() -> PathData.get(player).selection().primary().filter(path::equals).isPresent()?2:PathData.get(player).selection().unlocked().contains(path)?1:0).build());
        return state;
    }
    private static UIElement page(Player player, PathType path, String[] message) {
        var page=new UIElement().addClass("path-page").setId("path-page-"+path.getSerializedName());
        page.addChild(new Label().setText(path.displayName()+"  /  "+path.getSerializedName().toUpperCase(java.util.Locale.ROOT)).addClass("page-heading"));
        var body=new UIElement().addClass("dossier-body");
        var dossier=new UIElement().addClass("dossier");
        var portrait=new UIElement().addClass("path-portrait");
        var logo=new UIElement().addClass("portrait-logo");
        var state=state(player,path);
        portrait.addChildren(logo,state);
        var stateLabel=new Label(); stateLabel.addClass("muted");
        stateLabel.bind(DataBindingBuilder.componentS2C(() -> Component.literal(PathData.get(player).selection().primary().filter(path::equals).isPresent()?"当前主命途":PathData.get(player).selection().unlocked().contains(path)?"命途已开启":"命途尚未开启")).build());
        var level=new Label(); level.addClass("stat-value");
        level.bind(DataBindingBuilder.componentS2C(() -> Component.literal("等级  "+PathData.getLevel(player,path)+" / 100")).build());
        var points=new Label();
        points.bind(DataBindingBuilder.componentS2C(() -> Component.literal("命途点数  "+PathData.getPathExp(player,path))).build());
        var cost=new Label(); cost.addClass("muted");
        cost.bind(DataBindingBuilder.componentS2C(() -> Component.literal(PathData.getLevel(player,path)<100?"下级消耗  "+PathLeveling.nextCost(PathData.getLevel(player,path)):"已达最高等级")).build());
        dossier.addChildren(portrait,stateLabel,level,points,cost);
        var actions=new UIElement().addClass("path-actions");
        var back=action(player,"01   返回命途星图",PathMenu::open,message); back.setId("path-back");
        var select=action(player,"02   设为主命途",target -> MainPathManager.select(target,path),message);
        var abandon=action(player,"03   背离此命途",target -> MainPathManager.abandon(target,path),message);
        var skills=action(player,"04   升级和技能树解锁",target -> PathSkillTreeMenu.open(target,path),message);
        skills.setId("open-skill-tree-"+path.getSerializedName()); skills.addClass("primary-action");
        var upgrade=action(player,"05   提升命途等级",target -> {
            if(!PathData.get(target).selection().unlocked().contains(path)) throw new IllegalArgumentException("此命途尚未开启");
            PathLeveling.upgrade(target,path);
        },message);
        var abilities=action(player,"06   命途能力编辑",target -> PathAbilityMenu.open(target,path),message);
        abilities.setId("open-ability-editor-"+path.getSerializedName());abilities.addClass("ability-navigation");
        actions.addChildren(back,select,abandon,skills,upgrade,abilities);
        enabled(actions,select,() -> PathData.get(player).selection().unlocked().contains(path));
        enabled(actions,abandon,() -> PathData.get(player).selection().primary().filter(path::equals).isPresent());
        enabled(actions,skills,() -> PathData.get(player).selection().unlocked().contains(path));
        enabled(actions,upgrade,() -> PathData.get(player).selection().unlocked().contains(path) && PathData.getLevel(player,path)<100);
        enabled(actions,abilities,() -> PathData.get(player).selection().unlocked().contains(path));
        // String[] input={"100"};
        // var conversion=new UIElement().addClass("conversion-row");
        // var amount=new TextField().setText("100"); amount.addClass("conversion-input");
        // amount.bind(DataBindingBuilder.string(() -> input[0],value -> input[0]=value.length()<=16?value:"100").build());
        // var convert=action(player,"07   融入虚无",target -> NihilityConversion.convert(target,path,Double.parseDouble(input[0])),message);
        // convert.setId("path-convert-nihility");
        // conversion.addChildren(amount,convert,new Label().setText("100 的倍数").addClass("conversion-hint")); actions.addChild(conversion);
        // enabled(actions,convert,() -> path!=PathType.NIHILITY && PathData.get(player).selection().unlocked().contains(PathType.NIHILITY));
        var information=new UIElement().addClass("path-information");
        var unlockScroll=informationScroller("unlock-scroll");
        unlockScroll.viewContainer.addChild(informationLine("满足任意一项即可开启", "path-info-note"));
        var conditions=PathUnlocks.specialConditions(path);
        for(int i=0;i<conditions.size();i++)
            unlockScroll.viewContainer.addChild(informationLine((i+1)+"，"+conditions.get(i),"unlock-description"));
        if(PathUnlocks.hasFallback(path)) {
            var fallback=informationLine("","unlock-description");
            fallback.bind(DataBindingBuilder.componentS2C(() -> Component.literal((conditions.size()+1)+"，"+PathUnlocks.fallbackCondition()
                +"（当前 "+PathData.getPathExp(player,path)+"）")).build());
            unlockScroll.viewContainer.addChild(fallback);
        }
        unlockScroll.viewContainer.addChild(informationLine("达标自动开启，不消耗命途点数；开启后永久保留。","unlock-note"));
        var rewardScroll=informationScroller("point-sources-scroll");
        var sources=PathPointSources.entries(path);
        for(int i=0;i<sources.size();i++) rewardScroll.viewContainer.addChild(informationLine((i+1)+"，"+sources.get(i),"point-source"));
        rewardScroll.viewContainer.addChild(informationLine(PathPointSources.note(path),"path-info-note"));
        rewardScroll.setDisplay(false);
        var tabs=new UIElement().addClass("path-info-tabs");
        var unlockTab=new Button().setText("命途开启条件");unlockTab.setId("info-unlock");unlockTab.addClass("path-info-tab");unlockTab.addClass("selected-info-tab");
        var sourcesTab=new Button().setText("命途点数获取方法");sourcesTab.setId("info-sources");sourcesTab.addClass("path-info-tab");
        unlockTab.setOnClick(event -> {
            if(event.button!=0) return;
            unlockScroll.setDisplay(true);rewardScroll.setDisplay(false);
            unlockTab.addClass("selected-info-tab");sourcesTab.removeClass("selected-info-tab");
        });
        sourcesTab.setOnClick(event -> {
            if(event.button!=0) return;
            unlockScroll.setDisplay(false);rewardScroll.setDisplay(true);
            sourcesTab.addClass("selected-info-tab");unlockTab.removeClass("selected-info-tab");
        });
        tabs.addChildren(unlockTab,sourcesTab);
        information.addChildren(tabs,unlockScroll,rewardScroll);
        actions.addChild(information);
        body.addChildren(dossier,actions);page.addChild(body);
        if(player.level().isClientSide()) {
            logo.getStyle().backgroundTexture(PathVisuals.logo(path)); PathVisuals.emblem(portrait,state::getValue);
            PathVisuals.frame(dossier,false); PathVisuals.frame(actions,false);
        }
        return page;
    }
    private static Label informationLine(String text,String className) {
        var label=new Label();label.setText(text);
        label.addClass("path-info-line");label.addClass(className);
        label.textStyle(style -> style.adaptiveHeight(true));
        return label;
    }
    private static ScrollerView informationScroller(String id) {
        var scroller=new ScrollerView();scroller.setId(id);scroller.addClass("path-info-scroll");
        scroller.scrollerStyle(style -> style.mode(com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode.VERTICAL)
            .verticalScrollDisplay(com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay.AUTO)
            .horizontalScrollDisplay(com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay.NEVER).scrollerViewStyle(3));
        scroller.viewPort.layout(layout -> layout.paddingAll(0));
        if(net.neoforged.fml.loading.FMLEnvironment.dist.isClient())
            scroller.viewPort.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {});
        scroller.viewContainer.layout(layout -> layout.widthPercent(100).gapAll(2));
        scroller.verticalScroller.layout(layout -> layout.width(3));
        return scroller;
    }
    static void enabled(UIElement parent,Button button,java.util.function.Supplier<Boolean> condition) {
        button.setActive(false);var value=new BindableValue<Boolean>(false);value.setDisplay(false);
        value.registerValueListener(v -> button.setActive(Boolean.TRUE.equals(v)));
        value.bind(DataBindingBuilder.boolS2C(condition).build());parent.addChild(value);
    }
    static Button purchaseAction(Player player,net.luoshu.srps.neoforge.path.general.PathType path,net.luoshu.srps.neoforge.path.general.talent.AffixType affix,int tier,String[] message) {
        var button=new Button().setText("按住解锁");
        button.onMessage("purchase.begin",tag -> {
            if(!(player instanceof ServerPlayer server))return;
            try {net.luoshu.srps.neoforge.path.general.talent.PathTalentPurchases.begin(server,path,affix,tier,tag.getString("token"));message[0]="按住左键1.5秒解锁；松开取消";}
            catch(IllegalArgumentException error) {message[0]=error.getMessage();}
        });
        button.onMessage("purchase.heartbeat",tag -> {if(player instanceof ServerPlayer server)net.luoshu.srps.neoforge.path.general.talent.PathTalentPurchases.heartbeat(server,tag.getString("token"));});
        button.onMessage("purchase.end",tag -> {if(player instanceof ServerPlayer server)net.luoshu.srps.neoforge.path.general.talent.PathTalentPurchases.cancel(server,tag.getString("token"));});
        if(player.level().isClientSide()) {
            button.addEventListener(com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents.MOUSE_DOWN,event -> {
                if(event.button==0 && button.isActive() && net.luoshu.srps.neoforge.path.general.talent.PathDetectorTalents.unlockedTier(player,path,affix)<tier)net.luoshu.srps.neoforge.client.PurchaseHoldClient.start(button);
            });
            button.addEventListener(com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents.MOUSE_UP,event -> {if(event.button==0)net.luoshu.srps.neoforge.client.PurchaseHoldClient.release(button);});
        }
        var value=new BindableValue<Integer>(0);value.setDisplay(false);
        value.bind(DataBindingBuilder.intValS2C(() -> player instanceof ServerPlayer server?net.luoshu.srps.neoforge.path.general.talent.PathTalentPurchases.progress(server,path,affix,tier):0).build());button.addChild(value);
        var ring=new UIElement();ring.setAllowHitTest(false);
        ring.layout(l -> l.positionType(dev.vfyjxf.taffy.style.TaffyPosition.ABSOLUTE).left(0).top(0).widthPercent(100).heightPercent(100));button.addChild(ring);
        if(player.level().isClientSide())ring.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            float progress=Math.clamp(value.getValue()/1000f,0,1);
            if(progress<=0)return;
            float cx=x+w/2,cy=y+h/2,r=Math.min(14,Math.min(w,h)/2+3);
            net.luoshu.srps.neoforge.client.ui.PathVisuals.arc(g,cx,cy,r,-90,360,1,0xFF30414E);
            net.luoshu.srps.neoforge.client.ui.PathVisuals.arc(g,cx,cy,r,-90,360*progress,1.8f,0xFFE5EFC3);
        });
        return button;
    }
    static Button action(Player player,String label,Consumer<ServerPlayer> operation,String[] message) {
        return new Button().setText(label).setOnServerClick(event -> {
            if(event.button!=0 || !(player instanceof ServerPlayer target) || !target.isAlive() || target.isSpectator()) return;
            net.luoshu.srps.neoforge.path.general.talent.PathTalentPurchases.cancel(target);
            try { operation.accept(target);message[0]=label+"完成"; }
            catch(IllegalArgumentException | ArithmeticException exception) {message[0]=exception.getMessage();}
        });
    }
}


