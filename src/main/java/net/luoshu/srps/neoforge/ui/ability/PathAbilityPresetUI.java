package net.luoshu.srps.neoforge.ui.ability;

import net.luoshu.srps.neoforge.ui.common.PathSelector;
import net.luoshu.srps.neoforge.ui.common.PathUiLayers;

import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import java.util.*;
import net.luoshu.srps.neoforge.client.ui.AbilityPresetClipboard;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityPresets;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

// 使用菜单同步管理预设，以剪贴板分享码导入导出。
public final class PathAbilityPresetUI {
    private PathAbilityPresetUI() {}
    public static UIElement create(Player player,PathType path,String[] message,UIElement root) {
        var panel=new UIElement().setId("ability-presets");
        var dialog=new Dialog() {
            private boolean closing;
            @Override public void close() {
                if(closing)return;
                closing=true;
                try {setDisplay(false);if(isFocused() || isChildFocused())panel.focus();}
                finally {closing=false;}
            }
        };
        dialog.setId("ability-preset-dialog");dialog.setTitle("预设 · "+path.displayName());
        com.lowdragmc.lowdraglib2.gui.util.WindowDragHelper.setDragMove(dialog.overlay,dialog.overlay,
            e -> e.button==0 && PathAbilitySelection.isDragArea(dialog.overlay,e.target),e -> dialog.overlay.adaptPositionToElement(root));
        dialog.allowInteraction().setAutoClose(true).setClickOutsideClose(true);
        dialog.layout(l -> l.left(0).top(0));dialog.style(s -> s.zIndex(PathUiLayers.PRESETS));
        dialog.overlay.layout(l -> l.width(216));dialog.buttonContainer.setDisplay(false);dialog.setDisplay(false);
        var close=new Button().setText("×");close.addClass("preset-control");close.setId("ability-preset-close");close.layout(l -> l.width(16).height(16));
        close.setOnClick(e -> {if(e.button==0)dialog.close();});dialog.titleBar.addChild(close);
        var more=new Button().setText("预设");more.setId("ability-preset-more");
        var controls=new ScrollerView();controls.setId("ability-preset-controls");
        controls.scrollerStyle(s -> s.mode(ScrollerMode.VERTICAL).horizontalScrollDisplay(ScrollDisplay.NEVER).scrollerViewStyle(3));
        controls.viewPort.layout(l -> l.paddingAll(0));controls.viewContainer.layout(l -> l.widthPercent(100).gapAll(7));
        Runnable position=() -> {
            if(!dialog.isDisplayed())return;
            float width=Math.min(216,Math.max(120,root.getSizeWidth()-12));
            var anchor=root.worldToLocalLayoutOffset(more.localToWorld(new org.joml.Vector2f(more.getPositionX()+more.getSizeWidth(),more.getPositionY()+more.getSizeHeight())));
            float left=Math.clamp(anchor.x-width,6,Math.max(6,root.getSizeWidth()-width-6));
            float top=Math.clamp(anchor.y+3,6,Math.max(6,root.getSizeHeight()-dialog.getSizeHeight()-6));
            controls.layout(l -> l.widthPercent(100).height(Math.min(158,Math.max(60,root.getSizeHeight()-54))));
            dialog.overlay.layout(l -> l.width(width));dialog.layout(l -> l.left(left).top(top));
        };
        dialog.addEventListener(UIEvents.LAYOUT_CHANGED,e -> position.run());
        root.addEventListener(UIEvents.LAYOUT_CHANGED,e -> position.run());
        more.setOnClick(e -> {
            if(e.button!=0 || !player.level().isClientSide())return;
            if(dialog.isDisplayed())dialog.close();
            else {dialog.setDisplay(true);position.run();dialog.focus();}
        });
        dialog.addExternalElement(more);
        var saved=new UIElement().addClass("preset-section");
        var count=new Label().setText("我的预设 · 0 / 16");count.addClass("preset-heading");saved.addChild(count);
        var selector=new PathSelector<String>();selector.setId("ability-preset-selector");selector.addClass("preset-selector");
        var selected=new String[]{null};
        var apply=new Button().setText("应用");apply.addClass("preset-primary");
        var export=new Button().setText("复制分享码");
        var delete=new Button().setText("删除");delete.addClass("preset-danger");
        var actions=new Button[]{apply,export,delete};
        for(var button:actions)button.setActive(false);
        selector.setCandidateUIProvider(value -> new Label().setText(value==null?"选择已保存的预设":value).addClass("path-selector-option"));
        selector.selectorStyle(s -> s.maxItemCount(4).closeAfterSelect(true).showOverlay(true));
        selector.dialog.addClass("preset-popup");
        selector.setOnValueChanged(value -> {selected[0]=value;for(var button:actions)button.setActive(value!=null);delete.setText("删除");});
        var list=new Label();list.setId("ability-preset-list");list.setDisplay(false);
        list.bind(DataBindingBuilder.componentS2C(() -> Component.literal(String.join("、",player.getData(SrpsPathData.ABILITY_PRESETS).entries(path).keySet().stream().sorted().toList())))
            .onRemoteSyncReceived(value -> {
                var names=value.getString().isEmpty()?List.<String>of():Arrays.asList(value.getString().split("、"));
                selector.setCandidates(names);
                if(selected[0]==null || !names.contains(selected[0]))selected[0]=names.isEmpty()?null:names.getFirst();
                selector.setSelected(selected[0],false);
                for(var button:actions)button.setActive(selected[0]!=null);
                count.setText("我的预设 · "+names.size()+" / 16");
                delete.setText("删除");
            }).build());
        saved.addChildren(selector,new UIElement().addClass("preset-row").addChildren(apply,export,delete),list);
        var create=new UIElement().addClass("preset-section");
        create.addChild(new Label().setText("保存 / 导入").addClass("preset-heading"));
        var name=new TextField();name.setId("ability-preset-name");name.setAnyString();
        name.textFieldStyle(s -> s.placeholder(Component.literal("预设名称，或粘贴完整分享码")));
        var save=new Button().setText("保存当前");save.addClass("preset-primary");
        var load=new Button().setText("粘贴导入");
        create.addChildren(name,new UIElement().addClass("preset-row").addChildren(save,load),new Label().setText("导入仅保存，点击应用后生效").addClass("preset-hint"));
        var local=new Label();local.setId("ability-preset-feedback");local.addClass("preset-hint");local.setText("选择预设");
        var feedback=new Label();feedback.setDisplay(false);
        feedback.bind(DataBindingBuilder.componentS2C(() -> Component.literal(message[0])).onRemoteSyncReceived(value -> local.setText(value)).build());
        panel.onMessage("preset.operation",tag -> {
            if(!(player instanceof ServerPlayer server))return;
            var response=new CompoundTag();
            try {
                String key=tag.getString("name");
                var op=tag.getString("op");
                if(op.equals("save") || op.equals("import")) {
                    if(key.isBlank()) {
                        var entries=server.getData(SrpsPathData.ABILITY_PRESETS).entries(path);
                        int index=1;while(entries.containsKey("预设"+index))index++;key="预设"+index;
                    }
                }
                PathAbilityPresets.name(key);
                switch(op) {
                    case "save" -> PathAbilityPresets.store(server,path,key,PathAbilityPresets.capture(server,path));
                    case "apply" -> {String nameKey=key;net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityEditHistory.edit(server,path,() -> PathAbilityPresets.apply(server,path,nameKey));}
                    case "delete" -> PathAbilityPresets.delete(server,path,key);
                    case "import" -> PathAbilityPresets.store(server,path,key,PathAbilityPresets.unshare(path,tag.getString("code")));
                    case "export" -> response.putString("code",PathAbilityPresets.share(path,PathAbilityPresets.get(server,path,key)));
                    default -> throw new IllegalArgumentException("未知预设操作");
                }
                if(op.equals("save") || op.equals("import"))response.putString("selected",key);
                message[0]=switch(op) {
                    case "save" -> "已保存："+key;
                    case "apply" -> "已应用："+key;
                    case "delete" -> "已删除："+key;
                    case "import" -> "已导入："+key+"，点击应用即可使用";
                    default -> "分享码已复制，可以发送给朋友";
                };
                response.putString("message",message[0]);
            } catch(IllegalArgumentException error) {message[0]=error.getMessage();response.putString("message",message[0]);}
            panel.sendMessage("preset.result",response);
        });
        panel.onMessage("preset.result",tag -> {
            if(!player.level().isClientSide())return;
            if(tag.contains("code"))AbilityPresetClipboard.copy(tag.getString("code"));
            if(tag.contains("selected")) {
                selected[0]=tag.getString("selected");selector.setSelected(selected[0],false);name.setText("");
                for(var button:actions)button.setActive(true);
            }
            local.setText(tag.getString("message"));
        });
        var buttons=new Button[]{save,apply,delete,export,load};
        String[] operations={"save","apply","delete","export","import"};
        
        for(int i=0;i<buttons.length;i++) {
            var op=operations[i];var button=buttons[i];button.addClass("preset-control");button.setId("ability-preset-"+op);
            button.setOnClick(e -> {
                if(e.button!=0 || !player.level().isClientSide())return;
                if(op.equals("delete") && !delete.text.getText().getString().equals("确认删除")) {
                    delete.setText("确认删除");local.setText("再次点击确认删除："+selected[0]);return;
                }
                delete.setText("删除");
                var tag=new CompoundTag();tag.putString("op",op);
                tag.putString("name",op.equals("save") || op.equals("import")?name.getText().strip():Objects.toString(selected[0],""));
                if(op.equals("import")) {
                    var entered=name.getText().strip();
                    boolean pastedCode=entered.startsWith("SRPS2:");
                    var code=pastedCode?entered:AbilityPresetClipboard.read();
                    if(pastedCode)tag.putString("name","");
                    try {PathAbilityPresets.unshare(path,code);}catch(IllegalArgumentException error) {local.setText(error.getMessage());return;}
                    tag.putString("code",code);
                }
                panel.sendMessage("preset.operation",tag);
            });
        }
        controls.addScrollViewChild(saved);controls.addScrollViewChild(create);controls.addScrollViewChild(local);controls.addScrollViewChild(feedback);
        dialog.addContent(controls);
        if(player.level().isClientSide())net.luoshu.srps.neoforge.client.ui.PathVisuals.frame(dialog.overlay,false);
        root.addChild(dialog);panel.addChild(more);return panel;
    }
}
