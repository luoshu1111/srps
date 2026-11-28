package net.luoshu.srps.neoforge.ui.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.ui.common.*;

import net.luoshu.srps.neoforge.system.path.general.ability.*;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.*;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.*;
import java.util.function.Supplier;
import net.luoshu.srps.neoforge.client.ui.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector2f;
import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;

public final class PathAbilityCanvas extends GraphView {
    private final Player player;
    private final PathType path;
    private final Component[] message;
    private final CompoundTag snapshot;
    final boolean referencePreview;
    private final Card detector=new Card();
    private final UIElement editor=new UIElement();
    private final Label editorTitle=new Label(),editorHint=new Label();
    private PathAbilityRule.Trigger<?> draftTrigger=SrpsTriggers.NONE;
    private PathAbilityRule.Trigger.Instance<?> draftSource=SrpsTriggers.NONE.instantiate();
    private final Map<PathAbilityDesign.Kind,PathAbilityRule.Condition> draftModifiers=new LinkedHashMap<>();
    private int editingSlot=-1,visibleSlots;
    private boolean addingTrigger, savingTrigger;
    private Button applyRule;
    private final UIElement triggerPanel=new UIElement(),conditionPanel=new UIElement(),conditionSettings=new UIElement(),ruleActions=new UIElement();
    private final UIElement triggerOptions=new UIElement();
    private final Map<PathAbilityRule.Trigger<?>,Button> triggerChoices=new LinkedHashMap<>();
    private final Map<PathAbilityDesign.Kind,Button> modifierChoices=new LinkedHashMap<>();
    private UIElement editorAnchor;
    private int editorPlacementTicks;
    private final List<UIElement> socketRows=new ArrayList<>();
    private final UIElement[] referencePorts=new UIElement[5];
    private final Map<UIElement,Supplier<AbilityNodeTooltip.Content>> ruleTooltips=new IdentityHashMap<>();
    private final Label localHint=new Label();
    private int pendingSlot=-1;
    private String pendingNode;
    private String rejectedFrom,rejectedTo;
    private long rejectedUntil;
    private String selectedSource;
    private PathAbilityGraphEditor graphEditor;
    private float pointerX,pointerY;
    private boolean wireMoved;
    private boolean initialized;
    private record Move(Card card,float x,float y) {}
    record Connection(String node) {}
    private static final class Card {
        final UIElement element=new UIElement();
        float x,y;
        boolean moved;
    }
    public PathAbilityCanvas(Player player,PathType path,Component[] message) {
        this(player,path,message,null);
    }
    public PathAbilityCanvas(Player player,PathType path,Component[] message,CompoundTag snapshot) {
        this(player,path,message,snapshot,null);
    }
    public static PathAbilityCanvas reference(Player player,PathReferencePreset preset) {
        return new PathAbilityCanvas(player,preset.path,new Component[]{Component.empty()},null,preset.snapshot);
    }
    private PathAbilityCanvas(Player player,PathType path,Component[] message,CompoundTag snapshot,PathAbilityPresets.Snapshot reference) {
        this.referencePreview=reference!=null;
        this.player=player;this.path=path;this.message=message;this.snapshot=snapshot;localHint.setText("");
        setId("ability-canvas");addClass("ability-canvas");
        graphViewStyle(s -> s.allowPan(true).allowZoom(true).minScale(.35f).maxScale(1.5f));
        contentRoot.setAllowHitTest(false);contentRoot.layout(l -> l.width(1800).height(1400));
        if(snapshot!=null || referencePreview)graphViewStyle(s -> s.allowPan(false).allowZoom(false).minScale(.01f));
        if(!referencePreview && !PathAbilitySources.supported(path)) {
            message[0]=Texts.component("srps.path_ability_canvas.text_25");
            var notice=new Label().setText(Texts.component("srps.path_ability_canvas.text_24")).addClass("ability-local-hint");
            notice.setAllowHitTest(false);notice.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(12).top(12));
            addChild(notice);
            if(snapshot!=null)freeze(this);
            if(player.level().isClientSide())PathVisuals.frame(this,false);
            return;
        }
        if(snapshot==null && !referencePreview)onMessage("ability.rule",tag -> {
            if(!(player instanceof ServerPlayer server))return;
            boolean applied=false;
            try {
                var rule=PathAbilityRule.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("rule")).getOrThrow(IllegalArgumentException::new);
                PathAbilityEditHistory.edit(server,path,() -> PathAbilitySources.configureRule(server,path,tag.getInt("slot"),rule));message[0]=Texts.component("srps.path_ability_canvas.text_23");
                applied=true;
            } catch(IllegalArgumentException exception) {message[0]=Texts.component(Texts.message(exception));}
            if(tag.getBoolean("from_add")) {
                var result=new CompoundTag();
                result.putInt("slot",tag.getInt("slot"));result.putBoolean("applied",applied);
                if(!applied)result.putString("error",Component.Serializer.toJson(message[0],player.registryAccess()));
                sendMessage("ability.rule.result",result);
            }
        });
        if(snapshot==null && !referencePreview)onMessage("ability.rule.result",tag -> {
            if(!player.level().isClientSide() || !savingTrigger)return;
            savingTrigger=false;refreshApplyButton();
            if(!addingTrigger || editingSlot!=tag.getInt("slot"))return;
            if(tag.getBoolean("applied")) {
                selectedSource=PathAbilityDesign.rootId(editingSlot);
                closeEditor();
                placementHint("srps.editor.add_first_node");
            } else {
                editorHint.setText(Component.Serializer.fromJson(tag.getString("error"),player.registryAccess()));
                editorHint.setDisplay(true);
            }
        });
        var wires=new UIElement() {
            @Override protected boolean isInsideTheScissorView(GUIContext context) {return true;}
        };wires.setId("ability-wire-layer");wires.setAllowHitTest(false);
        wires.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(1800).height(1400));
        addContentChild(wires);
        if(player.level().isClientSide())wires.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            if(graphEditor!=null)graphEditor.drawWires(g,x,y);
            if(rejectedUntil>System.currentTimeMillis()) {
                var from=portPosition(rejectedFrom,true);var to=portPosition(rejectedTo,false);
                if(from!=null && to!=null)PathVisuals.curve(g,x+from.x,y+from.y,x+to.x,y+to.y,0xFFFF6464);
            }
            if(pendingNode!=null) {
                var from=portPosition(pendingNode,true);
                if(from!=null)PathVisuals.curve(g,x+from.x,y+from.y,x+pointerX,y+pointerY,graphEditor.wireColor(pendingNode,pointerX,pointerY));
            }
        });
        if(referencePreview)buildReferenceDetector(reference.rules());else buildDetector();
        if(snapshot!=null || referencePreview) {
            var graph=referencePreview?reference.graph():PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,snapshot.getCompound("graph")).getOrThrow();
            graphEditor=new PathAbilityGraphEditor(this,player,path,message,snapshot,graph);
            freeze(this);
            if(!referencePreview)PathUiSupport.decorateButtons(this);
            PathVisuals.frame(this,false);
            return;
        }
        buildEditor();
        graphEditor=new PathAbilityGraphEditor(this,player,path,message);
        localHint.setId("ability-local-hint");localHint.addClass("ability-local-hint");
        if(player.level().isClientSide()) {
            Component[] shortcut = {localHint.getText()};
            PathKeyHints.refreshWithTheme(localHint, () -> {
                if (!localHint.getText().equals(shortcut[0])) return;
                shortcut[0] = Texts.component("srps.path_ability_canvas.text_22", PathKeyHints.control());
                localHint.setText(shortcut[0]);
            });
        }
        localHint.setAllowHitTest(false);
        addChild(localHint);

        if(player.level().isClientSide())PathVisuals.frame(this,false);
    }
    private void freeze(UIElement element) {
        element.setAllowHitTest(false);element.setFocusable(false);
        for(var child:element.getChildren())freeze(child);
    }
    @Override public void screenTick() {if(snapshot==null && !referencePreview)super.screenTick();}
    private PathAbilityRule installedRule(int slot) {
        if(snapshot==null)return PathAbilitySources.rule(player,path,slot);
        var slots=snapshot.getList("slots",Tag.TAG_COMPOUND);
        return slot<slots.size()?PathAbilityRule.CODEC.parse(NbtOps.INSTANCE,slots.getCompound(slot).getCompound("rule")).getOrThrow():PathAbilityRule.DEFAULT;
    }
    private void buildEditor() {
        editor.setId("ability-link-editor");editor.addClass("ability-link-editor");editor.setDisplay(false);
        editor.style(s -> s.zIndex(PathUiLayers.LINK_EDITOR));
        editor.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(8).top(8).width(220));
        editorTitle.setId("ability-editor-title");editorTitle.addClass("ability-editor-title");editor.addChild(editorTitle);
        triggerPanel.addClass("ability-icon-row").addClass("tooltip-icon-list");
        for(var trigger:PathAbilityRule.Trigger.availableTypes()) {
            if(!trigger.available(path))continue;
            if(triggerChoices.keySet().stream().anyMatch(t -> t.group().equals(trigger.group())))continue;
            var choice=new Button().setText("");choice.setId("ability-trigger-"+trigger.elementId());choice.addClass("ability-rule-choice");
            choice.style(st -> st.tooltips(Texts.component(trigger.group().label())));
            choice.setOnClick(e -> {if(e.button==0) {
                if(!draftTrigger.group().equals(trigger.group())) {draftTrigger=trigger;draftSource=trigger.instantiate();}
                refreshTriggerOptions();refreshRuleChoices();
            }});
            triggerChoices.put(trigger,choice);
            ruleTooltips.put(choice,() -> triggerTooltip(draftTrigger.group().equals(trigger.group())?draftTrigger:trigger,editingSlot,true));
            if(player.level().isClientSide())PathVisuals.abilityRuleIcon(choice,trigger);
            triggerPanel.addChild(choice);
        }
        editor.addChild(triggerPanel);
        triggerOptions.setDisplay(false);editor.addChild(triggerOptions);
        conditionPanel.addClass("tooltip-icon-list");
        conditionPanel.addChild(new Label().setText(Texts.component("srps.path_ability_canvas.text_21")).addClass("ability-editor-caption"));
        var values=PathAbilityRule.Condition.availableTypes().toArray(PathAbilityDesign.Kind[]::new);
        for(int i=0;i<values.length;i+=6) {
            var row=new UIElement().addClass("ability-icon-row");
            for(int j=i;j<Math.min(i+6,values.length);j++) {
                var modifier=values[j];var button=new Button();button.setId("ability-link-modifier-"+modifier.elementId());button.addClass("ability-rule-choice");
                button.setText("");
                button.setOnClick(e -> {
                    if(e.button!=0)return;
                    openConditionSettings(modifier);
                });
                modifierChoices.put(modifier,button);
                ruleTooltips.put(button,() -> conditionTooltip(draftModifiers.getOrDefault(modifier,new PathAbilityRule.Condition(modifier)),draftTrigger.available(path),false));
                button.style(st -> st.tooltips(Texts.component(modifier.label())));button.addClass("ability-rule-choice");if(player.level().isClientSide())PathVisuals.abilityRuleIcon(button,modifier);fixedText(button);row.addChild(button);
            }
            conditionPanel.addChild(row);
        }
        editor.addChild(conditionPanel);
        conditionSettings.setId("ability-condition-settings");conditionSettings.addClass("ability-condition-settings");conditionSettings.setDisplay(false);editor.addChild(conditionSettings);
        editor.addEventListener(UIEvents.TICK,e -> refreshRuleChoices());
        dragPopup(editorTitle,editor,"ability-editor");
        editor.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);
        editor.addEventListener(UIEvents.LAYOUT_CHANGED,e -> {
            if(editorPlacementTicks>0) {
                editorPlacementTicks--;
                clampPopup(editor);
            }
        });
        if(player.level().isClientSide())PathVisuals.frame(editor,false);
        editorHint.addClass("ability-editor-hint");editorHint.setDisplay(false);editor.addChild(editorHint);
        var actions=ruleActions.addClass("ability-editor-row");
        applyRule=new Button().setText(Texts.component("srps.path_ability_canvas.text_20"));
        applyRule.setId("ability-link-confirm");applyRule.addClass("ability-editor-choice");
        applyRule.setOnClick(e -> {if(e.button==0)submitConnection();});fixedText(applyRule);
        var cancel=new Button().setText(Texts.component("srps.path_ability_canvas.text_18"));cancel.setId("ability-link-cancel");cancel.addClass("ability-editor-choice");
        cancel.setOnClick(e -> {if(e.button==0)closeEditor();});fixedText(cancel);
        actions.addChildren(applyRule,cancel);editor.addChild(actions);addChild(editor);
    }
    private void refreshApplyButton() {
        applyRule.setActive(!savingTrigger && (!addingTrigger || draftTrigger!=SrpsTriggers.NONE));
    }
    private void refreshRuleChoices() {
        if(editingSlot<0)return;
        refreshApplyButton();
        var modifiers=List.copyOf(draftModifiers.values());
        for(var entry:triggerChoices.entrySet()) {
            var choice=entry.getValue();
            if(draftTrigger.group().equals(entry.getKey().group()))choice.addClass("selected-rule");else choice.removeClass("selected-rule");
            choice.setDisplay(entry.getKey().groupChoices().stream().anyMatch(t -> validDraft(t,modifiers)));
        }
        for(var entry:modifierChoices.entrySet()) {
            var modifier=entry.getKey();var choice=entry.getValue();
            boolean selected=draftModifiers.containsKey(modifier);
            if(selected)choice.addClass("selected-rule");else choice.removeClass("selected-rule");
            var next=new ArrayList<>(modifiers);if(!next.removeIf(c -> c.kind()==modifier))next.add(new PathAbilityRule.Condition(modifier));
            choice.setDisplay(selected || validDraft(draftTrigger,next));
        }
    }
    private void openConditionSettings(PathAbilityDesign.Kind kind) {
        var condition=draftModifiers.getOrDefault(kind,new PathAbilityRule.Condition(kind));
        conditionSettings.clearAllChildren();
        conditionSettings.addChild(new Label().setText(kind.label()).addClass("ability-editor-caption"));
        conditionSettings.addChild(PathAbilityNodeSettings.create(condition.node(),player,node -> 0,node -> {
            draftModifiers.put(kind,new PathAbilityRule.Condition(node));closeConditionSettings();refreshRuleChoices();
        },(button,preview) -> ruleTooltips.put(button,() -> conditionTooltip(new PathAbilityRule.Condition(preview.get()),draftTrigger.available(path),false)),
            null,!draftModifiers.containsKey(kind)));
        var actions=new UIElement().addClass("ability-editor-row");
        var remove=new Button().setText(Texts.component("srps.path_ability_canvas.text_19"));remove.addClass("ability-editor-choice");
        remove.setId("ability-condition-remove");remove.setDisplay(draftModifiers.containsKey(kind));
        remove.setOnClick(e -> {if(e.button==0) {draftModifiers.remove(kind);closeConditionSettings();refreshRuleChoices();}});fixedText(remove);
        var cancel=new Button().setText(Texts.component("srps.path_ability_canvas.text_18"));cancel.addClass("ability-editor-choice");cancel.setId("ability-condition-cancel");
        cancel.setOnClick(e -> {if(e.button==0)closeConditionSettings();});fixedText(cancel);
        if(player.level().isClientSide()) {PathVisuals.button(remove);PathVisuals.button(cancel);}
        actions.addChildren(remove,cancel);conditionSettings.addChild(actions);
        conditionPanel.setDisplay(false);ruleActions.setDisplay(false);conditionSettings.setDisplay(true);editorPlacementTicks=3;
        if(player.level().isClientSide())SrpsSounds.playNodeAction(player);
    }
    private void refreshTriggerOptions() {
        triggerOptions.clearAllChildren();
        var options=draftTrigger.groupChoices().stream().filter(t -> t.available(path)).toList();
        triggerOptions.setDisplay(triggerPanel.isDisplayed() && options.size()>1);
        if(options.size()<2)return;
        triggerOptions.addChild(PathAbilityNodeSettings.optionList(options.stream().map(t -> new PathAbilityNodeSettings.Choice(
            "ability-trigger-option-"+t.elementId(),t.displayName(),() -> draftTrigger==t,() -> {
                if(validDraft(t,List.copyOf(draftModifiers.values()))) {draftTrigger=t;draftSource=t.instantiate();}
            })).toList(),this::refreshRuleChoices));
        editorPlacementTicks=3;
    }
    private void closeConditionSettings() {
        conditionSettings.setDisplay(false);conditionSettings.clearAllChildren();conditionPanel.setDisplay(true);ruleActions.setDisplay(true);
    }
    private boolean validDraft(PathAbilityRule.Trigger<?> trigger,List<PathAbilityRule.Condition> modifiers) {
        try {return editingSlot>=0 && PathAbilityCircuits.canConfigureRule(player,path,editingSlot,new PathAbilityRule(trigger==draftTrigger?draftSource:trigger.instantiate(),modifiers));}
        catch(IllegalArgumentException exception) {return false;}
    }
    private void openEditor(int slot) {
        if(slot<0 || slot>=visibleSlots)return;
        editorAnchor=null;editingSlot=slot;pendingSlot=-1;pendingNode=null;
        var rule=PathAbilitySources.rule(player,path,slot);
        draftTrigger=rule.trigger();draftSource=rule.source();draftModifiers.clear();rule.modifiers().forEach(c -> draftModifiers.put(c.kind(),c));
        closeConditionSettings();
        refreshTriggerOptions();
        refreshRuleChoices();editorHint.setDisplay(false);editor.setDisplay(true);localHint.setDisplay(false);
        editorPlacementTicks=3;
    }
    private void toggleRuleEditor(int slot,UIElement anchor,boolean trigger) {
        if(editor.isDisplayed() && editingSlot==slot && editorAnchor==anchor) {closeEditor();return;}
        if(!editor.isDisplayed() || editingSlot!=slot)openEditor(slot);
        addingTrigger=false;refreshApplyButton();
        editorAnchor=anchor;
        closeConditionSettings();
        triggerPanel.setDisplay(trigger);conditionPanel.setDisplay(!trigger);
        refreshTriggerOptions();
        editorTitle.setText(Texts.component("srps.path_ability_canvas.text_17", (slot+1), (trigger?"srps.path_ability_canvas.text_16":"srps.path_ability_canvas.text_15")));
        var position=new Vector2f((detector.x+(trigger?26:92)-getOffsetX())*getScale(),(detector.y+47+slot*28-getOffsetY())*getScale());
        editor.layout(l -> l.left(position.x+6).top(Math.max(0,position.y)));
        editorPlacementTicks=3;
    }
    private void buildRuleSlots(Button button,int slot,boolean trigger) {
        for(int index=0;index<(trigger?1:3);index++) {
            final int cell=index;
            var socket=new UIElement().addClass("ability-rule-socket");
            socket.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(trigger?0:cell*20).top(0));
            button.addChild(socket);
            ruleTooltips.put(socket,() -> {
                var installed=installedRule(slot);
                boolean draft=editor.isDisplayed() && editingSlot==slot;
                if(trigger)return triggerTooltip(draft?draftTrigger:installed.trigger(),slot,draft);
                boolean active=(draft?draftTrigger:installed.trigger()).available(path);
                var modifiers=draft?List.copyOf(draftModifiers.values()):installed.modifiers();
                boolean used=active && modifiers.equals(installed.modifiers()) && (!draft || draftTrigger==installed.trigger())
                    && (cell+1<installed.modifiers().size() || AbilityParameterFeedback.usesTrigger(PathAbilityCircuits.graph(player,path),PathAbilityDesign.rootId(slot),installed.trigger()));
                return cell<modifiers.size()?conditionTooltip(modifiers.get(cell),active,used):
                    new AbilityNodeTooltip.Content("srps.path_ability_canvas.text_14","srps.path_ability_canvas.text_13",AbilityParameterFeedback.providedParameters(false,"srps.parameter.flow"),AbilityParameterFeedback.parameters(active,"srps.parameter.flow"),List.of());
            });
            if(!player.level().isClientSide())continue;
            PathUiSkin.applyFrame(PathUiSkin.Surface.PANEL_FRAME,socket,new ColorBorderTexture(1,0xFF596B79));
            var icons=new ArrayList<UIElement>();
            int count=trigger?PathAbilityRule.Trigger.values().length:PathAbilityRule.Condition.availableTypes().size();
            for(int value=0;value<count;value++) {
                var icon=new UIElement();icon.setAllowHitTest(false);icon.layout(l -> l.width(18).height(18));
                if(trigger)PathVisuals.abilityRuleIcon(icon,PathAbilityRule.Trigger.values()[value]);
                else PathVisuals.abilityRuleIcon(icon,PathAbilityRule.Condition.availableTypes().get(value));
                icon.setDisplay(false);socket.addChild(icon);icons.add(icon);
            }
            Runnable update=() -> {
                var installed=installedRule(slot);
                boolean draft=editor.isDisplayed() && editingSlot==slot;
                var modifiers=draft?List.copyOf(draftModifiers.values()):installed.modifiers();
                int selected=trigger?(draft?draftTrigger:installed.trigger()).ordinal():cell<modifiers.size()?PathAbilityRule.Condition.availableTypes().indexOf(modifiers.get(cell).kind()):-1;
                if(trigger && !PathAbilityRule.Trigger.availableTypes().contains(draft?draftTrigger:installed.trigger()))selected=-1;
                for(int i=0;i<icons.size();i++)icons.get(i).setDisplay(i==selected);
            };
            update.run();
            if(snapshot==null)socket.addEventListener(UIEvents.TICK,e -> update.run());
        }
    }
    AbilityNodeTooltip.Content ruleTooltip(UIElement element) {
        var source=ruleTooltips.get(element);return source==null?null:source.get();
    }
    private AbilityNodeTooltip.Content triggerTooltip(PathAbilityRule.Trigger<?> trigger,int slot,boolean draft) {
        var installed=slot<0?PathAbilityRule.DEFAULT:PathAbilitySources.rule(player,path,slot);
        var shown=draft && trigger==draftTrigger?new PathAbilityRule(draftSource,List.copyOf(draftModifiers.values())):
            installed.trigger()==trigger?installed:new PathAbilityRule(trigger,List.of());
        var provided=AbilityParameterFeedback.triggerParameters(PathAbilityCircuits.graph(player,path),PathAbilityDesign.rootId(slot),shown,slot>=0 && shown.equals(installed),path);
        return new AbilityNodeTooltip.Content(trigger.displayName(),trigger.summary(),provided,List.of(),trigger.details());
    }

    private AbilityNodeTooltip.Content conditionTooltip(PathAbilityRule.Condition modifier,boolean active,boolean used) {
        var required=new ArrayList<>(AbilityParameterFeedback.parameters(active,"srps.parameter.flow"));
        required.addAll(AbilityParameterFeedback.pathRequirements(path,modifier.node(),active));
        return new AbilityNodeTooltip.Content(modifier.displayName(),modifier.kind().definition().summary(modifier.node()),AbilityParameterFeedback.providedParameters(used,"srps.parameter.flow"),required,
            modifier.kind().definition().details(modifier.node()),"srps.path_ability_canvas.text_11","",0xFFD5E7EF);
    }
    private void submitConnection() {
        if(editingSlot<0 || savingTrigger || addingTrigger && draftTrigger==SrpsTriggers.NONE)return;
        try {
            var tag=new CompoundTag();tag.putInt("slot",editingSlot);
            tag.put("rule",PathAbilityRule.CODEC.encodeStart(NbtOps.INSTANCE,new PathAbilityRule(draftSource,List.copyOf(draftModifiers.values()))).getOrThrow());
            if(addingTrigger) {tag.putBoolean("from_add",true);savingTrigger=true;refreshApplyButton();}
            sendMessage("ability.rule",tag);
            if(!addingTrigger)closeEditor();
        } catch(IllegalArgumentException exception) {
            savingTrigger=false;refreshApplyButton();
            editorHint.setText(Texts.message(exception));editorHint.setDisplay(true);
        }
    }
    private void closeEditor() {addingTrigger=false;editor.setDisplay(false);closeConditionSettings();editingSlot=-1;localHint.setDisplay(true);}
    private void buildReferenceDetector(List<PathAbilityRule> rules) {
        var box=detector.element;
        box.setId("detector-card");box.addClass("ability-detector-card").addClass("reference-detector");
        box.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(35).top(35).width(198));
        box.addChild(new Label().setText(Texts.component("srps.path_ability_canvas.text_10",path.displayName())).addClass("ability-node-heading"));
        for(int slot=0;slot<referencePorts.length;slot++) {
            var rule=rules.get(slot);
            if(rule.trigger()==SrpsTriggers.NONE)continue;
            var row=new UIElement().addClass("reference-interface");
            row.setId("ability-interface-row-"+slot);
            var triggerName=Texts.component(rule.trigger().displayName());
            if(rule.source().parameters() instanceof PathAbilityRule.ChangeDirection direction)
                triggerName.append(" · ").append(Texts.component(direction==PathAbilityRule.ChangeDirection.POSITIVE?
                    "srps.reference.health_increase":"srps.reference.health_decrease"));
            row.addChild(referenceEntry(rule.trigger().icon(),triggerName));
            for(var condition:rule.modifiers()) {
                var node=condition.node();
                var text=Texts.component(node.kind().label());
                var setting=PathAbilityGraphEditor.referenceSetting(node,player);
                if(!setting.getString().isEmpty())text.append(" · ").append(setting);
                row.addChild(referenceEntry(node.kind().definition().icon(),text));
            }
            var port=new Button().setText("");port.addClass("ability-port");
            port.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).right(1).top(4).width(10).height(10));
            referencePorts[slot]=port;row.addChild(port);box.addChild(row);
        }
        addContentChild(box);PathVisuals.frame(box,false);
    }
    private UIElement referenceEntry(net.minecraft.resources.ResourceLocation texture,Component text) {
        var entry=new UIElement().addClass("reference-rule");
        var socket=new UIElement().addClass("ability-rule-socket");
        var icon=new UIElement().layout(l -> l.width(18).height(18));
        PathVisuals.pixelIcon(icon,texture,0);socket.addChild(icon);
        var caption=new Label().setText(text);
        caption.addClass("ability-node-note").addClass("reference-rule-caption");
        caption.textStyle(style -> style.adaptiveHeight(true));
        entry.addChildren(socket,caption);
        return entry;
    }
    private void buildDetector() {
        detector.x=35;detector.y=35;
        var box=detector.element;box.setId("detector-card");box.addClass("ability-detector-card");
        box.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(detector.x).top(detector.y).width(198).height(72));
        var title=new Label();title.setId("detector-header");title.addClass("ability-node-heading");
        title.setText(Texts.component("srps.path_ability_canvas.text_10", path.displayName()));movable(box,detector);box.addChild(title);
        var note=new Label();note.addClass("ability-node-note");
        note.setText(Texts.component("srps.path_ability_canvas.text_8"));
        box.addChild(note);
        var next=new Label();next.setId("ability-next-interface");next.addClass("ability-node-note");box.addChild(next);
        next.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(8).top(48).width(180).height(14));
        if(snapshot==null)next.bind(DataBindingBuilder.componentS2C(() -> Texts.component(PathInterfaceGrowth.nextDescription(player,path))).build());
        else if(snapshot.contains("next"))next.setText(Component.Serializer.fromJson(snapshot.getString("next"),player.registryAccess()));
        for(int i=0;i<5;i++) {
            final int slot=i;
            var row=new UIElement().addClass("tooltip-icon-list");row.setId("ability-interface-row-"+slot);row.setDisplay(false);socketRows.add(row);
            row.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(47+slot*28).width(198).height(22));
            var button=new Button();button.setId("ability-interface-"+slot);button.addClass("ability-interface");
            button.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(8).top(0).width(18).height(18));
            button.setText("");button.style(st -> st.tooltips(Texts.component("srps.path_ability_canvas.text_7")));button.setOnClick(e -> {if(e.button==0) {toggleRuleEditor(slot,button,true);}});fixedText(button);row.addChild(button);
            var conditions=new Button().setText("");conditions.setId("ability-conditions-"+slot);conditions.addClass("ability-interface");conditions.style(st -> st.tooltips(Texts.component("srps.path_ability_canvas.text_6")));
            conditions.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(34).top(0).width(58).height(18));
            conditions.setOnClick(e -> {if(e.button==0) {toggleRuleEditor(slot,conditions,false);}});fixedText(conditions);row.addChild(conditions);buildRuleSlots(button,slot,true);buildRuleSlots(conditions,slot,false);
            var unlink=snapshot==null?PathUiSupport.action(player,"×",p -> PathAbilityEditHistory.edit(p,path,() -> PathAbilitySources.resetSource(p,path,slot)),message):new Button().setText("×");unlink.setId("ability-unlink-"+slot);
            unlink.addClass("ability-unlink");unlink.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(166).top(0).width(16).height(16));fixedText(unlink);row.addChild(unlink);
            var port=new Button().setText("");port.setId("ability-port-"+slot);port.addClass("ability-port");
            port.addEventListener(UIEvents.TICK,e -> {if(PathAbilityDesign.rootId(slot).equals(selectedSource))port.addClass("selected-source");else port.removeClass("selected-source");});
            var budget=new Label();budget.setId("ability-budget-"+slot);budget.addClass("ability-interface-budget");budget.setAllowHitTest(false);
            budget.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(100).top(0).width(58).height(18));
            Runnable updateBudget=() -> {
                String id=PathAbilityDesign.rootId(slot);
                var saved=snapshot==null?null:snapshot.getList("slots",Tag.TAG_COMPOUND).getCompound(slot);
                int capacity=saved==null?PathInterfaceGrowth.capacity(player,path,slot):saved.getInt("capacity");
                double remaining=saved==null?PathAbilityCircuits.remaining(player,path,id):saved.getDouble("remaining");
                int color=remaining<0?0xFF6464:remaining==0?0x72D69A:remaining<4?0xFFD36B:0xD5E7EF;
                String progress=PathAbilityDesign.Node.number(capacity-remaining)+"/"+capacity;
                var text=Texts.component(progress);
                if(remaining<4)text.withStyle(style -> style.withColor(color));
                budget.setText(text);
                port.style(st -> st.tooltips(Texts.component("srps.path_ability_canvas.text_5", (slot+1)),Texts.component(progress),Texts.component("srps.path_ability_canvas.text_4")));
            };
            updateBudget.run();
            if(snapshot==null)budget.addEventListener(UIEvents.TICK,e -> updateBudget.run());
            row.addChild(budget);
            port.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(184).top(2).width(10).height(10));
            port.addEventListener(UIEvents.MOUSE_DOWN,e -> {
                if(e.button==1) {graphEditor.disconnectPort(PathAbilityDesign.rootId(slot),true,e);return;}
                if(e.button!=0 || slot>=visibleSlots)return;e.stopPropagation();graphEditor.closePalette();pendingSlot=slot;pendingNode=PathAbilityDesign.rootId(slot);selectedSource=pendingNode;wireMoved=false;
                pointerX=detector.x+198;pointerY=detector.y+54+slot*28;port.startDrag(new Connection(pendingNode),null);
            });
            port.addEventListener(UIEvents.DRAG_SOURCE_UPDATE,e -> {
                if(!(e.dragHandler.draggingObject instanceof Connection))return;
                var pos=contentRoot.worldToLocalLayoutOffset(new Vector2f(e.x,e.y));pointerX=pos.x;pointerY=pos.y;
                wireMoved|=Math.abs(e.x-e.dragStartX)+Math.abs(e.y-e.dragStartY)>3;
            });
            port.addEventListener(UIEvents.DRAG_END,e -> {if(wireMoved) {pendingSlot=-1;pendingNode=null;}else selectOutput(PathAbilityDesign.rootId(slot));});
            port.addEventListener(UIEvents.MOUSE_UP,e -> {if(e.button==0 && !wireMoved)selectOutput(PathAbilityDesign.rootId(slot));});row.addChild(port);box.addChild(row);
        }
        if(snapshot==null) {
            var count=new BindableValue<Integer>(PathInterfaceGrowth.slotCount(player,path));count.setDisplay(false);
            count.registerValueListener(value -> {
                visibleSlots=value;for(int i=0;i<socketRows.size();i++)socketRows.get(i).setDisplay(i<value);
                box.layout(l -> l.height(72+value*28));next.layout(l -> l.top(48+value*28));
                if(editingSlot>=value)closeEditor();if(pendingSlot>=value)pendingSlot=-1;
            });count.bind(DataBindingBuilder.intValS2C(() -> PathInterfaceGrowth.slotCount(player,path)).build());box.addChild(count);
        }
        visibleSlots=snapshot==null?PathInterfaceGrowth.slotCount(player,path):snapshot.getList("slots",Tag.TAG_COMPOUND).size();
        for(int i=0;i<socketRows.size();i++)socketRows.get(i).setDisplay(i<visibleSlots);
        box.layout(l -> l.height(72+visibleSlots*28));next.layout(l -> l.top(48+visibleSlots*28));
        addContentChild(box);
        if(player.level().isClientSide())PathVisuals.frame(box,false);
    }
    public Vector2f portPosition(String id,boolean output) {
        if(id.startsWith("root.")) {
            int slot=Integer.parseInt(id.substring(5));
            if(referencePreview) {
                var port=referencePorts[slot];
                return port==null?null:new Vector2f(port.getPositionX()-contentRoot.getPositionX()+port.getSizeWidth()/2,
                    port.getPositionY()-contentRoot.getPositionY()+port.getSizeHeight()/2);
            }
            return new Vector2f(detector.x+189,detector.y+54+slot*28);
        }
        return graphEditor==null?null:graphEditor.position(id,output);
    }
    void rejectWire(String from,String to) {rejectedFrom=from;rejectedTo=to;rejectedUntil=System.currentTimeMillis()+800;}
    void beginNodeWire(Button port,String id,UIEvent event) {
        if(event.button!=0)return;event.stopPropagation();graphEditor.closePalette();pendingNode=id;selectedSource=id;pendingSlot=-1;wireMoved=false;
        var position=portPosition(id,true);pointerX=position.x;pointerY=position.y;port.startDrag(new Connection(id),null);
    }
    void updateNodeWire(UIEvent event) {
        var position=contentRoot.worldToLocalLayoutOffset(new Vector2f(event.x,event.y));pointerX=position.x;pointerY=position.y;
        wireMoved|=Math.abs(event.x-event.dragStartX)+Math.abs(event.y-event.dragStartY)>3;
    }
    void finishNodeWire() {if(wireMoved) {pendingNode=null;pendingSlot=-1;}else if(selectedSource!=null)selectOutput(selectedSource);}
    void clearNodeWire() {pendingNode=null;pendingSlot=-1;selectedSource=null;}
    String pendingSource() {return pendingNode;}
    String selectedSource() {return selectedSource;}
    void chooseNodeOutput(String id) {if(!wireMoved)selectOutput(id);}
    private void selectOutput(String id) {closeEditor();selectedSource=id;pendingNode=id;graphEditor.showPalette();localHint.setText(Texts.component("srps.path_ability_canvas.text_3"));}
    void nodeAddedHint() {localHint.setText(Texts.component("srps.path_ability_canvas.text_2"));}
    public void openNodePalette() {
        if(!canAddNode() || savingTrigger)return;
        if(selectedSource!=null && !selectedSource.startsWith("root.")) {
            if(graphEditor.closePalette())return;
            selectOutput(selectedSource);
            return;
        }
        int slot=0;
        if(selectedSource!=null && Integer.parseInt(selectedSource.substring(5))<visibleSlots)
            slot=Integer.parseInt(selectedSource.substring(5));
        else {
            for(int i=0;i<visibleSlots;i++)if(installedRule(i).trigger()!=SrpsTriggers.NONE) {slot=i;break;}
        }
        String source=PathAbilityDesign.rootId(slot);
        if(installedRule(slot).trigger()==SrpsTriggers.NONE) {
            if(addingTrigger && editingSlot==slot)return;
            graphEditor.closePalette();graphEditor.closeParameterPopup();graphEditor.cancelPlacement();clearNodeWire();closeEditor();
            toggleRuleEditor(slot,socketRows.get(slot),true);
            addingTrigger=true;refreshApplyButton();
            return;
        }
        if(graphEditor.closePalette())return;
        closeEditor();graphEditor.cancelPlacement();
        selectedSource=source;pendingNode=source;
        var port=portPosition(source,true);
        pointerX=port.x;pointerY=port.y;
        boolean first=PathAbilityCircuits.graph(player,path).edges().stream().noneMatch(edge -> edge.from().equals(source));
        graphEditor.showPalette(first);
        placementHint("srps.path_ability_canvas.text_3");
    }
    boolean canAddNode() {
        return graphEditor!=null && visibleSlots>0 && player.isAlive() && !player.isSpectator()
            && PathData.get(player).selection().unlocked().contains(path);
    }

    UIElement firstWireTarget(Button add) {
        if(!canAddNode() || savingTrigger || PathNodeUnlocks.owned(player).isEmpty())return null;
        if(editor.isDisplayed()) {
            if(!triggerPanel.isDisplayed())return null;
            if(draftTrigger==SrpsTriggers.NONE)
                return triggerChoices.values().stream().filter(Button::isDisplayed).findFirst().orElse(null);
            return applyRule;
        }
        return graphEditor.firstWireTarget(add);
    }
    void placementHint(String text) {localHint.setText(text);localHint.setDisplay(true);}
    public void attachNodeTooltips(UIElement root) {if(graphEditor!=null)graphEditor.attachTooltips(root);}
    void positionParameterPopup(UIElement popup) {
        var ui=getModularUI();if(ui==null)return;
        var mouse=worldToLocalLayoutOffset(new Vector2f(ui.getLastMouseX(),ui.getLastMouseY()));
        popup.transform(t -> t.pivot(0,0).scale(popupScale(popup)));
        popup.layout(l -> l.left(Math.max(0,mouse.x-8)).top(Math.max(0,mouse.y-8)));
        ui.select("#ability-node-tooltip").forEach(tooltip -> tooltip.setDisplay(false));
    }
    void clampPopup(UIElement popup) {
        float scale=popupScale(popup);
        popup.transform(t -> t.pivot(0,0).scale(scale));
        float x=Math.clamp(popup.getLayoutX(),0,Math.max(0,getContentWidth()-popup.getSizeWidth()*scale));
        float y=Math.clamp(popup.getLayoutY(),0,Math.max(0,getContentHeight()-popup.getSizeHeight()*scale));
        if(x!=popup.getLayoutX() || y!=popup.getLayoutY())popup.layout(l -> l.left(x).top(y));
    }
    private float popupScale(UIElement popup) {
        if(!player.level().isClientSide())return 1;
        boolean palette=popup.hasClass("graph-palette");
        if(!palette && popup!=editor && !"graph-parameter-popup".equals(popup.getId()))return 1;
        float fit=Math.min(Math.max(1,getContentWidth())/Math.max(1,popup.getSizeWidth()),
            Math.max(1,getContentHeight())/Math.max(1,popup.getSizeHeight()));
        boolean nativeFont=popup.select(palette?".graph-palette-title":".ability-editor-title",Label.class)
            .findFirst().map(PathPopupPixels::nativeSize).orElse(false);
        if(palette && !nativeFont)return 1;
        float preferred=palette?1:PathUiConfig.SUB_UI_SCALE.get().floatValue()*.8f;
        return PathPopupPixels.fit(preferred,palette?Math.min(1,fit):fit,
            getWorldMouseNormal(1,0).length()*PathPopupPixels.guiScale(),nativeFont);
    }
    void dragPopup(UIElement handle,UIElement popup,String token) {
        handle.setAllowHitTest(true);if(popup==editor)handle.layout(l -> l.widthPercent(100));final float[] origin=new float[2];
        popup.addEventListener(UIEvents.MOUSE_DOWN,e -> {
            if(e.button!=0 || !PathAbilitySelection.isDragArea(popup,e.target))return;e.stopImmediatePropagation();
            if(popup==editor)editorPlacementTicks=0;
            origin[0]=popup.getLayoutX();origin[1]=popup.getLayoutY();popup.startDrag(token,null);
        },true);
        popup.addEventListener(UIEvents.DRAG_SOURCE_UPDATE,e -> {
            if(!token.equals(e.dragHandler.draggingObject))return;e.stopPropagation();
            var start=getLocalMouse(e.dragStartX,e.dragStartY);var mouse=getLocalMouse(e.x,e.y);
            float scale=popupScale(popup);
            popup.layout(l -> l.left(Math.clamp(origin[0]+mouse.x-start.x,0,Math.max(0,getContentWidth()-popup.getSizeWidth()*scale)))
                .top(Math.clamp(origin[1]+mouse.y-start.y,0,Math.max(0,getContentHeight()-popup.getSizeHeight()*scale))));
        });
    }
    private void movable(UIElement handle,Card card) {
        handle.addEventListener(UIEvents.MOUSE_DOWN,e -> {
            if(e.button==0 && PathAbilitySelection.isDragArea(handle,e.target)) {e.stopImmediatePropagation();handle.startDrag(new Move(card,card.x,card.y),null);}
        },true);
        handle.addEventListener(UIEvents.DRAG_SOURCE_UPDATE,e -> {
            if(!(e.dragHandler.draggingObject instanceof Move move))return;
            var start=contentRoot.getLocalMouse(e.dragStartX,e.dragStartY);var mouse=contentRoot.getLocalMouse(e.x,e.y);
            card.x=Math.clamp(move.x()+mouse.x-start.x,-500,1500);card.y=Math.clamp(move.y()+mouse.y-start.y,-500,1200);card.moved=true;
            card.element.layout(l -> l.left(card.x).top(card.y));
        });
        handle.addEventListener(UIEvents.DRAG_END,e -> {
            if(e.dragHandler.draggingObject instanceof Move move && move.card()==card && (move.x()!=card.x || move.y()!=card.y))
                SrpsSounds.playNodeAction(player);
        });
    }
    @Override protected void onLayoutChanged() {
        super.onLayoutChanged();
        if(snapshot!=null && getContentWidth()>0 && getContentHeight()>0) {resetView();return;}
        if(!initialized && getContentWidth()>0 && getContentHeight()>0) {resetView();initialized=true;}
    }
    public void resetView() {
        if(referencePreview)return;
        if(snapshot!=null) {
            setScale(Math.min(1,Math.min(getContentWidth()/300,getContentHeight()/(96+visibleSlots*28))));
            setOffsetX(23);setOffsetY(23);refreshContentTransform();return;
        }
        setScale(Math.clamp(getContentWidth()/870f,.35f,1f));setOffsetX(-12);setOffsetY(-8);refreshContentTransform();
    }
    public void positionReferenceView(float x,float y) {
        if(!referencePreview || x==getOffsetX() && y==getOffsetY())return;
        setOffsetX(x);setOffsetY(y);refreshContentTransform();
    }
    @Override protected void refreshContentTransform() {
        contentRoot.transform(t -> t.pivot(0,0).translate(-getOffsetX()*getScale(),-getOffsetY()*getScale()).scale(getScale()));
    }
    @Override protected void onMouseWheel(UIEvent event) {
        if(graphEditor!=null && graphEditor.paletteHovered())return;
        if(editingSlot>=0 && editor.isSelfOrChildHover())return;
        if(!isSelfOrChildHover() || !isMouseOverContent(event.x,event.y))return;
        float old=getScale(),next=Math.clamp(old+event.deltaY*.1f,.35f,1.5f);
        if(next!=old) {
            var mouse=getLocalMouse(event.x,event.y);
            float x=mouse.x-getPositionX(),y=mouse.y-getPositionY();
            setOffsetX(getOffsetX()+x/old-x/next);setOffsetY(getOffsetY()+y/old-y/next);setScale(next);
        }
        event.stopPropagation();
    }
    @Override protected void onMouseDown(UIEvent event) {
        if(graphEditor!=null && graphEditor.beginSelection(event))return;
        super.onMouseDown(event);
    }
    @Override protected void onDragSourceUpdate(UIEvent event) {
        if(graphEditor!=null && graphEditor.dragSelection(event))return;
        super.onDragSourceUpdate(event);
    }
    public void collapseAll() {
        cancelDisconnection();
        if(graphEditor!=null) {graphEditor.clearSelection();graphEditor.closeParameterPopup();graphEditor.cancelPlacement();graphEditor.closePalette();graphEditor.collapseNodes();}
        clearNodeWire();closeEditor();
    }
    String draggedNode() {
        var dragging=getModularUI().getDragHandler().draggingObject;
        if(dragging instanceof String id && PathAbilityCircuits.graph(player,path).nodes().stream().anyMatch(n -> n.id().equals(id)))return id;
        return null;
    }
    void historyRestored() {collapseAll();}
    public boolean cancelDisconnection() {return graphEditor!=null && graphEditor.clearPendingDisconnect();}
    public boolean cancelOrCollapse() {
        if(cancelDisconnection())return true;
        if(graphEditor!=null && graphEditor.clearSelection())return true;
        if(graphEditor!=null && graphEditor.closeParameterPopup())return true;
        if(graphEditor!=null && graphEditor.cancelPlacement())return true;
        if(graphEditor!=null && graphEditor.closePalette())return true;
        if(editingSlot>=0) {closeEditor();return true;}
        if(pendingNode!=null || selectedSource!=null) {clearNodeWire();localHint.setText(Texts.component("srps.path_ability_canvas.text_1"));return true;}
        if(graphEditor!=null && graphEditor.collapseNodes())return true;
        return false;
    }
    private static void fixedText(Button button) {
        button.textStyle(s -> s.adaptiveWidth(false).adaptiveHeight(false));button.text.layout(l -> l.widthPercent(100).heightPercent(100));
    }
}
