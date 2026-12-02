package net.luoshu.srps.neoforge.ui.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.ui.common.*;

import net.luoshu.srps.neoforge.system.path.general.ability.*;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.data.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.*;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.*;
import net.luoshu.srps.neoforge.client.ui.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector2f;
import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import java.util.function.*;
import java.util.stream.IntStream;
import net.minecraft.client.gui.GuiGraphics;

public final class PathAbilityGraphEditor {
    private enum Category {
        PROCESS("srps.path_ability_graph_editor.text_49"),NUMBER("srps.parameter.number"),TARGET("srps.path_ability_graph_editor.text_48"),JUDGMENT("srps.path_ability_graph_editor.text_47"),ACTION("srps.path_ability_graph_editor.text_46"),ALL("srps.path_ability_graph_editor.text_45");
        final String name;
        Category(String name) {this.name=name;}
    }
    private static final class Card {
        PathAbilityDesign.Node configuration;UIElement element;float x,y;int width;boolean expanded;
    }
    private record PaletteChoice(Button button, boolean connectable, boolean exclusive,
                                 PathNodeAffinities.Status affinity, long missingParameters) {}
    private final PathAbilityCanvas canvas;
    private final Player player;
    private final PathType path;
    private final CompoundTag snapshot;
    private final Map<String,Card> cards=new HashMap<>();
    private final UIElement palette=new UIElement();
    private ScrollerView paletteScroll;
    private final Label emptyHint=new Label();
    private final Label finishPreview=new Label();
    private Button finishButton;
    private PathAbilityDesign.Graph finishExpected;
    private String finishSource;
    private String finishSignature="";
    private final Map<UIElement,String> choiceIssues=new WeakHashMap<>();
    private boolean showUnavailable=true,compatibleOnly;
    private final Map<Button,PathAbilityDesign.Node> choices=new LinkedHashMap<>();
    private final Map<UIElement,Supplier<AbilityNodeTooltip.Content>> settingTooltips=new WeakHashMap<>();
    private final Map<UIElement,PathAbilityDesign.Node> tooltipNodes=new WeakHashMap<>();
    private final Map<Button,Category> choiceCategories=new HashMap<>();
    private final Map<Category,Button> categoryButtons=new EnumMap<>(Category.class);
    private TextField search;
    private final UIElement categoryBar=new UIElement();
    private final UIElement preview=new UIElement();
    private Category category=Category.ALL;
    private String query="";
    private PathAbilityDesign.Node placing;
    private String placingSource;
    private float previewX,previewY;
    private String paletteSource;
    private PathAbilityDesign.Graph choiceGraph;
    private List<PathAbilityRule> choiceRules;
    private float paletteCanvasHeight=-1;
    private boolean paletteOpen,firstNodePalette;
    private Button firstConnectable;
    private final UIElement channel=new UIElement();
    private PathAbilityDesign.Graph rendered;
    private PathNodePricing pricing;
    private PathAbilityDesign.Graph budgetGraph;
    private AbilityGraphBudget budget;
    private final Map<PathAbilityDesign.Edge,PathVisuals.Curve> wireCurves=new HashMap<>();
    private PathAbilityDesign.Edge pendingDisconnect;
    private UIElement parameterPopup;
    private PathAbilitySelection selection;
    private AnchorBindingDialog anchorPicker;
    public PathAbilityGraphEditor(PathAbilityCanvas canvas,Player player,PathType path,Component[] message) {
        this(canvas,player,path,message,null,null);
    }
    PathAbilityGraphEditor(PathAbilityCanvas canvas,Player player,PathType path,Component[] message,CompoundTag snapshot,PathAbilityDesign.Graph previewGraph) {
        this.canvas=canvas;this.player=player;this.path=path;this.snapshot=snapshot;
        pricing=snapshot==null?PathNodePricing.forPlayer(player,path):
            new PathNodePricing(path,snapshot.getInt("level"),snapshot.getBoolean("playing_card"));
        if(previewGraph!=null) {
            rendered=previewGraph;
            for(var node:rendered.nodes()) {
                var card=buildNode(node);cards.put(node.id(),card);canvas.addContentChild(card.element);
            }
            return;
        }
        channel.setDisplay(false);canvas.addChild(channel);
        anchorPicker=new AnchorBindingDialog(channel,player);
        channel.onMessage("ability.graph",tag -> {
            if(!(player instanceof ServerPlayer server))return;
            try {
                PathAbilityEditHistory.edit(server,path,() -> {
                switch(tag.getString("operation")) {
                    case "add" -> {
                        PathAbilityCircuits.add(server,path,PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("node")).getOrThrow(IllegalArgumentException::new));
                        SrpsSounds.playNodeAction(server);
                    }
                    case "place" -> {
                        var node=PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("node")).getOrThrow(IllegalArgumentException::new);
                        String source=tag.getString("from");
                        PathAbilityCircuits.place(server,path,source,node);
                        if(!node.kind().configurable() && !PathAbilityCircuits.interfaceJudgment(source,node))SrpsSounds.playNodeAction(server);
                    }
                    case "connect" -> PathAbilityCircuits.connectConfigured(server,path,tag.getString("from"),tag.getString("to"),PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("node")).getOrThrow(IllegalArgumentException::new));
                    case "remove" -> PathAbilityCircuits.remove(server,path,tag.getString("id"));
                    case "disconnect" -> PathAbilityCircuits.disconnect(server,path,tag.getString("id"));
                    case "disconnect_output" -> PathAbilityCircuits.disconnect(server,path,tag.getString("id"),true);
                    case "disconnect_edge" -> PathAbilityCircuits.disconnect(server,path,new PathAbilityDesign.Edge(tag.getString("from"),tag.getString("to")));
                    case "move" -> {
                        var before=PathAbilityCircuits.graph(server,path);
                        PathAbilityCircuits.move(server,path,tag.getString("id"),tag.getInt("x"),tag.getInt("y"));
                        if(!before.equals(PathAbilityCircuits.graph(server,path)))SrpsSounds.playNodeAction(server);
                    }
                    case "paste" -> {
                        var addition=PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("graph")).getOrThrow(IllegalArgumentException::new);
                        PathAbilityCircuits.paste(server,path,addition);channel.sendMessage("ability.pasted",tag);
                        SrpsSounds.playNodeAction(server);
                    }
                    case "selection" -> {
                        var ids=new HashSet<String>();
                        for(var id:tag.getList("ids",Tag.TAG_STRING))ids.add(id.getAsString());
                        int dx=tag.getInt("dx"),dy=tag.getInt("dy");
                        if(Math.abs((long)dx)>2000 || Math.abs((long)dy)>1700)throw Texts.error("srps.path_ability_graph_editor.text_44");
                        PathAbilityCircuits.editSelection(server,path,ids,dx,dy,tag.getBoolean("remove"));
                        if(!tag.getBoolean("remove") && (dx!=0 || dy!=0))SrpsSounds.playNodeAction(server);
                    }
                    case "finish" -> {
                        PathAbilityCircuits.finish(server,path,tag.getString("from"),PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("expected")).getOrThrow(IllegalArgumentException::new),tag.getString("signature"));
                        SrpsSounds.playNodeAction(server);
                    }
                    case "setting" -> PathAbilityCircuits.configurePreset(server,path,tag.getString("id"),PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("node")).getOrThrow(IllegalArgumentException::new));
                    default -> throw Texts.error("srps.path_ability_graph_editor.text_43");
                }
                });
                message[0]=Texts.component(tag.getString("operation").startsWith("disconnect")?"srps.path_ability_graph_editor.text_42":tag.getString("operation").equals("connect")?"srps.path_ability_graph_editor.text_41":tag.getString("operation").equals("move")?"srps.path_ability_graph_editor.text_40":"srps.path_ability_graph_editor.text_39");
            } catch(IllegalArgumentException exception) {message[0]=Texts.component(Texts.message(exception));}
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
                channel.sendMessage("ability.restored",response);message[0]=Texts.component(tag.getBoolean("redo")?"srps.path_ability_graph_editor.text_38":"srps.path_ability_graph_editor.text_37");
            } catch(IllegalArgumentException error) {message[0]=Texts.component(Texts.message(error));}
        });
        channel.onMessage("ability.restored",tag -> {
            if(!player.level().isClientSide())return;
            canvas.historyRestored();selection.pasted(PathAbilityDesign.Graph.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("graph")).getOrThrow());
        });
        canvas.addEventListener(UIEvents.TICK,e -> refresh());
        preview.setId("graph-placement-preview");preview.addClass("graph-placement-preview");preview.setAllowHitTest(false);preview.setDisplay(false);canvas.addContentChild(preview);
        if(player.level().isClientSide())preview.style(st -> st.overlayTexture(new ColorBorderTexture(1,0xFFE8CC92)));
        canvas.addEventListener(UIEvents.MOUSE_MOVE,e -> {if(placing!=null)updatePreview(e.x,e.y);},true);
        canvas.addEventListener(UIEvents.MOUSE_DOWN,e -> {
            if(placing==null || e.button!=0)return;
            updatePreview(e.x,e.y);place();e.stopImmediatePropagation();
        },true);
    }
    private void bindBudgetState(UIElement element,String id) {
        if(snapshot!=null) {
            int root=PathAbilityCircuits.rootOf(rendered,id);
            if(root>=0 && snapshot.getList("slots",Tag.TAG_COMPOUND).getCompound(root).getDouble("remaining")<0)element.addClass("ability-over-budget");
            return;
        }
        if(player.level().isClientSide())element.addEventListener(UIEvents.TICK,e -> {
            boolean over=budget().remaining(id)<0;
            if(over!=element.hasClass("ability-over-budget")) {
                if(over)element.addClass("ability-over-budget");else element.removeClass("ability-over-budget");
            }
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
        var card=cards.get(node.id());if(card==null)return;
        card.x=node.x()+dx;card.y=node.y()+dy;card.element.layout(l -> l.left(card.x).top(card.y));
    }
    private int connectionColor(String from,PathAbilityDesign.Node target) {
        return PathAbilityCircuits.canConnect(player,path,from,target) && !PathAbilityCircuits.wouldOverBudget(player,path,from,target)?wireColor(from):0xFFFF6464;
    }
    private int progressColor(String id) {
        int root=snapshot==null?budget().root(id):PathAbilityCircuits.rootOf(rendered,id);
        double remaining=snapshot==null?budget().remaining(id):
            root<0?0:snapshot.getList("slots",Tag.TAG_COMPOUND).getCompound(root).getDouble("remaining");
        if(remaining<=0)return remaining==0 && root>=0?0xFF72D69A:0xFFFF6464;
        return remaining<4?0xFFFFD36B:0xFFD5E7EF;
    }
    private int wireColor(String from) {
        int color=canvas.referencePreview?0xFFD5E7EF:progressColor(from);
        if(color!=0xFFD5E7EF)return color;
        var theme=PathUiSkin.current();
        int normal=theme.color("graph_wire",theme.color("wire_normal",color));
        return from.equals(canvas.selectedSource())?theme.color("graph_wire_selected",normal):normal;
    }
    public int wireColor(String from,float px,float py) {
        for(var node:PathAbilityCircuits.graph(player,path).nodes()) {
            var position=canvas.portPosition(node.id(),false);if(position==null)continue;
            float width=cards.get(node.id()).width;
            if(px>=position.x-10 && px<=position.x+width && Math.abs(py-position.y)<34)
                return connectionColor(from,node);
        }
        return wireColor(from);
    }
    private void buildPalette() {
        paletteScroll=new ScrollerView();
        finishButton=EditorIcon.COMPLETE.button("srps.path_ability_graph_editor.text_33");
        search=new TextField();
        palette.setId("ability-node-palette");palette.addClass("graph-palette");palette.setDisplay(false);
        palette.style(s -> s.zIndex(PathUiLayers.PALETTE));
        palette.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(8).top(8).width(244));
        var header=new UIElement().addClass("graph-palette-header").addClass("tooltip-icon-list");
        var title=new Label().setText(Texts.component("srps.path_ability_graph_editor.text_36"));title.setId("graph-palette-title");title.addClass("graph-palette-title");header.addChild(title);
        canvas.dragPopup(title,palette,"node-palette");
        search.setId("graph-palette-search");search.addClass("graph-search");search.setAnyString();
        search.textFieldStyle(st -> st.placeholder(Texts.component("srps.path_ability_graph_editor.text_35")));
        search.setTextResponder(value -> {query=value.strip().toLowerCase(Locale.ROOT);choiceGraph=null;refreshChoices();});header.addChild(search);
        var clear=EditorIcon.CLEAR.button("srps.path_ability_graph_editor.text_34");clear.setId("graph-search-clear");clear.addClass("graph-search-clear");
        clear.setOnClick(e -> {if(e.button==0)search.setText("");});header.addChild(clear);
        finishButton.setId("graph-finish");finishButton.addClass("graph-finish");
        finishButton.setOnClick(e -> {if(e.button==0)finish();});header.addChild(finishButton);
        var close=EditorIcon.CLOSE.button("srps.editor.close");close.setId("graph-palette-close");close.addClass("graph-palette-close");
        close.setOnClick(e -> {if(e.button==0)closePalette();});header.addChild(close);palette.addChild(header);
        var tabs=categoryBar;tabs.setId("graph-categories");tabs.addClass("graph-categories");
        for(var value:Category.values()) {
            var button=new Button().setText(value.name);button.addClass("graph-category");button.setId("graph-category-"+value.name().toLowerCase(Locale.ROOT));
            button.setOnClick(e -> {if(e.button==0) {category=value;choiceGraph=null;refreshChoices();}});categoryButtons.put(value,button);tabs.addChild(button);
        }
        palette.addChild(tabs);
        var blocked=new Button().setText(Texts.component("srps.path_ability_graph_editor.text_32"));blocked.setId("graph-show-unavailable");blocked.addClass("graph-show-unavailable");
        blocked.setOnClick(e -> {if(e.button==0) {showUnavailable=!showUnavailable;blocked.setText(showUnavailable?"srps.path_ability_graph_editor.text_32":"srps.path_ability_graph_editor.text_31");choiceGraph=null;refreshChoices();}});
        var compatible=new Button().setText(Texts.component("srps.path_ability_graph_editor.text_30"));compatible.setId("graph-show-compatible");compatible.addClass("graph-show-compatible");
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
        for(var kind:PathAbilityDesign.Kind.availableTypes()) {
            var group=Category.valueOf(kind.definition().category().name().replace("OPERATOR","PROCESS"));
            addChoice(group,kind);
        }
        emptyHint.setId("graph-palette-empty");emptyHint.addClass("graph-palette-empty");paletteScroll.addScrollViewChild(emptyHint);
        palette.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);canvas.addChild(palette);
        palette.addEventListener(UIEvents.TICK,e -> refreshChoices());
        if(player.level().isClientSide())palette.addEventListener(UIEvents.LAYOUT_CHANGED,e -> canvas.clampPopup(palette));
        if(player.level().isClientSide())PathVisuals.frame(palette,false);
    }
    private Button choiceButton(Category group,String id,String name,String hint) {
        var button=new Button().setText("");button.setId(id);button.addClass("graph-choice");button.addClass("ability-square");
        var icon=new Button().setText("");icon.addClass("ability-square");icon.addClass("graph-choice-icon");icon.setAllowHitTest(false);button.addChild(icon);
        button.style(st -> st.tooltips(Texts.component(name),Texts.component(hint)));
        if(player.level().isClientSide())PathUiSkin.applyFrame(PathUiSkin.Surface.PANEL_FRAME,button,new ColorBorderTexture(1,0xFF3A4D5D));
        paletteScroll.addScrollViewChild(button);choiceCategories.put(button,group);return button;
    }
    private void addChoice(Category row,PathAbilityDesign.Kind kind) {
        var button=choiceButton(row,"graph-add-"+(kind.elementId()),kind.label(),description(kind));
        button.style(st -> st.tooltips(nodeTooltips(kind)));
        choices.put(button,PathNodeUnlocks.plan(kind)==null?PathAbilityDesign.Node.module("preview",kind,0,0):PathNodeUnlocks.plan(kind).initial().relocated("preview",0,0));
        tooltipNodes.put(button,choices.get(button));
        if(player.level().isClientSide())AbilityGraphVisuals.exclusive(button,choices.get(button));
        button.setOnClick(e -> {if(e.button==0)beginPlacement(tooltipNodes.get(button),e);});
        if(player.level().isClientSide())AbilityGraphVisuals.icon((Button)button.getChildren().stream().filter(c -> c.hasClass("graph-choice-icon")).findFirst().orElseThrow(),kind);
    }
    private Set<String> choiceUnlocks=Set.of();
    private void refreshChoices() {
        if(!paletteOpen)return;
        if(canvas.getContentHeight()>0 && paletteCanvasHeight!=canvas.getContentHeight()) {
            paletteCanvasHeight=canvas.getContentHeight();
            float height=Math.min(148,Math.max(80,paletteCanvasHeight-24));
            palette.layout(l -> l.height(height));
        }
        var source=canvas.selectedSource();var graph=PathAbilityCircuits.graph(player,path);var rules=IntStream.range(0,5).mapToObj(i -> PathAbilitySources.rule(player,path,i)).toList();
        if(finishExpected!=null && (!finishExpected.equals(graph) || !Objects.equals(finishSource,source)))resetFinish();
        var unlocks=PathNodeUnlocks.owned(player);
        if(Objects.equals(source,paletteSource) && graph.equals(choiceGraph) && rules.equals(choiceRules) && unlocks.equals(choiceUnlocks))return;
        choiceUnlocks=unlocks;
        paletteSource=source;choiceGraph=graph;choiceRules=rules;
        int root=PathAbilityCircuits.rootOf(graph,source);
        var trigger=root<0?SrpsTriggers.NONE:rules.get(root).trigger();
        var visible=new ArrayList<PaletteChoice>();
        var hidden=new ArrayList<UIElement>();
        finishButton.setActive(PathAbilityCircuits.completion(player,path,source).filter(nodes -> !nodes.isEmpty()).isPresent());
        for(var entry:choices.entrySet()) {
            var button=entry.getKey();
            var node=entry.getValue();
            boolean shown=(!firstNodePalette || !PathAbilityCircuits.interfaceJudgment(source,node))
                && PathNodeUnlocks.available(unlocks,node)
                && (category==Category.ALL || category==choiceCategories.get(button))
                && (query.isBlank() || Texts.format("srps.path_ability_graph_editor.format_3",node.kind().label(),description(node.kind())).toLowerCase(Locale.ROOT).contains(query));
            boolean available=false;
            if(shown) {
                for(var candidate:node.kind().definition().paletteVariants(node)) {
                    if(PathAbilityCircuits.canConnect(player,path,source,candidate)) {
                        node=candidate;
                        available=true;
                        break;
                    }
                }
                shown=(available || showUnavailable && !firstNodePalette) && (!compatibleOnly || node.affinity(path)==PathNodeAffinities.Status.GOOD);
            }
            button.setDisplay(shown);
            button.setActive(available);
            if(!shown) {
                hidden.add(button);
                continue;
            }
            tooltipNodes.put(button,node);
            choiceIssues.put(button,available?"":PathAbilityCircuits.unavailable(player,path,source,node));
            if(player.level().isClientSide())AbilityGraphVisuals.exclusive(button,node);
            boolean exclusive=node.configuration().exclusivePath()!=null || node.kind().definition().imaginaryEnergyExclusive();
            long missing=AbilityParameterFeedback.evaluate(graph,source,trigger,node,true,path).required().stream()
                .filter(parameter -> !parameter.available() && !parameter.optional()).count();
            visible.add(new PaletteChoice(button,available,exclusive,node.affinity(path),missing));
        }
        visible.sort(Comparator.comparing((PaletteChoice choice) -> choice.affinity() == PathNodeAffinities.Status.INCOMPATIBLE)
            .thenComparing(PaletteChoice::connectable,Comparator.reverseOrder())
            .thenComparing(PaletteChoice::exclusive,Comparator.reverseOrder())
            .thenComparing(PaletteChoice::affinity)
            .thenComparingLong(PaletteChoice::missingParameters));
        var order=new ArrayList<UIElement>();
        firstConnectable=visible.stream().filter(PaletteChoice::connectable).map(PaletteChoice::button).findFirst().orElse(null);
        visible.forEach(choice -> order.add(choice.button()));
        order.addAll(hidden);
        order.add(emptyHint);
        paletteScroll.viewContainer.reorderChildren(order);
        int count=visible.size();
        paletteTitleText(count);
        for(var entry:categoryButtons.entrySet()) {if(entry.getKey()==category)entry.getValue().addClass("selected-category");else entry.getValue().removeClass("selected-category");}
        if(firstNodePalette && query.isBlank() && category==Category.ALL && !compatibleOnly)
            emptyHint.setText(Texts.component("srps.editor.first_node_empty"));
        else emptyHint.setText(compatibleOnly?"srps.path_ability_graph_editor.text_29":source==null?"srps.path_ability_graph_editor.text_28":"srps.path_ability_graph_editor.text_27");
        emptyHint.setDisplay(count==0);
        paletteScroll.verticalScroller.setValue(0f);
    }
    private void refresh() {
        budget=null;
        var currentPricing=PathNodePricing.forPlayer(player,path);
        boolean feeChanged=!currentPricing.equals(pricing);
        pricing=currentPricing;
        var graph=PathAbilityCircuits.graph(player,path);if(graph.equals(rendered) && !feeChanged)return;clearPendingDisconnect();var previous=rendered;rendered=graph;
        wireCurves.keySet().retainAll(graph.edges());
        var source=canvas.selectedSource();
        if(source!=null && !source.startsWith("root.") && graph.nodes().stream().noneMatch(node -> node.id().equals(source))) {
            cancelPlacement();closePalette();canvas.clearNodeWire();
        }
        var present=new HashSet<String>();
        for(var node:graph.nodes())if(PathAbilityDesign.Kind.availableTypes().contains(node.kind())) {
            present.add(node.id());var card=cards.get(node.id());
            if(card==null || feeChanged || !card.configuration.configuration().equals(node.configuration())
                || previous!=null && PathAbilityCircuits.duplicateMultiplier(previous,node)!=PathAbilityCircuits.duplicateMultiplier(graph,node)) {
                if(card!=null)card.element.removeSelf();boolean expanded=card!=null && card.expanded;card=buildNode(node);card.expanded=expanded;
                if(expanded)expand(card,true);
                cards.put(node.id(),card);canvas.addContentChild(card.element);
            }
            card.x=node.x();card.y=node.y();card.element.layout(l -> l.left(node.x()).top(node.y()));
        }
        for(String id:List.copyOf(cards.keySet()))if(!present.contains(id)) {cards.get(id).element.removeSelf();cards.remove(id);}
    }
    private Card buildNode(PathAbilityDesign.Node node) {
        var card=new Card();card.x=node.x();card.y=node.y();card.configuration=node;var body=new UIElement();card.element=body;
        card.width=nodeWidth(node.kind());
        body.setId("graph-node-"+node.id());body.addClass("graph-node");
        body.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(node.x()).top(node.y()).width(card.width).height(66));
        if(canvas.referencePreview) {
            body.addClass("reference-node");
            body.layout(l -> l.heightAuto().minHeight(66));
            var title=new Label().setText(Texts.component(node.kind().label()));
            title.setId("graph-title-"+node.id());title.addClass("graph-node-title");
            title.textStyle(style -> style.adaptiveHeight(true));
            body.addChild(title);
        } else {
            var title=new PathEllipsisLabel().setText(node.kind().terminal()?node.kind().label():node.label());title.setId("graph-title-"+node.id());title.addClass("graph-node-title");body.addChild(title);
            if(node.kind().terminal())addActionDetails(body,node);
        }
        if(!node.kind().terminal() || canvas.referencePreview) {
            if(!node.kind().terminal())body.addClass("graph-parameter-node");
            var icon=new Button().setText("");icon.addClass("graph-node-icon");icon.addClass("ability-square");
            if(canvas.referencePreview)icon.addClass("reference-node-icon");
            else {
                icon.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(27).top(22).width(24).height(24));
                icon.style(st -> st.tooltips(nodeTooltips(node.kind())));
                tooltipNodes.put(icon,node);
            }
            if(player.level().isClientSide())AbilityGraphVisuals.icon(icon,node.kind());body.addChild(icon);
        }
        if(canvas.referencePreview) {
            var setting=referenceSetting(node,player);
            if(!setting.getString().isEmpty()) {
                var caption=new Label().setText(setting);
                caption.addClass("ability-node-note").addClass("reference-node-setting");
                caption.textStyle(style -> style.adaptiveHeight(true));
                body.addChild(caption);
            }
            addPort(body,node.id(),false);
            addPort(body,node.id(),true);
            PathVisuals.frame(body,false);
            AbilityGraphVisuals.exclusive(body,node);
            return card;
        }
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
        tooltipNodes.put(body,node);
        var remove=new Button().setText("×");remove.addClass("graph-remove");remove.setId("graph-remove-"+node.id());
        if(player.level().isClientSide())PathVisuals.button(remove);
        remove.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(node.kind().terminal()?204:64).top(node.kind().terminal()?5:1).width(12).height(12));remove.style(st -> st.tooltips(Texts.component("srps.path_ability_graph_editor.text_26")));
        remove.setOnClick(e -> {if(e.button==0)operation("remove",node.id());});body.addChild(remove);
        var input=addPort(body,node.id(),false);
        input.style(st -> st.tooltips(Texts.component("srps.path_ability_graph_editor.text_25")));

        input.setOnClick(e -> {if(e.button==0 && canvas.pendingSource()!=null)connect(canvas.pendingSource(),node.id());});
        input.addEventListener(UIEvents.MOUSE_DOWN,e -> disconnectPort(node.id(),false,e));
        input.addEventListener(UIEvents.DRAG_PERFORM,e -> {if(e.dragHandler.draggingObject instanceof PathAbilityCanvas.Connection link) {connect(link.node(),node.id());e.stopPropagation();}});
        {
            var output=addPort(body,node.id(),true);
            output.style(st -> st.tooltips(Texts.component("srps.path_ability_graph_editor.text_24")));
            output.addEventListener(UIEvents.MOUSE_DOWN,e -> {if(e.button==1)disconnectPort(node.id(),true,e);else canvas.beginNodeWire(output,node.id(),e);});
            output.addEventListener(UIEvents.MOUSE_UP,e -> {if(e.button==0)canvas.chooseNodeOutput(node.id());});
            output.addEventListener(UIEvents.TICK,e -> {
                boolean selected=node.id().equals(canvas.selectedSource());
                if(selected!=output.hasClass("selected-source")) {
                    if(selected)output.addClass("selected-source");else output.removeClass("selected-source");
                }
            });
            output.addEventListener(UIEvents.DRAG_SOURCE_UPDATE,canvas::updateNodeWire);output.addEventListener(UIEvents.DRAG_END,e -> canvas.finishNodeWire());
        }
        if(node.kind().configurable()) {
            if(snapshot==null) {
                var options=new UIElement().addClass("graph-node-options");options.setDisplay(false);
                options.addChild(PathAbilityNodeSettings.create(node,player,this::nodeCost,value -> {
                    var tag=new CompoundTag();tag.putString("operation","setting");tag.putString("id",node.id());tag.put("node",PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,value).getOrThrow());channel.sendMessage("ability.graph",tag);
                },(button,preview) -> settingTooltips.put(button,() -> settingTooltip(preview.get(),null)),anchorPicker));body.addChild(options);
            }
            var toggle=new Button().setText("");toggle.setId("graph-toggle-"+node.id());toggle.addClass("ability-expand");
            toggle.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(node.kind().terminal()?185:47).top(node.kind().terminal()?7:1).width(node.kind().terminal()?18:12).height(node.kind().terminal()?18:12));
            if(player.level().isClientSide())PathVisuals.expandIcon(toggle,() -> card.expanded);
            toggle.setOnClick(e -> {if(e.button==0)expand(card,!card.expanded);});body.addChild(toggle);
        }
        bindBudgetState(body,node.id());
        if(player.level().isClientSide()) {PathVisuals.frame(body,false);AbilityGraphVisuals.exclusive(body,node);}return card;
    }
    private static Button addPort(UIElement body,String nodeId,boolean output) {
        var port=new Button().setText("");
        port.addClass("ability-port");
        port.setId((output?"graph-out-":"graph-in-")+nodeId);
        port.layout(l -> {
            l.positionType(TaffyPosition.ABSOLUTE).top(27).width(10).height(10);
            if(output)l.right(2);else l.left(2);
        });
        body.addChild(port);
        return port;
    }
    private static int nodeWidth(PathAbilityDesign.Kind kind) {return kind.terminal()?220:78;}
    static Component referenceSetting(PathAbilityDesign.Node node,Player player) {
        var definition=node.kind().definition();
        var parts=new ArrayList<Component>();
        var tier=definition.tier(node);
        String parameter=node.presetLabel();
        if(parameter.isEmpty() && definition.configurable())parameter=definition.parameterText(node);
        var setting=Texts.component(parameter);
        for(var control:definition.controls(node,player))if(control instanceof PathGraphNode.Choice choice)
            for(var option:choice.options())if(option.selected().test(node) && !setting.getString().contains(option.label().getString()))
                parts.add(option.label());
        if(!parameter.isBlank())parts.add(setting);
        if(tier!=null && !definition.presetShowsTier())parts.add(Texts.component("srps.node_unlock.tier",tier.current()));
        return net.minecraft.network.chat.ComponentUtils.formatList(parts,Component.literal(" · "));
    }
    private double nodeCost(PathAbilityDesign.Node node) {
        var graph=snapshot==null && !canvas.referencePreview?PathAbilityCircuits.graph(player,path):rendered;
        String source=graph.nodes().stream().anyMatch(existing -> existing.id().equals(node.id()))?null:
            placing!=null && placing.id().equals(node.id())?placingSource:canvas.selectedSource();
        return nodeCost(node,source);
    }
    private double nodeCost(PathAbilityDesign.Node node,String source) {
        var graph=snapshot==null && !canvas.referencePreview?PathAbilityCircuits.graph(player,path):rendered;
        if(source!=null) {
            var nodes=new ArrayList<>(graph.nodes());
            if(nodes.stream().noneMatch(existing -> existing.id().equals(node.id())))nodes.add(node);
            var edges=new ArrayList<>(graph.edges());edges.removeIf(edge -> edge.to().equals(node.id()));
            edges.add(new PathAbilityDesign.Edge(source,node.id()));graph=new PathAbilityDesign.Graph(nodes,edges);
        }
        return PathAbilityCircuits.nodeCost(graph,node,pricing);
    }
    private void addActionDetails(UIElement body,PathAbilityDesign.Node node) {
        body.addClass("graph-action-node");
        var summary=new PathEllipsisLabel().setText(description(node.kind())).addClass("ability-node-note").addClass("graph-action-details");summary.setAllowHitTest(false);
        String setting=node.presetLabel();
        var state=new PathEllipsisLabel().setText(Texts.component("srps.path_ability_graph_editor.text_23", (setting.isEmpty()?"":Texts.resolve(setting)+" · "), PathAbilityDesign.Node.number(nodeCost(node)))).addClass("ability-node-note").addClass("graph-action-details");state.setAllowHitTest(false);
        body.addChildren(summary,state);
    }
    public Vector2f position(String id,boolean output) {var card=cards.get(id);return card==null?null:new Vector2f(card.x+(output?card.width-7:7),card.y+32);}
    UIElement nodeElement(String id) {var card=cards.get(id);return card==null?null:card.element;}
    public void connect(String from,String to) {
        var node=PathAbilityCircuits.graph(player,path).nodes().stream().filter(n -> n.id().equals(to)).findFirst().orElse(null);
        if(node==null)return;
        if(!PathAbilityCircuits.canConnect(player,path,from,node)) {canvas.rejectWire(from,to);canvas.placementHint(PathAbilityCircuits.unavailable(player,path,from,node));return;}
        Consumer<PathAbilityDesign.Node> submit=preset -> {
            var tag=new CompoundTag();tag.putString("operation","connect");tag.putString("from",from);tag.putString("to",to);tag.put("node",PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,preset).getOrThrow());channel.sendMessage("ability.graph",tag);closePalette();canvas.clearNodeWire();
        };
        if(!node.kind().configurable())submit.accept(node);else chooseParameters(node,submit,PathAbilityCircuits.interfaceJudgment(from,node),from);

    }
    private void expand(Card card,boolean show) {
        card.expanded=show;
        card.width=show?220:nodeWidth(card.configuration.kind());
        if(show)card.element.addClass("expanded-node");else card.element.removeClass("expanded-node");
        card.element.select(".graph-node-options").findFirst().ifPresent(options -> options.setDisplay(show));
        card.element.layout(l -> {l.width(card.width);if(show)l.heightAuto();else l.height(66);});card.element.style(st -> st.zIndex(show?20:0));
        card.element.select(".graph-action-details").forEach(detail -> detail.setDisplay(!show));
        card.element.select(".graph-node-icon").forEach(icon -> icon.layout(l -> l.left(show?7:27).top(show?7:22).width(show?22:24).height(show?22:24)));
        boolean wide=show || card.element.hasClass("graph-action-node");
        card.element.select(".ability-expand").forEach(toggle -> toggle.layout(l -> l.left(wide?185:47).top(wide?7:1).width(wide?18:12).height(wide?18:12)));
        card.element.select(".graph-remove").forEach(remove -> remove.layout(l -> l.left(wide?204:64).top(wide?5:1)));
    }
    public boolean collapseNodes() {
        boolean changed=false;
        for(var card:cards.values())if(card.expanded) {changed=true;expand(card,false);}
        return changed;
    }
    private void operation(String operation,String id) {var tag=new CompoundTag();tag.putString("operation",operation);tag.putString("id",id);channel.sendMessage("ability.graph",tag);}
    void disconnectPort(String id,boolean output,UIEvent event) {
        if(event.button!=1)return;
        event.stopImmediatePropagation();cancelPlacement();closePalette();canvas.clearNodeWire();
        var graph=PathAbilityCircuits.graph(player,path);
        if(pendingDisconnect!=null && graph.edges().contains(pendingDisconnect) && (output?pendingDisconnect.from():pendingDisconnect.to()).equals(id)) {
            var tag=new CompoundTag();tag.putString("operation","disconnect_edge");tag.putString("from",pendingDisconnect.from());tag.putString("to",pendingDisconnect.to());
            clearPendingDisconnect();channel.sendMessage("ability.graph",tag);return;
        }
        clearPendingDisconnect();
        pendingDisconnect=graph.edges().stream().filter(edge -> (output?edge.from():edge.to()).equals(id)).findFirst().orElse(null);
        if(pendingDisconnect==null) {
            canvas.placementHint("srps.path_ability_graph_editor.text_22");return;
        }
        String from=pendingDisconnect.from();
        canvas.selectId(from.startsWith("root.")?"ability-port-"+from.substring(5):"graph-out-"+from).forEach(port -> port.addClass("disconnect-pending"));
        canvas.selectId("graph-in-"+pendingDisconnect.to()).forEach(port -> port.addClass("disconnect-pending"));
        canvas.placementHint("srps.path_ability_graph_editor.text_21");
    }
    boolean clearPendingDisconnect() {
        if(pendingDisconnect==null)return false;
        pendingDisconnect=null;canvas.select(".ability-port").forEach(port -> port.removeClass("disconnect-pending"));
        canvas.placementHint("");return true;
    }
    public void drawWires(GuiGraphics graphics,float x,float y) {
        var graph=snapshot!=null || canvas.referencePreview?rendered:PathAbilityCircuits.graph(player,path);
        if(placing!=null) {
            var from=canvas.portPosition(placingSource,true);
            if(from!=null)PathVisuals.curve(graphics,x+from.x,y+from.y,x+previewX,y+previewY+32,connectionColor(placingSource,placing));
        }
        for(var edge:graph.edges()) {
            var from=canvas.portPosition(edge.from(),true);var to=canvas.portPosition(edge.to(),false);if(from==null || to==null)continue;
            wireCurves.computeIfAbsent(edge,key -> new PathVisuals.Curve()).draw(graphics,x+from.x,y+from.y,x+to.x,y+to.y,
                edge.equals(pendingDisconnect)?0xFFFF6464:wireColor(edge.from()));
        }
    }
    private AbilityGraphBudget budget() {
        var graph=PathAbilityCircuits.graph(player,path);
        if(budget==null || budgetGraph!=graph) {
            var growth=PathInterfaceGrowth.view(player,path);
            budget=new AbilityGraphBudget(graph,pricing,growth::capacity);budgetGraph=graph;
        }
        return budget;
    }
    UIElement firstWireTarget(Button add) {
        if(parameterPopup!=null)return parameterPopup.select("#graph-connection-confirm").findFirst().filter(UIElement::isActive).orElse(null);
        if(placing!=null)return preview;
        return paletteOpen?firstConnectable:add;
    }
    public void showPalette() {showPalette(false);}
    void showPalette(boolean firstNode) {
        firstNodePalette=firstNode;
        categoryButtons.get(Category.JUDGMENT).setDisplay(!firstNode);
        palette.select("#graph-show-unavailable").forEach(filter -> filter.setDisplay(!firstNode));
        if(firstNode)search.setText("");
        clearSelection();
        closeParameterPopup();
        paletteOpen=true;
        if(canvas.getModularUI()!=null)canvas.getModularUI().select("#ability-node-tooltip").forEach(tooltip -> tooltip.setDisplay(false));
        category=Category.ALL;compatibleOnly=false;
        palette.select("#graph-show-compatible").forEach(button -> button.removeClass("selected-category"));
        choiceGraph=null;refreshChoices();palette.setDisplay(true);
    }
    public boolean paletteHovered() {return paletteOpen && palette.isSelfOrChildHover();}
    public boolean closePalette() {boolean was=paletteOpen;paletteOpen=false;palette.setDisplay(false);resetFinish();return was;}
    private void resetFinish() {finishExpected=null;finishSource=null;finishSignature="";finishPreview.setDisplay(false);EditorIcon.COMPLETE.apply(finishButton,Texts.component("srps.path_ability_graph_editor.text_33"));}
    private void previewFinish() {
        var source=canvas.selectedSource();var additions=PathAbilityCircuits.completion(player,path,source).filter(nodes -> !nodes.isEmpty());if(additions.isEmpty())return;
        finishSource=source;finishExpected=PathAbilityCircuits.graph(player,path);finishSignature=PathAbilityCircuits.completionSignature(additions.get());
        finishPreview.setText(Texts.component("srps.path_ability_graph_editor.text_19", Texts.join(" → ",additions.get().stream().map(n -> n.kind().label()).toList())));
        finishPreview.setDisplay(true);EditorIcon.CONFIRM.apply(finishButton,Texts.component("srps.path_ability_graph_editor.text_18"));finishButton.setActive(true);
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
        palette.select("#graph-palette-title",Label.class).findFirst().ifPresent(title -> title.setText(Texts.component("srps.path_ability_graph_editor.text_17", count)));
    }
    private void beginPlacement(PathAbilityDesign.Node node,UIEvent event) {
        String source=canvas.selectedSource();
        if(!PathAbilityCircuits.canConnect(player,path,source,node))return;
        if(PathAbilityCircuits.interfaceJudgment(source,node)) {
            cancelPlacement();
            chooseParameters(node,value -> {
                var tag=new CompoundTag();tag.putString("operation","place");tag.putString("from",source);
                tag.put("node",PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,value).getOrThrow());channel.sendMessage("ability.graph",tag);
                canvas.placementHint("srps.path_ability_graph_editor.text_16");
            },true,source);
            return;
        }
        placing=node;placingSource=source;closePalette();
        for(var child:List.copyOf(preview.getChildren()))child.removeSelf();
        preview.removeClass("graph-action-node");
        var title=new PathEllipsisLabel().setText(node.kind().label());
        title.addClass("graph-preview-title");title.setAllowHitTest(false);preview.addChild(title);
        if(node.kind().terminal())addActionDetails(preview,node);
        else {
            var icon=new Button().setText("");icon.addClass("graph-preview-icon");icon.addClass("ability-square");icon.setAllowHitTest(false);preview.addChild(icon);
            if(player.level().isClientSide())AbilityGraphVisuals.icon(icon,node.kind());
        }
        preview.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).width(nodeWidth(node.kind())).height(66));
        if(player.level().isClientSide())AbilityGraphVisuals.exclusive(preview,node);
        preview.setDisplay(true);updatePreview(event.x,event.y);canvas.placementHint("srps.path_ability_graph_editor.text_15");
    }
    private void updatePreview(float x,float y) {
        if(placing==null)return;
        var point=canvas.contentRoot.worldToLocalLayoutOffset(new Vector2f(x,y));
        previewX=Math.clamp(point.x-nodeWidth(placing.kind())/2f,-500,1500);
        previewY=Math.clamp(point.y-33,-500,1200);preview.layout(l -> l.left(previewX).top(previewY));
    }
    private void place() {
        if(placing==null)return;
        var template=placing;String source=placingSource;
        if(!PathAbilityCircuits.canConnect(player,path,source,template)) {cancelPlacement();canvas.placementHint("srps.path_ability_graph_editor.text_14");return;}
        String id="node-"+UUID.randomUUID().toString().replace("-","").substring(0,12);
        var node=template.relocated(id,(int)previewX,(int)previewY);
        placing=null;placingSource=null;preview.setDisplay(false);
        Consumer<PathAbilityDesign.Node> submit=preset -> {
            var configured=preset;
            var tag=new CompoundTag();tag.putString("operation","place");tag.putString("from",source);tag.put("node",PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,configured).getOrThrow());channel.sendMessage("ability.graph",tag);
            canvas.clearNodeWire();canvas.placementHint("srps.path_ability_graph_editor.text_13");
        };
        if(!node.kind().configurable())submit.accept(node);else chooseParameters(node,submit,false,source);
    }
    private void chooseParameters(PathAbilityDesign.Node node,Consumer<PathAbilityDesign.Node> submit,boolean interfaceCondition,String source) {
        closeParameterPopup();closePalette();canvas.clearNodeWire();canvas.placementHint("srps.path_ability_graph_editor.text_12");
        parameterPopup=new UIElement().addClass("ability-link-editor");parameterPopup.setId("graph-parameter-popup");
        parameterPopup.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(8).top(8).width(220));
        parameterPopup.style(st -> st.zIndex(PathUiLayers.PARAMETERS));
        var title=new Label().setText(Texts.component("srps.path_ability_graph_editor.format_2", node.label(), (interfaceCondition?"srps.path_ability_graph_editor.text_11":"srps.path_ability_graph_editor.text_10"))).addClass("ability-editor-title");parameterPopup.addChild(title);
        canvas.dragPopup(title,parameterPopup,"graph-parameters");
        var settings=PathAbilityNodeSettings.create(node,player,value -> interfaceCondition?0:nodeCost(value,source),value -> {
            if(!PathAbilityCircuits.canConnect(player,path,source,value)) {
                canvas.placementHint(PathAbilityCircuits.unavailable(player,path,source,value));
                return;
            }
            submit.accept(value);closeParameterPopup();
        },
            (button,preview) -> settingTooltips.put(button,() -> settingTooltip(preview.get(),source)),anchorPicker,
            PathAbilityCircuits.graph(player,path).nodes().stream().noneMatch(existing -> existing.id().equals(node.id())));
        settings.setId("graph-connection-setting");
        settings.select(".ability-slider").forEach(slider -> slider.setId(slider.hasClass("motion-tier-slider")?"graph-connection-tier-slider":"graph-connection-slider"));
        settings.select("#graph-setting-confirm-"+node.id()).forEach(button -> button.setId("graph-connection-confirm"));
        parameterPopup.addChild(settings);
        var cancel=new Button().setText(Texts.component("srps.path_ability_graph_editor.text_9"));cancel.setId("graph-parameter-cancel");cancel.addClass("ability-editor-choice");
        if(player.level().isClientSide())PathVisuals.button(cancel);
        cancel.setOnClick(e -> {if(e.button==0)closeParameterPopup();});parameterPopup.addChild(cancel);
        parameterPopup.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);
        var popup=parameterPopup;popup.addEventListener(UIEvents.LAYOUT_CHANGED,e -> canvas.clampPopup(popup));
        canvas.addChild(popup);canvas.positionParameterPopup(popup);
        if(player.level().isClientSide()) {
            PathVisuals.frame(parameterPopup,false);
            SrpsSounds.playNodeAction(player);
        }
    }
    public boolean closeParameterPopup() {
        if(parameterPopup==null)return false;parameterPopup.removeSelf();parameterPopup=null;return true;
    }

    public boolean cancelPlacement() {
        if(placing==null)return false;placing=null;placingSource=null;preview.setDisplay(false);canvas.placementHint("srps.path_ability_graph_editor.text_8");return true;
    }
    public void attachTooltips(UIElement root) {
        root.addEventListener(UIEvents.MOUSE_DOWN,event -> {if(event.button!=1)clearPendingDisconnect();},true);
        if(player.level().isClientSide())selection.attachShortcuts(root);
        if(player.level().isClientSide())AbilityNodeTooltip.install(root,element -> {
            var rule=canvas.ruleTooltip(element);if(rule!=null)return rule;
            var setting=settingTooltips.get(element);if(setting!=null)return setting.get();
            if(root.getModularUI()!=null)for(var hovered=root.getModularUI().getLastHoveredElement();hovered!=null;hovered=hovered.getParent())
                if(hovered.hasClass("graph-node-setting") || hovered.hasClass("ability-expand"))return null;
            var node=tooltipNodes.get(element);if(node==null)return null;
            String budgetId=choiceIssues.containsKey(element) && canvas.selectedSource()!=null?canvas.selectedSource():node.id();
            var graph=PathAbilityCircuits.graph(player,path);int rootIndex=PathAbilityCircuits.rootOf(graph,budgetId);
            String source=choiceIssues.containsKey(element)?canvas.selectedSource():graph.edges().stream()
                .filter(edge -> edge.to().equals(node.id())).map(PathAbilityDesign.Edge::from).findFirst().orElse(null);
            var trigger=rootIndex<0?SrpsTriggers.NONE:PathAbilitySources.rule(player,path,rootIndex).trigger();
            var parameters=AbilityParameterFeedback.evaluate(graph,source,trigger,node,
                true,path);
            var basic=tooltipContent(node,parameters);
            int capacity=rootIndex<0?0:PathInterfaceGrowth.capacity(player,path,rootIndex);
            String progress=PathAbilityDesign.Node.number(capacity-PathAbilityCircuits.remaining(player,path,budgetId))+"/"+capacity;
            var issue=choiceIssues.getOrDefault(element,"");
            if(!node.configuration().available(path))issue="";
            boolean interfaceCondition=choiceIssues.containsKey(element) && PathAbilityCircuits.interfaceJudgment(source,node);
            var fee=Texts.component(PathAbilityDesign.Node.number(interfaceCondition?0:nodeCost(node)));
            var affinity=node.affinity(path);
            if(affinity.color()>=0)fee.withStyle(style -> style.withColor(affinity.color()));
            return new AbilityNodeTooltip.Content(basic.title(),Texts.format("srps.path_ability_graph_editor.format_1", basic.summary(), (interfaceCondition?"srps.path_ability_graph_editor.text_7":""), (issue.isEmpty()?"":Texts.format("srps.path_ability_graph_editor.text_6", issue))),basic.provided(),basic.required(),basic.details(),fee,progress,progressColor(budgetId),path,affinity,node.configuration().exclusivePath());
        });
    }
    private AbilityNodeTooltip.Content settingTooltip(PathAbilityDesign.Node node,String source) {
        var graph=PathAbilityCircuits.graph(player,path);
        if(source==null)source=graph.edges().stream().filter(edge -> edge.to().equals(node.id())).map(PathAbilityDesign.Edge::from).findFirst().orElse(null);
        int rootIndex=source==null?-1:PathAbilityCircuits.rootOf(graph,source);
        var trigger=rootIndex<0?SrpsTriggers.NONE:PathAbilitySources.rule(player,path,rootIndex).trigger();
        var preview=new PathAbilityDesign.Graph(graph.nodes().stream().map(current -> current.id().equals(node.id())?node:current).toList(),graph.edges());
        var parameters=AbilityParameterFeedback.evaluate(preview,source,trigger,node,true,path);
        return new AbilityNodeTooltip.Content(node.label(),node.kind().definition().parameterText(node),parameters.provided(),parameters.required(),List.of());
    }
    private AbilityNodeTooltip.Content tooltipContent(PathAbilityDesign.Node node,AbilityParameterFeedback.Parameters parameters) {
        var definition=node.kind().definition();
        return new AbilityNodeTooltip.Content(node.label(),definition.summary(node),parameters.provided(),parameters.required(),definition.details(node));
    }

    private static Component[] nodeTooltips(PathAbilityDesign.Kind kind) {
        String name=kind.label();
        return new Component[]{Texts.component(name),Texts.component(description(kind))};
    }
    private static String description(PathAbilityDesign.Kind kind) {return kind.definition().description();}
}
