package net.luoshu.srps.neoforge.ui.ability;


import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.path.general.ability.PathAbilityDesign;
import java.util.function.ToDoubleFunction;

// 用滑块预览节点参数与费用，确认后提交服务端校验。
public final class PathAbilityNodeSettings {
    private PathAbilityNodeSettings() {}
    private record Choice(String id,String label,java.util.function.BooleanSupplier selected,Runnable change) {}
    public static UIElement create(PathAbilityDesign.Node node,ToDoubleFunction<PathAbilityDesign.Node> nodeCost,Consumer<PathAbilityDesign.Node> save) {
        var panel=new UIElement().addClass("graph-node-setting");panel.setId("graph-setting-"+node.id());
        var value=new Label();value.addClass("ability-node-note");
        var cost=new Label();cost.addClass("ability-node-note");
        var strength=new Label();strength.addClass("ability-node-note");
        PathAbilityDesign.Node[] draft={node};
        boolean range=node.kind()==PathAbilityDesign.Kind.RANGE;
        boolean constant=node.kind()==PathAbilityDesign.Kind.CONSTANT;
        boolean motion=node.kind()==PathAbilityDesign.Kind.MOTION;
        boolean action=node.kind().terminal();
        double[] displayedCost={Double.NaN};
        Runnable update=() -> {
            var current=draft[0];
            value.setText(range?"范围半径 "+PathAbilityDesign.Node.number(current.range().radius())+"格"
                :constant?"常数 "+current.presetLabel()
                :current.kind().discrete()?"参数 "+current.presetLabel()
                :"参数 "+current.presetLabel()+" · "+PathAbilityDesign.Node.number(current.setting()/node.withPreset(0).setting())+"倍");
            strength.setText("强度 "+PathAbilityDesign.Node.number(current.setting()*100)+"% · "+current.actionTier()+"档");
            double difference=nodeCost.applyAsDouble(current)-nodeCost.applyAsDouble(node.withPreset(0));
            cost.setText("占用费用 "+PathAbilityDesign.Node.number(nodeCost.applyAsDouble(current))+" · "+(difference<0?"返还 "+PathAbilityDesign.Node.number(-difference):difference>0?"额外消耗 "+PathAbilityDesign.Node.number(difference):"默认费用"));
            displayedCost[0]=nodeCost.applyAsDouble(current);
        };
        panel.addEventListener(UIEvents.TICK,e -> {if(displayedCost[0]!=nodeCost.applyAsDouble(draft[0]))update.run();});
        var choices=new ArrayList<Choice>();
        if(node.kind().discrete()) {
            for(int i=0;i<node.kind().presets().size();i++) {
                int preset=i;
                choices.add(new Choice("graph-choice-"+node.id()+"-"+i,node.kind().presets().get(i),
                    () -> (motion?draft[0].motionMode():draft[0].preset())==preset,
                    () -> draft[0]=motion?draft[0].withMotion(preset,draft[0].actionTier()):draft[0].withPreset(preset)));
            }
        } else if(range) {
            choices.add(new Choice("graph-range-center","目标中心",() -> draft[0].range().eventCenter(),() -> {
                var settings=draft[0].range();draft[0]=draft[0].withRange(new PathAbilityDesign.RangeSettings(settings.radius(),!settings.eventCenter(),settings.excludeSelf()));
            }));
            choices.add(new Choice("graph-range-exclude","排除自身",() -> draft[0].range().excludeSelf(),() -> {
                var settings=draft[0].range();draft[0]=draft[0].withRange(new PathAbilityDesign.RangeSettings(settings.radius(),settings.eventCenter(),!settings.excludeSelf()));
            }));
        }
        if(!choices.isEmpty())panel.addChild(optionList(choices,update));
        if(range) {
            panel.addChildren(value,slider("graph-range-radius",.01f,(float)PathAbilityDesign.RangeSettings.MAX_RADIUS,.01f,(float)node.range().radius(),v -> {
                var settings=draft[0].range();draft[0]=draft[0].withRange(new PathAbilityDesign.RangeSettings(Math.max(.01,Math.round(v*100)/100.0),settings.eventCenter(),settings.excludeSelf()));update.run();
            },new float[]{.01f,2,4,6,8},new String[]{"0.01","2","4","6","8"}));
        } else if(constant) {
            panel.addChildren(value,slider("graph-slider-"+node.id(),1,PathAbilityDesign.Node.MAX_CONSTANT,1,(float)node.setting(),v -> {
                draft[0]=draft[0].withPreset(Math.round(v)-1);update.run();
            },new float[]{1,5,10,15,20},new String[]{"1","5","10","15","20"}));
        } else if(action) {
            panel.addChildren(strength,slider("graph-tier-slider-"+node.id(),1,PathAbilityDesign.Node.MAX_ACTION_TIER,1,node.actionTier(),v -> {
                draft[0]=draft[0].withActionTier(Math.round(v));update.run();
            },new float[]{1,3,5,7,10},new String[]{"1","3","5","7","10"}));
        } else if(node.kind()==PathAbilityDesign.Kind.COUNT) {
            panel.addChildren(value,slider("graph-slider-"+node.id(),1,15,1,(float)node.setting(),v -> {
                draft[0]=draft[0].withPreset(1000+Math.round(v/3*100));update.run();
            },new float[]{1,3,6,9,12,15},new String[]{"1","3","6","9","12","15"}));
        } else if(!node.kind().discrete()) {
            int maximum=node.kind().maximumPreset()-1100;
            panel.addChildren(value,slider("graph-slider-"+node.id(),-100,maximum,1,(float)((node.setting()/node.withPreset(0).setting()-1)*100),v -> {
                draft[0]=draft[0].withPreset(1100+Math.round(v));update.run();
            },new float[]{-100,0,maximum/2f,maximum},new String[]{"0×","1×",PathAbilityDesign.Node.number(1+maximum/200.0)+"×",PathAbilityDesign.Node.number(1+maximum/100.0)+"×"}));
        }
        var apply=new Button().setText("应用参数");apply.setId("graph-setting-confirm-"+node.id());apply.addClass("ability-editor-choice");
        if(net.neoforged.fml.loading.FMLEnvironment.dist.isClient())net.luoshu.srps.neoforge.client.ui.PathVisuals.button(apply);
        apply.setOnClick(e -> {if(e.button==0)save.accept(draft[0]);});
        panel.addChildren(cost,apply);panel.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);update.run();return panel;
    }
    private static UIElement optionList(java.util.List<Choice> choices,Runnable update) {
        var buttons=new ArrayList<Button>();
        Runnable refresh=() -> {
            for(int i=0;i<buttons.size();i++) {
                if(choices.get(i).selected().getAsBoolean())buttons.get(i).addClass("selected-rule");
                else buttons.get(i).removeClass("selected-rule");
            }
        };
        for(var choice:choices) {
            var button=new Button().setText(choice.label());button.setId(choice.id());button.addClass("graph-setting-choice");
            if(net.neoforged.fml.loading.FMLEnvironment.dist.isClient())net.luoshu.srps.neoforge.client.ui.PathVisuals.button(button);
            button.setOnClick(e -> {if(e.button==0) {choice.change().run();refresh.run();update.run();}});
            buttons.add(button);
        }
        refresh.run();
        var scroll=new ScrollerView();scroll.addClass("graph-setting-choices").addClass("tooltip-icon-list");
        scroll.scrollerStyle(st -> st.mode(ScrollerMode.VERTICAL).verticalScrollDisplay(ScrollDisplay.AUTO).horizontalScrollDisplay(ScrollDisplay.NEVER).scrollerViewStyle(3).minScrollPixel(25).maxScrollPixel(25));
        int rows=Math.min(2,(choices.size()+2)/3);
        scroll.layout(l -> l.height(6+rows*22+Math.max(0,rows-1)*3));
        scroll.viewContainer.addClass("graph-setting-grid");scroll.viewContainer.layout(l -> l.widthPercent(100));
        scroll.viewPort.layout(l -> l.paddingAll(3));scroll.viewContainer.addChildren(buttons.toArray(UIElement[]::new));
        scroll.addEventListener(UIEvents.MOUSE_WHEEL,UIEvent::stopPropagation);return scroll;
    }
    private static UIElement slider(String id,float min,float max,float step,float initial,it.unimi.dsi.fastutil.floats.FloatConsumer changed,float[] marks,String[] labels) {
        var slider=new Slider.Horizontal();slider.setId(id);slider.addClass("ability-slider");
        if(id.startsWith("graph-tier-slider-"))slider.addClass("motion-tier-slider");
        slider.setRange(min,max);slider.sliderStyle(st -> st.sliderStep(step/(max-min)));
        slider.setValue(initial,false);
        slider.setOnValueChanged(v -> {
            float snapped=Math.clamp(min+Math.round((v-min)/step)*step,min,max);
            slider.setValue(snapped,false);changed.accept(snapped);
        });
        slider.addEventListener(UIEvents.MOUSE_WHEEL,UIEvent::stopPropagation);
        var scale=new UIElement().addClass("ability-slider-scale");scale.setAllowHitTest(false);
        for(int i=0;i<marks.length;i++) {
            float percent=(marks[i]-min)/(max-min)*100;
            var tick=new UIElement().addClass("ability-slider-tick");tick.setAllowHitTest(false);
            tick.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).leftPercent(percent).top(0));scale.addChild(tick);
            var label=new Label().setText(labels[i]);label.addClass("ability-slider-tick-label");label.setAllowHitTest(false);
            if(i==0)label.addClass("first-tick");else if(i==marks.length-1)label.addClass("last-tick");
            float pivot=i==0?0:i==marks.length-1?1:.5f;
            label.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).leftPercent(percent).top(3).marginLeft(-24*pivot));scale.addChild(label);
        }
        return new UIElement().addClass("ability-slider-control").addChildren(slider,scale);
    }
}
