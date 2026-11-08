package net.luoshu.srps.neoforge.ui;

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
        ALL("全部"),SKILL("技能"),CONDITION("条件"),PROCESS("处理"),TARGET("目标"),ACTION("动作");
        final String name;
        Category(String name) {this.name=name;}
    }
    private static final class Card {
        UIElement element;float x,y;
    }
    private final PathAbilityCanvas canvas;
    private final Player player;
    private final PathType path;
    private final Map<String,Card> cards=new HashMap<>();
    private final UIElement palette=new UIElement();
    private final ScrollerView paletteScroll=new ScrollerView();
    private final Label emptyHint=new Label();
    private final Map<Button,PathAbilityDesign.Node> choices=new LinkedHashMap<>();
    private final Map<Button,Category> choiceCategories=new HashMap<>();
    private final Map<Button,String> choiceNames=new HashMap<>();
    private final Map<Category,Button> categoryButtons=new EnumMap<>(Category.class);
    private final TextField search=new TextField();
    private final UIElement categoryBar=new UIElement();
    private final UIElement preview=new UIElement();
    private Category category=Category.ALL;
    private String query="";
    private PathAbilityDesign.Node placing;
    private String placingSource;
    private float previewX,previewY;
    private String paletteSource;
    private PathAbilityDesign.Graph choiceGraph;
    private PathTalentLoadout.Entry choiceLoadout;
    private float paletteCanvasHeight=-1;
    private final UIElement channel=new UIElement();
    private PathAbilityDesign.Graph rendered;
    public PathAbilityGraphEditor(PathAbilityCanvas canvas,Player player,PathType path,String[] message) {
        this.canvas=canvas;this.player=player;this.path=path;
        channel.setDisplay(false);canvas.addChild(channel);
        channel.onMessage("ability.graph",tag -> {
            if(!(player instanceof ServerPlayer server))return;
            try {
                switch(tag.getString("operation")) {
                    case "add" -> PathAbilityCircuits.add(server,path,PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("node")).getOrThrow(IllegalArgumentException::new));
                    case "place" -> PathAbilityCircuits.place(server,path,tag.getString("from"),PathAbilityDesign.Node.CODEC.parse(NbtOps.INSTANCE,tag.getCompound("node")).getOrThrow(IllegalArgumentException::new));
                    case "connect" -> PathAbilityCircuits.connect(server,path,tag.getString("from"),tag.getString("to"),tag.getInt("tier"));
                    case "remove" -> PathAbilityCircuits.remove(server,path,tag.getString("id"));
                    case "disconnect" -> PathAbilityCircuits.disconnect(server,path,tag.getString("id"));
                    case "move" -> PathAbilityCircuits.move(server,path,tag.getString("id"),tag.getInt("x"),tag.getInt("y"));
                    default -> throw new IllegalArgumentException("未知图操作");
                }
                message[0]=tag.getString("operation").equals("connect")?"已连好":tag.getString("operation").equals("move")?"位置已保存":"节点已更新";
            } catch(IllegalArgumentException exception) {message[0]=exception.getMessage();}
        });
        buildPalette();
        canvas.addEventListener(UIEvents.TICK,e -> refresh());
        preview.setId("graph-placement-preview");preview.addClass("graph-placement-preview");preview.setAllowHitTest(false);preview.setDisplay(false);canvas.addContentChild(preview);
        if(player.level().isClientSide())preview.style(st -> st.overlayTexture(new com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture(1,0xFFE8CC92)));
        canvas.addEventListener(UIEvents.MOUSE_MOVE,e -> {if(placing!=null)updatePreview(e.x,e.y);},true);
        canvas.addEventListener(UIEvents.MOUSE_DOWN,e -> {
            if(placing==null || e.button!=0)return;
            updatePreview(e.x,e.y);place();e.stopImmediatePropagation();
        },true);
        for(var affix:PathTalentRules.configurableAffixes(path))canvas.select("#affix-card-"+affix.getSerializedName()).findFirst().ifPresent(card -> {
            var disconnect=new Button().setText("×");disconnect.addClass("graph-disconnect");disconnect.setId("graph-disconnect-"+affix.getSerializedName());
            disconnect.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(-22).top(5).width(12).height(12));
            disconnect.style(st -> st.tooltips(Component.literal("断开此效果的输入连线")));
            disconnect.setOnClick(e -> {if(e.button==0)operation("disconnect",PathAbilityDesign.effectId(affix));});card.addChild(disconnect);
        });
    }
    private void buildPalette() {
        palette.setId("ability-node-palette");palette.addClass("graph-palette");palette.setDisplay(false);
        palette.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(8).top(8).width(244));
        var header=new UIElement().addClass("graph-palette-header");
        var title=new Label().setText("节点");title.setId("graph-palette-title");title.addClass("graph-palette-title");header.addChild(title);
        canvas.dragPopup(title,palette,"node-palette");
        search.setId("graph-palette-search");search.addClass("graph-search");search.setAnyString();
        search.textFieldStyle(st -> st.fontSize(7).placeholder(Component.literal("搜索名字或用途")));
        search.setTextResponder(value -> {query=value.strip().toLowerCase(Locale.ROOT);choiceGraph=null;refreshChoices();});header.addChild(search);
        var clear=new Button().setText("清空");clear.setId("graph-search-clear");clear.addClass("graph-search-clear");
        clear.setOnClick(e -> {if(e.button==0)search.setText("");});header.addChild(clear);
        var close=new Button().setText("x");close.setId("graph-palette-close");close.addClass("graph-palette-close");
        close.setOnClick(e -> {if(e.button==0)closePalette();});header.addChild(close);palette.addChild(header);
        var tabs=categoryBar;tabs.setId("graph-categories");tabs.addClass("graph-categories");
        for(var value:Category.values()) {
            var button=new Button().setText(value.name);button.addClass("graph-category");button.setId("graph-category-"+value.name().toLowerCase(Locale.ROOT));
            button.setOnClick(e -> {if(e.button==0) {category=value;choiceGraph=null;refreshChoices();}});categoryButtons.put(value,button);tabs.addChild(button);
        }
        palette.addChild(tabs);
        paletteScroll.setId("graph-palette-scroll");paletteScroll.addClass("graph-palette-scroll");
        paletteScroll.scrollerStyle(st -> st.mode(ScrollerMode.VERTICAL).verticalScrollDisplay(ScrollDisplay.ALWAYS).horizontalScrollDisplay(ScrollDisplay.NEVER).scrollerViewStyle(3).minScrollPixel(24).maxScrollPixel(48));
        paletteScroll.viewContainer.addClass("graph-icon-grid");paletteScroll.viewContainer.layout(l -> l.widthPercent(100));paletteScroll.viewPort.layout(l -> l.paddingAll(0));palette.addChild(paletteScroll);
        var processing=Category.PROCESS;
        for(var kind:List.of(PathAbilityDesign.Kind.COUNT,PathAbilityDesign.Kind.CHANCE,PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.STORE))addChoice(processing,kind,PathAbilityRule.Modifier.LOW_HEALTH);
        var conditions=Category.CONDITION;
        for(var condition:PathAbilityRule.Modifier.values())addChoice(conditions,PathAbilityDesign.Kind.CONDITION,condition);
        var targets=Category.TARGET;
        for(var kind:List.of(PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.OTHER,PathAbilityDesign.Kind.ALLY,PathAbilityDesign.Kind.ENEMIES))addChoice(targets,kind,PathAbilityRule.Modifier.LOW_HEALTH);
        var actions=Category.ACTION;
        for(var kind:List.of(PathAbilityDesign.Kind.HEAL,PathAbilityDesign.Kind.HARM,PathAbilityDesign.Kind.REPAIR))addChoice(actions,kind,PathAbilityRule.Modifier.LOW_HEALTH);
        var skills=Category.SKILL;
        for(var affix:PathTalentRules.configurableAffixes(path)) {
            var button=choiceButton(skills,"graph-add-effect-"+affix.getSerializedName(),affix.displayName(),skillDescription(affix));
            var node=PathAbilityDesign.Node.effect(affix,0);choices.put(button,node);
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
        button.setOnClick(e -> {if(e.button==0)beginPlacement(choices.get(button),e);});
        if(player.level().isClientSide())AbilityGraphVisuals.icon((Button)button.getChildren().stream().filter(c -> c.hasClass("graph-choice-icon")).findFirst().orElseThrow(),kind,condition);
    }
    private void refreshChoices() {
        if(!palette.isDisplayed())return;
        if(canvas.getContentHeight()>0 && paletteCanvasHeight!=canvas.getContentHeight()) {
            paletteCanvasHeight=canvas.getContentHeight();
            float height=Math.min(148,Math.max(80,paletteCanvasHeight-24));
            palette.layout(l -> l.height(height));
        }
        var source=canvas.selectedSource();var graph=PathAbilityCircuits.graph(player,path);var loadout=player.getData(net.luoshu.srps.neoforge.initial.SrpsPathData.TALENTS).entry(path);
        if(Objects.equals(source,paletteSource) && graph.equals(choiceGraph) && loadout.equals(choiceLoadout))return;
        paletteSource=source;choiceGraph=graph;choiceLoadout=loadout;int count=0;
        for(var entry:choices.entrySet()) {
            var node=entry.getValue();boolean shown=PathAbilityCircuits.canConnect(player,path,source,node)
                && (node.kind()!=PathAbilityDesign.Kind.AFFIX || !canvas.affixShown(node.affix()));
            var group=choiceCategories.get(entry.getKey());
            shown&=(category==Category.ALL || category==group) && (query.isBlank() || (choiceNames.get(entry.getKey())+" "+description(node.kind(),node.condition())).toLowerCase(Locale.ROOT).contains(query));
            entry.getKey().setDisplay(shown);if(shown)count++;
        }
        paletteTitleText(count);
        for(var entry:categoryButtons.entrySet()) {if(entry.getKey()==category)entry.getValue().addClass("selected-category");else entry.getValue().removeClass("selected-category");}
        emptyHint.setText(source==null?"从接口右边的圆点开始":"没找到，试试清空搜索或换个分类");emptyHint.setDisplay(count==0);
        paletteScroll.verticalScroller.setValue(0f);
    }
    private void refresh() {
        var graph=PathAbilityCircuits.graph(player,path);if(graph.equals(rendered))return;rendered=graph;
        var present=new HashSet<String>();
        for(var node:graph.nodes())if(node.kind()!=PathAbilityDesign.Kind.AFFIX) {
            present.add(node.id());var card=cards.get(node.id());
            if(card==null) {card=buildNode(node);cards.put(node.id(),card);canvas.addContentChild(card.element);}
            card.x=node.x();card.y=node.y();card.element.layout(l -> l.left(node.x()).top(node.y()));
        }
        for(String id:List.copyOf(cards.keySet()))if(!present.contains(id)) {cards.get(id).element.removeSelf();cards.remove(id);}
    }
    private Card buildNode(PathAbilityDesign.Node node) {
        var card=new Card();card.x=node.x();card.y=node.y();var body=new UIElement();card.element=body;
        body.setId("graph-node-"+node.id());body.addClass("graph-node");
        body.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(node.x()).top(node.y()).width(78).height(66));
        var title=new Label().setText(node.kind()==PathAbilityDesign.Kind.CONDITION?node.condition().displayName():node.kind().label());title.setId("graph-title-"+node.id());title.addClass("graph-node-title");body.addChild(title);
        final float[] start=new float[2];
        title.addEventListener(UIEvents.MOUSE_DOWN,e -> {if(e.button==0) {e.stopPropagation();start[0]=card.x;start[1]=card.y;title.startDrag(node.id(),null);}});
        title.addEventListener(UIEvents.DRAG_SOURCE_UPDATE,e -> {
            if(!node.id().equals(e.dragHandler.draggingObject))return;
            var origin=canvas.contentRoot.getLocalMouse(e.dragStartX,e.dragStartY);var mouse=canvas.contentRoot.getLocalMouse(e.x,e.y);
            card.x=Math.clamp(start[0]+mouse.x-origin.x,-500,1500);card.y=Math.clamp(start[1]+mouse.y-origin.y,-500,1200);
            body.layout(l -> l.left(card.x).top(card.y));
        });
        title.addEventListener(UIEvents.DRAG_END,e -> {
            var tag=new CompoundTag();tag.putString("operation","move");tag.putString("id",node.id());tag.putInt("x",(int)card.x);tag.putInt("y",(int)card.y);channel.sendMessage("ability.graph",tag);
        });
        var icon=new Button().setText("");icon.addClass("graph-node-icon");icon.addClass("ability-square");
        icon.style(st -> st.tooltips(nodeTooltips(node.kind(),node.condition())));
        icon.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(27).top(22).width(24).height(24));
        if(player.level().isClientSide())AbilityGraphVisuals.icon(icon,node.kind(),node.condition());body.addChild(icon);
        var remove=new Button().setText("×");remove.addClass("graph-remove");remove.setId("graph-remove-"+node.id());
        remove.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(64).top(1).width(12).height(12));remove.style(st -> st.tooltips(Component.literal("删除节点及相连的线")));
        remove.setOnClick(e -> {if(e.button==0)operation("remove",node.id());});body.addChild(remove);
        var input=new Button().setText("");input.addClass("ability-port");input.setId("graph-in-"+node.id());
        input.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(-5).top(27).width(10).height(10));body.addChild(input);
        input.style(st -> st.tooltips(Component.literal("把线拖到这里")));
        input.addEventListener(UIEvents.TICK,e -> input.setDisplay(canvas.selectedSource()==null || PathAbilityCircuits.canConnect(player,path,canvas.selectedSource(),node)));
        input.setOnClick(e -> {if(e.button==0 && canvas.pendingSource()!=null)connect(canvas.pendingSource(),node.id(),0);});
        input.addEventListener(UIEvents.DRAG_PERFORM,e -> {if(e.dragHandler.draggingObject instanceof PathAbilityCanvas.Connection link) {connect(link.node(),node.id(),0);e.stopPropagation();}});
        if(!node.kind().terminal()) {
            var output=new Button().setText("");output.addClass("ability-port");output.setId("graph-out-"+node.id());
            output.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(73).top(27).width(10).height(10));output.style(st -> st.tooltips(Component.literal("点击看能接什么，或拖线连接")));
            output.addEventListener(UIEvents.MOUSE_DOWN,e -> canvas.beginNodeWire(output,node.id(),e));
            output.addEventListener(UIEvents.MOUSE_UP,e -> {if(e.button==0)canvas.chooseNodeOutput(node.id());});
            output.addEventListener(UIEvents.TICK,e -> {if(node.id().equals(canvas.selectedSource()))output.addClass("selected-source");else output.removeClass("selected-source");});
            output.addEventListener(UIEvents.DRAG_SOURCE_UPDATE,canvas::updateNodeWire);output.addEventListener(UIEvents.DRAG_END,e -> canvas.finishNodeWire());body.addChild(output);
        }
        if(player.level().isClientSide())PathVisuals.frame(body,false);return card;
    }
    public Vector2f position(String id,boolean output) {var card=cards.get(id);return card==null?null:new Vector2f(card.x+(output?78:0),card.y+32);}
    public void connect(String from,String to,int tier) {
        var node=PathAbilityCircuits.graph(player,path).nodes().stream().filter(n -> n.id().equals(to)).findFirst().orElse(null);
        if(node==null || !PathAbilityCircuits.canConnect(player,path,from,node))return;
        var tag=new CompoundTag();tag.putString("operation","connect");tag.putString("from",from);tag.putString("to",to);tag.putInt("tier",tier);channel.sendMessage("ability.graph",tag);canvas.clearNodeWire();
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
            if(from!=null)PathVisuals.curve(graphics,x+from.x,y+from.y,x+previewX,y+previewY+(placing.kind()==PathAbilityDesign.Kind.AFFIX?12:32),0xFFE8CC92);
        }
        for(var edge:graph.edges()) {
            var from=canvas.portPosition(edge.from(),true);var to=canvas.portPosition(edge.to(),false);if(from==null || to==null)continue;
            PathVisuals.curve(graphics,x+from.x,y+from.y,x+to.x,y+to.y,0xFFD5E7EF);
        }
    }
    public void togglePalette() {if(palette.isDisplayed())closePalette();else showPalette();}
    public void showPalette() {
        if(!Objects.equals(canvas.selectedSource(),paletteSource)) {category=Category.ALL;search.setText("");}
        choiceGraph=null;palette.setDisplay(true);refreshChoices();
    }
    public boolean paletteHovered() {return palette.isDisplayed() && palette.isSelfOrChildHover();}
    public boolean closePalette() {boolean was=palette.isDisplayed();palette.setDisplay(false);return was;}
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
            if(node.kind()==PathAbilityDesign.Kind.AFFIX)PathVisuals.abilityGlyph(icon,0,() -> true);else AbilityGraphVisuals.icon(icon,node.kind(),node.condition());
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
        var node=new PathAbilityDesign.Node(id,template.kind(),template.affix(),tier,template.condition(),(int)previewX,(int)previewY);
        if(template.kind()==PathAbilityDesign.Kind.AFFIX)canvas.placeAffix(template.affix(),(int)previewX,(int)previewY);
        placing=null;placingSource=null;preview.setDisplay(false);
        if(node.kind()==PathAbilityDesign.Kind.AFFIX && PathDetectorTalents.unlockedTier(player,path,node.affix())<tier) {
            canvas.connectPlacedAffix(source,node.affix());canvas.placementHint("选好档位并解锁后，会自动接好");return;
        }
        var tag=new CompoundTag();tag.putString("operation","place");tag.putString("from",source);tag.put("node",PathAbilityDesign.Node.CODEC.encodeStart(NbtOps.INSTANCE,node).getOrThrow());channel.sendMessage("ability.graph",tag);
        canvas.clearNodeWire();canvas.placementHint(node.kind().terminal()?"已放下并接好，可以点卡片调整档位":"已放下并接好，点右边的圆点继续添加");
    }
    public boolean cancelPlacement() {
        if(placing==null)return false;placing=null;placingSource=null;preview.setDisplay(false);canvas.placementHint("已取消放置");return true;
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
        return switch(kind) {
            case CONDITION -> switch(condition) {
                case SNEAKING -> "蹲下时才继续";case LOW_HEALTH -> "生命剩下一半或更少时才继续";
                case GROUNDED -> "站在地面时才继续";case AIRBORNE -> "离开地面时才继续";
                case IN_WATER -> "在水里时才继续";case DRY -> "离开水时才继续";
            };
            case COUNT -> "每触发3次，继续1次";
            case CHANCE -> "每次有20%概率继续";
            case EVENT_VALUE -> "记下这次打了多少或受了多少伤害";
            case RATIO -> "取传入数值的20%，最多2点";
            case STORE -> "攒满2点再释放，10秒不用会清空";
            case SELF -> "后面的效果对自己生效";
            case OTHER -> "选中这次攻击的对方";
            case ALLY -> "选6格内血量比例最低的可见队友";
            case ENEMIES -> "选6格内最多3个可见敌人，平分效果";
            case HEAL -> "按传来的点数回血";
            case HARM -> "按传来的点数造成伤害，不伤队友";
            case REPAIR -> "修复目标装备，最多2点耐久";
            case AFFIX -> "沿用技能已解锁的档位和持续时间";
        };
    }
    private static String skillDescription(AffixType affix) {
        return switch(affix) {
            case SPEED -> "让自己跑得更快";case DEFENSE -> "让自己更能扛";case DAMAGE -> "让自己打得更疼";
            case HEALING -> "让自己受到的治疗更多";case ARMOR_REPAIR -> "慢慢修好身上的盔甲";
            case WEAPON_REPAIR -> "慢慢修好手里的武器";case SHIELD_REPAIR -> "慢慢修好手里的盾牌";
            case FOOD -> "慢慢补充饱食度";case PHASE_STEP -> "撞墙时花虚数能穿过去";
            case WATER_WALK -> "可以走在水面上";case UNDERWATER_SPEED -> "在水下游得更快";
            default -> "命途专属技能，放下后可以选档位";
        };
    }
}
