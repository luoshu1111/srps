package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.lowdragmc.lowdraglib2.gui.texture.*;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.*;
import java.util.function.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.*;
import org.joml.Vector2f;
import org.joml.Matrix4f;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import net.minecraft.client.renderer.RenderType;

@OnlyIn(Dist.CLIENT)
public final class PathVisuals {
    private static final Map<PathType, ResourceLocation> LOGOS = new LinkedHashMap<>();
    private static final int ICON_LOCKED=0xFF536B7D,ICON_NORMAL=0xFF9DB4C5,ICON_BRIGHT=0xFFE4EFF5,ICON_SELECTED=0xFFD5B77B;
    private PathVisuals() {}
    public static double time() { return PathUiSkin.reducedMotion() ? 0 : System.nanoTime() / 1e9; }
    public static void actionIcon(UIElement button,String action,DoubleSupplier progress) {
        var icon=new UIElement().addClass("path-action-glyph");icon.setAllowHitTest(false);button.addChild(icon);
        if(action.equals("warning"))icon.addClass("path-warning-glyph");
        icon.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            float cx=x+w/2,cy=y+h/2,r=Math.min(w,h)*.34f;
            int color=button.isActive()?(button.isSelfOrChildHover()?ICON_BRIGHT:ICON_NORMAL):ICON_LOCKED;
            if(action.equals("abandon"))color=button.isActive()?(button.isSelfOrChildHover()?0xFFE6B4B4:0xFFC08B91):0xFF78545A;
            color=PathUiSkin.patternColor("action_icon",color);
            if(action.equals("upgrade")) {
                color=button.isActive()?0xFF141D26:ICON_LOCKED;
                line(g,cx,cy+r,cx,cy-r,.9f,color);
                line(g,cx-r*.65f,cy-r*.25f,cx,cy-r,.9f,color);
                line(g,cx+r*.65f,cy-r*.25f,cx,cy-r,.9f,color);
                line(g,cx-r*.65f,cy+r,cx+r*.65f,cy+r,.9f,color);
            } else if(action.equals("rotation")) {
                if(progress.getAsDouble()>0) {
                    arc(g,cx,cy,r,-55,290,.9f,color);
                    float tx=cx+(float)Math.cos(Math.toRadians(235))*r,ty=cy+(float)Math.sin(Math.toRadians(235))*r;
                    line(g,tx,ty,tx-.6f,ty+3,.9f,color);line(g,tx,ty,tx+3,ty+.4f,.9f,color);
                } else {
                    line(g,cx-r*.45f,cy-r*.75f,cx-r*.45f,cy+r*.75f,1.2f,color);
                    line(g,cx+r*.45f,cy-r*.75f,cx+r*.45f,cy+r*.75f,1.2f,color);
                }
            } else if(action.equals("appearance")) {
                for(int row=-1;row<=1;row++) {
                    float sy=cy+row*r*.75f,sx=cx+(row==0?r*.4f:-r*.4f);
                    line(g,cx-r,sy,sx-r*.2f,sy,.9f,color);
                    line(g,sx+r*.2f,sy,cx+r,sy,.9f,color);
                    line(g,sx,sy-r*.25f,sx,sy+r*.25f,1.2f,color);
                }
            } else if(action.equals("navigation")) {
                for(int row=-1;row<=1;row++)
                    line(g,cx-r,cy+row*r*.7f,cx+r,cy+row*r*.7f,.9f,color);
            } else if(action.equals("information")) {
                arc(g,cx,cy,r,0,360,.8f,color);
                line(g,cx,cy-r*.5f,cx,cy-r*.35f,1.2f,color);
                line(g,cx,cy-r*.05f,cx,cy+r*.55f,1.2f,color);
            } else if(action.equals("warning")) {
                color=icon.getStyle().color();
                line(g,cx,cy-r,cx-r,cy+r,.9f,color);
                line(g,cx-r,cy+r,cx+r,cy+r,.9f,color);
                line(g,cx+r,cy+r,cx,cy-r,.9f,color);
                line(g,cx,cy-r*.3f,cx,cy+r*.25f,1.2f,color);
                line(g,cx,cy+r*.55f,cx,cy+r*.65f,1.2f,color);
            } else if(action.equals("back")) {
                line(g,cx+r,cy,cx-r,cy,.9f,color);line(g,cx-r,cy,cx,cy-r,.9f,color);line(g,cx-r,cy,cx,cy+r,.9f,color);
            } else if(action.equals("select")) {
                arc(g,cx,cy,r,0,360,.8f,color);
                line(g,cx-r*.5f,cy,cx-r*.1f,cy+r*.4f,.9f,color);line(g,cx-r*.1f,cy+r*.4f,cx+r*.65f,cy-r*.5f,.9f,color);
            } else {
                arc(g,cx,cy,r,45,270,.8f,color);line(g,cx-r*.2f,cy,cx+r*1.25f,cy,.9f,color);
                line(g,cx+r*.7f,cy-r*.45f,cx+r*1.25f,cy,.9f,color);line(g,cx+r*.7f,cy+r*.45f,cx+r*1.25f,cy,.9f,color);
                double held=progress.getAsDouble();if(held>0)arc(g,cx,cy,r+3,-90,(float)(held*360),1.3f,0xFFE6B4B4);
            }
        });
    }
    public static IGuiTexture logo(PathType path) {return logo(path,"path_logo");}
    public static int logoPixel(int pixel,boolean lightForeground) {
        int brightness=((pixel&255)+(pixel>>8&255)+(pixel>>16&255))/3;
        int alpha=lightForeground?(pixel>>>24)*Math.max(0,brightness-64)/191:pixel>>>24;
        return alpha<<24|0xFFFFFF;
    }
    public static IGuiTexture logo(PathType path,String pattern) {
        var id = LOGOS.computeIfAbsent(path, key -> {
            var source = key.definition().icon();
            try (var stream = Minecraft.getInstance().getResourceManager().open(source)) {
                var pixels = NativeImage.read(stream);
                boolean lightForeground=false;
                for(int y=0;y<pixels.getHeight() && !lightForeground;y++)for(int x=0;x<pixels.getWidth();x++) {
                    int pixel=pixels.getPixelRGBA(x,y);
                    if((pixel>>>24)>128 && (pixel&255)>192 && (pixel>>8&255)>192 && (pixel>>16&255)>192) {lightForeground=true;break;}
                }
                for (int y = 0; y < pixels.getHeight(); y++) for (int x = 0; x < pixels.getWidth(); x++)
                    pixels.setPixelRGBA(x, y,logoPixel(pixels.getPixelRGBA(x,y),lightForeground));
                return Minecraft.getInstance().getTextureManager().register("srps_path_" + key.elementId(), new DynamicTexture(pixels));
            } catch (IOException e) { throw new IllegalStateException(Texts.format("srps.path_visuals.text_1", source), e); }
        });
        var texture=SpriteTexture.of(id);
        return new IGuiTexture() {
            private int tint=0xFFFFFFFF;
            @Override public IGuiTexture setColor(int color) {tint=color;return this;}
            @Override public void draw(GuiGraphics g,float mx,float my,float x,float y,float w,float h,float pt) {
                texture.setColor(PathUiSkin.patternColor(pattern,tint)).draw(g,mx,my,x,y,w,h,pt);
            }
        };
    }
    public static void emblem(UIElement element, IntSupplier state) {
        element.getStyle().backgroundTexture((g, mx, my, x, y, w, h, pt) -> {
            int mode = state.getAsInt();
            String pattern=element.hasClass("path-marker")?"galaxy_emblem":"emblem";
            float r = Math.min(w, h) * .44f, cx = x + w / 2, cy = y + h / 2;
            double phase = time();
            int color = mode == 0 ? PathUiSkin.patternColor(pattern,0xFF535A63) : PathUiSkin.patternColor(pattern,0xFFDCE1E7);
            arc(g, cx, cy, r, -90, 360, .55f, color);
            if (mode == 0) {
                arc(g, cx, cy, r * .84f, 30, 70, .6f, color);
                arc(g, cx, cy, r * .84f, 210, 70, .6f, color);
            } else if (mode == 1) {
                arc(g, cx, cy, r * .74f, 0, 360, .65f, color);
                for (int i = 0; i < 4; i++) {
                    float angle = i * 90;
                    radial(g, cx, cy, r * .75f, r * 1.11f, angle, .55f, PathUiSkin.patternColor(pattern,0xFF747E88));
                    arc(g, cx, cy, r, angle + (float)(phase * 25), 27, 1.6f, PathUiSkin.patternColor(pattern,0xFFF5F7FA));
                    arc(g, cx, cy, r * .74f, angle - (float)(phase * 19), 24, 1.15f, color);
                }
            } else {
                arc(g, cx, cy, r * .84f, 0, 360, 1.3f, color);
                arc(g, cx, cy, r * .65f, 0, 360, .55f, color);
                arc(g, cx, cy, r * .69f, 0, 360, .4f, PathUiSkin.patternColor(pattern,0xFF8D97A2));
                for (int i = 0; i < 4; i++) {
                    double a = Math.toRadians(i * 90 + phase * 22);
                    arc(g, cx + (float)Math.cos(a)*r, cy + (float)Math.sin(a)*r, r*.065f, 0, 360, .65f, color);
                    double b = Math.toRadians(i * 90 - phase * 14 + 35);
                    arc(g, cx + (float)Math.cos(b)*r*.84f, cy + (float)Math.sin(b)*r*.84f, r*.11f, 0, 360, .65f, color);
                    radial(g, cx, cy, r*.69f, r*.84f, (float)(i*90-phase*14), .6f, color);
                }
            }
        });
    }
    public static void imaginaryEnergyGlow(UIElement element) {
        if(element.getChildren().stream().anyMatch(child -> child.hasClass("imaginary-energy-glow")))return;
        element.addClass("imaginary-energy-exclusive");
        var glow=new UIElement().addClass("path-exclusive-glow").addClass("imaginary-energy-glow");
        glow.setAllowHitTest(false);
        glow.style(style -> style.zIndex(35));
        element.addChild(glow);
        glow.getStyle().overlayTexture((g,mx,my,x,y,w,h,pt) -> {
            float strength=!element.isActive()?.45f:element.isSelfOrChildHover() || element.hasClass("graph-selected")?1f:.8f;
            for(int i=0;i<5;i++) {
                float left=x+i,top=y+i,right=x+w-i,bottom=y+h-i;
                if(right-left<2 || bottom-top<2)break;
                int rgb=i==0?0x1B0D26:i==1?0x9863BE:0x562F70;
                int alpha=Math.round(strength*switch(i) {case 0 -> 235;case 1 -> 200;case 2 -> 125;case 3 -> 66;default -> 28;});
                int color=alpha<<24 | rgb;
                rect(g,left,top,right-left,1,color);
                rect(g,left,bottom-1,right-left,1,color);
                rect(g,left,top+1,1,bottom-top-2,color);
                rect(g,right-1,top+1,1,bottom-top-2,color);
            }
        });
    }
    public static void exclusiveWatermark(UIElement element, PathType path) {
        var mark=element.getChildren().stream().filter(child -> child.hasClass("path-exclusive-watermark")).findFirst().orElse(null);
        if(path==null) {if(mark!=null)mark.removeSelf();return;}
        if(mark==null) {
            mark=new UIElement().addClass("path-exclusive-watermark");mark.setAllowHitTest(false);
            element.addChildAt(mark,0);
        }
        var texture=logo(path,"watermark").setColor(0x24FFFFFF);
        mark.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            float size=Math.max(0,Math.min(w,h)-8);
            texture.draw(g,mx,my,x+(w-size)/2,y+(h-size)/2,size,size,pt);
        });
    }
    public static void exclusiveState(UIElement element,PathType path) {
        var control=element.hasClass("graph-choice-icon") && element.getParent()!=null?element.getParent():element;
        exclusiveState(element,path,control::isActive,() -> control.hasClass("selected-rule"));
    }
    public static void exclusiveState(UIElement element,PathType path,BooleanSupplier available,BooleanSupplier selected) {
        if(path!=null) {
            for(var parent=element.getParent();parent!=null;parent=parent.getParent())if(parent.getChildren().stream().anyMatch(child -> child.hasClass("path-exclusive-wash"))) {
                removeThemeLayers(element);return;
            }
            for(var child:List.copyOf(element.getChildren()))if(!child.hasClass("path-exclusive-wash") && !child.hasClass("path-exclusive-glow"))removeThemeLayers(child);
        }
        var glow=element.getChildren().stream().filter(child -> child.hasClass("path-exclusive-glow")).findFirst().orElse(null);
        var wash=element.getChildren().stream().filter(child -> child.hasClass("path-exclusive-wash")).findFirst().orElse(null);
        if(path==null || path.definition().palette().isEmpty()) {if(glow!=null)glow.removeSelf();if(wash!=null)wash.removeSelf();return;}
        if(wash==null) {
            wash=new UIElement().addClass("path-exclusive-wash");wash.setAllowHitTest(false);element.addChildAt(wash,0);
        }
        if(glow==null) {
            glow=new UIElement().addClass("path-exclusive-glow");glow.setAllowHitTest(false);
            glow.style(s -> s.zIndex(35));element.addChild(glow);
        }
        BooleanSupplier highlight=() -> selected.getAsBoolean() || element.hasClass("graph-selected") || element.isSelfOrChildHover();
        wash.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            boolean active=available.getAsBoolean();int alpha=active?(highlight.getAsBoolean()?255:230):75;
            var palette=PathThemes.forPath(path);
            for(int light=0;light<3;light++)lightField(g,x+1,y+h*.46f,w-2,h*.54f-1,palette.color(light),alpha,light,palette.lightOrder());
        });
        glow.getStyle().overlayTexture(themeBorder(path,available,highlight));
    }
    public static IGuiTexture themeBorder(PathType path,BooleanSupplier available,BooleanSupplier highlighted) {
        return (g,mx,my,x,y,w,h,pt) -> {
            if(w<6 || h<6)return;
            boolean active=available.getAsBoolean(),bright=active && highlighted.getAsBoolean();
            var palette=PathThemes.forPath(path);int alpha=active?255:75;
            float top=y+h*.46f,bottom=y+h-1,width=bright?1.6f:1.1f;
            for(int light=0;light<3;light++) {
                int rgb=palette.color(light);
                for(int part=0;part<16;part++) {
                    float a=part/16f,b=(part+1)/16f;
                    int ca=lightAlpha(alpha,a,0,light,palette.lightOrder())<<24|rgb,cb=lightAlpha(alpha,b,0,light,palette.lightOrder())<<24|rgb;
                    line(g,x+1+(w-2)*a,bottom,x+1+(w-2)*b,bottom,width,ca,cb);
                }
                for(int side=0;side<2;side++)for(int part=0;part<6;part++) {
                    float a=part/6f,b=(part+1)/6f,sx=side==0?x+1:x+w-1;
                    int ca=lightAlpha(alpha,side,a,light,palette.lightOrder())<<24|rgb,cb=lightAlpha(alpha,side,b,light,palette.lightOrder())<<24|rgb;
                    line(g,sx,bottom-(bottom-top)*a,sx,bottom-(bottom-top)*b,width,ca,cb);
                }
            }
        };
    }
    private static void removeThemeLayers(UIElement element) {
        for(var child:List.copyOf(element.getChildren())) {
            if(child.hasClass("path-exclusive-wash") || child.hasClass("path-exclusive-glow"))child.removeSelf();
            else removeThemeLayers(child);
        }
    }
    private static float lightFade(float upward) {
        float fade=1-Math.clamp(upward,0,1);
        return fade*fade*(3-2*fade);
    }
    private static int lightAlpha(int alpha,float across,float upward,int light,List<Integer> order) {
        float strength=0;
        for(int source=0;source<order.size();source++)if(order.get(source)==light) {
            float distance=(across-(source+.5f)/order.size())/.16f;
            strength+=(float)Math.exp(-2*distance*distance);
        }
        return Math.round(alpha*Math.min(1,strength)*lightFade(upward));
    }
    private static void lightField(GuiGraphics g,float x,float y,float w,float h,int rgb,int alpha,int light,List<Integer> order) {
        if(w<=0 || h<=0)return;
        var buffer=g.bufferSource().getBuffer(RenderType.guiOverlay());var pose=g.pose().last().pose();
        RenderSystem.disableDepthTest();
        for(int column=0;column<16;column++) {
            float left=column/16f,right=(column+1)/16f;
            int leftAlpha=lightAlpha(alpha,left,0,light,order),rightAlpha=lightAlpha(alpha,right,0,light,order);
            for(int row=0;row<6;row++) {
                float top=row/6f,bottom=(row+1)/6f,topFade=lightFade(1-top),bottomFade=lightFade(1-bottom);
                buffer.addVertex(pose,x+w*left,y+h*top,0).setColor(Math.round(leftAlpha*topFade)<<24|rgb);
                buffer.addVertex(pose,x+w*left,y+h*bottom,0).setColor(Math.round(leftAlpha*bottomFade)<<24|rgb);
                buffer.addVertex(pose,x+w*right,y+h*bottom,0).setColor(Math.round(rightAlpha*bottomFade)<<24|rgb);
                buffer.addVertex(pose,x+w*right,y+h*top,0).setColor(Math.round(rightAlpha*topFade)<<24|rgb);
            }
        }
    }
    public static void frame(UIElement element, boolean scan) {
        element.getStyle().overlayTexture(PathUiSkin.texture(scan?PathUiSkin.Surface.PAGE_FRAME:PathUiSkin.Surface.PANEL_FRAME,element,(g, mx, my, x, y, w, h, pt) -> {
            boolean dossier = element.hasClass("dossier"), actions = element.hasClass("path-actions");
            boolean canvas = element.hasClass("skill-tree");
            float joinTop=Float.POSITIVE_INFINITY,joinBottom=Float.POSITIVE_INFINITY;
            float topBreak = dossier ? .57f : actions ? .44f : canvas ? .39f : .68f;
            float bottomBreak = dossier ? .18f : actions ? .79f : canvas ? .83f : .24f;
            for (int side=0;side<2;side++) {
                float py=y+side*h;
                float gap=Math.min(side==0?8:6,w*.06f), split=w*(side==0?topBreak:bottomBreak);
                rail(g,x+10,py,Math.max(0,split-10),scan,time()/2.4+side*.5);
                rail(g,x+split+gap,py,Math.max(0,w-split-gap-10),false,0);
                float insetStart=side==0?x+14:x+w-22, direction=side==0?1:-1;
                float insetLength=Math.min(Math.max(0,w-36),side==0?32:21);
                line(g,insetStart,py+(side==0?3:-3),insetStart+direction*insetLength,py+(side==0?3:-3),.4f,0xFF394550);
                for (int corner=0;corner<2;corner++) {
                    float px=x+corner*w, dx=corner==0?1:-1, dy=side==0?1:-1;
                    line(g,px,py,px+dx*9,py,.9f,0xFFBECBD4);
                    if(corner==0)joinedVertical(g,px,py,py+dy*9,.9f,0xFFBECBD4,joinTop,joinBottom);
                    else line(g,px,py,px,py+dy*9,.9f,0xFFBECBD4);
                    line(g,px+dx*3,py+dy*3,px+dx*6,py+dy*3,.4f,0xFF657583);
                }
            }
            for (int side=0;side<2;side++) {
                float px=x+side*w;
                float mark=dossier?(side==0?.29f:.66f):actions?(side==0?.53f:.21f):canvas?(side==0?.24f:.62f):(side==0?.36f:.73f);
                joinedVertical(g,px,y+12,y+12+Math.max(0,h-24),.45f,0xFF394550,side==0?joinTop:Float.POSITIVE_INFINITY,joinBottom);
                joinedVertical(g,px,y+h*mark,y+h*mark+(side==0?8:5),.9f,0xFF8797A4,side==0?joinTop:Float.POSITIVE_INFINITY,joinBottom);
            }
        }));
    }
    private static void joinedVertical(GuiGraphics g,float x,float from,float to,float width,int color,float gapTop,float gapBottom) {
        float top=Math.min(from,to),bottom=Math.max(from,to);
        if(bottom<=gapTop || top>=gapBottom) {line(g,x,top,x,bottom,width,color);return;}
        if(top<gapTop)line(g,x,top,x,Math.min(bottom,gapTop),width,color);
        if(bottom>gapBottom)line(g,x,Math.max(top,gapBottom),x,bottom,width,color);
    }
    private static void rail(GuiGraphics g,float x,float y,float width,boolean scan,double phase) {
        line(g,x,y,x+width,y,.5f,0xFF52616F);
        if (!scan || PathUiSkin.reducedMotion()) return;
        float head=(float)(phase%1)*(width+24),from=Math.max(0,head-24),to=Math.min(width,head);
        if(to>from) line(g,x+from,y,x+to,y,.9f,0xFFBDCEDA);
    }
    public static void button(UIElement element) {
        double[] hoverStart={-1};
        element.getStyle().overlayTexture(PathUiSkin.texture(PathUiSkin.Surface.BUTTON_FRAME,element,(g,mx,my,x,y,w,h,pt) -> {
            boolean hover=element.isActive() && element.isSelfOrChildHover();
            if(hover && hoverStart[0]<0) hoverStart[0]=time();
            if(!hover) hoverStart[0]=-1;
            float strength=hover?(float)Math.min(1,(time()-hoverStart[0])/.12):0;
            int color=element.isActive()?(hover?0xFFDCE8F0:0xFF8093A3):0xFF45525D;
            line(g,x+1,y+5,x+1,y+1,.6f,color);line(g,x+1,y+1,x+5,y+1,.6f,color);
            line(g,x+w-5,y+h-1,x+w-1,y+h-1,.6f,color);
            line(g,x+w-1,y+h-1,x+w-1,y+h-5,.6f,color);
            line(g,x+7,y+h-1,x+w-7,y+h-1,.4f,0xFF526474);
            if(hover && !PathUiSkin.reducedMotion()) {
                float progress=(float)Math.min(1,(time()-hoverStart[0])/.45);
                float head=progress*Math.max(0,w-14),tail=Math.max(0,head-12);
                line(g,x+7+tail,y+h-1,x+7+head,y+h-1,.5f+strength*.35f,color);
            }
        }));
    }
    public static void orbit(UIElement element,Button rotation) {
        new PathGalaxy(element,rotation);
    }
    public static void galaxySpace(UIElement root) {
        PathGalaxy.addSpace(root);
    }
    public static void node(UIElement element, IntSupplier level, int required, boolean major, BooleanSupplier selected) {
        element.getStyle().overlayTexture((g,mx,my,x,y,w,h,pt) -> {
            float r=major?9:3.5f,cx=x+w/2,cy=y+h/2;
            int color=level.getAsInt()>=required?ICON_BRIGHT:ICON_LOCKED;
            arc(g,cx,cy,r,0,360,major?1:.65f,color);
            if(major) arc(g,cx,cy,r+3,30,280,.45f,color);
            if(level.getAsInt()>=required) rect(g,cx-1.3f,cy-1.3f,2.6f,2.6f,color);
            if(selected.getAsBoolean() || element.isSelfOrChildHover()) arc(g,cx,cy,r+5,(float)(time()*30),280,1,selected.getAsBoolean()?ICON_SELECTED:ICON_BRIGHT);
        });
    }
    public static void branch(UIElement element,BooleanSupplier available,BooleanSupplier owned) {
        branch(element,available,owned,() -> false);
    }
    public static void branch(UIElement element,BooleanSupplier available,BooleanSupplier owned,BooleanSupplier selected) {
        element.getStyle().overlayTexture((g,mx,my,x,y,w,h,pt) -> {
            float cx=x+w/2,cy=y+h/2;
            int color=selected.getAsBoolean()?ICON_SELECTED:owned.getAsBoolean()?ICON_BRIGHT:available.getAsBoolean()?ICON_NORMAL:ICON_LOCKED;
            boolean highlight=element.isSelfOrChildHover() || selected.getAsBoolean();
            float phase=highlight && !PathUiSkin.reducedMotion()?(float)(time()*22%360):0;
            arc(g,cx,cy,4.7f,0,360,.65f,color);
            for(int quadrant=0;quadrant<4;quadrant++)arc(g,cx,cy,7,phase+quadrant*90+8,64,highlight?1:.7f,color);
            arc(g,cx,cy,9,phase+22,58,.4f,highlight?0xFFDAEDF7:0xFF425766);
            arc(g,cx,cy,9,phase+202,58,.4f,highlight?0xFFDAEDF7:0xFF425766);
            if(owned.getAsBoolean())rect(g,cx-1.5f,cy-1.5f,3,3,color);
        });
    }
    public static void branchElbow(GuiGraphics g,float x1,float y1,float x2,float y2,float progress,int color) {
        float vertical=Math.abs(y2-y1),horizontal=Math.abs(x2-x1),distance=(vertical+horizontal)*progress;
        if(vertical>0)line(g,x1,y1,x1,y1+Math.signum(y2-y1)*Math.min(vertical,distance),.65f,color);
        if(distance>vertical && horizontal>0)line(g,x1,y2,x1+Math.signum(x2-x1)*Math.min(horizontal,distance-vertical),y2,.65f,color);
    }
    public static void arc(GuiGraphics g,float x,float y,float r,float start,float sweep,float width,int color) {
        var points=new ArrayList<Vector2f>();
        int segments=Math.max(2,(int)(Math.abs(sweep)*r/100));
        for(int i=0;i<=segments;i++) { double a=Math.toRadians(start+sweep*i/segments); points.add(new Vector2f(x+(float)Math.cos(a)*r,y+(float)Math.sin(a)*r)); }
        DrawerHelper.drawLines(g,points,color,color,width);
    }
    public static void radial(GuiGraphics g,float x,float y,float inner,float outer,float angle,float width,int color) {
        double a=Math.toRadians(angle);float dx=(float)Math.cos(a),dy=(float)Math.sin(a);
        line(g,x+dx*inner,y+dy*inner,x+dx*outer,y+dy*outer,width,color);
    }
    public static void line(GuiGraphics g,float x,float y,float ex,float ey,float width,int color) {
        line(g,x,y,ex,ey,width,color,color);
    }
    private static void line(GuiGraphics g,float x,float y,float ex,float ey,float width,int startColor,int endColor) {
        var buffer=g.bufferSource().getBuffer(RenderType.guiOverlay());
        RenderSystem.disableDepthTest();
        lineVertices(buffer,g.pose().last().pose(),x,y,ex,ey,width,startColor,endColor);
    }
    static void lineVertices(VertexConsumer buffer,Matrix4f pose,
                             float x,float y,float ex,float ey,float width,int startColor,int endColor) {
        float dx=ex-x,dy=ey-y,lengthSquared=dx*dx+dy*dy;
        if(lengthSquared<1.0e-12f)return;
        float factor=(float)(1.0/Math.sqrt(lengthSquared))*width,px=-dy*factor,py=dx*factor;
        buffer.addVertex(pose,x+px,y+py,0).setColor(startColor);
        buffer.addVertex(pose,ex+px,ey+py,0).setColor(endColor);
        buffer.addVertex(pose,ex-px,ey-py,0).setColor(endColor);
        buffer.addVertex(pose,x-px,y-py,0).setColor(startColor);
    }
    public static void rect(GuiGraphics g,float x,float y,float w,float h,int color) { DrawerHelper.drawSolidRect(g,x,y,w,h,color); }
    public static void abilityRuleIcon(UIElement button,PathAbilityRule.Trigger<?> trigger) {
        pixelIcon(button,trigger.icon(),0);
    }
    public static void abilityRuleIcon(UIElement button,PathAbilityDesign.Kind kind) {
        pixelIcon(button,kind.definition().icon(),0);
    }
    private static void abilityRuleIcon(UIElement button,String id) {
        pixelIcon(button,ResourceLocation.fromNamespaceAndPath("srps","textures/ui/ability_rules/"+id+".png"),0);
    }
    public static void pixelIcon(UIElement button,ResourceLocation atlas,int column) {
        var icon=new UIElement().addClass("ability-rule-icon");icon.setAllowHitTest(false);
        icon.layout(l -> l.positionType(dev.vfyjxf.taffy.style.TaffyPosition.ABSOLUTE).left(0).top(0).widthPercent(100).heightPercent(100));
        var texture=SpriteTexture.of(atlas).setSprite(column*16,0,16,16);
        var selection=new ColorBorderTexture(1,ICON_SELECTED);
        icon.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            var control=button.hasClass("graph-choice-icon") && button.getParent()!=null?button.getParent():button;
            boolean selected=control.hasClass("selected-rule");
            int tint=!control.isActive()?ICON_LOCKED:selected || control.isSelfOrChildHover()?0xFFFFFFFF:ICON_BRIGHT;
            texture.setColor(tint).draw(g,mx,my,x+(w-16)/2,y+(h-16)/2,16,16,pt);
            if(selected && !control.hasClass("imaginary-energy-exclusive"))selection.draw(g,mx,my,x,y,w,h,pt);
        });
        button.addChild(icon);
    }
    public static void expandIcon(UIElement element,BooleanSupplier selected) {
        element.getStyle().overlayTexture((g,mx,my,x,y,w,h,pt) -> {
            String state=!element.isActive()?"disabled":selected.getAsBoolean()?"selected":element.isSelfOrChildHover()?"hover":"normal";
            int color=PathUiSkin.color("expand_"+state,!element.isActive()?ICON_LOCKED:selected.getAsBoolean()?ICON_SELECTED:element.isSelfOrChildHover()?ICON_BRIGHT:ICON_NORMAL);
            float cx=x+w/2,cy=y+h/2,r=Math.min(w,h)*.23f,dy=selected.getAsBoolean()?-r*.5f:r*.5f;
            line(g,cx-r,cy-dy,cx,cy+dy,1,color);line(g,cx,cy+dy,cx+r,cy-dy,1,color);
        });
    }
    public static void curve(GuiGraphics g,float x1,float y1,float x2,float y2,int color) {
        new Curve().draw(g,x1,y1,x2,y2,color);
    }
    public static final class Curve {
        private float startX,startY,endX,endY;
        private final float[] vertices=new float[28*8];
        private int size;
        private boolean initialized;
        public void includeBounds(org.joml.Vector4f bounds,float x1,float y1,float x2,float y2) {
            rebuild(x1,y1,x2,y2);
            for(int i=0;i<size;i+=2) {
                bounds.x=Math.min(bounds.x,vertices[i]);bounds.z=Math.max(bounds.z,vertices[i]);
                bounds.y=Math.min(bounds.y,vertices[i+1]);bounds.w=Math.max(bounds.w,vertices[i+1]);
            }
        }
        public void draw(GuiGraphics g,float x1,float y1,float x2,float y2,int color) {
            if(!initialized || x1!=startX || y1!=startY || x2!=endX || y2!=endY)rebuild(x1,y1,x2,y2);
            var buffer=g.bufferSource().getBuffer(RenderType.gui());
            var pose=g.pose().last().pose();
            for(int i=0;i<size;i+=2)buffer.addVertex(pose,vertices[i],vertices[i+1],0).setColor(color);
        }
        private void rebuild(float x1,float y1,float x2,float y2) {
            startX=x1;startY=y1;endX=x2;endY=y2;initialized=true;size=0;
            float bend=Math.max(45,Math.abs(x2-x1)*.45f),lastX=x1,lastY=y1;
            for(int i=1;i<=28;i++) {
                float t=i/28f,u=1-t;
                float x=u*u*u*x1+3*u*u*t*(x1+bend)+3*u*t*t*(x2-bend)+t*t*t*x2;
                float y=u*u*u*y1+3*u*u*t*y1+3*u*t*t*y2+t*t*t*y2;
                float dx=x-lastX,dy=y-lastY,length=(float)Math.hypot(dx,dy);
                if(length>0.0001f) {
                    float px=-dy/length,py=dx/length;
                    vertices[size++]=lastX+px;vertices[size++]=lastY+py;
                    vertices[size++]=x+px;vertices[size++]=y+py;
                    vertices[size++]=x-px;vertices[size++]=y-py;
                    vertices[size++]=lastX-px;vertices[size++]=lastY-py;
                }
                lastX=x;lastY=y;
            }
        }
    }
}
