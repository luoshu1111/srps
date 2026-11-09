package net.luoshu.srps.neoforge.ui;

import net.luoshu.srps.neoforge.path.trailblaze.TrailblazeNode;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode;
import com.lowdragmc.lowdraglib2.gui.ui.event.*;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.*;
import net.luoshu.srps.neoforge.client.ui.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector2f;

// 在原画布直接增删可拖动中间节点，所有端口连线写入同一技能图。
public final class PathAbilityGraphEditor {
    private enum Category {
        SKILL("技能"),CONDITION("条件"),PROCESS("处理"),NUMBER("数字"),TARGET("目标"),ACTION("动作"),ALL("全部");
        final String name;
        Category(String name) {this.name=name;}
    }
    private static final class Card {
        UIElement element;float x,y;int preset;boolean expanded;
    }
    private final PathAbilityCanvas canvas;
    private final Player player;
    private final PathType path;
    private final Map<String,Card> cards=new HashMap<>();
    private final UIElement palette=new UIElement();
    private final ScrollerView paletteScroll=new ScrollerView();
    private final Label emptyHint=new Label();
    private final Label finishPreview=new Label();
    private final Button finishButton=new Button().setText("补齐");
    private PathAbilityDesign.Graph finishExpected;
    private String finishSource;
    private String finishSignature="";
    private final Map<UIElement,String> choiceIssues=new WeakHashMap<>();
    private boolean showUnavailable,compatibleOnly;
    private final Map<Button,PathAbilityDesign.Node> choices=new LinkedHashMap<>();
    private final Map<UIElement,PathAbilityDesign.Node> tooltipNodes=new WeakHashMap<>();
    private final Map<Button,Category> choiceCategories=new HashMap<>();
    private final Map<Button,String> choiceNames=new HashMap<>();
    private final Map<Category,Button> categoryButtons=new EnumMap<>(Category.class);
    private final TextField search=new TextField();
    private final UIElement categoryBar=new UIElement();
    private final UIElement preview=new UIElement();
    private Category category=Category.SKILL;
    private String query="";
    private PathAbilityDesign.Node placing;
    private String placingSource;
    private float previewX,previewY;
    private String paletteSource;
    private PathAbilityDesign.Graph choiceGraph;
    private PathTalentLoadout.Entry choiceLoadout;
    private float paletteCanvasHeight=-1;
    private boolean paletteOpen;
    private final UIElement channel=new UIElement();
    private PathAbilityDesign.Graph rendered;
    private UIElement parameterPopup;
    private PathAbilitySelection selection;
    public PathAbilityGraphEditor(PathAbilityCanvas canvas,Player player,PathType path,String[] message) {
        this.canvas=canvas;this.player=player;this.path=path;
        channel.setDisplay(false);canvas.addChild(channel);
        channel.onMessage("ability.graph",tag -> {
            if(!(player instanceof ServerPlayer server))return;
            try {
                PathAbilityEditHistory.edit(server,path,() -> {
                switch(tag.getString("operation")) {
                    case "add" -> PathAbilityCircuits.add(server,path,PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("node")).getOrThrow(IllegalArgumentException::new));
                    case "place" -> PathAbilityCircuits.place(server,path,tag.getString("from"),PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("node")).getOrThrow(IllegalArgumentException::new));
                    case "connect" -> PathAbilityCircuits.connectConfigured(server,path,tag.getString("from"),tag.getString("to"),tag.getInt("tier"),tag.getInt("preset"));
                    case "remove" -> PathAbilityCircuits.remove(server,path,tag.getString("id"));
                    case "disconnect" -> PathAbilityCircuits.disconnect(server,path,tag.getString("id"));
                    case "move" -> PathAbilityCircuits.move(server,path,tag.getString("id"),tag.getInt("x"),tag.getInt("y"));
                    case "paste" -> {
                        var addition=PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("graph")).getOrThrow(IllegalArgumentException::new);
                        PathAbilityCircuits.paste(server,path,addition);channel.sendMessage("ability.pasted",tag);
                    }
                    case "selection" -> {
                        var ids=new HashSet<String>();
                        for(var id:tag.getList("ids",Tag.TAG_STRING))ids.add(id.getAsString());
                        int dx=tag.getInt("dx"),dy=tag.getInt("dy");
                        if(Math.abs((long)dx)>2000 || Math.abs((long)dy)>1700)throw new IllegalArgumentException("移动超出画布范围");
                        PathAbilityCircuits.editSelection(server,path,ids,dx,dy,tag.getBoolean("remove"));
                    }
                    case "finish" -> PathAbilityCircuits.finish(server,path,tag.getString("from"),PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("expected")).getOrThrow(IllegalArgumentException::new),tag.getString("signature"));
                    case "setting" -> PathAbilityCircuits.configurePreset(server,path,tag.getString("id"),tag.getInt("preset"));
                    default -> throw new IllegalArgumentException("未知图操作");
                }
                });
                message[0]=tag.getString("operation").equals("connect")?"已连好":tag.getString("operation").equals("move")?"位置已保存":"节点已更新";
            } catch(IllegalArgumentException exception) {message[0]=exception.getMessage();}
        });
        buildPalette();
        refresh();
        selection=new PathAbilitySelection(canvas,player,path,this);
        channel.onMessage("ability.pasted",tag -> {
            if(player.level().isClientSide())selection.pasted(PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("graph")).getOrThrow());
        });
        channel.onMessage("ability.history",tag -> {
            if(!(player instanceof ServerPlayer server))return;
            try {
                var restored=PathAbilityEditHistory.restore(server,path,tag.getBoolean("redo"));
                var response=new CompoundTag();response.put("graph",PathAbilityDesign.Graph.CODEC.encodeStart(NbtOps.INSTANCE,restored).getOrThrow());
                channel.sendMessage("ability.restored",response);message[0]=tag.getBoolean("redo")?"已重做":"已撤销";
            } catch(IllegalArgumentException error) {message[0]=error.getMessage();}
        });
        channel.onMessage("ability.restored",tag -> {
            if(!player.level().isClientSide())return;
            canvas.historyRestored();selection.pasted(PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("graph")).getOrThrow());
        });
        canvas.addEventListener(UIEvents.TICK,e -> refresh());
        preview.setId("graph-placement-preview");preview.addClass("graph-placement-preview");preview.setAllowHitTest(false);preview.setDisplay(false);canvas.addContentChild(preview);
        if(player.level().isClientSide())preview.style(st -> st.overlayTexture(new com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture(1,0xFFE8CC92)));
        canvas.addEventListener(UIEvents.MOUSE_MOVE,e -> {if(placing!=null)updatePreview(e.x,e.y);},true);
        canvas.addEventListener(UIEvents.MOUSE_DOWN,e -> {
            if(placing==null || e.button!=0)return;
            updatePreview(e.x,e.y);place();e.stopImmediatePropagation();
        },true);
        for(var affix:PathTalentRules.configurableAffixes(path))canvas.select("#affix-card-"+affix.getSerializedName()).findFirst().ifPresent(card -> {
            String nodeId=PathAbilityDesign.effectId(affix);bindBudgetState(card,nodeId);
            var tooltipNode=PathAbilityDesign.Node.effect(affix,0);tooltipNodes.put(card,tooltipNode);
            for(int tier=0;tier<=PathTalentRules.maxTier(path,affix);tier++) {
                var tierNode=tooltipNode.withTier(tier);
                canvas.select("#affix-tier-"+affix.getSerializedName()+"-"+tier).findFirst().ifPresent(element -> tooltipNodes.put(element,tierNode));
            }
            for(String prefix:List.of("affix-header-","affix-toggle-"))canvas.select("#"+prefix+affix.getSerializedName()).findFirst().ifPresent(element -> tooltipNodes.put(element,tooltipNode));
            var output=new Button().setText("");output.addClass("ability-port");output.setId("graph-out-"+nodeId);
            output.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(214).top(6).width(12).height(12));
            output.addEventListener(UIEvents.MOUSE_DOWN,e -> canvas.beginNodeWire(output,nodeId,e));
            output.addEventListener(UIEvents.MOUSE_UP,e -> {if(e.button==0)canvas.chooseNodeOutput(nodeId);});
            output.addEventListener(UIEvents.DRAG_SOURCE_UPDATE,canvas::updateNodeWire);output.addEventListener(UIEvents.DRAG_END,e -> canvas.finishNodeWire());card.addChild(output);
            tooltipNodes.put(output,PathAbilityDesign.Node.effect(affix,0));
            var disconnect=new Button().setText("×");disconnect.addClass("graph-disconnect");disconnect.setId("graph-disconnect-"+affix.getSerializedName());
            disconnect.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(-22).top(5).width(12).height(12));
            disconnect.style(st -> st.tooltips(Component.literal("删除技能节点及相连的线，保留已解锁档位")));
            disconnect.setOnClick(e -> {if(e.button==0) {operation("remove",PathAbilityDesign.effectId(affix));canvas.hideAffixCard(affix);}});card.addChild(disconnect);
        });
    }
    private void bindBudgetState(UIElement element,String id) {
        if(player.level().isClientSide())element.addEventListener(UIEvents.TICK,e -> {
            if(PathAbilityCircuits.overBudget(player,path,id))element.addClass("ability-over-budget");
            else element.removeClass("ability-over-budget");
        });
    }
    boolean beginSelection(UIEvent event) {return selection!=null && placing==null && !paletteOpen && parameterPopup==null && canvas.selectedSource()==null && selection.begin(event);}
    boolean dragSelection(UIEvent event) {return selection!=null && selection.drag(event);}
    boolean clearSelection() {return selection!=null && selection.clear();}
    void sendSelection(Set<String> ids,int dx,int dy,boolean remove) {
        var tag=new CompoundTag();tag.putString("operation","selection");
        var list=new ListTag();ids.forEach(id -> list.add(StringTag.valueOf(id)));tag.put("ids",list);
        tag.putInt("dx",dx);tag.putInt("dy",dy);tag.putBoolean("remove",remove);channel.sendMessage("ability.graph",tag);
    }
    void paste(PathAbilityDesign.Graph graph) {
        var tag=new CompoundTag();tag.putString("operation","paste");tag.put("graph",PathAbilityDesign.Graph.CODEC.encodeStart(NbtOps.INSTANCE,graph).getOrThrow());channel.sendMessage("ability.graph",tag);
    }
    void history(boolean redo) {var tag=new CompoundTag();tag.putBoolean("redo",redo);channel.sendMessage("ability.history",tag);}
    void previewSelection(PathAbilityDesign.Node node,int dx,int dy) {
        if(node.kind()==PathAbilityDesign.Kind.AFFIX)canvas.placeAffix(node.affix(),node.x()+dx,node.y()+dy);
        else {
            var card=cards.get(node.id());if(card==null)return;
            card.x=node.x()+dx;card.y=node.y()+dy;card.element.layout(l -> l.left(card.x).top(card.y));
        }
    }
    private int connectionColor(String from,PathAbilityDesign.Node target) {
        return PathAbilityCircuits.canConnect(player,path,from,target) && !PathAbilityCircuits.wouldOverBudget(player,path,from,target)?progressColor(from):0xFFFF6464;
    }
    private int progressColor(String id) {
        double remaining=PathAbilityCircuits.remaining(player,path,id);
        if(remaining<=0)return remaining==0 && PathAbilityCircuits.rootOf(PathAbilityCircuits.graph(player,path),id)>=0?0xFF72D69A:0xFFFF6464;
        return PathAbilityCircuits.skillBudgetExhausted(player,path,id)?0xFFFFD36B:0xFFD5E7EF;
    }
    public int wireColor(String from,float px,float py) {
        for(var node:PathAbilityCircuits.graph(player,path).nodes()) {
            var position=canvas.portPosition(node.id(),false);if(position==null)continue;
            float width=node.kind()==PathAbilityDesign.Kind.AFFIX?220:78;
            if(px>=position.x-10 && px<=position.x+width && Math.abs(py-position.y)<34)
                return connectionColor(from,node);
        }
        for(var affix:PathTalentRules.configurableAffixes(path))if(canvas.affixShown(affix)) {
            var position=canvas.portPosition(PathAbilityDesign.effectId(affix),false);
            if(position!=null && px>=position.x-10 && px<=position.x+220 && Math.abs(py-position.y)<34)
                return connectionColor(from,PathAbilityDesign.Node.effect(affix,canvas.affixTier(affix)));
        }
        return progressColor(from);
    }
    private void buildPalette() {
        palette.setId("ability-node-palette");palette.addClass("graph-palette");palette.setDisplay(false);
        palette.style(s -> s.zIndex(PathUiLayers.PALETTE));
        palette.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(8).top(8).width(244));
        var header=new UIElement().addClass("graph-palette-header");
        var title=new Label().setText("节点");title.setId("graph-palette-title");title.addClass("graph-palette-title");header.addChild(title);
        canvas.dragPopup(title,palette,"node-palette");
        search.setId("graph-palette-search");search.addClass("graph-search");search.setAnyString();
        search.textFieldStyle(st -> st.fontSize(7).placeholder(Component.literal("搜索名字或用途")));
        search.setTextResponder(value -> {query=value.strip().toLowerCase(Locale.ROOT);choiceGraph=null;refreshChoices();});header.addChild(search);
        var clear=new Button().setText("清空");clear.setId("graph-search-clear");clear.addClass("graph-search-clear");
        clear.setOnClick(e -> {if(e.button==0)search.setText("");});header.addChild(clear);
        finishButton.setId("graph-finish");finishButton.addClass("graph-finish");
        finishButton.style(s -> s.tooltips(Component.literal("先预览，再确认补齐；只使用已解锁技能")));
        finishButton.setOnClick(e -> {if(e.button==0)finish();});header.addChild(finishButton);
        var close=new Button().setText("x");close.setId("graph-palette-close");close.addClass("graph-palette-close");
        close.setOnClick(e -> {if(e.button==0)closePalette();});header.addChild(close);palette.addChild(header);
        var tabs=categoryBar;tabs.setId("graph-categories");tabs.addClass("graph-categories");
        for(var value:Category.values()) {
            var button=new Button().setText(value.name);button.addClass("graph-category");button.setId("graph-category-"+value.name().toLowerCase(Locale.ROOT));
            button.setOnClick(e -> {if(e.button==0) {category=value;choiceGraph=null;refreshChoices();}});categoryButtons.put(value,button);tabs.addChild(button);
        }
        palette.addChild(tabs);
        var blocked=new Button().setText("查看不可接");blocked.setId("graph-show-unavailable");blocked.addClass("graph-show-unavailable");
        blocked.setOnClick(e -> {if(e.button==0) {showUnavailable=!showUnavailable;blocked.setText(showUnavailable?"只看可接":"查看不可接");choiceGraph=null;refreshChoices();}});
        var compatible=new Button().setText("相容");compatible.setId("graph-show-compatible");compatible.addClass("graph-show-compatible");
        compatible.setOnClick(e -> {if(e.button==0) {
            compatibleOnly=!compatibleOnly;
            if(compatibleOnly) {category=Category.ALL;compatible.addClass("selected-category");}
            else compatible.removeClass("selected-category");
            choiceGraph=null;refreshChoices();
        }});
        var filters=new UIElement().addClass("graph-palette-filters");filters.addChildren(blocked,compatible);palette.addChild(filters);
        finishPreview.setId("graph-finish-preview");finishPreview.addClass("graph-finish-preview");finishPreview.setDisplay(false);palette.addChild(finishPreview);
        paletteScroll.setId("graph-palette-scroll");paletteScroll.addClass("graph-palette-scroll");
        paletteScroll.scrollerStyle(st -> st.mode(ScrollerMode.VERTICAL).verticalScrollDisplay(ScrollDisplay.ALWAYS).horizontalScrollDisplay(ScrollDisplay.NEVER).scrollerViewStyle(3).minScrollPixel(24).maxScrollPixel(48));
        paletteScroll.viewContainer.addClass("graph-icon-grid").addClass("tooltip-icon-list");paletteScroll.viewContainer.layout(l -> l.widthPercent(100));paletteScroll.viewPort.layout(l -> l.paddingAll(0));palette.addChild(paletteScroll);
        var processing=Category.PROCESS;
        for(var kind:List.of(PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.CHANCE,PathAbilityDesign.Kind.INTERVAL,PathAbilityDesign.Kind.DISTANCE,
            PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.STORE,PathAbilityDesign.Kind.STRENGTH,PathAbilityDesign.Kind.BELOW,PathAbilityDesign.Kind.ABOVE))addChoice(processing,kind,PathAbilityRule.Modifier.LOW_HEALTH);
        for(var kind:List.of(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.BASE_VALUE,PathAbilityDesign.Kind.HEALTH,PathAbilityDesign.Kind.MISSING_HEALTH,
            PathAbilityDesign.Kind.TB_FOOD,PathAbilityDesign.Kind.ENERGY,PathAbilityDesign.Kind.TARGET_HEALTH,PathAbilityDesign.Kind.TARGET_MISSING,PathAbilityDesign.Kind.EQUIPMENT))addChoice(Category.NUMBER,kind,PathAbilityRule.Modifier.LOW_HEALTH);
        var conditions=Category.CONDITION;
        for(var condition:PathAbilityRule.Modifier.values())addChoice(conditions,PathAbilityDesign.Kind.CONDITION,condition);
        var targets=Category.TARGET;
        for(var kind:List.of(PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.OTHER,PathAbilityDesign.Kind.ALLY,PathAbilityDesign.Kind.ENEMIES))addChoice(targets,kind,PathAbilityRule.Modifier.LOW_HEALTH);
        var actions=Category.ACTION;
        for(var kind:List.of(PathAbilityDesign.Kind.HEAL,PathAbilityDesign.Kind.HARM,PathAbilityDesign.Kind.REPAIR))addChoice(actions,kind,PathAbilityRule.Modifier.LOW_HEALTH);
        if(path==PathType.TRAILBLAZE)for(var type:TrailblazeNode.values())
            addChoice(switch(type.category()) {case 0 -> Category.CONDITION;case 1 -> Category.NUMBER;case 2 -> Category.PROCESS;default -> Category.ACTION;},type.kind(),PathAbilityRule.Modifier.LOW_HEALTH);
        var skills=Category.SKILL;
        for(var affix:PathTalentRules.configurableAffixes(path)) {
            var button=choiceButton(skills,"graph-add-effect-"+affix.getSerializedName(),affix.displayName(),skillDescription(affix));
            var node=PathAbilityDesign.Node.effect(affix,0);choices.put(button,node);tooltipNodes.put(button,node);
            if(player.level().isClientSide()){PathVisuals.exclusiveWatermark(button,node.exclusivePath());PathVisuals.exclusiveState(button,node.exclusivePath());}
            button.setOnClick(e -> {if(e.button==0)beginPlacement(node,e);});
            if(player.level().isClientSide())AbilityGraphVisuals.skillIcon((Button)button.getChildren().stream().filter(c -> c.hasClass("graph-choice-icon")).findFirst().orElseThrow(),affix);
        }
        emptyHint.setId("graph-palette-empty");emptyHint.addClass("graph-palette-empty");paletteScroll.addScrollViewChild(emptyHint);
        palette.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);canvas.addChild(palette);
        palette.addEventListener(UIEvents.TICK,e -> refreshChoices());
        if(player.level().isClientSide())PathVisuals.frame(palette,false);
    }
    private Button choiceButton(Category group,String id,String name,String hint) {
        var button=new Button().setText("");button.setId(id);button.addClass("graph-choice");button.addClass("ability-square");
        var icon=new Button().setText("");icon.addClass("ability-square");icon.addClass("graph-choice-icon");icon.setAllowHitTest(false);button.addChild(icon);
        button.style(st -> st.tooltips(Component.literal(name),Component.literal(hint)));
        if(player.level().isClientSide())button.style(st -> st.overlayTexture(new com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture(1,0xFF3A4D5D)));
        paletteScroll.addScrollViewChild(button);choiceCategories.put(button,group);choiceNames.put(button,name+" "+hint);return button;
    }
    private void addChoice(Category row,PathAbilityDesign.Kind kind,PathAbilityRule.Modifier condition) {
        var button=choiceButton(row,"graph-add-"+(kind==PathAbilityDesign.Kind.CONDITION?condition.getSerializedName():kind.getSerializedName()),kind==PathAbilityDesign.Kind.CONDITION?condition.displayName():kind.label(),description(kind,condition));
        button.style(st -> st.tooltips(nodeTooltips(kind,condition)));
        choices.put(button,new PathAbilityDesign.Node("preview",kind,AffixType.SPEED,0,condition,0,0));
        tooltipNodes.put(button,choices.get(button));
        if(player.level().isClientSide()){PathVisuals.exclusiveWatermark(button,choices.get(button).exclusivePath());PathVisuals.exclusiveState(button,choices.get(button).exclusivePath());}
        button.setOnClick(e -> {if(e.button==0)beginPlacement(choices.get(button),e);});
        if(player.level().isClientSide())AbilityGraphVisuals.icon((Button)button.getChildren().stream().filter(c -> c.hasClass("graph-choice-icon")).findFirst().orElseThrow(),kind,condition);
    }
    private void refreshChoices() {
        if(!paletteOpen)return;
        if(canvas.getContentHeight()>0 && paletteCanvasHeight!=canvas.getContentHeight()) {
            paletteCanvasHeight=canvas.getContentHeight();
            float height=Math.min(148,Math.max(80,paletteCanvasHeight-24));
            palette.layout(l -> l.height(height));
        }
        var source=canvas.selectedSource();var graph=PathAbilityCircuits.graph(player,path);var loadout=player.getData(net.luoshu.srps.neoforge.initial.SrpsPathData.TALENTS).entry(path);
        if(finishExpected!=null && (!finishExpected.equals(graph) || !Objects.equals(finishSource,source)))resetFinish();
        if(Objects.equals(source,paletteSource) && graph.equals(choiceGraph) && loadout.equals(choiceLoadout))return;
        paletteSource=source;choiceGraph=graph;choiceLoadout=loadout;int count=0;
        finishButton.setActive(PathAbilityCircuits.completion(player,path,source).filter(nodes -> !nodes.isEmpty()).isPresent());
        for(var entry:choices.entrySet()) {
            var node=entry.getValue();boolean available=PathAbilityCircuits.canConnect(player,path,source,node)
                && (node.kind()!=PathAbilityDesign.Kind.AFFIX || !canvas.affixShown(node.affix()));
            boolean shown=compatibleOnly?node.affinity(path)==PathNodeAffinities.Status.GOOD:available || showUnavailable;
            var group=choiceCategories.get(entry.getKey());
            shown&=node.belongsTo(path);
            shown&=(category==Category.ALL || category==group) && (query.isBlank() || (choiceNames.get(entry.getKey())+" "+description(node.kind(),node.condition())).toLowerCase(Locale.ROOT).contains(query));
            entry.getKey().setDisplay(shown);entry.getKey().setActive(available);
            entry.getKey().style(s -> s.color(available?0xFFFFFFFF:0xFF637586));
            choiceIssues.put(entry.getKey(),available || !shown?"":node.kind()==PathAbilityDesign.Kind.AFFIX && canvas.affixShown(node.affix())?"已经放在画布上":PathAbilityCircuits.unavailable(player,path,source,node));
            if(shown)count++;
        }
        paletteTitleText(count);
        for(var entry:categoryButtons.entrySet()) {if(entry.getKey()==category)entry.getValue().addClass("selected-category");else entry.getValue().removeClass("selected-category");}
        emptyHint.setText(compatibleOnly?"没有匹配的相容节点":source==null?"从接口右边的圆点开始":"没有可接项：试试补齐、清空搜索或换个输出点");emptyHint.setDisplay(count==0);
        paletteScroll.verticalScroller.setValue(0f);
    }
    private void refresh() {
        var graph=PathAbilityCircuits.graph(player,path);if(graph.equals(rendered))return;rendered=graph;
        var source=canvas.selectedSource();
        if(source!=null && !source.startsWith("root.") && graph.nodes().stream().noneMatch(node -> node.id().equals(source))) {
            cancelPlacement();closePalette();canvas.clearNodeWire();
        }
        var present=new HashSet<String>();
        for(var node:graph.nodes())if(node.kind()!=PathAbilityDesign.Kind.AFFIX && node.belongsTo(path)) {
            present.add(node.id());var card=cards.get(node.id());
            if(card==null || card.preset!=node.preset()) {
                if(card!=null)card.element.removeSelf();boolean expanded=card!=null && card.expanded;card=buildNode(node);card.expanded=expanded;
                if(expanded)expand(card,true);
                cards.put(node.id(),card);canvas.addContentChild(card.element);
            }
            card.x=node.x();card.y=node.y();card.element.layout(l -> l.left(node.x()).top(node.y()));
        }
        for(String id:List.copyOf(cards.keySet()))if(!present.contains(id)) {cards.get(id).element.removeSelf();cards.remove(id);}
    }
    private Card buildNode(PathAbilityDesign.Node node) {
        var card=new Card();card.x=node.x();card.y=node.y();card.preset=node.preset();var body=new UIElement();card.element=body;
        body.setId("graph-node-"+node.id());body.addClass("graph-node");
        body.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(node.x()).top(node.y()).width(78).height(66));
        var title=new Label().setText(node.label());title.setId("graph-title-"+node.id());title.addClass("graph-node-title");body.addChild(title);
        final float[] start=new float[2];
        body.addEventListener(UIEvents.MOUSE_DOWN,e -> {if(e.button==0 && PathAbilitySelection.isDragArea(body,e.target)) {e.stopImmediatePropagation();start[0]=card.x;start[1]=card.y;body.startDrag(node.id(),null);}},true);
        body.addEventListener(UIEvents.DRAG_SOURCE_UPDATE,e -> {
            if(!node.id().equals(e.dragHandler.draggingObject))return;
            var origin=canvas.contentRoot.getLocalMouse(e.dragStartX,e.dragStartY);var mouse=canvas.contentRoot.getLocalMouse(e.x,e.y);
            card.x=Math.clamp(start[0]+mouse.x-origin.x,-500,1500);card.y=Math.clamp(start[1]+mouse.y-origin.y,-500,1200);
            body.layout(l -> l.left(card.x).top(card.y));
        });
        body.addEventListener(UIEvents.DRAG_END,e -> {
            if(!node.id().equals(e.dragHandler.draggingObject))return;
            var tag=new CompoundTag();tag.putString("operation","move");tag.putString("id",node.id());tag.putInt("x",(int)card.x);tag.putInt("y",(int)card.y);channel.sendMessage("ability.graph",tag);
        });
        var icon=new Button().setText("");icon.addClass("graph-node-icon");icon.addClass("ability-square");
        icon.style(st -> st.tooltips(nodeTooltips(node.kind(),node.condition())));
        tooltipNodes.put(icon,node);tooltipNodes.put(body,node);
        icon.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(27).top(22).width(24).height(24));
        if(player.level().isClientSide())AbilityGraphVisuals.icon(icon,node.kind(),node.condition());body.addChild(icon);
        var remove=new Button().setText("×");remove.addClass("graph-remove");remove.setId("graph-remove-"+node.id());
        remove.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(64).top(1).width(12).height(12));remove.style(st -> st.tooltips(Component.literal("删除节点及相连的线")));
        remove.setOnClick(e -> {if(e.button==0)operation("remove",node.id());});body.addChild(remove);
        var input=new Button().setText("");input.addClass("ability-port");input.setId("graph-in-"+node.id());
        input.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(-5).top(27).width(10).height(10));body.addChild(input);
        input.style(st -> st.tooltips(Component.literal("把线拖到这里")));

        input.setOnClick(e -> {if(e.button==0 && canvas.pendingSource()!=null)connect(canvas.pendingSource(),node.id(),0);});
        input.addEventListener(UIEvents.DRAG_PERFORM,e -> {if(e.dragHandler.draggingObject instanceof PathAbilityCanvas.Connection link) {connect(link.node(),node.id(),0);e.stopPropagation();}});
        {
            var output=new Button().setText("");output.addClass("ability-port");output.setId("graph-out-"+node.id());
            output.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(73).top(27).width(10).height(10));output.style(st -> st.tooltips(Component.literal("点击看能接什么，或拖线连接")));
            output.addEventListener(UIEvents.MOUSE_DOWN,e -> canvas.beginNodeWire(output,node.id(),e));
            output.addEventListener(UIEvents.MOUSE_UP,e -> {if(e.button==0)canvas.chooseNodeOutput(node.id());});
            output.addEventListener(UIEvents.TICK,e -> {if(node.id().equals(canvas.selectedSource()))output.addClass("selected-source");else output.removeClass("selected-source");});
            output.addEventListener(UIEvents.DRAG_SOURCE_UPDATE,canvas::updateNodeWire);output.addEventListener(UIEvents.DRAG_END,e -> canvas.finishNodeWire());body.addChild(output);
        }
        if(!node.kind().presets().isEmpty()) {
            var options=new UIElement().addClass("ability-affix-options").addClass("graph-node-options");options.setDisplay(false);
            options.addChild(PathAbilityNodeSettings.create(node,path,value -> {
                var tag=new CompoundTag();tag.putString("operation","setting");tag.putString("id",node.id());tag.putInt("preset",value);channel.sendMessage("ability.graph",tag);
            }));body.addChild(options);
            var toggle=new Button().setText("");toggle.setId("graph-toggle-"+node.id());toggle.addClass("ability-expand");
            toggle.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(47).top(1).width(12).height(12));
            if(player.level().isClientSide())PathVisuals.abilityGlyph(toggle,3,() -> card.expanded);
            toggle.setOnClick(e -> {if(e.button==0)expand(card,!card.expanded);});body.addChild(toggle);
        }
        bindBudgetState(body,node.id());
        if(player.level().isClientSide()) {PathVisuals.frame(body,false);PathVisuals.exclusiveWatermark(body,node.exclusivePath());PathVisuals.exclusiveState(body,node.exclusivePath());}return card;
    }
    public Vector2f position(String id,boolean output) {var card=cards.get(id);return card==null?null:new Vector2f(card.x+(output?78:0),card.y+32);}
    public void connect(String from,String to,int tier) {
        var node=PathAbilityCircuits.graph(player,path).nodes().stream().filter(n -> n.id().equals(to)).findFirst().orElse(null);
        if(node==null)return;
        if(!PathAbilityCircuits.canConnect(player,path,from,node)) {canvas.rejectWire(from,to);canvas.placementHint(PathAbilityCircuits.unavailable(player,path,from,node));return;}
        if(node.kind()==PathAbilityDesign.Kind.AFFIX) {canvas.connectPlacedAffix(from,node.affix());return;}
        java.util.function.IntConsumer submit=preset -> {
            var tag=new CompoundTag();tag.putString("operation","connect");tag.putString("from",from);tag.putString("to",to);tag.putInt("tier",tier);tag.putInt("preset",preset);channel.sendMessage("ability.graph",tag);closePalette();canvas.clearNodeWire();
        };
        if(node.kind().presets().isEmpty())submit.accept(node.preset());else chooseParameters(node,submit);

    }
    private void expand(Card card,boolean show) {
        card.expanded=show;
        if(show)card.element.addClass("expanded-node");else card.element.removeClass("expanded-node");
        card.element.select(".graph-node-options").findFirst().ifPresent(options -> options.setDisplay(show));
        card.element.layout(l -> l.width(show?220:78).height(show?176:66));card.element.style(st -> st.zIndex(show?20:0));
        card.element.select(".ability-expand").forEach(toggle -> toggle.layout(l -> l.left(show?185:47).top(show?7:1).width(show?18:12).height(show?18:12)));
        card.element.select(".graph-remove").forEach(remove -> remove.layout(l -> l.left(show?-22:64).top(show?5:1)));
    }
    public boolean collapseNodes() {
        boolean changed=false;
        for(var card:cards.values())if(card.expanded) {changed=true;expand(card,false);}
        return changed;
    }
    public int rootOf(String id) {
        var graph=PathAbilityCircuits.graph(player,path);String current=id;
        for(int i=0;i<25;i++) {
            if(current.startsWith("root."))return Integer.parseInt(current.substring(5));
            String target=current;var incoming=graph.edges().stream().filter(edge -> edge.to().equals(target)).findFirst();
            if(incoming.isEmpty())return -1;current=incoming.get().from();
        }
        return -1;
    }
    private void operation(String operation,String id) {var tag=new CompoundTag();tag.putString("operation",operation);tag.putString("id",id);channel.sendMessage("ability.graph",tag);}
    public void drawWires(net.minecraft.client.gui.GuiGraphics graphics,float x,float y) {
        var graph=PathAbilityCircuits.graph(player,path);
        if(placing!=null) {
            var from=canvas.portPosition(placingSource,true);
            if(from!=null)PathVisuals.curve(graphics,x+from.x,y+from.y,x+previewX,y+previewY+(placing.kind()==PathAbilityDesign.Kind.AFFIX?12:32),connectionColor(placingSource,placing));
        }
        for(var edge:graph.edges()) {
            var from=canvas.portPosition(edge.from(),true);var to=canvas.portPosition(edge.to(),false);if(from==null || to==null)continue;
            PathVisuals.curve(graphics,x+from.x,y+from.y,x+to.x,y+to.y,progressColor(edge.from()));
        }
    }
    public void togglePalette() {if(paletteOpen)closePalette();else showPalette();}
    public void showPalette() {
        clearSelection();
        closeParameterPopup();
        paletteOpen=true;
        if(canvas.getModularUI()!=null)canvas.getModularUI().select("#ability-node-tooltip").forEach(tooltip -> tooltip.setDisplay(false));
        category=Category.SKILL;compatibleOnly=false;
        palette.select("#graph-show-compatible").forEach(button -> button.removeClass("selected-category"));
        choiceGraph=null;refreshChoices();palette.setDisplay(true);
    }
    public boolean paletteHovered() {return paletteOpen && palette.isSelfOrChildHover();}
    public boolean closePalette() {boolean was=paletteOpen;paletteOpen=false;palette.setDisplay(false);resetFinish();return was;}
    private void resetFinish() {finishExpected=null;finishSource=null;finishSignature="";finishPreview.setDisplay(false);finishButton.setText("补齐");}
    private void previewFinish() {
        var source=canvas.selectedSource();var additions=PathAbilityCircuits.completion(player,path,source).filter(nodes -> !nodes.isEmpty());if(additions.isEmpty())return;
        finishSource=source;finishExpected=PathAbilityCircuits.graph(player,path);finishSignature=PathAbilityCircuits.completionSignature(additions.get());
        finishPreview.setText("将补："+String.join(" → ",additions.get().stream().map(n -> n.kind()==PathAbilityDesign.Kind.AFFIX?n.affix().displayName()+" "+n.affix().tierLabel(n.tier()):n.kind().label()).toList()));
        finishPreview.setDisplay(true);finishButton.setText("确认");finishButton.setActive(true);
    }
    private void finish() {
        if(finishExpected==null) {
            previewFinish();return;
        }
        var tag=new CompoundTag();tag.putString("operation","finish");tag.putString("from",finishSource);
        tag.putString("signature",finishSignature);
        tag.put("expected",PathAbilityDesign.Graph.CODEC.encodeStart(NbtOps.INSTANCE,finishExpected).getOrThrow());channel.sendMessage("ability.graph",tag);closePalette();canvas.clearNodeWire();
    }
    private void paletteTitleText(int count) {
        palette.select("#graph-palette-title",Label.class).findFirst().ifPresent(title -> title.setText("节点  "+count));
    }
    private void beginPlacement(PathAbilityDesign.Node node,UIEvent event) {
        String source=canvas.selectedSource();
        if(!PathAbilityCircuits.canConnect(player,path,source,node))return;
        placing=node;placingSource=source;closePalette();
        for(var child:List.copyOf(preview.getChildren()))child.removeSelf();
        var title=new Label().setText(node.kind()==PathAbilityDesign.Kind.AFFIX?node.affix().displayName():node.kind()==PathAbilityDesign.Kind.CONDITION?node.condition().displayName():node.kind().label());
        title.addClass("graph-preview-title");title.setAllowHitTest(false);preview.addChild(title);
        var icon=new Button().setText("");icon.addClass("graph-preview-icon");icon.addClass("ability-square");icon.setAllowHitTest(false);preview.addChild(icon);
        if(player.level().isClientSide()) {
            PathVisuals.exclusiveWatermark(preview,node.exclusivePath());PathVisuals.exclusiveState(preview,node.exclusivePath());
            if(node.kind()==PathAbilityDesign.Kind.AFFIX)AbilityGraphVisuals.skillIcon(icon,node.affix());else AbilityGraphVisuals.icon(icon,node.kind(),node.condition());
        }
        preview.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).width(node.kind()==PathAbilityDesign.Kind.AFFIX?220:78).height(66));
        preview.setDisplay(true);updatePreview(event.x,event.y);canvas.placementHint("移动鼠标选位置，左键放下并接线，右键取消");
    }
    private void updatePreview(float x,float y) {
        if(placing==null)return;
        var point=canvas.contentRoot.worldToLocalLayoutOffset(new Vector2f(x,y));
        previewX=Math.clamp(point.x-(placing.kind()==PathAbilityDesign.Kind.AFFIX?110:39),-500,1500);
        previewY=Math.clamp(point.y-33,-500,1200);preview.layout(l -> l.left(previewX).top(previewY));
    }
    private void place() {
        if(placing==null)return;
        var template=placing;String source=placingSource;
        if(!PathAbilityCircuits.canConnect(player,path,source,template)) {cancelPlacement();canvas.placementHint("这里已经接不了它了，请重新选择");return;}
        String id=template.kind()==PathAbilityDesign.Kind.AFFIX?PathAbilityDesign.effectId(template.affix()):"node-"+UUID.randomUUID().toString().replace("-","").substring(0,12);
        int tier=template.kind()==PathAbilityDesign.Kind.AFFIX?canvas.affixTier(template.affix()):0;
        var node=new PathAbilityDesign.Node(id,template.kind(),template.affix(),tier,template.condition(),(int)previewX,(int)previewY,template.preset());
        if(template.kind()==PathAbilityDesign.Kind.AFFIX)canvas.placeAffix(template.affix(),(int)previewX,(int)previewY);
        placing=null;placingSource=null;preview.setDisplay(false);
        if(node.kind()==PathAbilityDesign.Kind.AFFIX) {
            canvas.connectPlacedAffix(source,node.affix());canvas.placementHint("选好档位并解锁后，会自动接好");return;
        }
        java.util.function.IntConsumer submit=preset -> {
            var configured=node.withPreset(preset);
            var tag=new CompoundTag();tag.putString("operation","place");tag.putString("from",source);tag.put("node",PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,configured).getOrThrow());channel.sendMessage("ability.graph",tag);
            canvas.clearNodeWire();canvas.placementHint("已放下并接好，点右边的圆点继续添加");
        };
        if(node.kind().presets().isEmpty())submit.accept(node.preset());else chooseParameters(node,submit);
    }
    private void chooseParameters(PathAbilityDesign.Node node,java.util.function.IntConsumer submit) {
        closeParameterPopup();closePalette();canvas.clearNodeWire();canvas.placementHint("滑动选择参数和费用，确认后完成连接");
        parameterPopup=new UIElement().addClass("ability-link-editor");parameterPopup.setId("graph-parameter-popup");
        parameterPopup.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(8).top(8).width(220));
        parameterPopup.style(st -> st.zIndex(PathUiLayers.PARAMETERS));
        var title=new Label().setText(node.label()+" · 连接参数").addClass("ability-editor-title");parameterPopup.addChild(title);
        canvas.dragPopup(title,parameterPopup,"graph-parameters");
        var settings=PathAbilityNodeSettings.create(node,path,value -> {submit.accept(value);closeParameterPopup();});
        settings.setId("graph-connection-setting");
        settings.select(".ability-slider").forEach(slider -> slider.setId("graph-connection-slider"));
        settings.select(".ability-editor-choice").forEach(button -> button.setId("graph-connection-confirm"));
        parameterPopup.addChild(settings);
        var cancel=new Button().setText("取消连接");cancel.setId("graph-parameter-cancel");cancel.addClass("ability-editor-choice");
        cancel.setOnClick(e -> {if(e.button==0)closeParameterPopup();});parameterPopup.addChild(cancel);
        parameterPopup.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);
        var popup=parameterPopup;popup.addEventListener(UIEvents.LAYOUT_CHANGED,e -> canvas.clampPopup(popup));
        canvas.addChild(popup);canvas.positionParameterPopup(popup);
        if(player.level().isClientSide())PathVisuals.frame(parameterPopup,false);
    }
    public boolean closeParameterPopup() {
        if(parameterPopup==null)return false;parameterPopup.removeSelf();parameterPopup=null;return true;
    }

    public boolean cancelPlacement() {
        if(placing==null)return false;placing=null;placingSource=null;preview.setDisplay(false);canvas.placementHint("已取消放置");return true;
    }
    public void attachTooltips(UIElement root) {
        if(player.level().isClientSide())selection.attachShortcuts(root);
        if(player.level().isClientSide())AbilityNodeTooltip.install(root,element -> {
            var rule=canvas.ruleTooltip(element);if(rule!=null)return rule;
            if(root.getModularUI()!=null)for(var hovered=root.getModularUI().getLastHoveredElement();hovered!=null;hovered=hovered.getParent())
                if(hovered.hasClass("graph-node-setting") || hovered.hasClass("ability-expand"))return null;
            var node=tooltipNodes.get(element);if(node==null)return null;
            if(node.kind()==PathAbilityDesign.Kind.AFFIX && !element.getId().startsWith("affix-tier-"))node=node.withTier(canvas.affixTier(node.affix()));
            var basic=tooltipContent(node);
            if(element.getId().startsWith("affix-tier-"))basic=new AbilityNodeTooltip.Content(node.affix().tierLabel(node.tier()),PathDetectorTalents.preview(player,path,node.affix(),node.tier()),basic.provided(),basic.required(),basic.details());
            String budgetId=choiceIssues.containsKey(element) && canvas.selectedSource()!=null?canvas.selectedSource():node.id();
            var graph=PathAbilityCircuits.graph(player,path);int rootIndex=PathAbilityCircuits.rootOf(graph,budgetId);
            int capacity=rootIndex<0?0:PathInterfaceGrowth.capacity(player,path,rootIndex);
            String progress=PathAbilityDesign.Node.number(capacity-PathAbilityCircuits.remaining(player,path,budgetId))+"/"+capacity;
            var issue=choiceIssues.getOrDefault(element,"");
            var fee=Component.literal(PathAbilityDesign.Node.number(node.cost(path)));
            var affinity=node.affinity(path);
            if(affinity.color()>=0)fee.withStyle(style -> style.withColor(affinity.color()));
            return new AbilityNodeTooltip.Content(basic.title(),basic.summary()+(issue.isEmpty()?"":" · 不可接："+issue),basic.provided(),basic.required(),basic.details(),fee,progress,progressColor(budgetId),path,affinity,node.exclusivePath());
        });
    }
    private AbilityNodeTooltip.Content tooltipContent(PathAbilityDesign.Node node) {
        var kind=node.kind();var condition=node.condition();
        if(kind==PathAbilityDesign.Kind.AFFIX) {
            var affix=node.affix();int tier=node.tier(),owned=PathDetectorTalents.unlockedTier(player,path,affix);
            var details=new ArrayList<String>();
            details.add("档位："+affix.tierLabel(tier)+(owned>=tier?" · 已解锁":" · 需解锁"));
            details.add(PathDetectorTalents.preview(player,path,affix,tier));
            details.add("持续"+PathTalentDurationUpgrades.seconds(player,path)+"秒；重复触发只刷新时间");
            if(!affix.exclusive())details.add("强度上限100%，不超过已购档位");
            boolean empty=!affix.exclusive() && !affix.isRepair() && affix!=AffixType.FOOD && affix.value(tier)<=1;
            return new AbilityNodeTooltip.Content(affix.displayName(),empty?"此档无增益":skillDescription(affix),List.of("触发","自身"),affix.exclusive()?List.of("触发"):List.of("触发","可选强度"),List.copyOf(details));
        }
        if(kind.trailblaze()) {
            var type=TrailblazeNode.of(kind);
            return new AbilityNodeTooltip.Content(node.label(),type.effect(node),type.number()?List.of("数字"):type.action()?List.of("触发","自身"):List.of("触发"),type.action()?List.of("触发","虚数能"):List.of("触发"),type.details(node));
        }
        String provided=switch(kind) {
            case CONDITION,COUNT,CHANCE -> "触发";
            case TB_FOOD,EVENT_VALUE,RATIO,STORE,BASE_VALUE,HEALTH,MISSING_HEALTH,ENERGY,TARGET_HEALTH,TARGET_MISSING,EQUIPMENT -> "数字";
            case STRENGTH -> "强度";
            case INTERVAL,DISTANCE,BELOW,ABOVE -> "触发";
            case SELF,OTHER,ALLY,ENEMIES -> "生物";
            default -> "无";
        };
        List<String> required=switch(kind) {
            case TB_FOOD,CONDITION,COUNT,CHANCE,SELF,INTERVAL,DISTANCE,BASE_VALUE,HEALTH,MISSING_HEALTH,ENERGY,EQUIPMENT -> List.of("触发");
            case EVENT_VALUE -> List.of("伤害");
            case RATIO,STORE,STRENGTH,BELOW,ABOVE -> List.of("数字");
            case TARGET_HEALTH,TARGET_MISSING -> List.of("生物");
            case OTHER -> List.of("触发","对方");
            case ALLY -> List.of("触发","队友");
            case ENEMIES -> List.of("触发","敌人");
            default -> List.of("数字","生物","虚数能");
        };
        var details=new ArrayList<String>();
        switch(kind) {
            case TB_FOOD,HEALTH,MISSING_HEALTH,ENERGY,TARGET_HEALTH,TARGET_MISSING,EQUIPMENT -> {
                details.add("比例范围0～1");
                details.add("状态不能换成伤害或凭空回血");
            }
            case BASE_VALUE -> {details.add("每秒最多提供0.5；5秒内所有接口合计最多2");details.add("只用于治疗或修复，不能造成伤害");}
            case STRENGTH -> {details.add("数字映射到所选强度上限，最高100%");details.add("状态1、伤害10或效果数字2，达到所选上限");details.add("仅控制自己已购的属性技能，不增加档位");}
            case BELOW,ABOVE -> {details.add("触发时比较生命、能量或装备的比例，满足才继续");details.add("消耗本次状态数字");}
            case INTERVAL -> {}
            case DISTANCE -> {details.add("累计实际疾跑距离");details.add("传送、乘骑和异常位移不计入距离");}
            case CONDITION -> {
                details.add("放在计数前：只数符合条件的次数");
                details.add("放在计数后：先数次数，再检查条件");
            }
            case COUNT -> details.add("分叉不重复计数");
            case CHANCE -> {details.add("独立判定，无保底");details.add("失败时停止");}
            case EVENT_VALUE -> {details.add("数字来自这次真正打出或承受的伤害");details.add("疾跑没有伤害可读；同一条连线只能读取一次");}
            case RATIO -> {details.add("不能重复取比例");details.add("先接“伤害数值”；一次事件的数字在接口间平分");}
            case STORE -> {details.add("10秒未使用则清空");details.add("未生效时保留积攒；修改参数或连线会清空");}
            case SELF -> details.add("选择自己；接“伤害”不会伤到自己");
            case OTHER -> {details.add("选择这次交手的活着的生物；没有对方就不生效");details.add("伤害不会打到队友，也不会绕过服务器PVP规则");}
            case ALLY -> {details.add(node.presetLabel()+"内选1名看得见的队友，不包括自己");details.add("优先选剩余生命比例最低的人；没有队友就不生效");}
            case ENEMIES -> {details.add(node.presetLabel()+"内按远近选最多3个看得见的敌人，平分数字");details.add("排除自己、队友和自己的宠物；不绕过PVP规则");}
            default -> {
                if(kind==PathAbilityDesign.Kind.HARM)details.add("伤害只接受真实伤害数字，不能选自己");
                details.add(kind==PathAbilityDesign.Kind.REPAIR?"只修整数耐久，小数舍去；多人平分后可能不足1":"每1数字最多改变1点生命；多个生物平分数字");
                details.add("每点消耗2虚数能；此类效果共用1秒冷却");
                details.add("每次最多2点；5秒内合计最多4点");
                details.add("未生效部分退还能量");
            }
        }
        String summary=switch(kind) {
            case COUNT -> "每触发"+node.presetLabel()+"，继续一次";case CHANCE -> "每次有"+node.presetLabel()+"概率继续";
            case BELOW -> "数字不超过"+node.presetLabel()+"时继续";case ABOVE -> "数字达到"+node.presetLabel()+"时继续";
            case INTERVAL -> "每"+node.presetLabel()+"最多继续一次";case DISTANCE -> "每实际疾跑"+node.presetLabel()+"，继续一次";
            case RATIO -> "留下数字的"+node.presetLabel()+"，最多2";case STORE -> "攒满"+node.presetLabel()+"再释放";
            case BASE_VALUE -> "每次申请至多"+node.presetLabel()+"恢复数字";
            case ALLY -> "选择"+node.presetLabel()+"内最缺血的队友";case ENEMIES -> "选择"+node.presetLabel()+"内最多3个敌人";
            default -> description(kind,condition);
        };
        if(kind.terminal())details.add("成功后输出实际效果数字；可转为强度，不能复制恢复费用");
        return new AbilityNodeTooltip.Content(node.label(),summary,kind.terminal()?List.of("触发","实际效果数字"):List.of(provided),required,List.copyOf(details));
    }
    public void moveAffix(AffixType affix,int x,int y) {
        if(!PathAbilityCircuits.managed(player,path))return;
        var tag=new CompoundTag();tag.putString("operation","move");tag.putString("id",PathAbilityDesign.effectId(affix));tag.putInt("x",x);tag.putInt("y",y);channel.sendMessage("ability.graph",tag);
    }
    private static Component[] nodeTooltips(PathAbilityDesign.Kind kind,PathAbilityRule.Modifier condition) {
        String name=kind==PathAbilityDesign.Kind.CONDITION?condition.displayName():kind.label();
        if(kind==PathAbilityDesign.Kind.HEAL || kind==PathAbilityDesign.Kind.HARM || kind==PathAbilityDesign.Kind.REPAIR)
            return new Component[]{Component.literal(name),Component.literal(description(kind,condition)),Component.literal("每点耗2虚数能；共用1秒冷却"),Component.literal("5秒内合计最多4点")};
        return new Component[]{Component.literal(name),Component.literal(description(kind,condition))};
    }
    private static String description(PathAbilityDesign.Kind kind,PathAbilityRule.Modifier condition) {
        if(kind.trailblaze())return TrailblazeNode.of(kind).summary();
        return switch(kind) {
            case TB_FOOD -> "读出剩余饱食度比例";
            case HEALTH -> "读出自己剩余生命的比例";
            case MISSING_HEALTH -> "缺血越多，数字越大";
            case ENERGY -> "读出剩余虚数能的比例";
            case TARGET_HEALTH -> "读出所选生物的剩余生命比例";
            case TARGET_MISSING -> "所选生物缺血越多，数字越大";
            case EQUIPMENT -> "读出自己最破损装备的损耗比例";
            case BASE_VALUE -> "提供少量用于恢复的数字";
            case STRENGTH -> "用数字控制技能强弱，不超过已购档位";
            case BELOW -> "数字不超过一半时继续";
            case ABOVE -> "数字达到一半时继续";
            case INTERVAL -> "每秒最多继续一次";
            case DISTANCE -> "每实际疾跑10格，继续一次";
            case CONDITION -> switch(condition) {
                case SNEAKING -> "蹲下时才继续";case LOW_HEALTH -> "生命剩下一半或更少时才继续";
                case GROUNDED -> "站在地面时才继续";case AIRBORNE -> "离开地面时才继续";
                case IN_WATER -> "在水里时才继续";case DRY -> "离开水时才继续";
            };
            case COUNT -> "每触发3次，继续1次";
            case CHANCE -> "每次有20%概率继续";
            case EVENT_VALUE -> "把这次伤害变成数字";
            case RATIO -> "留下数字的20%，最多2";
            case STORE -> "攒满2点再释放，10秒不用会清空";
            case SELF -> "选择自己";
            case OTHER -> "选择这次交手的生物";
            case ALLY -> "选6格内血量比例最低的可见队友";
            case ENEMIES -> "选6格内最多3个可见敌人，平分效果";
            case HEAL -> "给选中的生物回血";
            case HARM -> "伤害选中的生物，不伤队友";
            case REPAIR -> "修复目标装备，最多2点耐久";
            case AFFIX -> "沿用技能已解锁的档位和持续时间";
            default -> throw new IllegalArgumentException("未知节点描述");
        };
    }
    private static String skillDescription(AffixType affix) {
        return switch(affix) {
            case SPEED -> "让自己跑得更快";case DEFENSE -> "让自己更能扛";case DAMAGE -> "让自己打得更疼";
            case HEALING -> "让自己受到的治疗更多";case ARMOR_REPAIR -> "慢慢修好身上的盔甲";
            case WEAPON_REPAIR -> "慢慢修好手里的武器";case SHIELD_REPAIR -> "慢慢修好手里的盾牌";
            case LONG_JUMP -> "疾跑起跳时大幅向前跃出";case CLIMBING -> "按住疾跑键和前进键，在任意位置攀升";case AIR_STEER -> "空中再按跳跃键，朝视线冲刺";
            case FOOD -> "慢慢补充饱食度";case PHASE_STEP -> "撞墙时花虚数能穿过去";
            case WATER_WALK -> "可以走在水面上";case UNDERWATER_SPEED -> "在水下游得更快";
            default -> "命途专属技能，放下后可以选档位";
        };
    }
}
