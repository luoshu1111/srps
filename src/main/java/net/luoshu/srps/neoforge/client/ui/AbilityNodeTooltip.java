package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.utils.TextUtilities;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.*;
import java.util.function.Function;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.Parameter;
import net.luoshu.srps.neoforge.ui.common.PathUiLayers;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.neoforged.api.distmarker.*;
import org.joml.Vector2f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.stream.Stream;

@OnlyIn(Dist.CLIENT)
public final class AbilityNodeTooltip {
    private static final float HOVER_MARGIN=6;
    public record Content(String title,String summary,List<Parameter> provided,List<Parameter> required,List<Component> details,Component cost,String progress,int budgetColor,PathType path,PathNodeAffinities.Status affinity,PathType exclusivePath) {
        public Content(String title,String summary,List<Parameter> provided,List<Parameter> required,List<Component> details,String cost,String progress,int budgetColor) {
            this(title,summary,provided,required,details,Texts.component(cost),progress,budgetColor,null,PathNodeAffinities.Status.GOOD,null);
        }
        public Content(String title,String summary,List<Parameter> provided,List<Parameter> required,List<Component> details) {
            this(title,summary,provided,required,details,"","",0xFFD5E7EF);
        }
    }
    private final UIElement panel = new PathTooltipBackdrop();
    private final UIElement parameters=new UIElement(),provided=new UIElement(),required=new UIElement(),details=new UIElement(),affinities=new UIElement(),affinityIcon=new UIElement(),footer=new UIElement();
    private final Label title=new Label(),summary=new Label(),hint=new Label(),cost=new Label(),progress=new Label(),affinityStatus=new Label(),affinityFee=new Label(),incompatibility=new Label();
    private record Hover(Content content, List<Component> nativeLines) {
        private static final Content EMPTY = new Content("", "", List.of(), List.of(), List.of());

        Component title() {
            return nativeLines.isEmpty() ? Texts.component(content.title()) : nativeLines.getFirst();
        }

