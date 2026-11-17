package net.luoshu.srps.neoforge.ui.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.ArrayList;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import java.util.function.ToDoubleFunction;

public final class PathAbilityNodeSettings {
    private PathAbilityNodeSettings() {}
    record Choice(String id,net.minecraft.network.chat.Component label,java.util.function.BooleanSupplier selected,Runnable change,Consumer<Button> decorate) {
        Choice(String id,String label,java.util.function.BooleanSupplier selected,Runnable change) {this(id,Texts.component(label),selected,change,button -> {});}
    }
    public static UIElement create(PathAbilityDesign.Node node,ToDoubleFunction<PathAbilityDesign.Node> nodeCost,Consumer<PathAbilityDesign.Node> save,java.util.function.BiConsumer<UIElement,java.util.function.Supplier<PathAbilityDesign.Node>> tooltip) {
        return create(node,null,nodeCost,save,tooltip);
    }
    public static UIElement create(PathAbilityDesign.Node node,net.minecraft.world.entity.player.Player player,ToDoubleFunction<PathAbilityDesign.Node> nodeCost,Consumer<PathAbilityDesign.Node> save,java.util.function.BiConsumer<UIElement,java.util.function.Supplier<PathAbilityDesign.Node>> tooltip) {
        var panel=new UIElement().addClass("graph-node-setting");panel.setId("graph-setting-"+node.id());
        var value=new Label();value.addClass("ability-node-note");
        var cost=new Label();cost.addClass("ability-node-note");
        var definition=node.kind().definition();
        PathAbilityDesign.Node[] draft={node};
        double[] displayedCost={Double.NaN};
        Runnable update=() -> {
            var current=draft[0];
            value.setText(definition.parameterText(current));
            double difference=nodeCost.applyAsDouble(current)-nodeCost.applyAsDouble(definition.reset(node));
            cost.setText(Texts.component("srps.path_ability_node_settings.text_5", PathAbilityDesign.Node.number(nodeCost.applyAsDouble(current)), (difference<0?Texts.component("srps.path_ability_node_settings.text_4", PathAbilityDesign.Node.number(-difference)):difference>0?Texts.component("srps.path_ability_node_settings.text_3", PathAbilityDesign.Node.number(difference)):"srps.path_ability_node_settings.text_2")));
            displayedCost[0]=nodeCost.applyAsDouble(current);
        };
        panel.addEventListener(UIEvents.TICK,e -> {if(displayedCost[0]!=nodeCost.applyAsDouble(draft[0]))update.run();});
        panel.addChild(value);
        for(var control:definition.controls(node,player)) {
            if(control instanceof net.luoshu.srps.neoforge.system.path.general.ability.PathGraphNode.Choice choice) {
                var choices=choice.options().stream().map(option -> new Choice(option.id(),option.label(),
                    () -> option.selected().test(draft[0]),() -> draft[0]=option.update().apply(draft[0]),button -> {
                        button.addClass("graph-setting-state");tooltip.accept(button,() -> option.update().apply(draft[0]));
                    })).toList();
                if(!choices.isEmpty())panel.addChild(optionList(choices,update));
            } else if(control instanceof net.luoshu.srps.neoforge.system.path.general.ability.PathGraphNode.NumberControl number) {
                panel.addChild(slider(number.id(),number.min(),number.max(),number.step(),(float)number.value().applyAsDouble(node),v -> {
                    draft[0]=number.update().apply(draft[0],v);update.run();
                },number.marks(),number.labels()));
            }
        }
        var apply=new Button().setText(Texts.component("srps.path_ability_node_settings.text_1"));apply.setId("graph-setting-confirm-"+node.id());apply.addClass("ability-editor-choice");
        if(net.neoforged.fml.loading.FMLEnvironment.dist.isClient())net.luoshu.srps.neoforge.client.ui.PathVisuals.button(apply);
        apply.setOnClick(e -> {if(e.button==0)save.accept(draft[0]);});
        panel.addChildren(cost,apply);panel.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);update.run();return panel;
    }
    static UIElement optionList(java.util.List<Choice> choices,Runnable update) {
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
            choice.decorate().accept(button);buttons.add(button);
        }
        refresh.run();
        var scroll=new ScrollerView();scroll.addClass("graph-setting-choices").addClass("tooltip-icon-list");
        scroll.scrollerStyle(st -> st.mode(ScrollerMode.VERTICAL).verticalScrollDisplay(ScrollDisplay.AUTO).horizontalScrollDisplay(ScrollDisplay.NEVER).adaptiveHeight(true).scrollerViewStyle(3).minScrollPixel(25).maxScrollPixel(25));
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
