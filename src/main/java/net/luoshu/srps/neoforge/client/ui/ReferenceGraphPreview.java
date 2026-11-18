package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.*;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.luoshu.srps.neoforge.system.path.general.ability.PathReferencePreset;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityCanvas;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector4f;

final class ReferenceGraphPreview {
    final ItemStack stack;
    final ClientTooltipPositioner positioner;
    final int originX,originY,screenWidth,screenHeight;
    private final PathAbilityCanvas canvas;
    private final ModularUI ui;
    private final Vector4f bounds;
    private final float overviewScale;
    private float anchorMouseX,anchorMouseY,anchorViewX,anchorViewY;

    ReferenceGraphPreview(Player player,PathReferencePreset preset,ItemStack stack,int mouseX,int mouseY,
                          int screenWidth,int screenHeight,ClientTooltipPositioner positioner) {
        this.stack=stack;
        this.positioner=positioner;
        this.originX=mouseX;this.originY=mouseY;
        this.screenWidth=screenWidth;this.screenHeight=screenHeight;
        int width=Math.min(184,Math.max(1,screenWidth-8)),height=Math.min(108,Math.max(1,screenHeight-8));
        int x=Math.clamp(mouseX-width/2,2,Math.max(2,screenWidth-width-2));
        int y=Math.clamp(mouseY-height/2,2,Math.max(2,screenHeight-height-2));
        canvas=PathAbilityCanvas.reference(player,preset);
        canvas.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(x).top(y).width(width).height(height).minHeight(0));
        var root=new UIElement().addClass("path-themed").addChild(canvas);
        root.setAllowHitTest(false);
        ui=ModularUI.of(UI.of(root,PathUiSkin.stylesheets(),size -> size));
        ui.setDrawTooltips(false);
        ui.init(screenWidth,screenHeight);

        var detector=ui.getElementById("detector-card");
        bounds=new Vector4f(detector.getLayoutX(),detector.getLayoutY(),
            detector.getLayoutX()+detector.getSizeWidth(),detector.getLayoutY()+detector.getSizeHeight());
        for(var card:canvas.contentRoot.getChildren())if(card.hasClass("graph-node")) {
            bounds.x=Math.min(bounds.x,card.getLayoutX());bounds.y=Math.min(bounds.y,card.getLayoutY());
            bounds.z=Math.max(bounds.z,card.getLayoutX()+card.getSizeWidth());
            bounds.w=Math.max(bounds.w,card.getLayoutY()+card.getSizeHeight());
        }
        var curve=new PathVisuals.Curve();
        for(var edge:preset.snapshot.graph().edges()) {
            var from=canvas.portPosition(edge.from(),true);
            var to=canvas.portPosition(edge.to(),false);
            if(from!=null && to!=null)curve.includeBounds(bounds,from.x,from.y,to.x,to.y);
        }
        float innerWidth=canvas.getContentWidth(),innerHeight=canvas.getContentHeight();
        overviewScale=Math.min(1,Math.min(Math.max(1,innerWidth-8)/(bounds.z-bounds.x),Math.max(1,innerHeight-8)/(bounds.w-bounds.y)));
        canvas.setScale(overviewScale);
        center();
    }

    private void center() {
        canvas.positionReferenceView((bounds.x+bounds.z-canvas.getContentWidth()/canvas.getScale())/2,
            (bounds.y+bounds.w-canvas.getContentHeight()/canvas.getScale())/2);
    }
    private static float bounded(float value,float min,float max,float span) {
        return max-min<=span?(min+max-span)/2:Math.clamp(value,min,max-span);
    }
    boolean contains(double x,double y) {
        return UIElement.isMouseOverRect(canvas.getContentX(),canvas.getContentY(),canvas.getContentWidth(),canvas.getContentHeight(),x,y);
    }
    void zoom(double mouseX,double mouseY,double steps) {
        mouseX=Math.floor(mouseX);mouseY=Math.floor(mouseY);
        pan(mouseX,mouseY);
        float old=canvas.getScale(),next=(float)Math.clamp(old*Math.pow(1.2,steps),overviewScale,1.5);
        if(next==old)return;
        canvas.setScale(next);
        if(next==overviewScale) {center();return;}
        float x=(float)mouseX-canvas.getContentX(),y=(float)mouseY-canvas.getContentY();
        float padding=4/next;
        canvas.positionReferenceView(bounded(canvas.getOffsetX()+x/old-x/next,bounds.x-padding,bounds.z+padding,canvas.getContentWidth()/next),
            bounded(canvas.getOffsetY()+y/old-y/next,bounds.y-padding,bounds.w+padding,canvas.getContentHeight()/next));
        anchorMouseX=x;anchorMouseY=y;
        anchorViewX=canvas.getOffsetX();anchorViewY=canvas.getOffsetY();
    }

    private static float panAxis(float mouse,float anchor,float offset,float viewport,float min,float max,float scale) {
        float delta=mouse-anchor;
        float span=viewport/scale;
        if(delta==0 || max-min<=span)return offset;
        float end=delta<0?min:max-span;
        float travel=delta<0?anchor:viewport-1-anchor;
        float fraction=Math.min(1,Math.abs(delta)/Math.max(1,travel));
        return offset+(end-offset)*fraction;
    }
    private void pan(double mouseX,double mouseY) {
        float scale=canvas.getScale();
        if(scale<=overviewScale || !contains(mouseX,mouseY))return;
        float padding=4/scale;
        canvas.positionReferenceView(
            panAxis((float)mouseX-canvas.getContentX(),anchorMouseX,anchorViewX,canvas.getContentWidth(),bounds.x-padding,bounds.z+padding,scale),
            panAxis((float)mouseY-canvas.getContentY(),anchorMouseY,anchorViewY,canvas.getContentHeight(),bounds.y-padding,bounds.w+padding,scale));
    }
    void render(GuiGraphics graphics,int mouseX,int mouseY,float partialTick) {
        pan(mouseX,mouseY);
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(0,0,500);
            ui.getWidget().render(graphics,-10000,-10000,partialTick);
        } finally {graphics.pose().popPose();}
    }
    void close() {ui.onRemoved();}
}