        Component summary(boolean pathKeys) {
            if (!nativeLines.isEmpty()) return ComponentUtils.formatList(nativeLines.subList(1, nativeLines.size()), Component.literal("\n"));
            return pathKeys ? Texts.component(content.summary(), PathKeyHints.shift(), PathKeyHints.tooltipControl())
                : Texts.component(content.summary());
        }
    }
    private Hover shown;
    private UIElement hoveredSource;
    private int listGapTicks;
    private boolean hasDetails,expanded,placeLeft,placeAbove;
    private float expandedTextWidth,panelWidth=210,left=Float.NaN,top=Float.NaN,scale=1;
    private AbilityNodeTooltip(UIElement root,Function<UIElement,Content> source) {
        panel.setId("ability-node-tooltip");panel.addClass("ability-tooltip");panel.setAllowHitTest(false);panel.setDisplay(false);
        panel.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(panelWidth));panel.style(s -> s.zIndex(PathUiLayers.TOOLTIP));
        var header=new UIElement().addClass("ability-tooltip-header");
        header.setAllowHitTest(false);
        title.setId("ability-tooltip-title");title.addClass("ability-tooltip-title");
        cost.setId("ability-tooltip-cost");cost.addClass("ability-tooltip-cost");
        affinities.setId("ability-tooltip-affinities");affinities.addClass("ability-tooltip-affinities");affinities.setAllowHitTest(false);
        affinityIcon.setId("ability-tooltip-affinity-icon");affinityIcon.addClass("ability-tooltip-affinity");affinityIcon.setAllowHitTest(false);
        affinityStatus.setId("ability-tooltip-affinity-status");affinityStatus.addClass("ability-tooltip-affinity-status");
        affinityFee.setId("ability-tooltip-affinity-fee");affinityFee.addClass("ability-tooltip-affinity-fee");
        affinities.addChildren(affinityIcon,affinityStatus,affinityFee);
        PathVisuals.frame(affinities,false);
        header.addChildren(title,cost);
        summary.setId("ability-tooltip-summary");summary.addClass("ability-tooltip-copy");
        parameters.addClass("ability-tooltip-parameters");
        provided.setId("ability-tooltip-provided");provided.addClass("ability-tooltip-parameter-group");
        required.setId("ability-tooltip-required");required.addClass("ability-tooltip-parameter-group");
        progress.setId("ability-tooltip-budget");progress.addClass("ability-tooltip-budget");
        incompatibility.setId("ability-tooltip-incompatibility");incompatibility.addClass("ability-tooltip-incompatibility");
        footer.addClass("ability-tooltip-footer");footer.setAllowHitTest(false);
        footer.addChildren(incompatibility,progress);
        var parameterCopy=new UIElement().addClass("ability-tooltip-parameter-copy");parameterCopy.setAllowHitTest(false);
        parameterCopy.addChildren(provided,required);
        var parameterRow=new UIElement().addClass("ability-tooltip-parameter-row");parameterRow.setAllowHitTest(false);
        parameterRow.addChildren(parameterCopy,affinities);
        parameters.addChildren(parameterRow,footer);
        details.setId("ability-tooltip-details");details.addClass("ability-tooltip-details");
        details.layout(l -> l.gapAll(2).paddingTop(2).paddingBottom(2));
        hint.setId("ability-tooltip-hint");hint.addClass("ability-tooltip-hint");
        var divider=new UIElement().addClass("ability-tooltip-divider");divider.setAllowHitTest(false);
        panel.addChildren(header,divider,summary,hint,details,parameters);
        for(var label:List.of(title,summary,hint,cost,progress,affinityStatus,affinityFee,incompatibility)) {
            label.setAllowHitTest(false);label.textStyle(s -> s.adaptiveHeight(true));
        }
        parameters.setAllowHitTest(false);provided.setAllowHitTest(false);required.setAllowHitTest(false);details.setAllowHitTest(false);
        PathVisuals.frame(panel,false);root.addChild(panel);
        PathKeyHints.refreshWithTheme(root, () -> shown = null);
        root.addEventListener(UIEvents.TICK,e -> update(root,source));
        root.addEventListener(UIEvents.MOUSE_MOVE,e -> {
            var ui=root.getModularUI();if(ui==null)return;
            var mouse=new Matrix4f(ui.getLastDrawPose()).invert().transformPosition(new Vector3f(e.x,e.y,0));
            position(root,mouse.x,mouse.y);
        },true);
        panel.addEventListener(UIEvents.LAYOUT_CHANGED,e -> {
            var ui=root.getModularUI();if(ui!=null)position(root,ui.getLastMouseX(),ui.getLastMouseY());
        });
    }
    public static void install(UIElement root,Function<UIElement,Content> source) {new AbilityNodeTooltip(root,source);}
    private void update(UIElement root,Function<UIElement,Content> source) {
        if(PathConstellationTransition.active()) {display(panel,false);return;}
        var ui=root.getModularUI();if(ui==null)return;
        ui.setDrawTooltips(false);
        var parameterPanels=Stream.concat(root.select("#graph-parameter-popup"),root.select("#ability-condition-settings")).filter(UIElement::isDisplayed).toList();
        boolean choosingParameter=!parameterPanels.isEmpty();
        boolean hoveringParameter=false;
        for(var element=ui.getLastHoveredElement();element!=null;element=element.getParent())
            if(parameterPanels.contains(element)) {hoveringParameter=true;break;}
        if(choosingParameter && !hoveringParameter) {hoveredSource=null;listGapTicks=0;display(panel,false);return;}
        Hover hover=null;
        UIElement nextSource=null;
        if(!ui.getDragHandler().isDragging())for(var element=ui.getLastHoveredElement();element!=null;element=element.getParent()) {
            if(!element.isDisplayed() || !element.isVisible())break;
            if(element.hasClass("tooltip-icon-list"))break;
            if(choosingParameter && !element.hasClass("graph-setting-state"))continue;
            hover=contentFor(element,source);
            if(hover!=null) {nextSource=element;break;}
        }
        if(hover!=null)listGapTicks=0;
        if(hover==null && !ui.getDragHandler().isDragging()
            && (retainsListHover(root,ui.getLastHoveredElement()) || retainsHover(root,ui.getLastHoveredElement(),ui.getLastMouseX(),ui.getLastMouseY()))) {
            hover=choosingParameter && !hoveredSource.hasClass("graph-setting-state")?null:contentFor(hoveredSource,source);
            if(hover!=null)nextSource=hoveredSource;
        }
        hoveredSource=nextSource;
        if(hover==null) {display(panel,false);placeLeft=false;placeAbove=false;return;}
        var content=hover.content();
        var previous=shown==null?null:shown.content();
        if(nextSource!=null && nextSource.hasClass("danger-action"))panel.addClass("danger-tooltip");
        else panel.removeClass("danger-tooltip");
        if(nextSource!=null && nextSource.hasClass("path-warning-action"))panel.addClass("path-warning-tooltip");
        else panel.removeClass("path-warning-tooltip");
        boolean pathInfo=nextSource!=null && nextSource.hasClass("path-card");
        boolean changed=!Objects.equals(shown,hover) || pathInfo!=panel.hasClass("path-info-tooltip");
        if(pathInfo)panel.addClass("path-info-tooltip");else panel.removeClass("path-info-tooltip");
        boolean pathPage=pathInfo && (Screen.hasShiftDown() || Screen.hasControlDown());
        if(changed) {
            PathVisuals.exclusiveWatermark(panel,content.exclusivePath());
            display(affinities,content.path()!=null);
            if(content.path()!=null) {
                var affinity=content.affinity();
                var logo=PathVisuals.logo(content.path());
                affinityIcon.getStyle().overlayTexture((g,mx,my,x,y,w,h,pt) ->
                    logo.draw(g,mx,my,x+4,y+4,w-8,h-8,pt));
                var status=Texts.component("srps.ability_node_tooltip.text_9", affinity.label());
                if(affinity.color()>=0)status.withStyle(style -> style.withColor(affinity.color()));
                affinityStatus.setText(status);
                display(affinityFee,affinity!=PathNodeAffinities.Status.GOOD);
                if(affinity!=PathNodeAffinities.Status.GOOD)affinityFee.setText(Texts.component(affinity==PathNodeAffinities.Status.INCOMPATIBLE?"srps.ability_node_tooltip.text_8":Texts.format("srps.ability_node_tooltip.text_7", PathAbilityDesign.Node.number(affinity.extraPercent())))
                    .withStyle(style -> style.withColor(affinity.color())));
            }
            cost.setText(content.cost());display(cost,!content.cost().getString().isEmpty());
            int budgetColor=content.budgetColor()&0xFFFFFF;
            var budgetText=Texts.component(content.progress());
            if(budgetColor!=0xD5E7EF)budgetText.withStyle(style -> style.withColor(budgetColor));
            progress.setText(budgetText);
            display(progress,!content.progress().isEmpty());
            boolean incompatible=content.path()!=null && content.affinity()==PathNodeAffinities.Status.INCOMPATIBLE;
            text(incompatibility,incompatible?Texts.format("srps.ability_node_tooltip.text_6", content.exclusivePath().displayName()):"");
            display(incompatibility,incompatible);
            display(footer,incompatible || !content.progress().isEmpty());
            var titleText=hover.title();
            var summaryText=hover.summary(pathInfo && !pathPage);
            title.setText(pathInfo?titleText.copy().withStyle(style -> style.withBold(true)):titleText);
            summary.setText(pathInfo && !pathPage?summaryText.copy().withStyle(style -> style.withBold(true)):summaryText);
            display(summary,!summaryText.getString().isBlank());
            if(previous==null || !previous.provided().equals(content.provided()))parameterLines(provided,"srps.ability_node_tooltip.text_5",content.provided(),"ability-tooltip-provided");
            if(previous==null || !previous.required().equals(content.required()))parameterLines(required,"srps.ability_node_tooltip.text_4",content.required(),"ability-tooltip-required");
            display(parameters,content.path()!=null || !content.provided().isEmpty() || !content.required().isEmpty() || !content.progress().isEmpty());
            if(previous==null || !previous.details().equals(content.details())) {
                lines(details,content.details(),"ability-tooltip-copy");
                hasDetails=details.getChildren().stream().anyMatch(UIElement::isDisplayed);
            }
            display(hint,hasDetails);
        }
        boolean showDetails=hasDetails && Screen.hasShiftDown();
        boolean expand=pathPage || showDetails;
        boolean reposition=changed || expanded!=expand || !panel.isDisplayed();
        if(changed || expanded!=expand) {
            display(details,showDetails);
            if(hasDetails)hint.setText(Texts.component(showDetails?"srps.ability_node_tooltip.text_3":"srps.ability_node_tooltip.text_2",PathKeyHints.shift()));
            expandedTextWidth=pathPage?textWidth(summary):0;
            if(showDetails)for(var row:details.getChildren())
                if(row.isDisplayed())expandedTextWidth=Math.max(expandedTextWidth,textWidth((Label)row));
        }
        shown=hover;expanded=expand;
        float desiredWidth=nextSource!=null && nextSource.hasClass("path-theme-choice") ? 254
            : Math.clamp(expandedTextWidth+16,210,root.getSizeHeight()<260?320:254);
        float width=Math.min(desiredWidth,Math.max(1,root.getSizeWidth()-12));
        if(panelWidth!=width) {panelWidth=width;panel.layout(l -> l.width(width));}
        display(panel,true);
        if(reposition)position(root,ui.getLastMouseX(),ui.getLastMouseY());
    }
    private static float textWidth(Label label) {
        var font=label.getFont();
        var styled=TextUtilities.withFont(label.getText(),label.getTextStyle().font());
        int width=font.split(styled,Integer.MAX_VALUE).stream().mapToInt(font::width).max().orElse(0);
        return (float)Math.ceil(width*label.getTextStyle().fontSize()/font.lineHeight);
    }
    private Hover contentFor(UIElement element,Function<UIElement,Content> source) {
        var content=source.apply(element);
        if(content!=null)return new Hover(content,List.of());
        var fallback=element.collectHoverTooltips();
        if(fallback==null || fallback.tooltipTexts().isEmpty())return null;
        return new Hover(Hover.EMPTY,List.copyOf(fallback.tooltipTexts()));
    }
    private boolean retainsHover(UIElement root,UIElement hovered,float mouseX,float mouseY) {
        if(hoveredSource==null || hovered==null)return false;
        boolean sameBranch=false,attached=false;
        for(var element=hoveredSource;element!=null;element=element.getParent()) {
            if(!element.isDisplayed() || !element.isVisible())return false;
            if(element==hovered)sameBranch=true;
            if(element==root) {attached=true;break;}
        }
        if(!attached || !sameBranch)return false;
        var screen=root.getModularUI().getLastDrawPose().transformPosition(new Vector3f(mouseX,mouseY,0));
        var mouse=hoveredSource.worldToLocalLayoutOffset(new Vector2f(screen.x,screen.y));
        return mouse.x>=-HOVER_MARGIN && mouse.x<=hoveredSource.getSizeWidth()+HOVER_MARGIN
            && mouse.y>=-HOVER_MARGIN && mouse.y<=hoveredSource.getSizeHeight()+HOVER_MARGIN;
    }
    private boolean retainsListHover(UIElement root,UIElement hovered) {
        if(hoveredSource==null || hovered==null || ++listGapTicks>3)return false;
        UIElement list=null;
        boolean attached=false;
        for(var element=hoveredSource;element!=null;element=element.getParent()) {
            if(!element.isDisplayed() || !element.isVisible())return false;
            if(list==null && element.hasClass("tooltip-icon-list"))list=element;
            if(element==root) {attached=true;break;}
        }
        if(!attached || list==null)return false;
        for(var element=hovered;element!=null;element=element.getParent())if(element==list)return true;
        return false;
    }
    private void position(UIElement root,float mouseX,float mouseY) {
        if(!panel.isDisplayed())return;
        var mouse=root.worldToLocalLayoutOffset(new Vector2f(mouseX,mouseY));
        float fitScale=Math.min(Math.max(1,root.getSizeWidth()-12)/panelWidth,
            Math.max(1,root.getSizeHeight()-12)/Math.max(1,panel.getSizeHeight()));
        float guiScale=PathPopupPixels.guiScale();
        var drawPose=new Matrix4f(root.getModularUI().getLastDrawPose()).mul(root.getLocalToWorldPose());
        float pixelsPerUnit=drawPose.getScale(new Vector3f()).x*guiScale;
        float nextScale=PathPopupPixels.fit(PathUiConfig.SUB_UI_SCALE.get().floatValue()*.8f,fitScale,pixelsPerUnit,summary);
        float width=panelWidth*nextScale,height=panel.getSizeHeight()*nextScale;
        float rightLimit=root.getSizeWidth()-width-18,bottomLimit=root.getSizeHeight()-height-18;
        if(mouse.x>rightLimit)placeLeft=true;
        else if(mouse.x<rightLimit-16)placeLeft=false;
        if(mouse.y>bottomLimit)placeAbove=true;
        else if(mouse.y<bottomLimit-16)placeAbove=false;
        float x=placeLeft?mouse.x-width-12:mouse.x+12,y=placeAbove?mouse.y-height-12:mouse.y+12;
        float nextLeft=Math.clamp(x,6,Math.max(6,root.getSizeWidth()-width-6));
        float nextTop=Math.clamp(y,6,Math.max(6,root.getSizeHeight()-height-6));
        if(pixelsPerUnit>0) {
            var origin=drawPose.transformPosition(root.getPositionX(),root.getPositionY(),0,new Vector3f()).mul(guiScale);
            nextLeft=PathPopupPixels.snap(nextLeft,origin.x,pixelsPerUnit);
            nextTop=PathPopupPixels.snap(nextTop,origin.y,pixelsPerUnit);
        }
        if(left!=nextLeft || top!=nextTop || scale!=nextScale) {
            left=nextLeft;top=nextTop;scale=nextScale;panel.transform(t -> t.pivot(0,0).translate(left,top).scale(scale));
        }
    }
    private void parameterLines(UIElement group,String heading,List<Parameter> values,String style) {
        display(group,!values.isEmpty());
        if(values.isEmpty())return;
        if(group.getChildren().isEmpty()) {
            var title=new Label().setText(heading).addClass(style);title.setAllowHitTest(false);group.addChild(title);
        }
        for(int i=0;i<Math.max(values.size(),group.getChildren().size()-1);i++) {
            UIElement row;
            if(i+1<group.getChildren().size())row=group.getChildren().get(i+1);
            else {
                row=new UIElement().addClass("ability-tooltip-parameter-entry");row.setAllowHitTest(false);
                var dot=new Label().setText("●").addClass("ability-parameter-dot");dot.setAllowHitTest(false);
                var label=new Label();label.addClass(style);label.addClass("ability-parameter-text");label.setAllowHitTest(false);
                var stack=new Label().setText("←").addClass("ability-parameter-stack").addClass("parameter-valid");stack.setAllowHitTest(false);
                label.textStyle(s -> s.adaptiveHeight(true));row.addChildren(dot,label,stack);group.addChild(row);
            }
            boolean visible=i<values.size();display(row,visible);if(!visible)continue;
            var value=values.get(i);
            var dot=row.getChildren().getFirst();
            for(String status:List.of("valid","missing","optional")) {
                if(status.equals(value.status()))dot.addClass("parameter-"+status);else dot.removeClass("parameter-"+status);
            }
            text((Label)row.getChildren().get(1),Texts.format("srps.ability_node_tooltip.format_1", (i+1), value.label(), (value.optional()?"srps.ability_node_tooltip.text_1":"")));
            display(row.getChildren().get(2),value.stacked());
        }
    }
    private void lines(UIElement group,List<Component> values,String style) {
        for(int i=0;i<Math.max(values.size(),group.getChildren().size());i++) {
            Label label;
            if(i<group.getChildren().size())label=(Label)group.getChildren().get(i);
            else {
                label=new Label();label.addClass(style);label.setAllowHitTest(false);
                label.textStyle(s -> s.adaptiveHeight(true));group.addChild(label);
            }
            boolean visible=i<values.size();
            if(visible)label.setText(values.get(i));
            display(label,visible && !label.getText().getString().isBlank());
        }
    }
    private static void display(UIElement element,boolean visible) {if(element.isDisplayed()!=visible)element.setDisplay(visible);}
    private static void text(Label label,String value) {if(!label.getText().getString().equals(value))label.setText(value);}
}
