package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.lowdragmc.lowdraglib2.gui.texture.*;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.math.Axis;
import net.luoshu.srps.neoforge.system.path.general.PathDefinition.Palette;
import java.util.*;
import java.util.function.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.*;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Dialog;
import net.luoshu.srps.neoforge.ui.common.PathUiLayers;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import net.minecraft.client.renderer.RenderType;

@OnlyIn(Dist.CLIENT)
public final class PathVisuals {
    private static final int ICON_LOCKED=0xFF536B7D,ICON_NORMAL=0xFF9DB4C5,ICON_BRIGHT=0xFFE4EFF5,ICON_SELECTED=0xFFD5B77B;
    private PathVisuals() {}
    public static double time() { return PathUiSkin.reducedMotion() ? 0 : System.nanoTime() / 1e9; }
    public static void firstWireGuide(UIElement guide,Supplier<UIElement> target) {
        guide.style(s -> s.zIndex(PathUiLayers.PARAMETERS+1));
        guide.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            var control=target.get();
            if(w<26 || control==null || control.getSizeWidth()<=0 || guide.getModularUI().getDragHandler().isDragging())return;
            for(var focused=guide.getModularUI().getFocusedElement();focused!=null;focused=focused.getParent())
                if(focused instanceof Dialog && focused.isDisplayed())return;
            var world=control.localToWorld(new Vector2f(control.getPositionX()+control.getSizeWidth()/2,control.getPositionY()));
            var point=guide.worldToLocalLayoutOffset(world);
            if(point.x<4 || point.x>w-4 || point.y<0 || point.y>h)return;
            boolean below=point.y<38;
            if(below)point=guide.worldToLocalLayoutOffset(control.localToWorld(
                new Vector2f(control.getPositionX()+control.getSizeWidth()/2,control.getPositionY()+control.getSizeHeight())));
            float direction=below?-1:1;
            float lift=PathUiSkin.reducedMotion()?4:4+(float)(1-Math.cos(time()*5))*3;
            float tipX=x+Math.clamp(point.x,13,w-13),tipY=y+point.y-direction*lift;
            int color=PathUiSkin.color("key_hint",ICON_SELECTED);
            guideArrow(g,tipX,tipY,direction,1.5f,0xFF17212B);
            guideArrow(g,tipX,tipY,direction,0,color);
            rect(g,tipX-2,tipY-direction*19-3,2,6,ICON_BRIGHT);
        });
    }
    private static void guideArrow(GuiGraphics g,float x,float tip,float direction,float outline,int color) {
        for(int step=0;step<5;step++) {
            float halfWidth=2+step*2+outline;
            float center=tip-direction*(step*3+1.5f);
            rect(g,x-halfWidth,center-1.5f-outline,halfWidth*2,3+2*outline,color);
        }
        rect(g,x-4-outline,tip-direction*20-6-outline,8+2*outline,12+2*outline,color);
    }
    public static void actionIcon(Button button, int[][] strokes) {
        var glyph = button.select(".editor-action-glyph").findFirst().orElseGet(() -> {
            var element = new UIElement().addClass("editor-action-glyph");
            element.setAllowHitTest(false);
            button.addChild(element);
            return element;
        });
        glyph.getStyle().backgroundTexture((g, mx, my, x, y, w, h, pt) -> {
            float scale = Math.min(20, Math.min(w, h)) / 14f;
            float left = x + w / 2 - 6 * scale, top = y + h / 2 - 6 * scale;
            int color = actionStateColor(button, PathUiSkin.color("toolbar_icon", button.text.getTextStyle().textColor()));
            for (var points : strokes) {
                for (int i = 2; i < points.length; i += 2) {
                    line(g, left + points[i - 2] * scale, top + points[i - 1] * scale,
                        left + points[i] * scale, top + points[i + 1] * scale, .75f * scale, color);
                }
            }
        });
    }
    public static void actionIcon(UIElement button,String action,DoubleSupplier progress) {
        var icon=new UIElement().addClass("path-action-glyph");icon.setAllowHitTest(false);button.addChild(icon);
        if(action.equals("warning"))icon.addClass("path-warning-glyph");
        icon.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            float cx=x+w/2,cy=y+h/2,r=Math.min(w,h)*.34f;
            if(action.equals("upgrade")) {
                int color=button.isActive()?PathUiSkin.color("primary_text",0xFF141D26):PathUiSkin.color("action_icon_disabled",ICON_LOCKED);
                line(g,cx,cy+r,cx,cy-r,.9f,color);
                line(g,cx-r*.65f,cy-r*.25f,cx,cy-r,.9f,color);
                line(g,cx+r*.65f,cy-r*.25f,cx,cy-r,.9f,color);
                line(g,cx-r*.65f,cy+r,cx+r*.65f,cy+r,.9f,color);
                return;
            }
            int color=button.isActive()?(button.isSelfOrChildHover()?ICON_BRIGHT:ICON_NORMAL):ICON_LOCKED;
            if(action.equals("abandon"))color=button.isActive()?(button.isSelfOrChildHover()?0xFFE6B4B4:0xFFC08B91):0xFF78545A;
            color=actionStateColor(button,PathUiSkin.patternColor("action_icon",color));
            if(action.equals("speaker")) {
                rect(g,cx-r,cy-r*.3f,r*.5f,r*.6f,color);
                line(g,cx-r*.5f,cy-r*.3f,cx,cy-r*.8f,1,color);
                line(g,cx,cy-r*.8f,cx,cy+r*.8f,1,color);
                line(g,cx,cy+r*.8f,cx-r*.5f,cy+r*.3f,1,color);
                arc(g,cx,cy,r*.8f,-55,110,1,color);
            } else if(action.equals("beam_mode")) {
                if(progress.getAsDouble()>0) {
                    arc(g,cx-r,cy-r*.65f,r*1.55f,0,90,1.2f,color);
                    rect(g,cx+r*.55f-1,cy-r*.65f-1,2,2,color);
                } else {
                    line(g,cx-r,cy+r*.85f,cx+r*.6f,cy-r*.65f,1.2f,color);
                    rect(g,cx+r*.6f-1,cy-r*.65f-1,2,2,color);
                }
            } else if(action.equals("trajectory")) {
                line(g,cx-r,cy+r*.7f,cx-r*.35f,cy-r*.6f,1,color);
                line(g,cx-r*.35f,cy-r*.6f,cx+r*.3f,cy+r*.15f,1,color);
                line(g,cx+r*.3f,cy+r*.15f,cx+r,cy-r,.95f,color);
                rect(g,cx+r-1,cy-r-1,2,2,color);
            } else if(action.equals("launch_frame")) {
                if (progress.getAsDouble() > 0) {
                    arc(g,cx,cy,r,0,360,.8f,color);
                    line(g,cx+r*.42f,cy-r*.65f,cx+r*.15f,cy+r*.2f,1,color);
                    line(g,cx+r*.15f,cy+r*.2f,cx-r*.42f,cy+r*.65f,1,color);
                    line(g,cx-r*.42f,cy+r*.65f,cx-r*.15f,cy-r*.2f,1,color);
                    line(g,cx-r*.15f,cy-r*.2f,cx+r*.42f,cy-r*.65f,1,color);
                } else {
                    arc(g,cx,cy,r*.65f,0,360,.8f,color);
                    for (int angle = 0; angle < 360; angle += 90)
                        radial(g,cx,cy,r*.4f,r,angle,1,color);
                }
            } else if(action.equals("rotation")) {
                if(progress.getAsDouble()>0) {
                    arc(g,cx,cy,r,-55,290,.9f,color);
                    float tx=cx+(float)Math.cos(Math.toRadians(235))*r,ty=cy+(float)Math.sin(Math.toRadians(235))*r;
                    line(g,tx,ty,tx-.6f,ty+3,.9f,color);line(g,tx,ty,tx+3,ty+.4f,.9f,color);
                } else {
                    line(g,cx-r*.45f,cy-r*.75f,cx-r*.45f,cy+r*.75f,1.2f,color);
                    line(g,cx+r*.45f,cy-r*.75f,cx+r*.45f,cy+r*.75f,1.2f,color);
                }
            } else if(action.equals("energy_hud")) {
                line(g,cx-r,cy-r*.65f,cx+r,cy-r*.65f,.7f,color);
                line(g,cx-r,cy-r*.65f,cx-r,cy+r*.65f,.7f,color);
                line(g,cx-r,cy+r*.65f,cx+r*.3f,cy+r*.65f,.7f,color);
                line(g,cx+r,cy-r*.65f,cx+r,cy,.7f,color);
                line(g,cx-r*.55f,cy,cx+r*.25f,cy,.8f,color);
                rect(g,cx+r*.6f,cy+r*.3f,r*.65f,r*.65f,color);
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
    private static int actionStateColor(UIElement button, int original) {
        if (!button.isActive()) return PathUiSkin.color("action_icon_disabled", original);
        return button.isSelfOrChildHover() ? PathUiSkin.color("action_icon_hover", original) : original;
    }
    public static int logoPixel(int pixel,boolean lightForeground) {
        int brightness=((pixel&255)+(pixel>>8&255)+(pixel>>16&255))/3;
        int alpha=lightForeground?(pixel>>>24)*Math.max(0,brightness-64)/191:pixel>>>24;
        return alpha<<24|0xFFFFFF;
    }
    public static void preloadLogos() {
        PathType.enabledValues().forEach(PathVisuals::logoTexture);
    }
    private static ResourceLocation logoTexture(PathType path) {
        var source = path.definition().icon();
        var id = source.withPrefix("dynamic/srps_path_mask/");
        var textures = Minecraft.getInstance().getTextureManager();
        if (textures.getTexture(id, null) == null) {
            textures.register(id, new SimpleTexture(source) {
                @Override protected TextureImage getTextureImage(ResourceManager resources) {
                    try (var stream = resources.open(location)) {
                        var pixels = NativeImage.read(stream);
                        boolean mask = hasLightForeground(pixels);
                        pixels.applyToAllPixels(pixel -> logoPixel(pixel, mask));
                        return new TextureImage(null, pixels);
                    } catch (IOException e) {
                        return new TextureImage(new IOException(Texts.format("srps.path_visuals.text_1", location), e));
                    }
                }
            });
        }
        return id;
    }
    private static boolean hasLightForeground(NativeImage pixels) {
        for (int y=0;y<pixels.getHeight();y++) for (int x=0;x<pixels.getWidth();x++) {
            int pixel=pixels.getPixelRGBA(x,y);
            if ((pixel>>>24)>128 && (pixel&255)>192 && (pixel>>8&255)>192 && (pixel>>16&255)>192) return true;
        }
        return false;
    }
    public static IGuiTexture logo(PathType path,String pattern) {
        var texture=SpriteTexture.of(logoTexture(path));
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
    public static void exclusiveWatermark(UIElement element, PathType path) {
        var mark=element.getChildren().stream().filter(child -> child.hasClass("path-exclusive-watermark")).findFirst().orElse(null);
        if(path==null) {if(mark!=null)mark.removeSelf();return;}
        if(mark==null) {
            mark=new UIElement().addClass("path-exclusive-watermark");mark.setAllowHitTest(false);
            element.addChildAt(mark,0);
        }
        boolean tooltip=element.hasClass("ability-tooltip");
        var texture=logo(path,tooltip?"tooltip_watermark":"watermark").setColor(tooltip?0x48FFFFFF:0x24FFFFFF);
        mark.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            float size=Math.max(0,Math.min(w,h)-8);
            texture.draw(g,mx,my,x+(w-size)/2,y+(h-size)/2,size,size,pt);
        });
    }
    private static final Palette IMAGINARY_ENERGY=new Palette(0x82639E,0x503760,0x211829);

    public static void exclusiveState(UIElement element,PathType path,boolean imaginaryEnergy) {
        var control=element.hasClass("graph-choice-icon") && element.getParent()!=null?element.getParent():element;
        var palette=path==null?null:path.definition().palette().orElse(null);
        exclusiveState(element,palette,imaginaryEnergy,control::isActive,() -> control.hasClass("selected-rule"));
    }
    public static void exclusiveState(UIElement element,PathType path) {
        exclusiveState(element,path,false);
    }
    public static void exclusiveState(UIElement element,PathType path,BooleanSupplier available,BooleanSupplier selected) {
        exclusiveState(element,path==null?null:path.definition().palette().orElse(null),false,available,selected);
    }
    private static void exclusiveState(UIElement element,Palette palette,boolean imaginaryEnergy,BooleanSupplier available,BooleanSupplier selected) {
        if(palette!=null || imaginaryEnergy) {
            for(var parent=element.getParent();parent!=null;parent=parent.getParent())if(parent.getChildren().stream().anyMatch(child -> child.hasClass("path-exclusive-wash"))) {
                removeThemeLayers(element);return;
            }
            for(var child:List.copyOf(element.getChildren()))if(!child.hasClass("path-exclusive-wash") && !child.hasClass("path-exclusive-glow"))removeThemeLayers(child);
        }
        var glow=element.getChildren().stream().filter(child -> child.hasClass("path-exclusive-glow")).findFirst().orElse(null);
        var wash=element.getChildren().stream().filter(child -> child.hasClass("path-exclusive-wash")).findFirst().orElse(null);
        if(palette==null && !imaginaryEnergy) {if(glow!=null)glow.removeSelf();if(wash!=null)wash.removeSelf();return;}
        if(wash==null) {
            wash=new UIElement().addClass("path-exclusive-wash");wash.setAllowHitTest(false);element.addChildAt(wash,0);
        }
        if(glow==null) {
            glow=new UIElement().addClass("path-exclusive-glow");glow.setAllowHitTest(false);
            glow.style(s -> s.zIndex(35));element.addChild(glow);
        }
        BooleanSupplier highlight=() -> selected.getAsBoolean() || element.hasClass("graph-selected") || element.isSelfOrChildHover();
        wash.getStyle().backgroundTexture(exclusiveLight(palette,imaginaryEnergy,false,available,highlight));
        glow.getStyle().overlayTexture(exclusiveLight(palette,imaginaryEnergy,true,available,highlight));
    }
    public static IGuiTexture themeBorder(PathType path,BooleanSupplier available,BooleanSupplier highlighted) {
        return exclusiveLight(PathThemes.forPath(path),false,true,available,highlighted);
    }
    private static IGuiTexture exclusiveLight(Palette pathPalette,boolean imaginaryEnergy,boolean border,BooleanSupplier available,BooleanSupplier highlighted) {
        return (g,mx,my,x,y,w,h,pt) -> {
            if(w<=2 || h<=2 || border && (w<6 || h<6))return;
            boolean active=available.getAsBoolean(),bright=active && highlighted.getAsBoolean();
            int alpha=active?(border || bright?255:230):75;
            var pose=g.pose();
            pose.pushPose();
            pose.translate(x+w/2,y+h/2,0);
            boolean split=imaginaryEnergy && pathPalette!=null;
            float rimDepth=(Math.min(w,h)-2)*.25f;
            float splitDepth=(h-2)*.62f;
            for(int side=0;side<(imaginaryEnergy?4:1);side++) {
                boolean energyEdge=imaginaryEnergy && (side!=0 || pathPalette==null);
                var palette=energyEdge?IMAGINARY_ENERGY:pathPalette;
                float stroke=(bright?1.6f:1.1f)*(energyEdge?.5f:1f);
                float depth=energyEdge?rimDepth:h*.54f-1;
                if(split && side%2==0)depth=splitDepth;
                int opacity=split && !border?Math.round(alpha*.72f):alpha;
                float span=(side%2==0?w:h)-2,edge=(side%2==0?h:w)/2-1;
                int cycles=energyEdge?Math.max(2,Math.round(span/52f)):1;
                int fadeDirection=split && side%2==1?2-side:0;
                float inset=energyEdge?rimDepth:0;
                float startInset=fadeDirection>0?splitDepth:inset,endInset=fadeDirection<0?splitDepth:inset;
                for(int light=0;light<3;light++) {
                    if(border)lightBorder(g,span-2*stroke,edge-stroke,depth,stroke,palette,opacity,light,energyEdge,cycles,fadeDirection);
                    else lightField(g,-span/2,edge-depth,span,depth,startInset,endInset,palette.color(light),opacity,light,palette.lightOrder(),cycles,fadeDirection);
                }
                if(imaginaryEnergy)pose.mulPose(Axis.ZP.rotationDegrees(90));
            }
            pose.popPose();
        };
    }
    private static void lightBorder(GuiGraphics g,float span,float edge,float depth,float stroke,Palette palette,int alpha,int light,boolean energyEdge,int cycles,int fadeDirection) {
        int rgb=palette.color(light);
        var order=palette.lightOrder();
        int segments=16*cycles;
        for(int part=0;part<segments;part++) {
            float a=(float)part/segments,b=(float)(part+1)/segments;
            int ca=edgeAlpha(alpha,part,cycles,light,order,fadeDirection)<<24|rgb,cb=edgeAlpha(alpha,part+1,cycles,light,order,fadeDirection)<<24|rgb;
            line(g,span*(a-.5f),edge,span*(b-.5f),edge,stroke,ca,cb);
        }
        if(energyEdge)return;
        for(int side=0;side<2;side++)for(int part=0;part<6;part++) {
            float a=part/6f,b=(part+1)/6f,sx=span*(side-.5f);
            int ca=lightAlpha(alpha,side,a,light,order)<<24|rgb,cb=lightAlpha(alpha,side,b,light,order)<<24|rgb;
            line(g,sx,edge-depth*a,sx,edge-depth*b,stroke,ca,cb);
        }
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
    private static int edgeAlpha(int alpha,int sample,int cycles,int light,List<Integer> order,int fadeDirection) {
        if(fadeDirection!=0) {
            float height=sample/(16f*cycles);
            if(fadeDirection<0)height=1-height;
            alpha=Math.round(alpha*lightFade((height-.30f)/.32f));
        }
        float across=cycles==1?sample/16f:((sample+8)%16)/16f;
        return lightAlpha(alpha,across,0,light,order);
    }
    private static void lightField(GuiGraphics g,float x,float y,float w,float h,float startInset,float endInset,int rgb,int alpha,int light,List<Integer> order,int cycles,int fadeDirection) {
        if(w<=0 || h<=0)return;
        var buffer=g.bufferSource().getBuffer(RenderType.guiOverlay());var pose=g.pose().last().pose();
        RenderSystem.disableDepthTest();
        int segments=16*cycles;
        for(int column=0;column<segments;column++) {
            float left=(float)column/segments,right=(float)(column+1)/segments;
            int leftAlpha=edgeAlpha(alpha,column,cycles,light,order,fadeDirection),rightAlpha=edgeAlpha(alpha,column+1,cycles,light,order,fadeDirection);
            if(leftAlpha==0 && rightAlpha==0)continue;
            for(int row=0;row<6;row++) {
                float top=row/6f,bottom=(row+1)/6f,topFade=lightFade(1-top),bottomFade=lightFade(1-bottom);
                float topX=x+startInset*(1-top),bottomX=x+startInset*(1-bottom);
                float topWidth=w-(startInset+endInset)*(1-top),bottomWidth=w-(startInset+endInset)*(1-bottom);
                buffer.addVertex(pose,topX+topWidth*left,y+h*top,0).setColor(Math.round(leftAlpha*topFade)<<24|rgb);
                buffer.addVertex(pose,bottomX+bottomWidth*left,y+h*bottom,0).setColor(Math.round(leftAlpha*bottomFade)<<24|rgb);
                buffer.addVertex(pose,bottomX+bottomWidth*right,y+h*bottom,0).setColor(Math.round(rightAlpha*bottomFade)<<24|rgb);
                buffer.addVertex(pose,topX+topWidth*right,y+h*top,0).setColor(Math.round(rightAlpha*topFade)<<24|rgb);
            }
        }
    }
    public static void frame(UIElement element, boolean scan) {
        frame(element, scan, false);
    }
    static void frame(UIElement element, boolean scan, boolean compact) {
        PathUiSkin.applyFrame(scan?PathUiSkin.Surface.PAGE_FRAME:PathUiSkin.Surface.PANEL_FRAME,element,(g, mx, my, x, y, w, h, pt) -> {
            float density = compact ? Math.min(1, Math.min(w,h) / 44f) : 1;
            if (density <= 0) return;
            if (density < 1) {
                g.pose().pushPose();
                g.pose().translate(x,y,0);
                g.pose().scale(density,density,1);
                x = y = 0;
                w /= density;
                h /= density;
            }
            boolean dossier = element.hasClass("dossier"), actions = element.hasClass("path-actions");
            boolean canvas = element.hasClass("skill-tree");
            float joinTop=Float.POSITIVE_INFINITY,joinBottom=Float.POSITIVE_INFINITY;
            float topBreak = dossier ? .57f : actions ? .44f : canvas ? .39f : .68f;
            float bottomBreak = dossier ? .18f : actions ? .79f : canvas ? .83f : .24f;
            for (int side=0;side<2;side++) {
                float py=y+side*h;
                float gap=Math.min(side==0?8:6,w*.06f), split=w*(side==0?topBreak:bottomBreak);
                rail(g,x+10,py,Math.max(0,split-10),scan,scan ? time()/2.4+side*.5 : 0);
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
            if (density < 1) g.pose().popPose();
        });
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
        PathUiSkin.applyFrame(PathUiSkin.Surface.BUTTON_FRAME,element,(g,mx,my,x,y,w,h,pt) -> {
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
        });
    }
    public static void orbit(UIElement element,UIElement cards,Button rotation) {
        new PathGalaxy(element,cards,rotation);
    }
    public static void galaxySpace(UIElement root) {
        PathGalaxy.addSpace(root);
    }
    public static void node(UIElement element, IntSupplier level, int required, boolean major, BooleanSupplier selected) {
        element.getStyle().overlayTexture((g,mx,my,x,y,w,h,pt) -> {
            float r=major?9:3.5f,cx=x+w/2,cy=y+h/2;
            boolean owned = level.getAsInt() >= required;
            var theme = PathUiSkin.current();
            int color=owned?theme.color("level_owned",ICON_BRIGHT):theme.color("level_locked",ICON_LOCKED);
            arc(g,cx,cy,r,0,360,major?1:.65f,color);
            if(major) arc(g,cx,cy,r+3,30,280,.45f,color);
            if(owned) rect(g,cx-1.3f,cy-1.3f,2.6f,2.6f,color);
            boolean chosen = selected.getAsBoolean();
            if(chosen || element.isSelfOrChildHover()) {
                float start=(float)(time()*30);
                var outline=chosen?theme.colors().get("level_selected_outline"):null;
                levelArc(g,cx,cy,r+5,start,280,1,
                    chosen?theme.color("level_selected",ICON_SELECTED):theme.color("level_hover",ICON_BRIGHT),outline);
            }
        });
    }
    public static void branch(UIElement element,BooleanSupplier available,BooleanSupplier owned) {
        branch(element,available,owned,() -> false);
    }
    public static void branch(UIElement element,BooleanSupplier available,BooleanSupplier owned,BooleanSupplier selected) {
        element.getStyle().overlayTexture((g,mx,my,x,y,w,h,pt) -> {
            float cx=x+w/2,cy=y+h/2;
            var theme = PathUiSkin.current();
            boolean chosen = selected.getAsBoolean();
            int color=chosen?theme.color("level_selected",ICON_SELECTED):owned.getAsBoolean()?theme.color("level_owned",ICON_BRIGHT)
                :available.getAsBoolean()?theme.color("level_available",ICON_NORMAL):theme.color("level_locked",ICON_LOCKED);
            boolean highlight=element.isSelfOrChildHover() || chosen;
            float phase=highlight && !PathUiSkin.reducedMotion()?(float)(time()*22%360):0;
            var outline=chosen?theme.colors().get("level_selected_outline"):null;
            levelArc(g,cx,cy,4.7f,0,360,.65f,color,outline);
            for(int quadrant=0;quadrant<4;quadrant++)levelArc(g,cx,cy,7,phase+quadrant*90+8,64,highlight?1:.7f,color,outline);
            int rim = highlight ? theme.color("level_hover",0xFFDAEDF7) : theme.color("level_rim",0xFF425766);
            arc(g,cx,cy,9,phase+22,58,.4f,rim);
            arc(g,cx,cy,9,phase+202,58,.4f,rim);
            if(owned.getAsBoolean())rect(g,cx-1.5f,cy-1.5f,3,3,color);
        });
    }
    private static void levelArc(GuiGraphics g,float x,float y,float radius,float start,float sweep,float width,int color,Integer outline) {
        if(outline!=null)arc(g,x,y,radius,start,sweep,width+.8f,0xFF000000|outline);
        arc(g,x,y,radius,start,sweep,width,color);
    }
    public static void branchElbow(GuiGraphics g,float x1,float y1,float x2,float y2,float progress,int color) {
        float vertical=Math.abs(y2-y1),horizontal=Math.abs(x2-x1),distance=(vertical+horizontal)*progress;
        if(vertical>0)line(g,x1,y1,x1,y1+Math.signum(y2-y1)*Math.min(vertical,distance),.65f,color);
        if(distance>vertical && horizontal>0)line(g,x1,y2,x1+Math.signum(x2-x1)*Math.min(horizontal,distance-vertical),y2,.65f,color);
    }
    public static void arc(GuiGraphics g,float x,float y,float r,float start,float sweep,float width,int color) {
        var buffer=g.bufferSource().getBuffer(RenderType.guiOverlay());
        var pose=g.pose().last().pose();
        RenderSystem.disableDepthTest();
        int segments=Math.max(2,(int)(Math.abs(sweep)*r/100));
        double angle=Math.toRadians(start);
        float lastX=x+(float)Math.cos(angle)*r,lastY=y+(float)Math.sin(angle)*r;
        for(int i=1;i<=segments;i++) {
            angle=Math.toRadians(start+sweep*i/segments);
            float nextX=x+(float)Math.cos(angle)*r,nextY=y+(float)Math.sin(angle)*r;
            lineVertices(buffer,pose,lastX,lastY,nextX,nextY,width,color,color);
            lastX=nextX;lastY=nextY;
        }
    }
    public static void annularSector(GuiGraphics graphics, float inner, float outer, float start, float sweep, int color) {
        var buffer = graphics.bufferSource().getBuffer(RenderType.guiOverlay());
        var pose = graphics.pose().last().pose();
        int segments = Math.max(2, (int)Math.ceil(Math.abs(sweep) / 5));
        double angle = Math.toRadians(start);
        float x = (float)Math.cos(angle), y = (float)Math.sin(angle);
        for (int i = 1; i <= segments; i++) {
            angle = Math.toRadians(start + sweep * i / segments);
            float nextX = (float)Math.cos(angle), nextY = (float)Math.sin(angle);
            buffer.addVertex(pose, x * inner, y * inner, 0).setColor(color);
            buffer.addVertex(pose, nextX * inner, nextY * inner, 0).setColor(color);
            buffer.addVertex(pose, nextX * outer, nextY * outer, 0).setColor(color);
            buffer.addVertex(pose, x * outer, y * outer, 0).setColor(color);
            x = nextX;
            y = nextY;
        }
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
    static int iconTint(java.util.Map<String,Integer> colors, String state, boolean themed) {
        int fallback = switch (state) {
            case "icon_tint" -> themed ? 0xFFFFFFFF : ICON_BRIGHT;
            case "icon_disabled_tint" -> themed ? 0xFF888888 : ICON_LOCKED;
            default -> 0xFFFFFFFF;
        };
        return 0xFF000000 | colors.getOrDefault(state, fallback);
    }

    public static void pixelIcon(UIElement button,ResourceLocation atlas,int column) {
        var icon=new UIElement().addClass("ability-rule-icon");icon.setAllowHitTest(false);
        icon.layout(l -> l.positionType(dev.vfyjxf.taffy.style.TaffyPosition.ABSOLUTE).left(0).top(0).widthPercent(100).heightPercent(100));
        var source=new PathUiIconTextures.Icon(atlas,column);
        icon.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            var control=button.hasClass("graph-choice-icon") && button.getParent()!=null?button.getParent():button;
            boolean selected=control.hasClass("selected-rule");
            var theme=PathUiSkin.current();
            var art=PathUiIconTextures.of(theme);
            boolean themed=art.usesCustomArt(source);
            String state = !control.isActive() ? "icon_disabled_tint" : selected ? "icon_selected_tint"
                : control.isSelfOrChildHover() ? "icon_hover_tint" : "icon_tint";
            int tint = iconTint(theme.colors(), state, themed);
            var texture=art.sprite(source);
            texture.setColor(tint).draw(g,mx,my,x+(w-16)/2,y+(h-16)/2,16,16,pt);
            if(selected && !(art.styledSelectionFrame && (control.hasClass("graph-choice") || control.hasClass("ability-rule-choice"))))
                art.selectionFrame.draw(g,mx,my,x,y,w,h,pt);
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
