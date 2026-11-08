package net.luoshu.srps.neoforge.client.hud;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import java.util.*;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.progression.PathGrowth;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

// 参考圆环09的十字双环，将追猎目标投影到HUD并保留隔墙可见性。
// @EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class HuntMarkerHud {
    private static final Matrix4f projection=new Matrix4f();
    private static final Map<UUID,Double> arrivals=new HashMap<>();
    private static Vec3 camera=Vec3.ZERO;
    private static Object capturedLevel;
    private static long frameAt;
    private HuntMarkerHud() {}
    @SubscribeEvent public static void capture(RenderLevelStageEvent event) {
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL)return;
        projection.set(event.getProjectionMatrix()).mul(event.getModelViewMatrix());
        camera=event.getCamera().getPosition();capturedLevel=Minecraft.getInstance().level;frameAt=System.nanoTime();
    }
    public static void render(GuiGraphics g,DeltaTracker delta) {
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null || mc.player.isSpectator() || !mc.player.isAlive()
            || !PathGrowth.isActive(PathData.get(mc.player),PathType.HUNT) || PathData.getLevel(mc.player,PathType.HUNT)<10) {arrivals.clear();return;}
        if(mc.options.hideGui || mc.screen!=null || capturedLevel!=mc.level || System.nanoTime()-frameAt>500000000L)return;
        var marks=mc.player.getData(SrpsPathData.HUNT_MARKS).targets();
        var alive=new HashSet<UUID>();double now=System.nanoTime()/1e9;
        for(var mark:marks) {
            if(mark.expires()<=mc.level.getGameTime())continue;
            alive.add(mark.id());double first=arrivals.computeIfAbsent(mark.id(),id -> now);
            Vec3 pos=new Vec3(mark.x(),mark.y(),mark.z());
            for(var entity:mc.level.entitiesForRendering())if(entity.getUUID().equals(mark.id())) {
                pos=entity.getPosition(delta.getGameTimeDeltaPartialTick(false)).add(0,entity.getBbHeight()*.8,0);break;
            }
            Vec3 relative=pos.subtract(camera);
            var clip=projection.transform(new Vector4f((float)relative.x,(float)relative.y,(float)relative.z,1));
            if(!Float.isFinite(clip.w) || Math.abs(clip.w)<.0001f)continue;
            float nx=clip.x/Math.abs(clip.w),ny=-clip.y/Math.abs(clip.w);
            boolean outside=clip.w<=0 || Math.abs(nx)>.94 || Math.abs(ny)>.9;
            float x,y;
            if(outside) {
                if(Math.abs(nx)+Math.abs(ny)<.0001f)ny=1;
                float factor=Math.max(Math.abs(nx)/.94f,Math.abs(ny)/.9f);
                if(factor<.0001f)continue;
                x=(1+nx/factor)*g.guiWidth()/2;y=(1+ny/factor)*g.guiHeight()/2;
            } else {x=(1+nx)*g.guiWidth()/2;y=(1+ny)*g.guiHeight()/2;}
            float radius=outside?7:13;
            drawMarker(g,x,y,radius,now-first,mark.id().hashCode());
            String label=(int)relative.length()+"m";
            g.drawString(mc.font,label,(int)x-mc.font.width(label)/2,(int)(y+radius+3),0xFFCBDDE7,false);
        }
        arrivals.keySet().retainAll(alive);
    }
    public static void drawMarker(GuiGraphics g,float x,float y,float r,double age,int phase) {
        boolean reduced=Boolean.getBoolean("srps.ui.reducedMotion");
        float cross=reduced?1:(float)Math.clamp(age/.12,0,1);
        float rings=reduced?1:(float)Math.clamp((age-.08)/.24,0,1);
        float nodes=reduced?1:(float)Math.clamp((age-.2)/.2,0,1);
        int bright=0xFFEAF6FC;
        PathVisuals.line(g,x-r*1.15f*cross,y,x+r*1.15f*cross,y,.55f,bright);
        PathVisuals.line(g,x,y-r*1.15f*cross,x,y+r*1.15f*cross,.55f,bright);
        PathVisuals.arc(g,x,y,r,-90,360*rings,.85f,bright);
        PathVisuals.arc(g,x,y,r*.91f,-90,360*rings,.6f,bright);
        PathVisuals.arc(g,x,y,r*.37f,0,360,.4f,0x889BBBCB);
        float pulse=reduced?.8f:(float)(.65+.2*Math.cos(age*2*Math.PI/.833+phase));
        int color=((int)(255*pulse*nodes)<<24)|0xDDEEF8;
        for(int i=0;i<4;i++) {
            float angle=45+i*90;
            PathVisuals.radial(g,x,y,r*.37f,r*.66f*nodes,angle,.45f,color);
            double a=Math.toRadians(angle);
            PathVisuals.arc(g,x+(float)Math.cos(a)*r*.66f,y+(float)Math.sin(a)*r*.66f,r*.055f,0,360,.5f,color);
        }
    }
}
