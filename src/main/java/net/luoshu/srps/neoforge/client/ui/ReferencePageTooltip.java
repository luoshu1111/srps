package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import dev.vfyjxf.taffy.style.TaffyPosition;
import dev.vfyjxf.taffy.style.FlexDirection;
import java.util.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.item.PathReferencePage;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class ReferencePageTooltip {
    private record View(PathReferencePage.Inscription content,PathReferencePreset preset,int damage,int maximum,long level,
                        Set<String> owned,boolean shift,boolean control,int width,int height,Object theme,Object language) {}
    private static View shown;
    private static ModularUI ui;
    private static UIElement panel;
    private ReferencePageTooltip() {}

    @SubscribeEvent public static void close(ScreenEvent.Closing event) {clear();}
    private static void clear() {
        if(ui!=null)ui.onRemoved();
        ui=null;panel=null;shown=null;
    }
    @SubscribeEvent public static void render(RenderTooltipEvent.Pre event) {
        var stack=event.getItemStack();
        var player=Minecraft.getInstance().player;
        if(player==null || !stack.is(PathReferencePage.ITEM))return;
        var content=stack.get(PathReferencePage.CONTENT);
        var preset=content==null?null:content.preset().resolve(player.registryAccess());
        boolean control=Screen.hasControlDown();
        var view=new View(content,preset,stack.getDamageValue(),stack.getMaxDamage(),preset==null?0:PathData.getLevel(player,preset.path),
            control?PathNodeUnlocks.owned(player):Set.of(),Screen.hasShiftDown(),control,event.getScreenWidth(),event.getScreenHeight(),
            PathUiSkin.current(),net.minecraft.locale.Language.getInstance());
        if(!view.equals(shown)) {
            clear();
            build(view);
            shown=view;
        }
        event.setCanceled(true);
        float scale=Math.min(1,(view.height-6)/Math.max(1,panel.getSizeHeight()));
        int width=(int)Math.ceil(panel.getSizeWidth()*scale),height=(int)Math.ceil(panel.getSizeHeight()*scale);
        var pos=event.getTooltipPositioner().positionTooltip(view.width,view.height,event.getX(),event.getY(),width,height);
        var graphics=event.getGraphics();
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(Math.clamp(pos.x(),2,Math.max(2,view.width-width-2)),
                Math.clamp(pos.y(),2,Math.max(2,view.height-height-2)),500);
            graphics.pose().scale(scale,scale,1);
            ui.getWidget().render(graphics,-10000,-10000,0);
        } finally {graphics.pose().popPose();}
    }
    private static UIElement label(Component text,String role) {
        var label=new Label().setText(text);
        label.addClass(role);
        label.textStyle(style -> style.adaptiveHeight(true));
        return label;
    }
    private static void line(Component text,String role) {panel.addChild(label(text,role));}
    private static void build(View view) {
        var missing=view.control && view.preset!=null?view.preset.missing(view.owned):List.<Component>of();
        int desired=214;
        if(view.shift && view.preset!=null)desired=Math.clamp(66+view.preset.snapshot.graph().nodes().size()*50,214,Math.max(310,view.width*3/4));
        if(view.control)desired=Math.max(desired,missing.size()>5?Math.max(280,view.width*3/4):280);
        int width=Math.min(desired,Math.max(32,view.width-8));
        var root=new UIElement().addClass("path-themed");
        panel=new UIElement().addClass("ability-tooltip").addClass("reference-tooltip");
        panel.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(width).gapAll(3));
        root.addChild(panel);
        var content=view.content;
        if(content!=null)line(Texts.component("item.srps.path_reference_page"),"ability-tooltip-hint");
        if(content==null)line(Texts.component("item.srps.path_reference_page"),"ability-tooltip-title");
        else line(Texts.component(content.preset().titleKey(Minecraft.getInstance().player.registryAccess())),"ability-tooltip-title");
        panel.addChild(new UIElement().addClass("ability-tooltip-divider"));
        if(content!=null)line(content.preset().description(Minecraft.getInstance().player.registryAccess()),"ability-tooltip-copy");
        if(view.preset==null)line(Texts.component(content==null?"srps.reference.blank":"srps.preset.incompatible"),"ability-tooltip-hint");
        else {
            var preset=view.preset;
            line(Texts.component("srps.reference.path",preset.path.displayName()),"ability-tooltip-copy");
            for(var rule:preset.routes.stream().map(route -> preset.snapshot.rules().get(route.root())).distinct().toList()) {
                var trigger=Texts.component(rule.trigger().displayName());
                for(var condition:rule.modifiers())trigger.append(" + ").append(Texts.component(condition.displayName()));
                line(Texts.component("srps.reference.carried_trigger",trigger),"ability-tooltip-provided");
            }
            line(Texts.component("srps.reference.cost",PathAbilityDesign.Node.number(preset.graphCost(view.level)),content.wear()),"ability-tooltip-budget");
            line(Texts.component("srps.reference.durability",view.maximum-view.damage,view.maximum),"ability-tooltip-copy");
            line(Texts.component("srps.reference.use"),"ability-tooltip-hint");
            if(view.shift)panel.addChild(new ReferenceGraphPreview(preset.snapshot).create(width-16,Math.max(54,view.height-110)));
            else line(Texts.component("srps.reference.layout_hint",PathKeyHints.shift()),"ability-tooltip-hint");
            if(view.control) {
                if(missing.isEmpty())line(Texts.component("srps.reference.complete"),"ability-tooltip-provided");
                else {
                    line(Texts.component("srps.reference.missing"),"ability-tooltip-required");
                    if(missing.size()>5 && width>=280) {
                        var row=new UIElement().layout(l -> l.flexDirection(FlexDirection.ROW).gapAll(5));
                        var left=new UIElement().layout(l -> l.width((width-21)/2f).gapAll(2));
                        var right=new UIElement().layout(l -> l.width((width-21)/2f).gapAll(2));
                        for(int i=0;i<missing.size();i++)
                            (i<(missing.size()+1)/2?left:right).addChild(label(missing.get(i),"ability-tooltip-provided"));
                        row.addChildren(left,right);
                        panel.addChild(row);
                    } else for(var entry:missing)line(entry,"ability-tooltip-provided");
                }
            } else line(Texts.component("srps.reference.missing_hint",PathKeyHints.control()),"ability-tooltip-hint");
        }
        PathVisuals.frame(panel,false);
        root.setAllowHitTest(false);
        ui=ModularUI.of(UI.of(root,PathUiSkin.stylesheets(),size -> size));
        ui.setDrawTooltips(false);
        ui.init(view.width,view.height);
    }
}
