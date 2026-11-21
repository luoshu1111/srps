package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.luoshu.srps.neoforge.client.input.ModKeyMappings;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.command.PathCommands;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class InactivePathNotice {
    private static PathType path,pending;
    private static long started,requested;
    private static ModularUI ui;
    private static UIElement panel;
    private static Label hint;
    private static Object theme,level;
    private static int width,height;
    private InactivePathNotice() {}
    public static void show(PathType edited) {
        clear();path=edited;started=System.nanoTime();level=Minecraft.getInstance().level;
    }
    private static void clear() {
        if(ui!=null)ui.onRemoved();
        ui=null;path=null;pending=null;
    }
    private static boolean active() {
        var mc=Minecraft.getInstance();
        if(mc.player==null || mc.level!=level || !mc.player.isAlive()) {clear();return false;}
        if(path!=null && (System.nanoTime()-started>=10_000_000_000L
            || PathData.get(mc.player).selection().primary().filter(path::equals).isPresent())) {
            if(ui!=null)ui.onRemoved();ui=null;path=null;
        }
        if(pending!=null && System.nanoTime()-requested>5_000_000_000L)pending=null;
        return path!=null;
    }
    public static boolean activate() {
        if(!active())return false;
        var mc=Minecraft.getInstance();if(mc.getConnection()==null)return false;
        pending=path;requested=System.nanoTime();path=null;
        if(ui!=null)ui.onRemoved();ui=null;
        mc.getConnection().sendCommand(PathCommands.OPEN_UI+" "+pending.getSerializedName());
        return true;
    }
    public static boolean consume(PathType destination) {
        active();
        if(pending!=destination)return false;
        pending=null;return true;
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {active();}
    @SubscribeEvent public static void key(ScreenEvent.KeyPressed.Pre event) {
        if(ModKeyMappings.OPEN.matches(event.getKeyCode(),event.getScanCode()) && activate())event.setCanceled(true);
    }
    @SubscribeEvent public static void mouse(ScreenEvent.MouseButtonPressed.Pre event) {
        if(ModKeyMappings.OPEN.matchesMouse(event.getButton()) && activate())event.setCanceled(true);
    }
    @SubscribeEvent public static void screen(ScreenEvent.Render.Post event) {render(event.getGuiGraphics(),event.getPartialTick());}
    @SubscribeEvent public static void hud(RenderGuiEvent.Post event) {
        if(Minecraft.getInstance().screen==null)render(event.getGuiGraphics(),event.getPartialTick().getGameTimeDeltaPartialTick(false));
    }
    private static void render(GuiGraphics graphics,float partialTick) {
        if(!active())return;
        int w=graphics.guiWidth(),h=graphics.guiHeight();
        if(ui==null || !PathUiSkin.current().equals(theme) || w!=width || h!=height) {
            if(ui!=null)ui.onRemoved();theme=PathUiSkin.current();width=w;height=h;
            var root=new UIElement().addClass("path-themed");root.setAllowHitTest(false);
            panel=new UIElement().addClass("ability-tooltip").addClass("inactive-path-notice");panel.setAllowHitTest(false);
            panel.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).right(10).top(Math.max(12,h*.18f)).width(Math.min(210,w-20)));
            var tint=new UIElement().addClass("inactive-path-filter");tint.setAllowHitTest(false);
            hint=new Label();hint.addClass("inactive-path-hint");
            var title=new Label().setText("srps.inactive_path.title");title.addClass("inactive-path-title");
            title.textStyle(s -> s.adaptiveHeight(true));hint.textStyle(s -> s.adaptiveHeight(true));
            panel.addChildren(tint,title,hint);
            root.addChild(panel);PathVisuals.frame(panel,false);
            ui=ModularUI.of(UI.of(root,PathUiSkin.stylesheets(),size -> size));ui.init(w,h);
        }
        hint.setText(Texts.component("srps.inactive_path.shortcut",PathKeyHints.key(ModKeyMappings.OPEN.getTranslatedKeyMessage())));
        float pixels=PathPopupPixels.guiScale();
        boolean nativeFont=PathPopupPixels.nativeSize(hint);
        float fit=Math.min(1,Math.max(1,h-panel.getPositionY()-4)/Math.max(1,panel.getSizeHeight()));
        float scale=PathPopupPixels.fit(1,fit,pixels,nativeFont);
        float drift=PathUiSkin.reducedMotion()?0:(float)Math.sin((System.nanoTime()-started)/1_000_000_000.0*1.8)*3;
        float y=nativeFont?PathPopupPixels.snap(drift,panel.getPositionY()*pixels,pixels):drift;
        panel.transform(t -> t.pivot(1,0).translate(0,y).scale(scale));
        graphics.pose().pushPose();graphics.pose().translate(0,0,2000);
        ui.getWidget().render(graphics,-10000,-10000,partialTick);
        graphics.pose().popPose();
    }
}
