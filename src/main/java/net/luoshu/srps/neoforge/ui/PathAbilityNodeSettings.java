package net.luoshu.srps.neoforge.ui;


import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import java.util.function.IntConsumer;
import net.luoshu.srps.neoforge.path.general.ability.PathAbilityDesign;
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
        boolean discrete=node.kind().discrete();
        int steps=discrete?node.kind().presets().size()-1:node.kind().maximumPreset()-1000;
        slider.setRange(discrete?0:-100,discrete?steps:steps-100);
        slider.setClampNormalizedValue(v -> Math.round(v*steps)/(float)steps);
        slider.sliderStyle(st -> st.sliderStep(1f/steps).trackSize(1).handleSize(7));
        Runnable update=() -> {
            var draft=node.withPreset(selected[0]);
            value.setText("参数 "+draft.presetLabel()+(discrete?"":" · "+PathAbilityDesign.Node.number(draft.setting()/node.withPreset(0).setting())+"倍"));
            double difference=draft.cost(path)-node.withPreset(0).cost(path);
            cost.setText("占用费用 "+PathAbilityDesign.Node.number(draft.cost(path))+" · "+(difference<0?"返还 "+PathAbilityDesign.Node.number(-difference):difference>0?"额外消耗 "+PathAbilityDesign.Node.number(difference):"默认费用"));
        };
        slider.setValue(discrete?node.preset():(float)Math.clamp((node.setting()/node.withPreset(0).setting()-1)*100,-100,steps-100),false);
        slider.setOnValueChanged(v -> {selected[0]=(discrete?0:1100)+Math.round(v);update.run();});
        slider.addEventListener(UIEvents.MOUSE_WHEEL,UIEvent::stopPropagation);
        var apply=new Button().setText("应用参数");apply.setId("graph-setting-confirm-"+node.id());apply.addClass("ability-editor-choice");
        if(net.neoforged.fml.loading.FMLEnvironment.dist.isClient())net.luoshu.srps.neoforge.client.ui.PathVisuals.button(apply);
        apply.setOnClick(e -> {if(e.button==0)save.accept(selected[0]);});
        panel.addChildren(value,slider,cost,apply);panel.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);update.run();return panel;
    }
}
