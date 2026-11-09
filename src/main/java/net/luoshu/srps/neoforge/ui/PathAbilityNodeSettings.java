package net.luoshu.srps.neoforge.ui;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture;
import java.util.function.IntConsumer;
import net.luoshu.srps.neoforge.path.general.talent.PathAbilityDesign;
import net.luoshu.srps.neoforge.path.general.PathType;

// 用滑块预览节点参数与费用，确认后提交服务端校验。
public final class PathAbilityNodeSettings {
    private PathAbilityNodeSettings() {}
    public static UIElement create(PathAbilityDesign.Node node,PathType path,IntConsumer save) {
        var panel=new UIElement().addClass("graph-node-setting");panel.setId("graph-setting-"+node.id());
        var value=new Label();value.addClass("ability-node-note");
        var cost=new Label();cost.addClass("ability-node-note");
        int[] selected={node.preset()};
        var slider=new Slider.Horizontal();slider.setId("graph-slider-"+node.id());slider.addClass("ability-slider");
        slider.setRange(-100,400);slider.setClampNormalizedValue(v -> Math.round(v*500)/500f);
        slider.sliderStyle(st -> st.sliderStep(.002f).trackSize(1).handleSize(7));
        slider.handle.buttonStyle(st -> st.baseTexture(new ColorRectTexture(0xFF7B9CAF)).hoverTexture(new ColorRectTexture(0xFFAAC6D6)).pressedTexture(new ColorRectTexture(0xFF66879C)));
        slider.track.style(st -> st.backgroundTexture(new ColorRectTexture(0xFF2C4352)));
        slider.fill.style(st -> st.backgroundTexture(new ColorRectTexture(0xFF7B9CAF)));
        Runnable update=() -> {
            var draft=node.withPreset(selected[0]);
            value.setText("参数 "+draft.presetLabel()+" · "+PathAbilityDesign.Node.number(draft.setting()/node.withPreset(0).setting())+"倍");
            double difference=draft.cost(path)-node.withPreset(0).cost(path);
            cost.setText("占用费用 "+PathAbilityDesign.Node.number(draft.cost(path))+" · "+(difference<0?"返还 "+PathAbilityDesign.Node.number(-difference):difference>0?"额外消耗 "+PathAbilityDesign.Node.number(difference):"默认费用"));
        };
        slider.setValue((float)Math.clamp((node.setting()/node.withPreset(0).setting()-1)*100,-100,400),false);
        slider.setOnValueChanged(v -> {selected[0]=1100+Math.round(v);update.run();});
        slider.addEventListener(UIEvents.MOUSE_WHEEL,UIEvent::stopPropagation);
        var apply=new Button().setText("应用参数");apply.setId("graph-setting-confirm-"+node.id());apply.addClass("ability-editor-choice");
        apply.setOnClick(e -> {if(e.button==0)save.accept(selected[0]);});
        panel.addChildren(value,slider,cost,apply);panel.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);update.run();return panel;
    }
}
