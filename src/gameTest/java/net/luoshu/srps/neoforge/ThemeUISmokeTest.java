package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Slider;
import net.luoshu.srps.neoforge.client.ui.PathUiSkin;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityCircuits;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityCanvas;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import static net.luoshu.srps.neoforge.UiTestInteractions.*;

// 仅检查新版原版皮肤，通过游戏内组件操作截图，不控制系统鼠标、键盘或窗口焦点。
@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class ThemeUISmokeTest {
    private static int ticks,stage;
    private static boolean finished;
    private static volatile Throwable failure;
    private static Slider draft;
    private static Object menu;
    private static String originalTheme;
    private static long transitionStart;
    private static int transitionShot;
    private ThemeUISmokeTest() {}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.themeSmoke") || finished)return;
        if(failure!=null)throw new IllegalStateException("Theme server check",failure);
        var mc=Minecraft.getInstance();
        if(++ticks>1800)throw new IllegalStateException("Theme check timeout "+stage);
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<(stage==0?100:28))return;
        if(stage==0) {
            originalTheme=PathUiConfig.THEME.get();
            mc.options.pauseOnLostFocus=false;mc.options.guiScale().set(2);mc.resizeDisplay();
            PathUiConfig.THEME.set("srps:vanilla");
            server(player -> {
                PathRewards.unlock(player,SrpsPaths.TRAILBLAZE);PathData.setLevel(player,SrpsPaths.TRAILBLAZE,100);PathData.setPathExp(player,SrpsPaths.TRAILBLAZE,0);
                PathAbilityCircuits.save(player,SrpsPaths.TRAILBLAZE,PathAbilityDesign.Graph.EMPTY);
                PathAbilityCircuits.add(player,SrpsPaths.TRAILBLAZE,PathAbilityDesign.Node.module("theme_count",SrpsAbilityNodes.COUNT,300,100));
                PathAbilityCircuits.add(player,SrpsPaths.TRAILBLAZE,PathAbilityDesign.Node.module("theme_motion",SrpsAbilityNodes.MOTION,440,100));
                PathMenu.open(player);
            });next();return;
        }
        if(!(mc.screen instanceof ModularUIContainerScreen screen))return;
        if(stage==1) {
            var base=PathUiSkin.current();
            if(!base.name().equals("原版"))throw new IllegalStateException("Theme not loaded from synced registry: "+base);
            var colors=new java.util.HashMap<>(base.colors());colors.put("port",0x497359);colors.put("slider_handle",0x71516F);
            PathUiSkin.registerTheme(ResourceLocation.parse("srps:theme_check"),new net.luoshu.srps.neoforge.ui.theme.PathUiTheme("配色检查",base.stylesheet(),base.renderer(),colors,base.invertedPatterns(),true,false));
        }
        switch(stage) {
            case 1 -> {capture("galaxy");click(screen,"path-theme-settings");}
            case 2 -> {
                capture("settings");menu=screen.getMenu();
                ((Selector<?>)element(screen,"path-theme-selector")).show();stage=20;ticks=0;return;
            }
            case 20 -> {
                capture("dropdown");((Selector<?>)element(screen,"path-theme-selector")).hide();
                switchTheme(screen,"srps:astral");stage=21;ticks=0;return;
            }
            case 21 -> {
                if(transitionShot<4 || net.luoshu.srps.neoforge.client.ui.PathPageTransition.active())throw new IllegalStateException("Theme reveal did not complete");
                if(screen.getMenu()!=menu)throw new IllegalStateException("Theme reveal replaced Menu");
                capture("astral-revealed");switchTheme(screen,"srps:vanilla");stage=22;ticks=0;return;
            }
            case 22 -> {
                if(transitionShot<4 || net.luoshu.srps.neoforge.client.ui.PathPageTransition.active())throw new IllegalStateException("Reverse theme reveal did not complete");
                capture("vanilla-revealed");stage=3;ticks=0;return;
            }
            case 3 -> {
                if(screen.getMenu()!=menu || screen.getMenu().getModularUI().select("#path-theme-background, #path-theme-motion").findAny().isPresent())
                    throw new IllegalStateException("Appearance menu must only switch themes");
                click(screen,"path-theme-done");
                server(player -> PathMenu.open(player,SrpsPaths.TRAILBLAZE));
            }
            case 4 -> {capture("dossier");server(player -> PathSkillTreeMenu.open(player,SrpsPaths.TRAILBLAZE));}
            case 5 -> {capture("tree");server(player -> PathAbilityMenu.open(player,SrpsPaths.TRAILBLAZE));}
            case 6 -> {
                var budget=(com.lowdragmc.lowdraglib2.gui.ui.elements.Label)element(screen,"ability-budget-0");
                if(budget.getText().getStyle().getColor()!=null || budget.getTextStyle().textColor()!=0xFFEEEEEE)
                    throw new IllegalStateException("Normal budget number bypasses the theme text color");
                inside(screen,"theme_count");inside(screen,"theme_motion");capture("editor");click(screen,"graph-toggle-theme_count");}
            case 7 -> {
                inside(screen,"theme_count");
                draft=(Slider)element(screen,"graph-slider-theme_count");draft.setValue(2f);
                capture("parameters");click(screen,"path-theme-settings");
            }
            case 8 -> {
                menu=screen.getMenu();
                @SuppressWarnings("unchecked") var selector=(Selector<ResourceLocation>)element(screen,"path-theme-selector");
                selector.setSelected(ResourceLocation.parse("srps:theme_check"),true);
            }
            case 9 -> {
                if(menu!=screen.getMenu() || element(screen,"graph-slider-theme_count")!=draft || Math.abs(draft.getValue()-2f)>.001f)
                    throw new IllegalStateException("Theme switch rebuilt menu or lost pending draft");
                if(PathUiSkin.color("port",0xFFFFFFFF)!=0xFF497359 || PathUiSkin.color("slider_handle",0xFFFFFFFF)!=0xFF71516F)
                    throw new IllegalStateException("Custom palette not applied");
                if(!element(screen,"ability-shell").hasClass("path-solid") || !PathUiSkin.reducedMotion()
                    || net.luoshu.srps.neoforge.client.ui.PathVisuals.time()!=0)throw new IllegalStateException("Registered appearance flags not applied");
                capture("live-switch");PathUiConfig.THEME.set("srps:vanilla");click(screen,"path-theme-done");
                click(screen,"graph-setting-confirm-theme_count");
            }
            case 10 -> {
                if(element(screen,"ability-shell").hasClass("path-solid") || PathUiSkin.reducedMotion())throw new IllegalStateException("Appearance flags leaked between themes");
                if(PathAbilityCircuits.graph(mc.player,SrpsPaths.TRAILBLAZE).nodes().stream().noneMatch(node -> node.id().equals("theme_count") && node.setting()==2))
                    throw new IllegalStateException("Draft could not save after theme switch");
                ((PathAbilityCanvas)element(screen,"ability-canvas")).openNodePalette();
            }
            case 11 -> {
                capture("palette");((PathAbilityCanvas)element(screen,"ability-canvas")).collapseAll();click(screen,"graph-toggle-theme_motion");
            }
            case 12 -> {
                inside(screen,"theme_motion");capture("action-parameters");
                PathUiConfig.THEME.set(originalTheme);PathUiConfig.SPEC.save();
                finished=true;System.out.println("THEME CHECK PASSED: vanilla skin, custom palette, synced definitions, registered background/motion, same Menu and pending draft, server save, palette screenshots");mc.stop();return;
            }
        }
        next();
    }
    private static void inside(ModularUIContainerScreen screen,String id) {
        var card=element(screen,"graph-node-"+id);
        for(var control:card.getChildren())if(control.hasClass("ability-port") || control.hasClass("graph-remove")) {
            if(control.getLayoutX()<0 || control.getLayoutY()<0 || control.getLayoutX()+control.getSizeWidth()>card.getSizeWidth()+.1f
                || control.getLayoutY()+control.getSizeHeight()>card.getSizeHeight()+.1f)throw new IllegalStateException("Control outside node: "+control.getId());
        }
        var detector=element(screen,"detector-card");var port=element(screen,"ability-port-0");
        if(port.getLayoutX()+port.getSizeWidth()>detector.getSizeWidth())throw new IllegalStateException("Interface port outside card");
        var options=card.select(".graph-node-options").findFirst().orElseThrow();
        if(options.isDisplayed() && options.getLayoutX()+options.getSizeWidth()>card.getSizeWidth())throw new IllegalStateException("Expanded options outside card");
    }
    private static void next() {stage++;ticks=0;}
    private static void switchTheme(ModularUIContainerScreen screen,String id) {
        @SuppressWarnings("unchecked") var selector=(Selector<ResourceLocation>)element(screen,"path-theme-selector");
        transitionStart=0;transitionShot=0;selector.setSelected(ResourceLocation.parse(id),true);
        if(!net.luoshu.srps.neoforge.client.ui.PathPageTransition.active())throw new IllegalStateException("Theme reveal did not start");
    }
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
    public static void render(net.neoforged.neoforge.client.event.ScreenEvent.Render.Post event) {
        if(!Boolean.getBoolean("srps.themeSmoke") || (stage!=21 && stage!=22)
            || !net.luoshu.srps.neoforge.client.ui.PathPageTransition.active())return;
        if(transitionStart==0)transitionStart=System.nanoTime();
        if(transitionShot<7 && System.nanoTime()-transitionStart>=transitionShot*100_000_000L) {
            event.getGuiGraphics().flush();capture("reveal-"+stage+"-"+transitionShot++);
        }
    }
    private static void capture(String view) {
        var mc=Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory,"theme-vanilla-"+view+".png",mc.getMainRenderTarget(),message -> {});
        System.out.println("THEME FRAME "+view);
    }
    private static void server(java.util.function.Consumer<ServerPlayer> action) {
        var mc=Minecraft.getInstance();
        mc.getSingleplayerServer().execute(() -> {try {action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()));}catch(Throwable error){failure=error;}});
    }
}
