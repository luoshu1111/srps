package net.luoshu.srps.neoforge.ui;

import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.*;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.*;
import java.util.function.Supplier;
import net.luoshu.srps.neoforge.client.ui.AbilityNodeTooltip;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector2f;

// 检测组件与词条卡片共享画布坐标，拖动端口建立受校验的连接。
public final class PathAbilityCanvas extends GraphView {
    private final Player player;
    private final PathType path;
    private final String[] message;
    private final EnumMap<AffixType,Card> cards=new EnumMap<>(AffixType.class);
    private final EnumMap<AffixType,Integer> selected=new EnumMap<>(AffixType.class);
    private final Card detector=new Card();
    private final UIElement editor=new UIElement();
    private final Label editorTitle=new Label(),editorHint=new Label();
    private AffixType editingAffix;
    private String editingInputNode;
    private boolean editingRuleOnly;
    private int editingTier;
    private PathAbilityRule.Trigger draftTrigger=PathAbilityRule.Trigger.PATH;
    private final EnumSet<PathAbilityRule.Modifier> draftModifiers=EnumSet.noneOf(PathAbilityRule.Modifier.class);
    private int editingSlot=-1,visibleSlots;
    private final UIElement triggerPanel=new UIElement(),conditionPanel=new UIElement(),tuning=new UIElement();
    private final EnumMap<PathAbilityRule.Trigger,Button> triggerChoices=new EnumMap<>(PathAbilityRule.Trigger.class);
    private final EnumMap<PathAbilityRule.Modifier,Button> modifierChoices=new EnumMap<>(PathAbilityRule.Modifier.class);
    private final EnumMap<AffixType,UIElement> tuners=new EnumMap<>(AffixType.class);
    private final EnumMap<AffixType,Slider> sliders=new EnumMap<>(AffixType.class);
    private boolean awaitingUnlock;
    private UIElement editorAnchor;
    private int editorPlacementTicks;
    private final EnumMap<AffixType,List<Button>> useButtons=new EnumMap<>(AffixType.class);
    private final List<UIElement> socketRows=new ArrayList<>();
    private final Map<UIElement,Supplier<AbilityNodeTooltip.Content>> ruleTooltips=new IdentityHashMap<>();
    private final Label localHint=new Label();
    private int pendingSlot=-1;
    private String pendingNode;
    private String rejectedFrom,rejectedTo;
    private long rejectedUntil;
    private String selectedSource;
    private final EnumSet<AffixType> shownAffixes=EnumSet.noneOf(AffixType.class);
    private PathAbilityGraphEditor graphEditor;
    private float pointerX,pointerY;
    private boolean wireMoved;
    private AffixType expanded;
    private boolean initialized;
    private PathAbilityDesign.Graph affixLayout;
    private record Move(Card card,float x,float y) {}
    record Connection(String node) {}
    private static final class Card {
        final UIElement element=new UIElement();
        UIElement options;
        float x,y;
        boolean moved;
    }
    public PathAbilityCanvas(Player player,PathType path,String[] message) {
        this.player=player;this.path=path;this.message=message;
        setId("ability-canvas");addClass("ability-canvas");
        graphViewStyle(s -> s.allowPan(true).allowZoom(true).minScale(.35f).maxScale(1.5f)
            .gridLineColor(0x162C3B47).gridAccentColor(0x24455665));
        contentRoot.setAllowHitTest(false);contentRoot.layout(l -> l.width(1800).height(1400));
        if(!PathTalentRules.supported(path)) {
            message[0]="能力配置尚未开放，效果与组件待确认。";
            var notice=new Label().setText("能力与词条待配置").addClass("ability-local-hint");
            notice.setAllowHitTest(false);notice.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(12).top(12));
            addChild(notice);
            if(player.level().isClientSide())PathVisuals.frame(this,false);
            return;
        }
        onMessage("purchase.cancel",tag -> {if(player instanceof ServerPlayer server)PathTalentPurchases.cancel(server);});
        onMessage("ability.connect",tag -> {
            if(!(player instanceof ServerPlayer server))return;
            try {
                PathAbilityEditHistory.edit(server,path,() -> {
                if(tag.contains("position_x") && (tag.getInt("position_x")< -500 || tag.getInt("position_x")>1500 || tag.getInt("position_y")< -500 || tag.getInt("position_y")>1200))
                    throw new IllegalArgumentException("这个位置放不下，请重新放置");
                var affix=AffixType.valueOf(tag.getString("affix"));
                var rule=PathAbilityRule.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE,tag.getCompound("rule")).getOrThrow(IllegalArgumentException::new);
                if(tag.contains("from_node"))PathAbilityCircuits.connect(server,path,tag.getString("from_node"),PathAbilityDesign.effectId(affix),tag.getInt("tier"),tag.getInt("slot"),rule);
                else PathDetectorTalents.install(server,path,tag.getInt("slot"),affix,tag.getInt("tier"),rule);
                if(tag.contains("position_x"))PathAbilityCircuits.move(server,path,PathAbilityDesign.effectId(affix),tag.getInt("position_x"),tag.getInt("position_y"));
                message[0]="接口"+(tag.getInt("slot")+1)+"已连接"+affix.displayName()+" "+affix.tierLabel(tag.getInt("tier"));
                });
            } catch(IllegalArgumentException exception) {message[0]=exception.getMessage();}
        });
        onMessage("ability.rule",tag -> {
            if(!(player instanceof ServerPlayer server))return;
            try {
                var rule=PathAbilityRule.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("rule")).getOrThrow(IllegalArgumentException::new);
                PathAbilityEditHistory.edit(server,path,() -> PathDetectorTalents.configureRule(server,path,tag.getInt("slot"),rule));message[0]="来源规则已保存";
            } catch(IllegalArgumentException exception) {message[0]=exception.getMessage();}
        });
        var wires=new UIElement() {
            @Override protected boolean isInsideTheScissorView(com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext context) {return true;}
        };wires.setId("ability-wire-layer");wires.setAllowHitTest(false);
        wires.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(1800).height(1400));
        addContentChild(wires);
        if(player.level().isClientSide())wires.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            if(graphEditor!=null)graphEditor.drawWires(g,x,y);
            else for(int slot=0;slot<visibleSlots;slot++) {
                var link=PathDetectorTalents.slot(player,path,slot);if(link.isEmpty())continue;
                var card=cards.get(link.affix());if(card==null)continue;
                PathVisuals.curve(g,x+detector.x+198,y+detector.y+54+slot*28,x+card.x,y+card.y+12,0xFFD5E7EF);
            }
            if(rejectedUntil>System.currentTimeMillis()) {
                var from=portPosition(rejectedFrom,true);var to=portPosition(rejectedTo,false);
                if(from!=null && to!=null)PathVisuals.curve(g,x+from.x,y+from.y,x+to.x,y+to.y,0xFFFF6464);
            }
            if(pendingNode!=null) {
                var from=portPosition(pendingNode,true);
                if(from!=null)PathVisuals.curve(g,x+from.x,y+from.y,x+pointerX,y+pointerY,graphEditor.wireColor(pendingNode,pointerX,pointerY));
            }
        });
        buildDetector();
        for(var affix:PathTalentRules.configurableAffixes(path))buildAffix(affix);
        layoutCards();
        for(var node:PathAbilityCircuits.graph(player,path).nodes())if(node.kind()==PathAbilityDesign.Kind.AFFIX)showAffixCard(node.affix());
        buildEditor();
        graphEditor=new PathAbilityGraphEditor(this,player,path,message);
        localHint.setId("ability-local-hint");localHint.addClass("ability-local-hint");
        localHint.setText("长按0.35秒框选 · Ctrl多选 · 拖动卡片移动 · 拖动空白平移");localHint.setAllowHitTest(false);
        localHint.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(6).bottom(3).height(12).widthPercent(95));addChild(localHint);
        if(player.level().isClientSide()) {
            PathVisuals.frame(this,false);
            addEventListener(UIEvents.TICK,e -> {

                var graph=PathAbilityCircuits.graph(player,path);
                if(!graph.equals(affixLayout)) {
                    if(affixLayout!=null)for(var previous:affixLayout.nodes())if(previous.kind()==PathAbilityDesign.Kind.AFFIX
                        && graph.nodes().stream().noneMatch(node -> node.id().equals(previous.id())))hideAffixCard(previous.affix());
                    affixLayout=graph;
                    for(var node:graph.nodes())if(node.kind()==PathAbilityDesign.Kind.AFFIX) {
                        var card=cards.get(node.affix());if(card==null)continue;
                        showAffixCard(node.affix());
                        selected.put(node.affix(),node.tier());
                        if(node.x()!=0 || node.y()!=0) {card.x=node.x();card.y=node.y();card.moved=true;card.element.layout(l -> l.left(card.x).top(card.y));}
                        else card.moved=false;
                    }
                    layoutCards();
                }
                for(var affix:cards.keySet()) {
                    if(graph.edges().stream().anyMatch(edge -> edge.to().equals(PathAbilityDesign.effectId(affix))))showAffixCard(affix);
                    if(selected.getOrDefault(affix,-1)<0)for(int i=0;i<5;i++) {
                        var slot=PathDetectorTalents.slot(player,path,i);
                        if(!slot.isEmpty() && slot.affix()==affix)selected.put(affix,slot.tier());
                    }
                }
            });
        }
    }
    private void buildEditor() {
        editor.setId("ability-link-editor");editor.addClass("ability-link-editor");editor.setDisplay(false);
        editor.style(s -> s.zIndex(PathUiLayers.LINK_EDITOR));
        editor.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(8).top(8).width(184));
        editorTitle.setId("ability-editor-title");editorTitle.addClass("ability-editor-title");editor.addChild(editorTitle);
        triggerPanel.addClass("ability-icon-row").addClass("tooltip-icon-list");
        for(var trigger:PathAbilityRule.Trigger.values()) {
            var choice=new Button().setText("");choice.setId("ability-trigger-"+trigger.getSerializedName());choice.addClass("ability-rule-choice");
            choice.style(st -> st.tooltips(Component.literal(trigger.displayName())));
            choice.setOnClick(e -> {if(e.button==0) {draftTrigger=trigger;refreshRuleChoices();}});
            triggerChoices.put(trigger,choice);
            ruleTooltips.put(choice,() -> triggerTooltip(trigger));
            if(player.level().isClientSide())PathVisuals.abilityRuleIcon(choice,trigger);
            triggerPanel.addChild(choice);
        }
        editor.addChild(triggerPanel);
        conditionPanel.addClass("tooltip-icon-list");
        conditionPanel.addChild(new Label().setText("条件 · 最多三项").addClass("ability-editor-caption"));
        var values=PathAbilityRule.Modifier.values();
        for(int i=0;i<values.length;i+=6) {
            var row=new UIElement().addClass("ability-icon-row");
            for(int j=i;j<Math.min(i+6,values.length);j++) {
                var modifier=values[j];var button=new Button();button.setId("ability-link-modifier-"+modifier.getSerializedName());button.addClass("ability-rule-choice");
                button.setText("");
                button.setOnClick(e -> {
                    if(e.button!=0)return;
                    if(!draftModifiers.remove(modifier) && draftModifiers.size()<3)draftModifiers.add(modifier);
                    refreshRuleChoices();
                });
                modifierChoices.put(modifier,button);
                ruleTooltips.put(button,() -> conditionTooltip(modifier));
                button.style(st -> st.tooltips(Component.literal(modifier.displayName())));button.addClass("ability-rule-choice");if(player.level().isClientSide())PathVisuals.abilityRuleIcon(button,modifier);fixedText(button);row.addChild(button);
            }
            conditionPanel.addChild(row);
        }
        editor.addChildren(conditionPanel,tuning);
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
        var actions=new UIElement().addClass("ability-editor-row");
        var confirm=new Button().setText("应用设置");confirm.setId("ability-link-confirm");confirm.addClass("ability-editor-choice");
        confirm.setOnClick(e -> {if(e.button==0)submitConnection();});fixedText(confirm);
        var cancel=new Button().setText("取消");cancel.setId("ability-link-cancel");cancel.addClass("ability-editor-choice");
        cancel.setOnClick(e -> {if(e.button==0)closeEditor();});fixedText(cancel);
        actions.addChildren(confirm,cancel);editor.addChild(actions);addChild(editor);
    }
    private void refreshRuleChoices() {
        if(editingSlot<0)return;
        var modifiers=List.copyOf(draftModifiers);
        for(var entry:triggerChoices.entrySet()) {
            var choice=entry.getValue();
            if(draftTrigger==entry.getKey())choice.addClass("selected-rule");else choice.removeClass("selected-rule");
            choice.setDisplay(validDraft(entry.getKey(),modifiers));
        }
        for(var entry:modifierChoices.entrySet()) {
            var modifier=entry.getKey();var choice=entry.getValue();
            boolean selected=draftModifiers.contains(modifier);
            if(selected)choice.addClass("selected-rule");else choice.removeClass("selected-rule");
            var next=new ArrayList<>(modifiers);if(!next.remove(modifier))next.add(modifier);
            choice.setDisplay(selected || validDraft(draftTrigger,next));
        }
    }
    private boolean validDraft(PathAbilityRule.Trigger trigger,List<PathAbilityRule.Modifier> modifiers) {
        try {return editingSlot>=0 && PathAbilityCircuits.canConfigureRule(player,path,editingSlot,new PathAbilityRule(trigger,modifiers));}
        catch(IllegalArgumentException exception) {return false;}
    }
    private void openEditor(int slot,AffixType preferred) {
        if(slot<0 || slot>=visibleSlots)return;
        cancelPurchase();editingRuleOnly=false;editorAnchor=null;editingInputNode=null;editingSlot=slot;pendingSlot=-1;pendingNode=null;
        var installed=PathDetectorTalents.slot(player,path,slot);var rule=installed.rule();
        var affix=preferred!=null?preferred:!installed.isEmpty()?installed.affix():null;
        editingAffix=affix;
        editingTier=affix==null?0:preferred!=null?Math.max(0,selected.getOrDefault(affix,0)):installed.tier();
        triggerPanel.setDisplay(false);conditionPanel.setDisplay(false);
        for(var entry:tuners.entrySet())entry.getValue().setDisplay(entry.getKey()==affix);
        if(affix!=null)sliders.get(affix).setValue((float)editingTier);
        updateTuningButtons();
        draftTrigger=rule.trigger();draftModifiers.clear();draftModifiers.addAll(rule.modifiers());
        refreshRuleChoices();
        editorTitle.setText("接口 "+(slot+1)+" · 连接");
        editorHint.setText("选好后点应用，再从圆点添加节点");editorHint.setDisplay(affix==null);
        float left=Math.clamp((detector.x+210-getOffsetX())*getScale(),4,Math.max(4,getContentWidth()-188));
        editor.layout(l -> l.left(left).top(6));editor.setDisplay(true);localHint.setDisplay(false);
        editorPlacementTicks=3;
        if(affix!=null)positionParameterPopup(editor);
    }
    private void updateTuningButtons() {
        for(var entry:useButtons.entrySet())for(int tier=0;tier<entry.getValue().size();tier++)
            entry.getValue().get(tier).setDisplay(entry.getKey()==editingAffix && tier==editingTier);
    }
    private void toggleRuleEditor(int slot,UIElement anchor,boolean trigger) {
        if(editor.isDisplayed() && editingSlot==slot && editorAnchor==anchor) {closeEditor();return;}
        if(!editor.isDisplayed() || editingSlot!=slot || !editingRuleOnly)openEditor(slot,null);
        editingRuleOnly=true;editingAffix=null;editingInputNode=null;
        for(var panel:tuners.values())panel.setDisplay(false);
        editorHint.setDisplay(false);updateTuningButtons();
        editorAnchor=anchor;
        triggerPanel.setDisplay(trigger);conditionPanel.setDisplay(!trigger);
        editorTitle.setText("接口 "+(slot+1)+(trigger?" · 触发器":" · 条件"));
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
                var installed=PathDetectorTalents.slot(player,path,slot);
                boolean draft=editor.isDisplayed() && editingSlot==slot;
                if(trigger)return triggerTooltip(draft?draftTrigger:installed.rule().trigger());
                var modifiers=draft?List.copyOf(draftModifiers):installed.rule().modifiers();
                return cell<modifiers.size()?conditionTooltip(modifiers.get(cell)):
                    new AbilityNodeTooltip.Content("空条件","点击选择生效条件",List.of("触发"),List.of("触发"),List.of());
            });
            if(!player.level().isClientSide())continue;
            socket.style(st -> st.overlayTexture(new com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture(1,0xFF596B79)));
            var icons=new ArrayList<UIElement>();
            int count=trigger?PathAbilityRule.Trigger.values().length:PathAbilityRule.Modifier.values().length;
            for(int value=0;value<count;value++) {
                var icon=new UIElement();icon.setAllowHitTest(false);icon.layout(l -> l.width(18).height(18));
                if(trigger)PathVisuals.abilityRuleIcon(icon,PathAbilityRule.Trigger.values()[value]);
                else PathVisuals.abilityRuleIcon(icon,PathAbilityRule.Modifier.values()[value]);
                icon.setDisplay(false);socket.addChild(icon);icons.add(icon);
            }
            socket.addEventListener(UIEvents.TICK,e -> {
                var installed=PathDetectorTalents.slot(player,path,slot);
                boolean draft=editor.isDisplayed() && editingSlot==slot;
                var modifiers=draft?List.copyOf(draftModifiers):installed.rule().modifiers();
                int selected=trigger?(draft?draftTrigger:installed.rule().trigger()).ordinal():cell<modifiers.size()?modifiers.get(cell).ordinal():-1;
                for(int i=0;i<icons.size();i++)icons.get(i).setDisplay(i==selected);
            });
        }
    }
    AbilityNodeTooltip.Content ruleTooltip(UIElement element) {
        var source=ruleTooltips.get(element);return source==null?null:source.get();
    }
    private AbilityNodeTooltip.Content triggerTooltip(PathAbilityRule.Trigger trigger) {
        String summary=switch(trigger) {
            case PATH -> PathTalentRules.detectorName(path)+"时触发";
            case SPRINT -> "疾跑时持续触发";
            case HIT -> "造成实际伤害后触发";
            case HURT -> "受到实际伤害后触发";
        };
        boolean damage=trigger==PathAbilityRule.Trigger.HIT || trigger==PathAbilityRule.Trigger.HURT;
        return new AbilityNodeTooltip.Content(trigger.displayName(),summary,damage?List.of("触发","伤害","对方"):List.of("触发"),List.of(),
            trigger==PathAbilityRule.Trigger.HURT?List.of("伤害来源是生物时提供对方"):List.of());
    }
    private AbilityNodeTooltip.Content conditionTooltip(PathAbilityRule.Modifier modifier) {
        return new AbilityNodeTooltip.Content(modifier.displayName(),"满足条件时继续触发",List.of("触发"),List.of("触发"),List.of());
    }
    private void submitConnection() {
        if(editingSlot<0)return;
        if(editingAffix==null) {
            try {
                var tag=new CompoundTag();tag.putInt("slot",editingSlot);
                tag.put("rule",PathAbilityRule.CODEC.encodeStart(NbtOps.INSTANCE,new PathAbilityRule(draftTrigger,List.copyOf(draftModifiers))).getOrThrow());
                sendMessage("ability.rule",tag);closeEditor();
            } catch(IllegalArgumentException exception) {editorHint.setText(exception.getMessage());editorHint.setDisplay(true);}
            return;
        }
        try {
            var rule=new PathAbilityRule(draftTrigger,List.copyOf(draftModifiers));
            if(!PathAbilityCircuits.managed(player,path) || !PathAbilityCircuits.composable(editingAffix))rule.validate(editingAffix);
            var tag=new CompoundTag();tag.putInt("slot",editingSlot);tag.putString("affix",editingAffix.name());tag.putInt("tier",editingTier);
            if(editingInputNode!=null)tag.putString("from_node",editingInputNode);
            var placed=cards.get(editingAffix);
            if(placed.moved) {tag.putInt("position_x",(int)placed.x);tag.putInt("position_y",(int)placed.y);}
            tag.put("rule",PathAbilityRule.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,rule).getOrThrow());
            selected.put(editingAffix,editingTier);sendMessage("ability.connect",tag);localHint.setText("连接结果见下方提示");
        } catch(IllegalArgumentException exception) {editorHint.setText(exception.getMessage());editorHint.setDisplay(true);}
    }
    private void cancelPurchase() {awaitingUnlock=false;if(player.level().isClientSide()) {net.luoshu.srps.neoforge.client.PurchaseHoldClient.cancel();sendMessage("purchase.cancel",new CompoundTag());}}
    private void closeEditor() {cancelPurchase();editor.setDisplay(false);editingSlot=-1;editingInputNode=null;localHint.setDisplay(true);}
    private void buildDetector() {
        detector.x=35;detector.y=35;
        var box=detector.element;box.setId("detector-card");box.addClass("ability-detector-card");
        box.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(detector.x).top(detector.y).width(198).height(72));
        var title=new Label();title.setId("detector-header");title.addClass("ability-node-heading");
        title.setText(path.displayName()+" · 技能接口");movable(box,detector);box.addChild(title);
        var note=new Label();note.addClass("ability-node-note");
        note.bind(DataBindingBuilder.componentS2C(() -> Component.literal(PathData.getLevel(player,path)<20?"20级开放":"持续"+PathTalentDurationUpgrades.seconds(player,path)+"秒 · 设为主命途生效")).build());box.addChild(note);
        var next=new Label();next.setId("ability-next-interface");next.addClass("ability-node-note");box.addChild(next);
        next.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(8).top(48).width(180).height(14));
        next.bind(DataBindingBuilder.componentS2C(() -> {
            return Component.literal(PathInterfaceGrowth.nextDescription(player,path));
        }).build());
        for(int i=0;i<5;i++) {
            final int slot=i;var row=new UIElement().addClass("tooltip-icon-list");row.setId("ability-interface-row-"+slot);row.setDisplay(false);socketRows.add(row);
            row.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(47+slot*28).width(204).height(22));
            var button=new Button();button.setId("ability-interface-"+slot);button.addClass("ability-interface");
            button.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(8).top(0).width(18).height(18));
            button.setText("");button.style(st -> st.tooltips(Component.literal("设置触发时机")));button.setOnClick(e -> {if(e.button==0) {toggleRuleEditor(slot,button,true);}});fixedText(button);row.addChild(button);
            var conditions=new Button().setText("");conditions.setId("ability-conditions-"+slot);conditions.addClass("ability-interface");conditions.style(st -> st.tooltips(Component.literal("设置生效条件")));
            conditions.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(34).top(0).width(58).height(18));
            conditions.setOnClick(e -> {if(e.button==0) {toggleRuleEditor(slot,conditions,false);}});fixedText(conditions);row.addChild(conditions);buildRuleSlots(button,slot,true);buildRuleSlots(conditions,slot,false);
            var unlink=PathMenu.action(player,"×",p -> PathAbilityEditHistory.edit(p,path,() -> PathDetectorTalents.uninstall(p,path,slot)),message);unlink.setId("ability-unlink-"+slot);
            unlink.addClass("ability-unlink");unlink.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(166).top(0).width(16).height(16));fixedText(unlink);row.addChild(unlink);
            var port=new Button().setText("");port.setId("ability-port-"+slot);port.addClass("ability-port");
            port.addEventListener(UIEvents.TICK,e -> {if(PathAbilityDesign.rootId(slot).equals(selectedSource))port.addClass("selected-source");else port.removeClass("selected-source");});
            var budget=new Label();budget.setId("ability-budget-"+slot);budget.addClass("ability-interface-budget");budget.setAllowHitTest(false);
            budget.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(100).top(0).width(58).height(18));
            Runnable updateBudget=() -> {
                String id=PathAbilityDesign.rootId(slot);
                int capacity=PathInterfaceGrowth.capacity(player,path,slot);double remaining=PathAbilityCircuits.remaining(player,path,id);
                int color=remaining<0?0xFF6464:remaining==0?0x72D69A:PathAbilityCircuits.skillBudgetExhausted(player,path,id)?0xFFD36B:0xD5E7EF;
                String progress=PathAbilityDesign.Node.number(capacity-remaining)+"/"+capacity;
                budget.setText(Component.literal(progress).withStyle(style -> style.withColor(color)));
                port.style(st -> st.tooltips(Component.literal("接口 "+(slot+1)),Component.literal(progress)));
            };
            updateBudget.run();budget.addEventListener(UIEvents.TICK,e -> updateBudget.run());row.addChild(budget);
            port.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(192).top(1).width(12).height(12));
            port.addEventListener(UIEvents.MOUSE_DOWN,e -> {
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
        var count=new BindableValue<Integer>(PathInterfaceGrowth.slotCount(player,path));count.setDisplay(false);
        count.registerValueListener(value -> {
            visibleSlots=value;for(int i=0;i<socketRows.size();i++)socketRows.get(i).setDisplay(i<value);
            box.layout(l -> l.height(72+value*28));next.layout(l -> l.top(48+value*28));
            if(editingSlot>=value)closeEditor();if(pendingSlot>=value)pendingSlot=-1;
        });count.bind(DataBindingBuilder.intValS2C(() -> PathInterfaceGrowth.slotCount(player,path)).build());box.addChild(count);
        visibleSlots=PathInterfaceGrowth.slotCount(player,path);
        for(int i=0;i<socketRows.size();i++)socketRows.get(i).setDisplay(i<visibleSlots);
        box.layout(l -> l.height(72+visibleSlots*28));next.layout(l -> l.top(48+visibleSlots*28));
        addContentChild(box);
        if(player.level().isClientSide())PathVisuals.frame(box,false);
    }
    private void buildAffix(AffixType affix) {
        String id=affix.name().toLowerCase(Locale.ROOT);
        var card=new Card();cards.put(affix,card);
        selected.put(affix,Math.max(-1,PathDetectorTalents.unlockedTier(player,path,affix)));
        var savedNode=PathAbilityCircuits.graph(player,path).nodes().stream().filter(node -> node.kind()==PathAbilityDesign.Kind.AFFIX && node.affix()==affix).findFirst();
        if(savedNode.isPresent()) {
            selected.put(affix,savedNode.get().tier());
            if(savedNode.get().x()!=0 || savedNode.get().y()!=0) {card.x=savedNode.get().x();card.y=savedNode.get().y();card.moved=true;card.element.layout(l -> l.left(card.x).top(card.y));}
        }
        for(int slot=0;slot<5;slot++) {
            var installed=PathDetectorTalents.slot(player,path,slot);
            if(!installed.isEmpty() && installed.affix()==affix)selected.put(affix,installed.tier());
        }
        card.element.setId("affix-card-"+id);card.element.addClass("ability-affix-card");
        card.element.setDisplay(false);
        card.element.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).width(220).height(66));
        movable(card.element,card);
        var header=new UIElement().addClass("ability-card-header");
        var name=new Label().setText(affix.displayName()).addClass("ability-affix-name");name.setId("affix-header-"+id);header.addChild(name);
        var toggle=new Button().setText("");toggle.setId("affix-toggle-"+id);toggle.addClass("ability-expand");
        if(player.level().isClientSide())PathVisuals.abilityGlyph(toggle,3,() -> expanded==affix);toggle.style(st -> st.tooltips(Component.literal("展开 "+affix.displayName()+" · 悬浮查看效果")));toggle.setOnClick(e -> {if(e.button==0)toggle(affix);});fixedText(toggle);header.addChild(toggle);card.element.addChild(header);
        var owned=new Label();owned.setId("affix-state-"+id);owned.addClass("ability-node-note");
        owned.bind(DataBindingBuilder.componentS2C(() -> {
            int tier=PathDetectorTalents.unlockedTier(player,path,affix);
            int level=PathTalentRules.requiredLevel(path,affix);
            return Component.literal(PathData.getLevel(player,path)<level?level+"级开放 · 可展开预览":tier<0?"未解锁 · 连线后长按解锁":"已解锁至 "+affix.tierLabel(tier));
        }).build());card.element.addChild(owned);
        var choice=new Label();choice.addClass("ability-node-note");choice.setId("affix-choice-"+id);card.element.addChild(choice);
        if(player.level().isClientSide())choice.addEventListener(UIEvents.TICK,e -> {
            int tier=selected.getOrDefault(affix,-1);
            choice.setText(tier<0?"尚未选档位":"当前选档 "+affix.tierLabel(tier));
        });
        var options=new UIElement().addClass("ability-affix-options").addClass("tooltip-icon-list");options.setId("affix-options-"+id);options.setDisplay(false);card.options=options;
        var panel=new UIElement().addClass("ability-tuner");panel.setDisplay(false);tuners.put(affix,panel);tuning.addChild(panel);
        int max=PathTalentRules.maxTier(path,affix);
        var slider=new Slider.Horizontal();slider.setId("ability-slider-"+id);slider.addClass("ability-slider");sliders.put(affix,slider);
        if(player.level().isClientSide())slider.getStyle().overlayTexture((g,mx,my,x,y,w,h,pt) -> {
            for(int tick=0;tick<=max;tick++) {float px=x+(max==0?0:tick*w/max);PathVisuals.line(g,px,y+h/2-3,px,y+h/2+3,.5f,0xFF8796A5);}
        });
        slider.setRange(0,max);slider.setClampNormalizedValue(v -> max==0?0f:Math.round(v*max)/(float)max);
        slider.sliderStyle(st -> st.sliderStep(1f/Math.max(1,max)).trackSize(1).handleSize(7));
        slider.setOnValueChanged(v -> {if(editingAffix==affix) {cancelPurchase();editingTier=Math.round(v);updateTuningButtons();}});
        slider.addEventListener(UIEvents.MOUSE_WHEEL,e -> e.stopPropagation());
        var fee=new Label();fee.setId("ability-skill-fee-"+id);fee.addClass("ability-skill-fee");fee.setAllowHitTest(false);
        fee.addEventListener(UIEvents.TICK,e -> {if(editingAffix==affix)fee.setText(PathAbilityDesign.Node.number(PathAbilityDesign.Node.effect(affix,editingTier).cost(path)));});
        var sliderRow=new UIElement().addClass("ability-skill-slider-row");sliderRow.addChildren(slider,fee);panel.addChild(sliderRow);
        var buttons=new ArrayList<Button>();useButtons.put(affix,buttons);
        for(int i=0;i<=max;i++) {
            final int tier=i;
            var icon=new Button().setText("");icon.setId("affix-tier-"+id+"-"+tier);icon.addClass("ability-square");
            if(player.level().isClientSide()) {PathVisuals.abilityGlyph(icon,tier,() -> selected.getOrDefault(affix,-1)==tier);PathVisuals.exclusiveWatermark(icon,affix.owner());PathVisuals.exclusiveState(icon,affix.owner(),() -> PathDetectorTalents.unlockedTier(player,path,affix)>=tier,() -> selected.getOrDefault(affix,-1)==tier);}
            icon.addEventListener(UIEvents.TICK,e -> {
                boolean unlocked=PathDetectorTalents.unlockedTier(player,path,affix)>=tier;
                icon.style(st -> st.color(unlocked?0xFFFFFFFF:0x88FFFFFF).tooltips(Component.literal(affix.tierLabel(tier)),Component.literal(PathDetectorTalents.preview(player,path,affix,tier)),Component.literal(unlocked?"已解锁":"连线后长按解锁")));
            });
            icon.setOnClick(e -> {
                if(e.button!=0)return;selected.put(affix,tier);
                if(PathAbilityCircuits.managed(player,path)) {
                    var route=PathAbilityCircuits.routes(player,path).stream().filter(r -> r.output().kind()==PathAbilityDesign.Kind.AFFIX && r.output().affix()==affix).findFirst();
                    if(route.isPresent()) {openEditor(route.get().root(),affix);sliders.get(affix).setValue((float)tier);return;}
                }
                for(int slot=0;slot<visibleSlots;slot++) {var link=PathDetectorTalents.slot(player,path,slot);if(!link.isEmpty() && link.affix()==affix) {openEditor(slot,affix);sliders.get(affix).setValue((float)tier);return;}}
                localHint.setText("从接口圆点连线到此词条，再滑动选档");
            });options.addChild(icon);
            var use=PathMenu.purchaseAction(player,path,affix,tier,message);use.setId("affix-buy-"+id+"-"+tier);use.addClass("ability-use");use.setDisplay(false);buttons.add(use);
            use.setOnClick(e -> {if(e.button==0 && PathDetectorTalents.unlockedTier(player,path,affix)>=tier)submitConnection();});
            use.addEventListener(UIEvents.MOUSE_DOWN,e -> {if(e.button==0 && PathDetectorTalents.unlockedTier(player,path,affix)<tier)awaitingUnlock=true;});
            use.addEventListener(UIEvents.MOUSE_LEAVE,e -> {if(!use.isSelfOrChildHover())awaitingUnlock=false;});
            use.addEventListener(UIEvents.MOUSE_UP,e -> {if(e.button==0)awaitingUnlock=false;});
            use.addEventListener(UIEvents.TICK,e -> {
                boolean visible=editingAffix==affix && editingTier==tier;
                if(!visible)return;
                boolean unlocked=PathDetectorTalents.unlockedTier(player,path,affix)>=tier;
                use.setText(affix.tierLabel(tier)+(unlocked?" · 点击使用":" · 按住解锁并使用"));
                if(awaitingUnlock && unlocked && editor.isDisplayed()) {awaitingUnlock=false;submitConnection();}
            });panel.addChild(use);
        }
        var detail=new Label();detail.addClass("ability-tuning-detail");
        detail.addEventListener(UIEvents.TICK,e -> {
            if(editingAffix!=affix)return;int tier=editingTier;
            boolean unlocked=PathDetectorTalents.unlockedTier(player,path,affix)>=tier;
            detail.setText(PathDetectorTalents.preview(player,path,affix,tier)+"\n"+(unlocked?"已解锁":PathTalentRules.requiredLevel(path,affix)+"级 · "+PathDetectorTalents.bulkPrice(player,path,affix,tier)+"命途点 · 长按1.5秒"));
        });panel.addChild(detail);card.element.addChild(options);
        var input=new Button().setText("");input.setId("affix-input-"+id);input.addClass("ability-port");
        input.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(-6).top(6).width(12).height(12));

        input.setOnClick(e -> {if(e.button==0 && pendingNode!=null)connectEndpoint(pendingNode,affix);});card.element.addChild(input);
        card.element.addEventListener(UIEvents.DRAG_PERFORM,e -> {
            if(e.dragHandler.draggingObject instanceof Connection link) {connectEndpoint(link.node(),affix);e.stopPropagation();}
        });
        addContentChild(card.element);
        if(player.level().isClientSide()) {PathVisuals.frame(card.element,false);PathVisuals.exclusiveWatermark(card.element,affix.owner());PathVisuals.exclusiveState(card.element,affix.owner(),() -> PathDetectorTalents.unlockedTier(player,path,affix)>=0,() -> expanded==affix);}
    }
    private void connectEndpoint(String from,AffixType affix) {
        if(!PathAbilityCircuits.canConnect(player,path,from,PathAbilityDesign.Node.effect(affix,Math.max(0,selected.getOrDefault(affix,0))))) {
            rejectWire(from,PathAbilityDesign.effectId(affix));localHint.setText(PathAbilityCircuits.unavailable(player,path,from,PathAbilityDesign.Node.effect(affix,affixTier(affix))));return;
        }
        if(from.startsWith("root."))connect(Integer.parseInt(from.substring(5)),affix);
        else {
            int root=graphEditor.rootOf(from);
            if(root<0) {localHint.setText("请先将这个节点接入来源接口");return;}
            openEditor(root,affix);editingInputNode=from;
        }
    }
    Vector2f portPosition(String id,boolean output) {
        if(id.startsWith("root."))return new Vector2f(detector.x+198,detector.y+54+Integer.parseInt(id.substring(5))*28);
        if(id.startsWith("effect.")) {
            for(var entry:cards.entrySet())if(PathAbilityDesign.effectId(entry.getKey()).equals(id))return new Vector2f(entry.getValue().x+(output?220:0),entry.getValue().y+12);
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
    private void selectOutput(String id) {closeEditor();selectedSource=id;pendingNode=id;graphEditor.showPalette();localHint.setText("选择节点后左键放置，自动接线");}
    boolean affixShown(AffixType affix) {return shownAffixes.contains(affix);}
    private void showAffixCard(AffixType affix) {
        var card=cards.get(affix);if(card==null)return;
        shownAffixes.add(affix);card.element.setDisplay(true);
    }
    void hideAffixCard(AffixType affix) {
        shownAffixes.remove(affix);var card=cards.get(affix);if(card==null)return;card.element.setDisplay(false);card.options.setDisplay(false);
        card.element.layout(l -> l.height(66));
        if(expanded==affix)expanded=null;
        if(editingAffix==affix)closeEditor();
    }
    void showAffix(AffixType affix) {showAffixCard(affix);localHint.setText("连接技能左侧圆点后选档位");}
    void nodeAddedHint() {localHint.setText("拖动输出圆点连接新节点");}
    public void openNodePalette() {
        if(graphEditor==null)return;
        if(selectedSource==null && visibleSlots>0)selectOutput(PathAbilityDesign.rootId(0));else graphEditor.togglePalette();
    }
    void placementHint(String text) {localHint.setText(text);localHint.setDisplay(true);}
    public void attachNodeTooltips(UIElement root) {if(graphEditor!=null)graphEditor.attachTooltips(root);}
    int affixTier(AffixType affix) {return Math.max(0,selected.getOrDefault(affix,PathDetectorTalents.unlockedTier(player,path,affix)));}
    void placeAffix(AffixType affix,int x,int y) {
        var card=cards.get(affix);card.x=x;card.y=y;card.moved=true;card.element.layout(l -> l.left(x).top(y));showAffixCard(affix);
    }
    void connectPlacedAffix(String source,AffixType affix) {connectEndpoint(source,affix);}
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
        if(!player.level().isClientSide() || (popup!=editor && !"graph-parameter-popup".equals(popup.getId())))return 1;
        return Math.min(PathUiConfig.SUB_UI_SCALE.get().floatValue()*.8f,Math.min(
            Math.max(1,getContentWidth())/Math.max(1,popup.getSizeWidth()),
            Math.max(1,getContentHeight())/Math.max(1,popup.getSizeHeight())));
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
    private void connect(int slot,AffixType affix) {
        openEditor(slot,affix);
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
            if(graphEditor==null || !(e.dragHandler.draggingObject instanceof Move move))return;
            for(var entry:cards.entrySet())if(entry.getValue()==move.card())graphEditor.moveAffix(entry.getKey(),(int)move.card().x,(int)move.card().y);
        });
    }
    private void toggle(AffixType affix) {
        if(player.level().isClientSide())sendMessage("purchase.cancel",new CompoundTag());
        expanded=expanded==affix?null:affix;
        for(var entry:cards.entrySet()) {
            boolean show=entry.getKey()==expanded;entry.getValue().options.setDisplay(show);entry.getValue().element.style(st -> st.zIndex(show?20:0));
            entry.getValue().element.layout(l -> l.height(show?expandedHeight(entry.getKey()):66));
        }
        layoutCards();
    }
    private int expandedHeight(AffixType affix) {return 72+((PathTalentRules.maxTier(path,affix)+7)/7)*27;}
    private void layoutCards() {
        float[] nextY={24,24};int index=0;
        for(var entry:cards.entrySet()) {
            int col=index++%2;var card=entry.getValue();
            if(!card.moved) {
                card.x=330+col*260;card.y=nextY[col];card.element.layout(l -> l.left(card.x).top(card.y));
            }
            nextY[col]+=entry.getKey()==expanded?expandedHeight(entry.getKey())+30:96;
        }
    }
    @Override protected void onLayoutChanged() {
        super.onLayoutChanged();
        if(!initialized && getContentWidth()>0 && getContentHeight()>0) {resetView();initialized=true;}
    }
    public void resetView() {
        setScale(Math.clamp(getContentWidth()/870f,.35f,1f));setOffsetX(-12);setOffsetY(-8);refreshContentTransform();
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
        if(graphEditor!=null)graphEditor.clearSelection();
        if(graphEditor!=null) {graphEditor.closeParameterPopup();graphEditor.cancelPlacement();graphEditor.closePalette();graphEditor.collapseNodes();}
        pendingSlot=-1;pendingNode=null;selectedSource=null;expanded=null;
        closeEditor();
        for(var card:cards.values()) {card.options.setDisplay(false);card.element.layout(l -> l.height(66));card.element.style(st -> st.zIndex(0));}
        var installed=PathAbilityCircuits.graph(player,path).edges();
        shownAffixes.removeIf(affix -> installed.stream().noneMatch(edge -> edge.to().equals(PathAbilityDesign.effectId(affix))));
        for(var entry:cards.entrySet())entry.getValue().element.setDisplay(shownAffixes.contains(entry.getKey()));
        layoutCards();
    }
    String draggedNode() {
        var dragging=getModularUI().getDragHandler().draggingObject;
        if(dragging instanceof String id && PathAbilityCircuits.graph(player,path).nodes().stream().anyMatch(n -> n.id().equals(id)))return id;
        if(dragging instanceof Move move)for(var entry:cards.entrySet())if(entry.getValue()==move.card())return PathAbilityDesign.effectId(entry.getKey());
        return null;
    }
    void historyRestored() {collapseAll();affixLayout=null;}
    public boolean cancelOrCollapse() {
        if(graphEditor!=null && graphEditor.clearSelection())return true;
        if(graphEditor!=null && graphEditor.closeParameterPopup())return true;
        if(graphEditor!=null && graphEditor.cancelPlacement())return true;
        if(graphEditor!=null && graphEditor.closePalette())return true;
        if(player.level().isClientSide())sendMessage("purchase.cancel",new CompoundTag());
        if(editingSlot>=0) {closeEditor();return true;}
        if(pendingNode!=null || selectedSource!=null) {clearNodeWire();localHint.setText("已取消连线");return true;}
        if(graphEditor!=null && graphEditor.collapseNodes())return true;
        if(expanded!=null) {collapseAll();return true;}
        return false;
    }
    private static void fixedText(Button button) {
        button.textStyle(s -> s.adaptiveWidth(false).adaptiveHeight(false));button.text.layout(l -> l.widthPercent(100).heightPercent(100));
    }
}
