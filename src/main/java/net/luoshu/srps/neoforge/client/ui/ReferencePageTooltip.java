package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.client.LDLibClientConfig;
import com.lowdragmc.lowdraglib2.client.font.LDFontManager;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import dev.vfyjxf.taffy.style.TaffyPosition;
import dev.vfyjxf.taffy.style.FlexDirection;
import java.util.*;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.item.PathReferencePage;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class ReferencePageTooltip {
    private record View(PathReferencePreset.Reference reference,int wear,PathReferencePreset preset,int damage,int maximum,long level,
                        Set<String> owned,boolean showUnlocks,int width,int height,Object theme,Object language) {}
    private record Restored(ItemStack stack,int anchorX,int anchorY,int mouseX,int mouseY,ClientTooltipPositioner positioner) {}
    private record Card(ModularUI ui, UIElement panel, Label scaleLabel) {}
    private static final ItemTooltipCache<View, Card> cards = new ItemTooltipCache<>(ReferencePageTooltip::build, card -> card.ui.onRemoved());
    private static ReferenceGraphPreview preview;
    private static Restored restored;
    private static View shown;
    private static Card card;
    private ReferencePageTooltip() {}

    public static void prepareRenderer() {
        clear();
        AccessoryTooltip.clear();
        var language = Language.getInstance();
        if (LDLibClientConfig.isSmoothFont()) {
            var font = LDFontManager.INSTANCE.apply(Style.DEFAULT_FONT);
            language.getLanguageData().entrySet().stream().filter(entry -> tooltipTranslation(entry.getKey()))
                .flatMapToInt(entry -> entry.getValue().codePoints()).distinct().forEach(font::getGlyph);
        }
        AccessorySlotClient.prepareSkin();
        var mc = Minecraft.getInstance();
        var graphics = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        var blank = new View(null, 0, null, 0, PathReferencePage.ITEM.get().getDefaultInstance().getMaxDamage(), 0,
            Set.of(), false, graphics.guiWidth(), graphics.guiHeight(), PathUiSkin.current(), language);
        var sample = cards.get(blank);
        graphics.enableScissor(0, 0, 0, 0);
        graphics.pose().pushPose();
        try {
            float scale = position(graphics, sample.panel, sample.scaleLabel, 0, 0,
                DefaultTooltipPositioner.INSTANCE).scale;
            graphics.pose().scale(scale, scale, 1);
            sample.ui.getWidget().render(graphics, -10000, -10000, 0);
            graphics.flush();
        } finally {
            graphics.pose().popPose();
            graphics.disableScissor();
        }
    }
    private static boolean tooltipTranslation(String key) {
        return key.startsWith("srps.accessory.") || key.startsWith("srps.reference.")
            || key.startsWith("reference_preset.srps.") || key.startsWith("item.srps.") || key.startsWith("srps.key_hint.");
    }

    @SubscribeEvent public static void preloadIcons(ClientPlayerNetworkEvent.LoggingIn event) {
        var presets=event.getPlayer().registryAccess().registry(PathReferencePreset.REGISTRY);
        if(presets.isEmpty())return;
        var textures=Minecraft.getInstance().getTextureManager();
        var icons=new HashSet<ResourceLocation>();
        for(var preset:presets.get()) {
            for(var node:preset.snapshot.graph().nodes())icons.add(node.kind().definition().icon());
            for(var rule:preset.snapshot.rules()) {
                if(rule.trigger()==SrpsTriggers.NONE)continue;
                icons.add(rule.trigger().icon());
                for(var condition:rule.modifiers())icons.add(condition.kind().definition().icon());
            }
        }
        for(var icon:icons)textures.preload(icon,Util.backgroundExecutor());
    }

    @SubscribeEvent public static void close(ScreenEvent.Closing event) { clear(); }
    private static void clear() {
        release();
        shown=null;
        card=null;
        cards.clear();
    }
    private static void release() {
        if(preview!=null)preview.close();
        preview=null;restored=null;
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void click(ScreenEvent.MouseButtonPressed.Pre event) {
        if(preview!=null && Screen.hasControlDown() && preview.contains(event.getMouseX(),event.getMouseY()))event.setCanceled(true);
        else release();
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void scroll(ScreenEvent.MouseScrolled.Pre event) {
        if(preview==null || !Screen.hasControlDown() || !preview.contains(event.getMouseX(),event.getMouseY()))return;
        preview.zoom(event.getMouseX(),event.getMouseY(),event.getScrollDeltaY());
        event.setCanceled(true);
    }
    @SubscribeEvent public static void beforeScreen(ScreenEvent.Render.Pre event) {
        var mc=Minecraft.getInstance();
        if(event.getScreen()!=mc.screen)return;
        if(!mc.isWindowActive() || mc.player==null || preview!=null &&
            (event.getScreen().width!=preview.screenWidth || event.getScreen().height!=preview.screenHeight)) {
            release();return;
        }
        if(preview!=null && !Screen.hasControlDown()) {
            restored=new Restored(preview.stack,preview.originX,preview.originY,event.getMouseX(),event.getMouseY(),preview.positioner);
            preview.close();preview=null;
        }
        if(restored!=null && (restored.mouseX!=event.getMouseX() || restored.mouseY!=event.getMouseY() || Screen.hasControlDown()))restored=null;
    }
    @SubscribeEvent public static void afterScreen(ScreenEvent.Render.Post event) {
        if(event.getScreen()!=Minecraft.getInstance().screen)return;
        if(preview!=null)preview.render(event.getGuiGraphics(),event.getMouseX(),event.getMouseY(),event.getPartialTick());
        else if(restored!=null)description(restored.stack,event.getGuiGraphics(),restored.anchorX,restored.anchorY,restored.positioner);
    }
    @SubscribeEvent public static void render(RenderTooltipEvent.Pre event) {
        if(preview!=null || restored!=null) {event.setCanceled(true);return;}
        var stack=tooltipStack(event);
        var mc=Minecraft.getInstance();
        var player=mc.player;
        if(player==null || !stack.is(PathReferencePage.ITEM))return;
        event.setCanceled(true);
        if(Screen.hasControlDown() && mc.screen!=null && mc.isWindowActive()) {
            var content=stack.get(PathReferencePage.CONTENT);
            var preset=content==null?null:content.preset().resolve(player.registryAccess());
            if(preset!=null) {
                preview=new ReferenceGraphPreview(player,preset,stack,event.getX(),event.getY(),event.getScreenWidth(),event.getScreenHeight(),event.getTooltipPositioner());
                return;
            }
        }
        description(stack,event.getGraphics(),event.getX(),event.getY(),event.getTooltipPositioner());
    }
    static ItemStack tooltipStack(RenderTooltipEvent.Pre event) {
        var stack = event.getItemStack();
        if (stack.isEmpty() && Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> screen
            && screen instanceof top.theillusivec4.curios.api.client.ICuriosScreen && screen.getSlotUnderMouse() != null)
            return screen.getSlotUnderMouse().getItem();
        return stack;
    }
    private static void description(ItemStack stack,GuiGraphics graphics,int x,int y,ClientTooltipPositioner positioner) {
        var player=Minecraft.getInstance().player;
        if(player==null)return;
        var content=stack.get(PathReferencePage.CONTENT);
        var preset=content==null?null:content.preset().resolve(player.registryAccess());
        boolean showUnlocks=preset!=null && Screen.hasShiftDown();
        var view=new View(content==null?null:content.preset(),content==null?0:content.wear(),preset,
            stack.getDamageValue(),stack.getMaxDamage(),preset==null?0:PathData.getLevel(player,preset.path),
            showUnlocks?PathNodeUnlocks.owned(player):Set.of(),showUnlocks,graphics.guiWidth(),graphics.guiHeight(),
            PathUiSkin.current(),Language.getInstance());
        if(!view.equals(shown)) {
            card=cards.get(view);
            shown=view;
        }
        var bounds = position(graphics, card.panel, card.scaleLabel, x, y, positioner);
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(bounds.x(), bounds.y(), 500);
            graphics.pose().scale(bounds.scale(),bounds.scale(),1);
            card.ui.getWidget().render(graphics,-10000,-10000,0);
        } finally {graphics.pose().popPose();}
    }
    record Bounds(int x, int y, float scale) {}
    static Bounds position(GuiGraphics graphics, UIElement panel, Label scaleLabel, int x, int y, ClientTooltipPositioner positioner) {
        int screenWidth = graphics.guiWidth(), screenHeight = graphics.guiHeight();
        float fit=Math.min(Math.max(1,screenWidth-4)/Math.max(1,panel.getSizeWidth()),
            Math.max(1,screenHeight-6)/Math.max(1,panel.getSizeHeight()));
        float pixelsPerUnit=PathPopupPixels.guiScale()*graphics.pose().last().pose().getScale(new org.joml.Vector3f()).x;
        float preferredScale=PathUiConfig.SUB_UI_SCALE.get().floatValue()*.8f;
        float scale=PathPopupPixels.fit(preferredScale,fit,pixelsPerUnit,scaleLabel);
        int width=(int)Math.ceil(panel.getSizeWidth()*scale),height=(int)Math.ceil(panel.getSizeHeight()*scale);
        var pos=positioner.positionTooltip(screenWidth,screenHeight,x,y,width,height);
        return new Bounds(Math.clamp(pos.x(),2,Math.max(2,screenWidth-width-2)),
            Math.clamp(pos.y(),2,Math.max(2,screenHeight-height-2)),scale);
    }
    static Label label(Component text,String role) {
        var label=new Label();label.setText(text);
        label.addClass(role);
        label.textStyle(style -> style.adaptiveHeight(true));
        return label;
    }
    private static void line(UIElement panel,Component text,String role) {panel.addChild(label(text,role));}
    static UIElement panel(int width) {
        var panel = new PathTooltipBackdrop().addClass("ability-tooltip").addClass("reference-tooltip");
        var rim = new UIElement().addClass("item-tooltip-rim");
        rim.setAllowHitTest(false);
        panel.addChild(rim);
        panel.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(width).gapAll(3));
        PathVisuals.frame(panel,false);
        return panel;
    }
    private static Card build(View view) {
        var missing=view.showUnlocks && view.preset!=null?view.preset.missing(view.owned):List.<Component>of();
        int desired=214;
        boolean twoColumns=missing.size()>5 && view.width-8>=214;
        if(twoColumns) {
            int longest=missing.stream().mapToInt(Minecraft.getInstance().font::width).max().orElse(0);
            desired=Math.clamp(21+2*longest,desired,Math.max(280,view.width*3/4));
        }
        int width=Math.min(desired,Math.max(32,view.width-8));
        var root=new UIElement().addClass("path-themed");
        var panel=panel(width);
        root.addChild(panel);
        var reference=view.reference;
        if(reference!=null)line(panel,Texts.component("item.srps.path_reference_page"),"ability-tooltip-hint");
        var title=label(Texts.component(reference==null?"item.srps.path_reference_page":
            reference.titleKey(Minecraft.getInstance().player.registryAccess())),"ability-tooltip-title");
        panel.addChild(title);
        panel.addChild(new UIElement().addClass("ability-tooltip-divider"));
        if(reference!=null)line(panel,reference.description(Minecraft.getInstance().player.registryAccess()),"ability-tooltip-copy");
        if(view.preset==null)line(panel,Texts.component(reference==null?"srps.reference.blank":"srps.preset.incompatible"),"ability-tooltip-hint");
        else {
            var preset=view.preset;
            line(panel,Texts.component("srps.reference.path",preset.path.displayName()),"ability-tooltip-copy");
            for(var rule:preset.routes.stream().map(route -> preset.snapshot.rules().get(route.root())).distinct().toList()) {
                var trigger=Texts.component(rule.trigger().displayName());
                for(var condition:rule.modifiers())trigger.append(" + ").append(Texts.component(condition.displayName()));
                line(panel,Texts.component("srps.reference.carried_trigger",trigger),"ability-tooltip-provided");
            }
            line(panel,Texts.component("srps.reference.cost",PathAbilityDesign.Node.number(preset.graphCost(view.level)),view.wear),"ability-tooltip-budget");
            line(panel,Texts.component("srps.reference.durability",view.maximum-view.damage,view.maximum),"ability-tooltip-copy");
            line(panel,Texts.component("srps.reference.use"),"ability-tooltip-hint");
            if(view.showUnlocks) {
                if(missing.isEmpty())line(panel,Texts.component("srps.reference.complete"),"ability-tooltip-provided");
                else {
                    line(panel,Texts.component("srps.reference.missing"),"ability-tooltip-required");
                    if(twoColumns) {
                        var row=new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).gapAll(5));
                        var left=new UIElement().layout(l -> l.width((width-21)/2f).gapAll(2));
                        var right=new UIElement().layout(l -> l.width((width-21)/2f).gapAll(2));
                        for(int i=0;i<missing.size();i++)
                            (i<(missing.size()+1)/2?left:right).addChild(label(missing.get(i),"ability-tooltip-provided"));
                        row.addChildren(left,right);
                        panel.addChild(row);
                    } else for(var entry:missing)line(panel,entry,"ability-tooltip-provided");
                }
            } else line(panel,Texts.component("srps.reference.missing_hint",PathKeyHints.shift()),"ability-tooltip-hint");
            line(panel,Texts.component("srps.reference.layout_hint",PathKeyHints.tooltipControl()),"ability-tooltip-hint");
        }
        root.setAllowHitTest(false);
        var ui=ModularUI.of(UI.of(root,PathUiSkin.stylesheets(),size -> size));
        ui.setDrawTooltips(false);
        ui.init(view.width,view.height);
        return new Card(ui,panel,panel.select(".ability-tooltip-copy",Label.class).findFirst().orElse(title));
    }
}
