package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.UIVisualLayer;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.ui.style.StyleOrigin;
import com.mojang.blaze3d.systems.RenderSystem;
import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;

// 只对页面内容应用原生透明图层与变换，外框保留原位，星图图标逐帧旋转。
@EventBusSubscriber(modid=SrpsNeoForge.MOD_ID,value=Dist.CLIENT)
public final class PathConstellationTransition {
    public record Bounds(float x,float y,float width,float height) {
        float centerX() {return x+width/2;}
        float centerY() {return y+height/2;}
    }
    public record Pose(float scale,float x,float y) {}
    public record Motion(float zoom,float detailAlpha,float starTextAlpha,float detailTextAlpha) {
        public float starAlpha() {return 1-detailAlpha;}
    }
    private static final long DURATION_NANOS=500_000_000L;
    private static final long TEXT_FADE_NANOS=100_000_000L;
    private static final List<UIElement> suppressed=new ArrayList<>();
    private static Screen source;
    private static UIElement sourceRoot;
    private static Bounds sourceIcon,starIcon,portrait;
    private static Matrix4f sourcePose;
    private static String iconSelector,destination;
    private static boolean returning;
    private static int guiWidth,guiHeight;
    private static long requested,started;
    private PathConstellationTransition() {}
    public static boolean active() {return source!=null;}
    public static Motion motion(float progress,boolean reverse) {
        float phase=reverse?1-progress:progress;
        float fade=(phase-3f/7)/(4f/7);
        float textDuration=(float)TEXT_FADE_NANOS/DURATION_NANOS;
        return new Motion(ease(phase),ease(fade),1-ease(phase/textDuration),ease((phase-1+textDuration)/textDuration));
    }
    public static Pose align(Bounds from,Bounds to,float progress) {
        float scale=1+(to.width()/from.width()-1)*progress;
        return new Pose(scale,(to.centerX()-from.centerX()*to.width()/from.width())*progress,
            (to.centerY()-from.centerY()*to.width()/from.width())*progress);
    }
    private static float ease(float value) {float t=Math.clamp(value,0,1);return t*t*(3-2*t);}
    public static void bind(Button button,PathType path,boolean reverse) {
        button.setOnClick(event -> {if(event.button==0)begin(path,reverse);});
    }
    private static Bounds bounds(UIElement element) {
        var first=element.localToWorld(new Vector2f(element.getPositionX(),element.getPositionY()));
        var last=element.localToWorld(new Vector2f(element.getPositionX()+element.getSizeWidth(),element.getPositionY()+element.getSizeHeight()));
        return new Bounds(first.x,first.y,last.x-first.x,last.y-first.y);
    }
    private static void begin(PathType path,boolean reverse) {
        var minecraft=Minecraft.getInstance();
        if(PathUiSkin.reducedMotion() || active()
            || !(minecraft.screen instanceof ModularUIContainerScreen screen))return;
        var ui=screen.getMenu().getModularUI();
        iconSelector="#path-card-"+path.elementId()+" .path-logo";
        var icon=ui.select(reverse?".portrait-logo":iconSelector).findFirst().orElse(null);
        var root=ui.select("#paths-shell").findFirst().orElse(null);
        if(icon==null || root==null || icon.getSizeWidth()<=0)return;
        sourceIcon=bounds(icon);sourceRoot=root;sourcePose=new Matrix4f(root.getLocalToWorldPose());
        returning=reverse;source=screen;requested=System.nanoTime();
        guiWidth=minecraft.getWindow().getGuiScaledWidth();guiHeight=minecraft.getWindow().getGuiScaledHeight();
        destination=reverse?".constellation":"#path-page-"+path.elementId();
        ui.select("#ability-node-tooltip").forEach(element -> element.setDisplay(false));
    }
    @SubscribeEvent
    public static void before(ScreenEvent.Render.Pre event) {
        restore();
        if(!active())return;
        if(!(event.getScreen() instanceof ModularUIContainerScreen screen) || !validWindow()) {clear();return;}
        var ui=screen.getMenu().getModularUI();
        if(event.getScreen()!=source && ui.select(destination).findAny().isEmpty()) {clear();return;}
        ui.select("#paths-shell").findFirst().ifPresent(root -> {
            for(var child:root.getChildren())if(child.isVisible()) {suppressed.add(child);child.setVisible(false);}
        });
    }
    @SubscribeEvent
    public static void render(ScreenEvent.Render.Post event) {
        restore();
        if(!active())return;
        if(!(event.getScreen() instanceof ModularUIContainerScreen screen) || !validWindow()) {clear();return;}
        var ui=screen.getMenu().getModularUI();
        var root=ui.select("#paths-shell").findFirst().orElse(null);
        if(root==null) {clear();return;}
        var graphics=event.getGuiGraphics();graphics.flush();
        var clipStart=root.localToWorld(new Vector2f(root.getPositionX()+1,root.getPositionY()+1));
        var clipEnd=root.localToWorld(new Vector2f(root.getPositionX()+root.getSizeWidth()-1,root.getPositionY()+root.getSizeHeight()-1));
        var viewport=new Bounds(clipStart.x,clipStart.y,clipEnd.x-clipStart.x,clipEnd.y-clipStart.y);
        graphics.enableScissor((int)Math.ceil(clipStart.x),(int)Math.ceil(clipStart.y),(int)Math.floor(clipEnd.x),(int)Math.floor(clipEnd.y));
        try {
            if(event.getScreen()==source) {
                draw(graphics,sourceRoot,sourcePose,new Pose(1,0,0),1,1,event.getPartialTick(),viewport);return;
            }
            if(ui.select(destination).findAny().isEmpty()) {clear();return;}
            if(started==0) {
                var icon=ui.select(returning?iconSelector:".portrait-logo").findFirst().orElse(null);
                if(icon==null || icon.getSizeWidth()<=0)return;
                starIcon=returning?bounds(icon):sourceIcon;portrait=returning?sourceIcon:bounds(icon);started=System.nanoTime();
            }
            float progress=Math.clamp((System.nanoTime()-started)/(float)DURATION_NANOS,0,1);
            var motion=motion(progress,returning);
            var star=returning?root:sourceRoot;var detail=returning?sourceRoot:root;
            draw(graphics,star,returning?root.getLocalToWorldPose():sourcePose,align(starIcon,portrait,motion.zoom()),motion.starAlpha(),motion.starTextAlpha(),event.getPartialTick(),viewport);
            draw(graphics,detail,returning?sourcePose:root.getLocalToWorldPose(),new Pose(1,0,0),motion.detailAlpha(),motion.detailTextAlpha(),event.getPartialTick(),viewport);
            if(progress>=1)clear();
        } finally {
            graphics.flush();graphics.disableScissor();RenderSystem.setShaderColor(1,1,1,1);
            RenderSystem.depthMask(true);RenderSystem.enableDepthTest();RenderSystem.defaultBlendFunc();
        }
    }
    private static void draw(GuiGraphics graphics,UIElement root,Matrix4f originalPose,Pose transform,float alpha,float textAlpha,float partialTick,Bounds viewport) {
        if(alpha<=0)return;
        var hidden=new ArrayList<UIElement>();
        root.select("#ability-node-tooltip").filter(UIElement::isVisible).forEach(element -> {element.setVisible(false);hidden.add(element);});
        var textColors=new HashMap<Label,Integer>();
        var controlColors=new HashMap<UIElement,Integer>();
        float textFactor=Math.clamp(textAlpha/alpha,0,1);
        root.select(".transition-with-text").filter(UIElement::isVisible).forEach(element -> {
            if(textFactor==0) {element.setVisible(false);hidden.add(element);return;}
            fadeControl(element,textFactor,controlColors);
        });
        root.select("label",Label.class).filter(UIElement::isVisible).forEach(label -> {
            int color=label.getTextStyle().textColor();
            int textOpacity=Math.round((color>>>24)*textFactor);
            if(textOpacity<4) {label.setVisible(false);hidden.add(label);return;}
            textColors.put(label,color);
            int faded=(color&0xFFFFFF)|(textOpacity<<24);
            label.getStyleBag().onAnimationUpdate(StyleOrigin.ANIMATION,PropertyRegistry.TEXT_COLOR,faded);
        });
        float opacity=root.getStyle().opacity();root.getStyleBag().onAnimationUpdate(StyleOrigin.ANIMATION,PropertyRegistry.OPACITY,alpha);
        graphics.pose().pushPose();graphics.pose().setIdentity();
        graphics.pose().translate(0,0,1500);graphics.pose().mulPose(originalPose);
        var context=GUIContext.of(root.getModularUI(),graphics,-10000,-10000,partialTick);
        var space=root.select(".galaxy-space").filter(UIElement::isVisible).findFirst().orElse(null);
        var orbit=root.select(".constellation").filter(UIElement::isVisible).findFirst().orElse(null);
        if(space!=null) {space.setVisible(false);hidden.add(space);}
        var layer=new UIVisualLayer(root);context.pushVisualLayer(layer);
        try {
            if(space!=null) {
                graphics.pose().pushPose();graphics.pose().setIdentity();
                graphics.pose().translate(transform.x(),transform.y(),1500);graphics.pose().scale(transform.scale(),transform.scale(),1);graphics.pose().mulPose(originalPose);
                var inverse=new Matrix4f(graphics.pose().last().pose()).invert();
                var first=inverse.transformPosition(new org.joml.Vector3f(viewport.x(),viewport.y(),0));
                var last=inverse.transformPosition(new org.joml.Vector3f(viewport.x()+viewport.width(),viewport.y()+viewport.height(),0));
                try {PathGalaxy.drawSpace(graphics,first.x,first.y,last.x,last.y,1);}
                finally {graphics.flush();graphics.pose().popPose();}
            }
            if(orbit!=null)orbit.setVisible(false);
            try {
                root.drawContents(context);
            } finally {if(orbit!=null)orbit.setVisible(true);}
            if(orbit!=null) {
                graphics.flush();
                graphics.pose().pushPose();graphics.pose().setIdentity();
                graphics.pose().translate(transform.x(),transform.y(),1500);graphics.pose().scale(transform.scale(),transform.scale(),1);graphics.pose().mulPose(originalPose);
                try {orbit.drawInBackground(context);}
                finally {graphics.flush();graphics.pose().popPose();}
            }
            context.callPostRendering();
        } finally {
            com.lowdragmc.lowdraglib2.client.shader.LDLibShaders.getVisualLayerShader().setSampler("DiffuseSampler",layer.textureId());
            context.popVisualLayer();graphics.pose().popPose();
            root.getStyleBag().onAnimationUpdate(StyleOrigin.ANIMATION,PropertyRegistry.OPACITY,opacity);
            root.getStyleBag().removeCandidates(PropertyRegistry.OPACITY,slot -> slot.origin()==StyleOrigin.ANIMATION);
            textColors.forEach((label,color) -> {
                label.getStyleBag().onAnimationUpdate(StyleOrigin.ANIMATION,PropertyRegistry.TEXT_COLOR,color);
                label.getStyleBag().removeCandidates(PropertyRegistry.TEXT_COLOR,slot -> slot.origin()==StyleOrigin.ANIMATION);
            });
            controlColors.forEach((element,value) -> {
                element.getStyleBag().onAnimationUpdate(StyleOrigin.ANIMATION,PropertyRegistry.COLOR,value);
                element.getStyleBag().removeCandidates(PropertyRegistry.COLOR,slot -> slot.origin()==StyleOrigin.ANIMATION);
            });
            root.clearPoseCache();
            hidden.forEach(element -> element.setVisible(true));
        }
    }
    private static void fadeControl(UIElement element,float factor,java.util.Map<UIElement,Integer> originals) {
        int color=element.getStyle().color();originals.put(element,color);
        int faded=(color&0xFFFFFF)|(Math.round((color>>>24)*factor)<<24);
        element.getStyleBag().onAnimationUpdate(StyleOrigin.ANIMATION,PropertyRegistry.COLOR,faded);
        element.getChildren().forEach(child -> fadeControl(child,factor,originals));
    }
    private static boolean validWindow() {
        var window=Minecraft.getInstance().getWindow();
        return guiWidth==window.getGuiScaledWidth() && guiHeight==window.getGuiScaledHeight();
    }
    private static void restore() {suppressed.forEach(element -> element.setVisible(true));suppressed.clear();}
    @SubscribeEvent
    public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        if(active() && (Minecraft.getInstance().screen==null || !validWindow()
            || (started==0?System.nanoTime()-requested>2_000_000_000L:System.nanoTime()-started>DURATION_NANOS+100_000_000L)))clear();
    }
    private static void clear() {
        restore();source=null;sourceRoot=null;sourcePose=null;sourceIcon=null;starIcon=null;portrait=null;
        destination=null;iconSelector=null;requested=0;started=0;
    }
}
