package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Vector2f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

// 用命途面板的断线边框与分区文字显示节点参数和按住 Shift 的详情。
@OnlyIn(Dist.CLIENT)
public final class AbilityNodeTooltip {
    public record Content(String title,String summary,List<String> provided,List<String> required,List<String> details) {}
    private final UIElement panel=new UIElement(),parameters=new UIElement(),provided=new UIElement(),required=new UIElement(),details=new UIElement();
    private final Label title=new Label(),summary=new Label(),hint=new Label();
    private Content shown;
    private boolean expanded,placeLeft,placeAbove;
    private float panelWidth=210,left=Float.NaN,top=Float.NaN,scale=1;
    private AbilityNodeTooltip(UIElement root,Function<UIElement,Content> source) {
        panel.setId("ability-node-tooltip");panel.addClass("ability-tooltip");panel.setAllowHitTest(false);panel.setDisplay(false);
        panel.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(panelWidth));panel.style(s -> s.zIndex(500));
        title.setId("ability-tooltip-title");title.addClass("ability-tooltip-title");
        summary.setId("ability-tooltip-summary");summary.addClass("ability-tooltip-copy");
        parameters.addClass("ability-tooltip-parameters");
        provided.setId("ability-tooltip-provided");provided.addClass("ability-tooltip-parameter-group");
        required.setId("ability-tooltip-required");required.addClass("ability-tooltip-parameter-group");
        parameters.addChildren(provided,required);
        details.setId("ability-tooltip-details");details.addClass("ability-tooltip-details");
        details.layout(l -> l.gapAll(2).paddingTop(2).paddingBottom(2));
        hint.setId("ability-tooltip-hint");hint.addClass("ability-tooltip-hint");
        var divider=new UIElement().addClass("ability-tooltip-divider");divider.setAllowHitTest(false);
        panel.addChildren(title,divider,summary,hint,details,parameters);
        for(var label:List.of(title,summary,hint)) {
            label.setAllowHitTest(false);label.textStyle(s -> s.adaptiveHeight(true));
        }
        parameters.setAllowHitTest(false);provided.setAllowHitTest(false);required.setAllowHitTest(false);details.setAllowHitTest(false);
        PathVisuals.frame(panel,false);root.addChild(panel);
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
        var ui=root.getModularUI();if(ui==null)return;
        ui.setDrawTooltips(false);
        Content content=null;
        if(!ui.getDragHandler().isDragging())for(var element=ui.getLastHoveredElement();element!=null;element=element.getParent()) {
            if(!element.isDisplayed() || !element.isVisible())break;
            content=source.apply(element);
            if(content!=null)break;
            var fallback=element.collectHoverTooltips();
            if(fallback!=null && !fallback.tooltipTexts().isEmpty()) {
                var lines=fallback.tooltipTexts();
                content=new Content(lines.getFirst().getString(),String.join("；",lines.stream().skip(1).map(c -> c.getString()).toList()),List.of(),List.of(),List.of());break;
            }
        }
        if(content==null) {display(panel,false);placeLeft=false;placeAbove=false;return;}
        boolean shift=Screen.hasShiftDown();
        boolean changed=!Objects.equals(shown,content);
        boolean reposition=changed || expanded!=shift || !panel.isDisplayed();
        if(changed) {
            text(title,content.title());text(summary,content.summary());display(summary,!content.summary().isBlank());
            if(shown==null || !shown.provided().equals(content.provided()))parameterLines(provided,"提供参数：",content.provided(),"ability-tooltip-provided");
            if(shown==null || !shown.required().equals(content.required()))parameterLines(required,"需求参数：",content.required(),"ability-tooltip-required");
            display(parameters,!content.provided().isEmpty() || !content.required().isEmpty());
            if(shown==null || !shown.details().equals(content.details()))lines(details,content.details(),"ability-tooltip-copy");
            display(hint,!content.details().isEmpty());
        }
        if(changed || expanded!=shift) {
            display(details,shift && !content.details().isEmpty());
            text(hint,shift?"松开 Shift 收起详情":"按住 Shift 查看详情");
        }
        shown=content;expanded=shift;
        float width=Math.min(shift?(root.getSizeHeight()<260?320:254):210,Math.max(1,root.getSizeWidth()-12));
        if(panelWidth!=width) {panelWidth=width;panel.layout(l -> l.width(width));}
        display(panel,true);
        if(reposition)position(root,ui.getLastMouseX(),ui.getLastMouseY());
    }
    private void position(UIElement root,float mouseX,float mouseY) {
        if(!panel.isDisplayed())return;
        var mouse=root.worldToLocalLayoutOffset(new Vector2f(mouseX,mouseY));
        float nextScale=Math.min(1,Math.max(1,root.getSizeHeight()-12)/Math.max(1,panel.getSizeHeight()));
        float width=panelWidth*nextScale,height=panel.getSizeHeight()*nextScale;
        float rightLimit=root.getSizeWidth()-width-18,bottomLimit=root.getSizeHeight()-height-18;
        if(mouse.x>rightLimit)placeLeft=true;
        else if(mouse.x<rightLimit-16)placeLeft=false;
        if(mouse.y>bottomLimit)placeAbove=true;
        else if(mouse.y<bottomLimit-16)placeAbove=false;
        float x=placeLeft?mouse.x-width-12:mouse.x+12,y=placeAbove?mouse.y-height-12:mouse.y+12;
        float nextLeft=Math.clamp(x,6,Math.max(6,root.getSizeWidth()-width-6));
        float nextTop=Math.clamp(y,6,Math.max(6,root.getSizeHeight()-height-6));
        if(left!=nextLeft || top!=nextTop || scale!=nextScale) {
            left=nextLeft;top=nextTop;scale=nextScale;panel.transform(t -> t.pivot(0,0).translate(nextLeft,nextTop).scale(nextScale));
        }
    }
    private void parameterLines(UIElement group,String heading,List<String> values,String style) {
        display(group,!values.isEmpty());
        var texts=new java.util.ArrayList<String>();
        if(!values.isEmpty()) {
            texts.add(heading);
            for(int i=0;i<values.size();i++)texts.add((i+1)+"、"+values.get(i));
        }
        lines(group,texts,style);
    }
    private void lines(UIElement group,List<String> values,String style) {
        for(int i=0;i<Math.max(values.size(),group.getChildren().size());i++) {
            Label label;
            if(i<group.getChildren().size())label=(Label)group.getChildren().get(i);
            else {
                label=new Label();label.addClass(style);label.setAllowHitTest(false);
                label.textStyle(s -> s.adaptiveHeight(true));group.addChild(label);
            }
            boolean visible=i<values.size();
            if(visible)text(label,values.get(i));
            display(label,visible);
        }
    }
    private static void display(UIElement element,boolean visible) {if(element.isDisplayed()!=visible)element.setDisplay(visible);}
    private static void text(Label label,String value) {if(!label.getText().getString().equals(value))label.setText(value);}
}
