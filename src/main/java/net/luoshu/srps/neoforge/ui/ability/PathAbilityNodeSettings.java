package net.luoshu.srps.neoforge.ui.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.data.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.*;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.*;
import java.util.function.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import it.unimi.dsi.fastutil.floats.FloatConsumer;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.client.NodeMediaPlayback;
import net.luoshu.srps.neoforge.system.path.content.PlayMusicNode;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.loading.FMLEnvironment;

public final class PathAbilityNodeSettings {
    private PathAbilityNodeSettings() {}
    record Choice(String id,Component label,BooleanSupplier selected,Consumer<Runnable> change,Consumer<Button> decorate) {
        Choice(String id,String label,BooleanSupplier selected,Runnable change) {this(id,Texts.component(label),selected,refresh -> {change.run();refresh.run();},button -> {});}
    }
    public static UIElement create(PathAbilityDesign.Node node,ToDoubleFunction<PathAbilityDesign.Node> nodeCost,Consumer<PathAbilityDesign.Node> save,BiConsumer<UIElement,Supplier<PathAbilityDesign.Node>> tooltip) {
        return create(node,null,nodeCost,save,tooltip,null);
    }
    public static UIElement create(PathAbilityDesign.Node node,Player player,ToDoubleFunction<PathAbilityDesign.Node> nodeCost,Consumer<PathAbilityDesign.Node> save,BiConsumer<UIElement,Supplier<PathAbilityDesign.Node>> tooltip, AnchorBindingDialog picker) {
        return create(node,player,nodeCost,save,tooltip,picker,false);
    }
    static UIElement create(PathAbilityDesign.Node node,Player player,ToDoubleFunction<PathAbilityDesign.Node> nodeCost,Consumer<PathAbilityDesign.Node> save,BiConsumer<UIElement,Supplier<PathAbilityDesign.Node>> tooltip, AnchorBindingDialog picker,boolean captureKey) {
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
        boolean[] awaitingKey = {false};
        var apply=new Button().setText(Texts.component("srps.path_ability_node_settings.text_1"));
        apply.setId("graph-setting-confirm-"+node.id());apply.addClass("ability-editor-choice");
        Runnable refreshApply = () -> apply.setActive(!awaitingKey[0] && (player==null || PathNodeUnlocks.available(player,draft[0])));
        var controls = definition.controls(node,player);
        for(var control:controls) {
            if(control instanceof PathGraphNode.Choice choice) {
                var choices = new ArrayList<Choice>();
                for (var entry : choice.options()) {
                    BooleanSupplier selected = () -> entry.selected().test(draft[0]);
                    if (entry instanceof PathGraphNode.ItemBinding binding && picker != null) {
                        choices.add(new Choice(entry.id(),entry.label(),selected,refresh ->
                            picker.open(binding.current().apply(draft[0]), id -> {
                                var next = binding.update().apply(draft[0],id);
                                if (PathNodeUnlocks.available(player,next)) draft[0] = next;
                                refresh.run();
                            }),button -> {}));
                    } else if (entry instanceof PathGraphNode.Option option) {
                        choices.add(new Choice(entry.id(),entry.label(),selected,refresh -> {
                            var next = option.update().apply(draft[0]);
                            if (player==null || PathNodeUnlocks.available(player,next)) draft[0]=next;
                            refresh.run();
                        },button -> {
                            button.addEventListener(UIEvents.TICK,e -> button.setActive(player==null || PathNodeUnlocks.available(player,option.update().apply(draft[0]))));
                            button.addClass("graph-setting-state");tooltip.accept(button,() -> option.update().apply(draft[0]));
                        }));
                    }
                }
                if (!choices.isEmpty()) panel.addChild(optionList(choices,update));
            } else if(control instanceof PathGraphNode.KeyBinding key) {
                value.setDisplay(false);
                var button = controlButton(panel);
                if (FMLEnvironment.dist.isClient() && (player == null || player.level().isClientSide())) {
                    awaitingKey[0] = captureKey;
                    net.luoshu.srps.neoforge.client.ui.NodeKeyCapture.install(button, () -> key.value().applyAsInt(draft[0]),
                        code -> { draft[0] = key.update().apply(draft[0],code); awaitingKey[0] = false; refreshApply.run(); update.run(); },captureKey);
                }
            } else if(control instanceof PathGraphNode.ResourceChoice choice) {
                value.setDisplay(false);
                Button button;
                if (definition instanceof PlayMusicNode music) {
                    var row = new UIElement().addClass("media-sound-row");
                    panel.addChild(row);
                    button = controlButton(row);
                    var preview = new Button().noText();
                    preview.addClasses("path-icon-action","media-preview");
                    preview.style(s -> s.tooltips(Texts.component("srps.media.preview")));
                    row.addChild(preview);
                    if (FMLEnvironment.dist.isClient() && (player == null || player.level().isClientSide())) {
                        PathVisuals.button(preview);
                        PathVisuals.actionIcon(preview,"speaker",() -> 0);
                        preview.setOnClick(e -> { if (e.button == 0) NodeMediaPlayback.preview(music.parameters(draft[0])); });
                    }
                } else button = controlButton(panel);
                if (FMLEnvironment.dist.isClient() && (player == null || player.level().isClientSide())) {
                    Runnable refresh = () -> button.setText(RegistryMediaPicker.caption(choice.kind(),choice.value().apply(draft[0]).id()));
                    refresh.run();
                    button.setOnClick(e -> {
                        if (e.button == 0) RegistryMediaPicker.open(button, choice.kind(), choice.value().apply(draft[0]), selected -> {
                            draft[0] = choice.update().apply(draft[0], selected); refresh.run(); update.run();
                        });
                    });
                }
            } else if(control instanceof PathGraphNode.NumberControl number) {
                panel.addChild(slider(number.id(),number.min(),number.max(),number.step(),(float)number.value().applyAsDouble(node),v -> {
                    var next=number.update().apply(draft[0],v);
                    if(player==null || PathNodeUnlocks.available(player,next))draft[0]=next;update.run();return (float)number.value().applyAsDouble(draft[0]);
                },number.marks(),number.labels()));
            }
        }
        var adjustments = controls.stream().filter(PathGraphNode.Adjustment.class::isInstance).map(PathGraphNode.Adjustment.class::cast).toList();
        if (!adjustments.isEmpty()) adjustments(panel, adjustments, draft, update);
        if(FMLEnvironment.dist.isClient())PathVisuals.button(apply);
        refreshApply.run();
        panel.addEventListener(UIEvents.TICK,e -> refreshApply.run());
        apply.setOnClick(e -> {if(e.button==0 && !awaitingKey[0] && (player==null || PathNodeUnlocks.available(player,draft[0])))save.accept(draft[0]);});
        panel.addChildren(cost,apply);panel.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);update.run();return panel;
    }
    private static Button controlButton(UIElement panel) {
        var button = new Button();
        button.addClass("ability-editor-choice");
        if (FMLEnvironment.dist.isClient()) PathVisuals.button(button);
        panel.addChild(button);
        return button;
    }

    private static void adjustments(UIElement panel, List<PathGraphNode.Adjustment> adjustments, PathAbilityDesign.Node[] draft, Runnable update) {
        var row = new UIElement().addClass("media-adjustments");
        var sliders = new UIElement();
        panel.addChildren(row, sliders);
        for (var adjustment : adjustments) {
            var tab = new Button();
            tab.addClass("graph-setting-choice");
            Runnable label = () -> tab.setText(Texts.component(adjustment.label(), adjustment.value().applyAsInt(draft[0])));
            label.run();
            if (FMLEnvironment.dist.isClient()) PathVisuals.button(tab);
            tab.setOnClick(e -> {
                if (e.button != 0) return;
                boolean close = tab.hasClass("selected-rule");
                row.getChildren().forEach(child -> child.removeClass("selected-rule"));
                sliders.clearAllChildren();
                if (close) return;
                tab.addClass("selected-rule");
                var slider = new Slider.Horizontal();
                slider.addClass("ability-slider");
                slider.setRange(adjustment.min(), adjustment.max());
                slider.sliderStyle(st -> st.sliderStep(1f / (adjustment.max() - adjustment.min())));
                slider.setValue((float)adjustment.value().applyAsInt(draft[0]), false);
                slider.setOnValueChanged(v -> {
                    int next = Math.clamp(Math.round(v), adjustment.min(), adjustment.max());
                    draft[0] = adjustment.update().apply(draft[0], next);
                    slider.setValue((float) next,false);
                    label.run(); update.run();
                });
                sliders.addChild(slider);
            });
            row.addChild(tab);
        }
    }

    static UIElement optionList(List<Choice> choices,Runnable update) {
        var buttons=new ArrayList<Button>();
        Runnable refresh=() -> {
            for(int i=0;i<buttons.size();i++) {
                if(choices.get(i).selected().getAsBoolean())buttons.get(i).addClass("selected-rule");
                else buttons.get(i).removeClass("selected-rule");
            }
        };
        for(var choice:choices) {
            var button=new Button().setText(choice.label());button.setId(choice.id());button.addClass("graph-setting-choice");
            if(FMLEnvironment.dist.isClient())PathVisuals.button(button);
            button.setOnClick(e -> {if(e.button==0) choice.change().accept(() -> {refresh.run();update.run();});});
            choice.decorate().accept(button);buttons.add(button);
        }
        refresh.run();
        var scroll=new ScrollerView();scroll.addClass("graph-setting-choices").addClass("tooltip-icon-list");
        scroll.scrollerStyle(st -> st.mode(ScrollerMode.VERTICAL).verticalScrollDisplay(ScrollDisplay.AUTO).horizontalScrollDisplay(ScrollDisplay.NEVER).adaptiveHeight(true).scrollerViewStyle(3).minScrollPixel(25).maxScrollPixel(25));
        scroll.viewContainer.addClass("graph-setting-grid");scroll.viewContainer.layout(l -> l.widthPercent(100));
        scroll.viewPort.layout(l -> l.paddingAll(3));scroll.viewContainer.addChildren(buttons.toArray(UIElement[]::new));
        scroll.addEventListener(UIEvents.MOUSE_WHEEL,UIEvent::stopPropagation);return scroll;
    }
    private static UIElement slider(String id,float min,float max,float step,float initial,Function<Float,Float> changed,float[] marks,String[] labels) {
        var slider=new Slider.Horizontal();slider.setId(id);slider.addClass("ability-slider");
        if(id.startsWith("graph-tier-slider-"))slider.addClass("motion-tier-slider");
        slider.setRange(min,max);slider.sliderStyle(st -> st.sliderStep(step/(max-min)));
        slider.setValue(initial,false);
        slider.setOnValueChanged(v -> {
            float snapped=Math.clamp(min+Math.round((v-min)/step)*step,min,max);
            slider.setValue(changed.apply(snapped),false);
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
