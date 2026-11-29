package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL30;
import java.util.concurrent.CompletableFuture;

@EventBusSubscriber(modid=SrpsNeoForge.MOD_ID,value=Dist.CLIENT)
public final class PathPageTransition {
    private static TextureTarget snapshot;
    private static Screen source;
    private static String destination,previewId;
    private static boolean returning;
    private static float centerX,centerY;
    private static long requested,started;
    private static UIElement themeShell;
    private static Runnable themeChange;
    private static CompletableFuture<Void> themeAssets;
    private static boolean themeReady;
    private PathPageTransition() {}
    public static boolean active() {return themeShell!=null || snapshot!=null && started!=0 || PathConstellationTransition.active() || MainPageTransition.active();}
    public static void theme(UIElement shell,float x,float y,CompletableFuture<Void> assets,Runnable change) {
        if(active())return;
        if(PathUiSkin.reducedMotion() && assets.isDone()) {change.run();return;}
        clear();
        source=Minecraft.getInstance().screen;themeShell=shell;themeChange=change;themeAssets=assets;
        centerX=x;centerY=y;
    }
    public static void themeReady(UIElement shell) {
        if(themeShell==shell && themeChange==null)themeReady=true;
    }
    static void themePickerClosed() {
        if(themeShell!=null && snapshot!=null)clear();
    }
    public static void destination(UIElement root,PathType path,String page) {root.addClass(marker(path,page));}
    public static void preview(Button button,PathType path,String page) {
        button.setOnClick(e -> {if(e.button==0)begin(path,page,false,e.x,e.y);});
    }
    public static void back(Button button,PathType path,String page) {
        button.setOnClick(e -> {if(e.button==0)begin(path,page,true,0,0);});
    }
    private static String marker(PathType path,String page) {return "path-destination-"+path.elementId()+"-"+page;}
    private static void begin(PathType path,String page,boolean reverse,float x,float y) {
        clear();
        if(PathUiSkin.reducedMotion())return;
        capture();
        if(snapshot==null)return;
        source=Minecraft.getInstance().screen;destination=marker(path,reverse?"detail":page);
        previewId=(page.equals("tree")?"open-skill-tree-":"open-ability-editor-")+path.elementId();
        returning=reverse;centerX=x;centerY=y;requested=System.nanoTime();started=0;
    }
    private static void capture() {
        var target=Minecraft.getInstance().getMainRenderTarget();
        if(target.width<=0 || target.height<=0)return;
        int previousRead=GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING),previousDraw=GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        snapshot=new TextureTarget(target.width,target.height,false,Minecraft.ON_OSX);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,target.frameBufferId);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,snapshot.frameBufferId);
        GL30.glBlitFramebuffer(0,0,target.width,target.height,0,0,target.width,target.height,GL30.GL_COLOR_BUFFER_BIT,GL30.GL_NEAREST);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,previousRead);GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,previousDraw);
    }
    @SubscribeEvent
    public static void render(ScreenEvent.Render.Post event) {
        if(themeShell!=null && event.getScreen()!=source) {clear();return;}
        if(themeChange!=null) {
            if(!themeAssets.isDone())return;
            if(!PathUiSkin.reducedMotion()) {event.getGuiGraphics().flush();capture();}
            requested=System.nanoTime();
            var change=themeChange;themeChange=null;change.run();
            if(snapshot==null)clear();
            return;
        }
        if(snapshot==null)return;
        var minecraft=Minecraft.getInstance();long now=System.nanoTime();
        if(snapshot.width!=minecraft.getMainRenderTarget().width || snapshot.height!=minecraft.getMainRenderTarget().height
            || now-requested>2_000_000_000L) {clear();return;}
        if(themeShell==null && event.getScreen()==source)return;
        if(!(event.getScreen() instanceof ModularUIContainerScreen screen)) {clear();return;}
        var ui=screen.getMenu().getModularUI();
        if(themeShell==null && ui.select("."+destination).findAny().isEmpty()) {clear();return;}
        if(started==0 && (themeShell==null || themeReady)) {
            if(returning) {
                var preview=ui.select("#"+previewId).findFirst().orElse(null);
                if(preview==null || preview.getSizeWidth()<=0)return;
                var center=preview.localToWorld(new Vector2f(preview.getPositionX()+preview.getSizeWidth()/2,preview.getPositionY()+preview.getSizeHeight()/2));
                centerX=center.x;centerY=center.y;
            }
            started=now;
        }
        float progress=started==0?0:Math.clamp((now-started)/(themeShell==null?550_000_000f:600_000_000f),0,1);
        if(progress>=1) {clear();return;}
        float eased=progress*progress*(3-2*progress);
        var window=minecraft.getWindow();
        float width=(float)(window.getWidth()/window.getGuiScale()),height=(float)(window.getHeight()/window.getGuiScale());
        float left=0,top=0,right=width,bottom=height;
        if(themeShell!=null) {
            var canvas=new Matrix4f(ui.getLastDrawPose()).mul(themeShell.getLocalToWorldPose());
            var first=canvas.transformPosition(themeShell.getPositionX(),themeShell.getPositionY(),0,new Vector3f());
            var last=canvas.transformPosition(themeShell.getPositionX()+themeShell.getSizeWidth(),themeShell.getPositionY()+themeShell.getSizeHeight(),0,new Vector3f());
            left=first.x;top=first.y;right=last.x;bottom=last.y;
        }
        float radius=radius(centerX,centerY,left,top,right,bottom);
        float inner=returning?0:radius*eased,outer=returning?radius*(1-eased):radius*2;
        var graphics=event.getGuiGraphics();graphics.flush();
        if(themeShell!=null)graphics.enableScissor((int)Math.floor(left),(int)Math.floor(top),(int)Math.ceil(right),(int)Math.ceil(bottom));
        graphics.pose().pushPose();graphics.pose().translate(0,0,1500);
        RenderSystem.setShader(GameRenderer::getPositionTexShader);RenderSystem.setShaderTexture(0,snapshot.getColorTextureId());
        RenderSystem.setShaderColor(1,1,1,1);RenderSystem.disableDepthTest();RenderSystem.disableCull();RenderSystem.disableBlend();
        var buffer=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
        var pose=graphics.pose().last().pose();
        for(int i=0;i<128;i++) {
            double a=i*Math.PI/64,b=(i+1)*Math.PI/64;
            vertex(buffer,pose,centerX+(float)Math.cos(a)*inner,centerY+(float)Math.sin(a)*inner,width,height);
            vertex(buffer,pose,centerX+(float)Math.cos(a)*outer,centerY+(float)Math.sin(a)*outer,width,height);
            vertex(buffer,pose,centerX+(float)Math.cos(b)*outer,centerY+(float)Math.sin(b)*outer,width,height);
            vertex(buffer,pose,centerX+(float)Math.cos(b)*inner,centerY+(float)Math.sin(b)*inner,width,height);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.enableCull();RenderSystem.enableDepthTest();RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();graphics.pose().popPose();
        if(themeShell!=null)graphics.disableScissor();
    }
    public static float radius(float x,float y,float left,float top,float right,float bottom) {
        return (float)Math.hypot(Math.max(Math.abs(x-left),Math.abs(right-x)),Math.max(Math.abs(y-top),Math.abs(bottom-y)))+2;
    }
    private static void vertex(BufferBuilder buffer,Matrix4f pose,float x,float y,float width,float height) {
        buffer.addVertex(pose,x,y,0).setUv(x/width,1-y/height);
    }
    @SubscribeEvent
    public static void opening(ScreenEvent.Opening event) {
        if(themeShell!=null && event.getNewScreen()!=source) {clear();return;}
        if(snapshot!=null && (event.getNewScreen()==null?started!=0:!(event.getNewScreen() instanceof ModularUIContainerScreen)))clear();
    }
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if(snapshot!=null && System.nanoTime()-requested>2_000_000_000L)clear();
    }
    @SubscribeEvent
    public static void mouse(ScreenEvent.MouseButtonPressed.Pre event) {
        if(active())event.setCanceled(true);
    }
    @SubscribeEvent
    public static void key(ScreenEvent.KeyPressed.Pre event) {
        if(active())event.setCanceled(true);
    }
    private static void clear() {
        if(snapshot!=null) {
            int read=GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING),draw=GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING),id=snapshot.frameBufferId;
            snapshot.destroyBuffers();
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,read==id?0:read);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,draw==id?0:draw);
        }
        snapshot=null;source=null;destination=null;previewId=null;requested=0;started=0;
        themeShell=null;themeChange=null;themeAssets=null;themeReady=false;returning=false;
    }
}
