package net.luoshu.srps.neoforge.ui.ability;


import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.path.general.PathType;

// 用滑块预览节点参数与费用，确认后提交服务端校验。
public final class PathAbilityNodeSettings {
    private PathAbilityNodeSettings() {}
    public static UIElement create(PathAbilityDesign.Node node,PathType path,Consumer<PathAbilityDesign.Node> save) {
        if(node.kind()==PathAbilityDesign.Kind.RANGE)return range(node,path,save);
        var panel=new UIElement().addClass("graph-node-setting");panel.setId("graph-setting-"+node.id());
        var value=new Label();value.addClass("ability-node-note");
        var cost=new Label();cost.addClass("ability-node-note");
        var strength=new Label();strength.addClass("ability-node-note");
        int[] selected={node.preset()};
        var slider=new Slider.Horizontal();slider.setId("graph-slider-"+node.id());slider.addClass("ability-slider");
        boolean discrete=node.kind().discrete();
        boolean motion=node.kind()==PathAbilityDesign.Kind.MOTION;
        int steps=discrete?node.kind().presets().size()-1:node.kind().maximumPreset()-1000;
        slider.setRange(discrete?0:-100,discrete?steps:steps-100);
        slider.setClampNormalizedValue(v -> Math.round(v*steps)/(float)steps);
        slider.sliderStyle(st -> st.sliderStep(1f/steps).trackSize(1).handleSize(7));
        Runnable update=() -> {
            var draft=node.withPreset(selected[0]);
            value.setText(motion?"模式 "+draft.kind().presets().get(draft.motionMode()):"参数 "+draft.presetLabel()+(discrete?"":" · "+PathAbilityDesign.Node.number(draft.setting()/node.withPreset(0).setting())+"倍"));
            strength.setText("强度 "+PathAbilityDesign.Node.number(draft.setting()*100)+"% · "+draft.motionTier()+"档");
            double difference=draft.cost(path)-node.withPreset(0).cost(path);
            cost.setText("占用费用 "+PathAbilityDesign.Node.number(draft.cost(path))+" · "+(difference<0?"返还 "+PathAbilityDesign.Node.number(-difference):difference>0?"额外消耗 "+PathAbilityDesign.Node.number(difference):"默认费用"));
        };
        slider.setValue(motion?node.motionMode():discrete?node.preset():(float)Math.clamp((node.setting()/node.withPreset(0).setting()-1)*100,-100,steps-100),false);
        slider.setOnValueChanged(v -> {var draft=node.withPreset(selected[0]);selected[0]=motion?draft.withMotion(Math.round(v),draft.motionTier()).preset():(discrete?0:1100)+Math.round(v);update.run();});
        slider.addEventListener(UIEvents.MOUSE_WHEEL,UIEvent::stopPropagation);
        var apply=new Button().setText("应用参数");apply.setId("graph-setting-confirm-"+node.id());apply.addClass("ability-editor-choice");
        if(net.neoforged.fml.loading.FMLEnvironment.dist.isClient())net.luoshu.srps.neoforge.client.ui.PathVisuals.button(apply);
        apply.setOnClick(e -> {if(e.button==0)save.accept(node.withPreset(selected[0]));});
        panel.addChildren(value,slider);
        if(motion) {
            int maximum=PathAbilityDesign.Node.MAX_MOTION_TIER;
            var tiers=new Slider.Horizontal();tiers.setId("graph-tier-slider-"+node.id());tiers.addClass("ability-slider");tiers.addClass("motion-tier-slider");
            tiers.setRange(0,maximum);tiers.setClampNormalizedValue(v -> Math.round(v*maximum)/(float)maximum);
            tiers.sliderStyle(st -> st.sliderStep(1f/maximum).trackSize(1).handleSize(7));tiers.setValue((float)node.motionTier(),false);
            tiers.setOnValueChanged(v -> {var draft=node.withPreset(selected[0]);selected[0]=draft.withMotion(draft.motionMode(),Math.round(v)).preset();update.run();});
            tiers.addEventListener(UIEvents.MOUSE_WHEEL,UIEvent::stopPropagation);panel.addChildren(strength,tiers);
        }
        panel.addChildren(cost,apply);panel.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);update.run();return panel;
    }
    private static UIElement range(PathAbilityDesign.Node node,PathType path,Consumer<PathAbilityDesign.Node> save) {
        var panel=new UIElement().addClass("graph-node-setting");panel.setId("graph-setting-"+node.id());
        var radius=new TextField().setText(PathAbilityDesign.Node.number(node.range().radius()));radius.setId("graph-range-radius");radius.setAnyString();
        boolean[] center={node.range().eventCenter()},exclude={node.range().excludeSelf()};
        var centerButton=new Button();centerButton.addClass("ability-editor-choice");centerButton.setId("graph-range-center");
        var excludeButton=new Button();excludeButton.addClass("ability-editor-choice");excludeButton.setId("graph-range-exclude");
        var feedback=new Label();feedback.addClass("ability-node-note");
        Runnable update=() -> {
            centerButton.setText(center[0]?"中心：事件对方":"中心：自身");excludeButton.setText(exclude[0]?"排除自己：是":"排除自己：否");
            try {var draft=node.withRange(new PathAbilityDesign.RangeSettings(Double.parseDouble(radius.getText()),center[0],exclude[0]));feedback.setText("占用费用 "+PathAbilityDesign.Node.number(draft.cost(path)));}
            catch(IllegalArgumentException error) {feedback.setText("请输入有效正数半径");}
        };
        centerButton.setOnClick(e -> {if(e.button==0){center[0]=!center[0];update.run();}});
        excludeButton.setOnClick(e -> {if(e.button==0){exclude[0]=!exclude[0];update.run();}});
        radius.setTextResponder(value -> update.run());
        var apply=new Button().setText("应用参数");apply.setId("graph-setting-confirm-"+node.id());apply.addClass("ability-editor-choice");
        apply.setOnClick(e -> {if(e.button==0)try {save.accept(node.withRange(new PathAbilityDesign.RangeSettings(Double.parseDouble(radius.getText()),center[0],exclude[0])));}catch(IllegalArgumentException error){feedback.setText("请输入有效正数半径");}});
        panel.addChildren(new Label().setText("范围半径"),radius,centerButton,excludeButton,feedback,apply);
        panel.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);update.run();return panel;
    }
}
