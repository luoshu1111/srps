package net.luoshu.srps.neoforge.ui;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.path.general.talent.PathAbilityDesign;
import net.minecraft.network.chat.Component;

// 用固定选项调整单个节点的次数、门槛、距离和强度。
public final class PathAbilityNodeSettings {
    private PathAbilityNodeSettings() {}
    public static UIElement create(PathAbilityDesign.Node node,IntConsumer save) {
        var selector=new PathSelector<Integer>();selector.setId("graph-setting-"+node.id());selector.addClass("graph-node-setting");
        selector.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(4).top(48).width(70).height(13));
        selector.selectorStyle(s -> s.maxItemCount(3).closeAfterSelect(true).showOverlay(true));
        selector.setCandidateUIProvider(value -> {
            var label=new Label().setText(value==null?"参数":node.withPreset(value).presetLabel());label.addClass("path-selector-option");return label;
        });
        selector.setCandidates(IntStream.range(0,node.kind().presets().size()).boxed().sorted(java.util.Comparator.comparingDouble(value -> node.withPreset(value).setting())).toList());selector.setSelected(node.preset(),false);
        selector.style(s -> s.tooltips(Component.literal("选择参数"),Component.literal(String.join(" / ",node.kind().presets()))));
        selector.setOnValueChanged(value -> {if(value!=null && value!=node.preset())save.accept(value);});
        selector.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);
        selector.dialog.addClass("graph-node-setting-popup");selector.dialog.style(s -> s.zIndex(450));return selector;
    }
}
