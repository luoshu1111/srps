package net.luoshu.srps.neoforge.ui.common;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.ability.EditorIcon;
import net.luoshu.srps.neoforge.ui.ability.PathAbilitySelection;
import net.luoshu.srps.neoforge.system.preset.PresetShareCode;

import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.data.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import java.util.*;
import net.luoshu.srps.neoforge.client.ui.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import com.lowdragmc.lowdraglib2.gui.util.WindowDragHelper;
import org.joml.Vector2f;

public final class PresetPanel {
    private PresetPanel() {}

    public interface Library {
        List<String> names();
        String save(ServerPlayer player, String name, CompoundTag request);
        String importCode(ServerPlayer player, String name, String code);
        String share(ServerPlayer player, String name);
        void delete(ServerPlayer player, String name);
        Apply prepare(ServerPlayer player, String name, CompoundTag response);
        default boolean addDraft(CompoundTag request) { return true; }
        default void receive(CompoundTag response) {}
    }

    @FunctionalInterface
    public interface Apply {
        Optional<String> confirmed(boolean backup, CompoundTag request, CompoundTag response);
    }

    public static UIElement create(Player player, Component[] message, UIElement root, Component title,
                                   int limit, String warningKey, Library library) {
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
        dialog.setId("ability-preset-dialog");dialog.setTitle(Texts.format("srps.path_ability_preset_u_i.text_23", title));
        WindowDragHelper.setDragMove(dialog.overlay,dialog.overlay,
            e -> e.button==0 && PathAbilitySelection.isDragArea(dialog.overlay,e.target),e -> dialog.overlay.adaptPositionToElement(root));
        dialog.allowInteraction().setAutoClose(true).setClickOutsideClose(true);
        dialog.layout(l -> l.left(0).top(0));dialog.style(s -> s.zIndex(PathUiLayers.PRESETS));
        dialog.overlay.layout(l -> l.width(216));dialog.buttonContainer.setDisplay(false);dialog.setDisplay(false);
        var close=new Button().setText("×");close.addClass("preset-control");close.setId("ability-preset-close");close.layout(l -> l.width(16).height(16));
        close.setOnClick(e -> {if(e.button==0)dialog.close();});dialog.titleBar.addChild(close);
        var more=EditorIcon.FOLDER.button("srps.path_ability_preset_u_i.text_22");more.setId("ability-preset-more");
        var controls=new ScrollerView();controls.setId("ability-preset-controls");
        controls.scrollerStyle(s -> s.mode(ScrollerMode.VERTICAL).horizontalScrollDisplay(ScrollDisplay.NEVER).scrollerViewStyle(3));
        controls.viewPort.layout(l -> l.paddingAll(0));controls.viewContainer.layout(l -> l.widthPercent(100).gapAll(7));
        Runnable position=() -> {
            if(!dialog.isDisplayed())return;
            float width=Math.min(216,Math.max(120,root.getSizeWidth()-12));
            var anchor=root.worldToLocalLayoutOffset(more.localToWorld(new Vector2f(more.getPositionX()+more.getSizeWidth(),more.getPositionY()+more.getSizeHeight())));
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
        var count=new Label().setText(Texts.component("srps.preset.count",0,limit));count.addClass("preset-heading");saved.addChild(count);
        var selector=new PathSelector<String>();selector.setId("ability-preset-selector");selector.addClass("preset-selector");
        var selected=new String[]{null};
        var apply=new Button().setText(Texts.component("srps.path_ability_preset_u_i.text_20"));apply.addClass("preset-primary");
        var export=new Button().setText(Texts.component("srps.path_ability_preset_u_i.text_19"));
        var delete=new Button().setText(Texts.component("srps.path_ability_preset_u_i.text_1"));delete.addClass("preset-danger");
        var actions=new Button[]{apply,export,delete};
        for(var button:actions)button.setActive(false);
        var titleKeys=new LinkedHashMap<String,String>();
        selector.setCandidateUIProvider(value -> new Label().setText(value==null?Texts.component("srps.path_ability_preset_u_i.text_18"):PathAbilityPresets.displayName(value,titleKeys.getOrDefault(value,value))).addClass("path-selector-option"));
        selector.selectorStyle(s -> s.maxItemCount(4).closeAfterSelect(true).showOverlay(true));
        selector.dialog.addClass("preset-popup");
        selector.setOnValueChanged(value -> {
            selected[0]=value;
            for(var button:actions)button.setActive(value!=null);
            delete.setActive(value!=null && !PathAbilityPresets.isBuiltin(value));
            delete.setText(Texts.component("srps.path_ability_preset_u_i.text_1"));
        });
        var list=new BindableValue<Tag>(new ListTag());list.setId("ability-preset-list");list.setDisplay(false);
        list.bind(DataBindingBuilder.tagS2C(() -> {
            var entries=new ListTag();
            for(var key:library.names()) {
                var entry=new CompoundTag();
                entry.putString("id",key);
                if(PathAbilityPresets.isBuiltin(key))entry.putString("name",PathAbilityPresets.titleKey(player,key));
                entries.add(entry);
            }
            return entries;
        }).onRemoteSyncReceived(value -> {
                if(!(value instanceof ListTag entries))return;
                titleKeys.clear();
                for(int i=0;i<entries.size();i++) {
                    var entry=entries.getCompound(i);
                    titleKeys.put(entry.getString("id"),entry.getString("name"));
                }
                var names=List.copyOf(titleKeys.keySet());
                selector.setCandidates(names);
                if(selected[0]==null || !names.contains(selected[0]))selected[0]=names.isEmpty()?null:names.getFirst();
                selector.setSelected(selected[0],false);
                for(var button:actions)button.setActive(selected[0]!=null);
                delete.setActive(selected[0]!=null && !PathAbilityPresets.isBuiltin(selected[0]));
                long builtins=names.stream().filter(PathAbilityPresets::isBuiltin).count();
                count.setText(builtins==0?Texts.component("srps.preset.count",names.size(),limit)
                    :Texts.component("srps.reference.library_count",names.size()-builtins,builtins));
                delete.setText(Texts.component("srps.path_ability_preset_u_i.text_1"));
            }).build());
        saved.addChildren(selector,new UIElement().addClass("preset-row").addChildren(apply,export,delete),list);
        var create=new UIElement().addClass("preset-section");
        create.addChild(new Label().setText(Texts.component("srps.path_ability_preset_u_i.text_16")).addClass("preset-heading"));
        var name=new TextField();name.setId("ability-preset-name");name.setAnyString();
        name.textFieldStyle(s -> s.placeholder(Texts.component("srps.path_ability_preset_u_i.text_15")));
        var save=new Button().setText(Texts.component("srps.path_ability_preset_u_i.text_14"));save.addClass("preset-primary");
        var load=new Button().setText(Texts.component("srps.path_ability_preset_u_i.text_13"));
        create.addChildren(name,new UIElement().addClass("preset-row").addChildren(save,load),new Label().setText(Texts.component("srps.path_ability_preset_u_i.text_12")).addClass("preset-hint"));
        var local=new Label();local.setId("ability-preset-feedback");local.addClass("preset-hint");local.setText(Texts.component("srps.path_ability_preset_u_i.text_11"));
        var feedback=new Label();feedback.setDisplay(false);
        feedback.bind(DataBindingBuilder.componentS2C(() -> Texts.component(message[0])).onRemoteSyncReceived(value -> local.setText(value)).build());
        var confirm=new Dialog() {
            @Override public void close() {setDisplay(false);if(dialog.isDisplayed())dialog.focus();}
        };
        confirm.setId("ability-preset-confirm");confirm.addClass("path-confirm-dialog").addClass("danger-dialog");
        confirm.setTitle(Texts.resolve("srps.preset.confirm_title"));
        confirm.setAutoClose(true).setClickOutsideClose(false);confirm.setDisplay(false);
        confirm.style(s -> s.zIndex(PathUiLayers.PRESETS+1));confirm.buttonContainer.setDisplay(false);
        confirm.overlay.layout(l -> l.width(260).maxWidthPercent(94));
        var warning=new Label();warning.addClass("path-confirm-copy");
        warning.textStyle(s -> s.adaptiveHeight(true));
        var pending=new String[]{null};
        var cancel=new Button().setText(Texts.component("srps.path_ability_canvas.text_18"));
        cancel.setId("ability-preset-cancel");
        cancel.setOnClick(e -> {if(e.button==0)confirm.close();});
        var replace=new Button().setText(Texts.component("srps.preset.replace"));
        replace.setId("ability-preset-replace");replace.addClass("preset-danger");
        var backup=new Button().setText(Texts.component("srps.preset.save_and_replace"));
        backup.setId("ability-preset-backup");backup.addClass("preset-primary");
        for(var action:List.of(replace,backup))action.setOnClick(e -> {
            if(e.button!=0 || !player.level().isClientSide() || !confirm.isDisplayed())return;
            var tag=new CompoundTag();tag.putString("op",action==backup?"backup_apply":"apply");
            tag.putString("name",pending[0]);
            if(action==backup && !library.addDraft(tag))return;
            confirm.close();panel.sendMessage("preset.operation",tag);
        });
        confirm.contentContainer.addChildren(warning,new UIElement().addClass("path-confirm-actions").addChildren(cancel,replace,backup));
        dialog.addExternalElement(confirm);
        var prepared=new Apply[1];
        var preparedName=new String[1];
        panel.onMessage("preset.operation",tag -> {
            if(!(player instanceof ServerPlayer server) || !server.isAlive() || server.isSpectator())return;
            var response=new CompoundTag();
            try {
                String key=tag.getString("name");
                var op=tag.getString("op");
                var literal=op.equals("apply") || op.equals("backup_apply")?PathAbilityPresets.displayName(key,PathAbilityPresets.isBuiltin(key)?PathAbilityPresets.titleKey(server,key):key):Component.literal(key);
                message[0]=switch(op) {
                    case "save", "import" -> {
                        var savedName=op.equals("save")?library.save(server,key,tag)
                            :library.importCode(server,key,tag.getString("code"));
                        response.putString("selected",savedName);
                        yield op.equals("save")?Texts.component("srps.path_ability_preset_u_i.text_8",Component.literal(savedName))
                            :Texts.component("srps.path_ability_preset_u_i.text_5",Component.literal(savedName));
                    }
                    case "prepare" -> {
                        prepared[0]=null;
                        prepared[0]=library.prepare(server,key,response);
                        preparedName[0]=key;
                        response.putString("confirm",key);
                        yield message[0];
                    }
                    case "apply", "backup_apply" -> {
                        var target=prepared[0];prepared[0]=null;
                        if(target==null || !key.equals(preparedName[0]))throw Texts.error("srps.preset.selection_changed");
                        var copy=target.confirmed(op.equals("backup_apply"),tag,response);
                        yield copy.isPresent()?Texts.component("srps.preset.saved_and_applied",Component.literal(copy.get()),literal)
                            :Texts.component("srps.path_ability_preset_u_i.text_7",literal);
                    }
                    case "delete" -> {
                        library.delete(server,key);
                        yield Texts.component("srps.path_ability_preset_u_i.text_6",literal);
                    }
                    case "export" -> {
                        response.putString("code",library.share(server,key));
                        yield Texts.component("srps.path_ability_preset_u_i.text_4");
                    }
                    default -> throw Texts.error("srps.path_ability_preset_u_i.text_9");
                };
            } catch(IllegalArgumentException error) {message[0]=Texts.component(Texts.message(error));}
            response.putString("message",Component.Serializer.toJson(message[0],player.registryAccess()));
            panel.sendMessage("preset.result",response);
        });
        panel.onMessage("preset.result",tag -> {
            if(!player.level().isClientSide())return;
            library.receive(tag);
            if(tag.contains("message"))local.setText(Component.Serializer.fromJson(tag.getString("message"),player.registryAccess()));
            if(tag.contains("confirm") && dialog.isDisplayed() && tag.getString("confirm").equals(selected[0])) {
                pending[0]=selected[0];
                var prompt=Texts.component(warningKey,PathAbilityPresets.displayName(pending[0],titleKeys.getOrDefault(pending[0],pending[0])));
                if(tag.getInt("nodes")!=0 || tag.getInt("rules")!=0)
                    prompt.append("\n").append(Texts.component("srps.preset.partial_load",tag.getInt("nodes"),tag.getInt("edges"),tag.getInt("rules")));
                warning.setText(prompt);
                confirm.setDisplay(true);confirm.focus();
            }
            if(tag.contains("code"))AbilityPresetClipboard.copy(tag.getString("code"));
            if(tag.contains("selected")) {
                selected[0]=tag.getString("selected");selector.setSelected(selected[0],false);name.setText("");
                for(var button:actions)button.setActive(true);
            }

        });
        var buttons=new Button[]{save,apply,delete,export,load};
        String[] operations={"save","apply","delete","export","import"};

        for(int i=0;i<buttons.length;i++) {
            var op=operations[i];var button=buttons[i];button.addClass("preset-control");button.setId("ability-preset-"+op);
            button.setOnClick(e -> {
                if(e.button!=0 || !player.level().isClientSide())return;
                if(op.equals("delete") && !delete.text.getText().getString().equals(Texts.resolve("srps.path_ability_preset_u_i.text_3"))) {
                    delete.setText(Texts.component("srps.path_ability_preset_u_i.text_3"));local.setText(Texts.component("srps.path_ability_preset_u_i.text_2", Component.literal(selected[0])));return;
                }
                delete.setText(Texts.component("srps.path_ability_preset_u_i.text_1"));
                var tag=new CompoundTag();tag.putString("op",op.equals("apply")?"prepare":op);
                tag.putString("name",op.equals("save") || op.equals("import")?name.getText().strip():Objects.toString(selected[0],""));
                if(op.equals("save") && !library.addDraft(tag))return;
                if(op.equals("import")) {
                    var entered=name.getText().strip();
                    boolean pastedCode=entered.startsWith(PresetShareCode.PREFIX);
                    var code=pastedCode?entered:AbilityPresetClipboard.read();
                    if(pastedCode)tag.putString("name","");
                    if(code.length()>PresetShareCode.MAX_LENGTH) {local.setText(Texts.component("srps.path_ability_presets.text_9"));return;}
                    tag.putString("code",code);
                }
                panel.sendMessage("preset.operation",tag);
            });
        }
        controls.addScrollViewChild(saved);controls.addScrollViewChild(create);controls.addScrollViewChild(local);controls.addScrollViewChild(feedback);
        dialog.addContent(controls);
        if(player.level().isClientSide())PathVisuals.frame(dialog.overlay,false);
        root.addChildren(dialog,confirm);panel.addChild(more);return panel;
    }
}
