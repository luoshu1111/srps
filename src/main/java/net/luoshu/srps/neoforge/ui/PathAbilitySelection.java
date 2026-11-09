package net.luoshu.srps.neoforge.ui;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.*;
import com.lowdragmc.lowdraglib2.gui.texture.ColorBorderTexture;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector2f;

// 空白长按框选与整组拖动共用画布坐标，快速拖动保留即时平移。
public final class PathAbilitySelection {
    private final PathAbilityCanvas canvas;
    private final Player player;
    private final PathType path;
    private final PathAbilityGraphEditor editor;
    private final Set<String> selected=new LinkedHashSet<>();
    private final Map<String,UIElement> borders=new HashMap<>();
    private final UIElement box=new UIElement(),toolbar=new UIElement();
    private final Button delete=new Button();
    private Gesture active;
    private static final String CLIPBOARD_PREFIX="srps-ability-selection:";
    private Set<String> pastedIds=Set.of();
    private int pasteSequence,pasteWait;
    private static final class Gesture {
        final long started=System.nanoTime();
        final Vector2f screen,origin;
        final float offsetX,offsetY;
        final List<PathAbilityDesign.Node> nodes;
        final Set<String> previousSelection;
        int mode,dx,dy;
        Gesture(Vector2f screen,Vector2f origin,float x,float y,List<PathAbilityDesign.Node> nodes,Set<String> previousSelection,int mode) {
            this.screen=screen;this.origin=origin;offsetX=x;offsetY=y;this.nodes=nodes;this.previousSelection=previousSelection;this.mode=mode;
        }
    }
    public PathAbilitySelection(PathAbilityCanvas canvas,Player player,PathType path,PathAbilityGraphEditor editor) {
        this.canvas=canvas;this.player=player;this.path=path;this.editor=editor;
        box.setId("graph-selection-box");box.setAllowHitTest(false);box.setDisplay(false);
        box.layout(l -> l.positionType(TaffyPosition.ABSOLUTE));box.style(s -> s.zIndex(50));canvas.addContentChild(box);
        toolbar.setId("graph-selection-toolbar");toolbar.setDisplay(false);
        toolbar.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).right(4).top(4).width(168).height(20).flexDirection(dev.vfyjxf.taffy.style.FlexDirection.ROW));
        toolbar.style(s -> s.zIndex(60));
        delete.setId("graph-selection-delete");delete.layout(l -> l.width(116).height(20));
        delete.setOnClick(e -> {if(e.button==0)deleteSelected();});
        var cancel=new Button().setText("取消");cancel.setId("graph-selection-clear");cancel.layout(l -> l.width(48).height(20));cancel.setOnClick(e -> {if(e.button==0)clear();});
        toolbar.addChildren(delete,cancel);toolbar.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);canvas.addChild(toolbar);
        if(player.level().isClientSide()) {
            canvas.setFocusable(true);
            box.style(s -> s.backgroundTexture(new com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture(0x304DB4D9)).overlayTexture(new ColorBorderTexture(1,0xFFD8C28C)));
            canvas.addEventListener(UIEvents.MOUSE_DOWN,e -> {
                if(e.button!=0 || selected.isEmpty())return;
                for(String node:selected) {
                    var element=element(node);
                    if(element!=null && isDragArea(element,e.target)) {
                        start(e,3);e.stopImmediatePropagation();return;
                    }
                }
            },true);
            canvas.addEventListener(UIEvents.DRAG_END,e -> {
                if(!(e.dragHandler.draggingObject instanceof Gesture g) || g!=active)return;
                if(g.mode==3 && (g.dx!=0 || g.dy!=0))editor.sendSelection(Set.copyOf(selected),g.dx,g.dy,false);
                if(g.mode==0 && !e.isCtrlDown())clearSelected();
                active=null;box.setDisplay(false);update();
            });
            canvas.addEventListener(UIEvents.TICK,e -> update());
        }
    }
    void attachShortcuts(UIElement root) {
        root.addEventListener(UIEvents.VALIDATE_COMMAND,e -> {if(accepts(e))e.stopPropagation();});
        root.addEventListener(UIEvents.EXECUTE_COMMAND,e -> {
            if(!accepts(e))return;
            execute(e.command);
            e.stopPropagation();
        });
        root.addEventListener(UIEvents.KEY_DOWN,e -> {
            if(typing(e))return;
            String command=com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState.isSelectAll(e.keyCode)?CommandEvents.SELECT_ALL
                :com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState.isCopy(e.keyCode)?CommandEvents.COPY
                :com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState.isPaste(e.keyCode)?CommandEvents.PASTE
                :com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState.isCommandChord() && e.keyCode==org.lwjgl.glfw.GLFW.GLFW_KEY_Z?CommandEvents.UNDO
                :com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState.isCommandChord() && e.keyCode==org.lwjgl.glfw.GLFW.GLFW_KEY_Y?CommandEvents.REDO:null;
            if(active!=null && !clipboardCommand(command))return;
            if(command!=null) {execute(command);e.stopImmediatePropagation();}
            else if(e.keyCode==org.lwjgl.glfw.GLFW.GLFW_KEY_DELETE && !selected.isEmpty()) {deleteSelected();e.stopImmediatePropagation();}
        },true);
    }
    private void execute(String command) {
        switch(command) {
            case CommandEvents.SELECT_ALL -> {selected.clear();PathAbilityCircuits.graph(player,path).nodes().forEach(n -> selected.add(n.id()));canvas.focus();update();}
            case CommandEvents.COPY -> copy();
            case CommandEvents.PASTE -> paste();
            case CommandEvents.UNDO -> editor.history(false);
            case CommandEvents.REDO -> editor.history(true);
        }
    }
    private boolean typing(UIEvent e) {
        for(var current=e.target;current!=null;current=current.getParent())if(current.isTextInput() || current.ownsKey(e))return true;
        return false;
    }
    private boolean accepts(UIEvent e) {
        return (active==null || clipboardCommand(e.command)) && !typing(e) && (CommandEvents.SELECT_ALL.equals(e.command) || CommandEvents.COPY.equals(e.command) || CommandEvents.PASTE.equals(e.command) || CommandEvents.UNDO.equals(e.command) || CommandEvents.REDO.equals(e.command));
    }
    private boolean clipboardCommand(String command) {return CommandEvents.COPY.equals(command) || CommandEvents.PASTE.equals(command);}
    private void deleteSelected() {
        if(selected.isEmpty())return;
        editor.sendSelection(Set.copyOf(selected),0,0,true);clear();
    }
    private void copy() {
        var graph=PathAbilityCircuits.graph(player,path);
        String dragged=canvas.draggedNode();
        Set<String> ids=dragged==null?Set.copyOf(selected):Set.of(dragged);
        if(ids.isEmpty())return;
        var copied=new PathAbilityDesign.Graph(graph.nodes().stream().filter(n -> ids.contains(n.id())).map(n -> {
            var card=element(n.id());
            return card==null?n:new PathAbilityDesign.Node(n.id(),n.kind(),n.affix(),n.tier(),n.condition(),Math.round(card.getLayoutX()),Math.round(card.getLayoutY()),n.preset());
        }).toList(),graph.edges().stream().filter(e -> ids.contains(e.from()) && ids.contains(e.to())).toList());
        net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(CLIPBOARD_PREFIX+PathAbilityDesign.Graph.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,copied).getOrThrow());
        pasteSequence=0;canvas.placementHint("已复制 "+copied.nodes().size()+" 个节点及内部连线");
    }
    private void paste() {
        try {
            var mc=net.minecraft.client.Minecraft.getInstance();var text=mc.keyboardHandler.getClipboard();
            if(!text.startsWith(CLIPBOARD_PREFIX))return;
            if(active!=null || canvas.draggedNode()!=null)canvas.getModularUI().getDragHandler().stopDrag(null);
            if(text.length()>65536)throw new IllegalArgumentException("剪贴板内容过大");
            var source=PathAbilityDesign.Graph.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,com.google.gson.JsonParser.parseString(text.substring(CLIPBOARD_PREFIX.length()))).getOrThrow(IllegalArgumentException::new);
            var existing=PathAbilityCircuits.graph(player,path).nodes().stream().map(PathAbilityDesign.Node::id).collect(java.util.stream.Collectors.toSet());
            var originals=source.nodes().stream().filter(n -> n.kind()!=PathAbilityDesign.Kind.AFFIX || !existing.contains(PathAbilityDesign.effectId(n.affix()))).toList();
            if(originals.isEmpty())throw new IllegalArgumentException("所复制的技能节点已存在，不能重复放置");
            var ui=canvas.getModularUI();
            var point=canvas.contentRoot.worldToLocalLayoutOffset(new Vector2f(ui.getLastMouseX(),ui.getLastMouseY()));
            if(!canvas.isMouseOverContent(ui.getLastMouseX(),ui.getLastMouseY()))point=new Vector2f(canvas.getOffsetX()+canvas.getContentWidth()/canvas.getScale()/2,canvas.getOffsetY()+canvas.getContentHeight()/canvas.getScale()/2);
            int minX=originals.stream().mapToInt(PathAbilityDesign.Node::x).min().orElse(0),maxX=originals.stream().mapToInt(PathAbilityDesign.Node::x).max().orElse(0);
            int minY=originals.stream().mapToInt(PathAbilityDesign.Node::y).min().orElse(0),maxY=originals.stream().mapToInt(PathAbilityDesign.Node::y).max().orElse(0);
            int dx=Math.clamp(Math.round(point.x)+24*pasteSequence-minX,-500-minX,1500-maxX),dy=Math.clamp(Math.round(point.y)+24*pasteSequence-minY,-500-minY,1200-maxY);
            var ids=new HashMap<String,String>();
            originals.forEach(n -> ids.put(n.id(),n.kind()==PathAbilityDesign.Kind.AFFIX?PathAbilityDesign.effectId(n.affix()):"copy-"+UUID.randomUUID().toString().replace("-","")));
            var nodes=originals.stream().map(n -> new PathAbilityDesign.Node(ids.get(n.id()),n.kind(),n.affix(),n.tier(),n.condition(),n.x()+dx,n.y()+dy,n.preset())).toList();
            var edges=source.edges().stream().filter(e -> ids.containsKey(e.from()) && ids.containsKey(e.to())).map(e -> new PathAbilityDesign.Edge(ids.get(e.from()),ids.get(e.to()))).toList();
            editor.paste(new PathAbilityDesign.Graph(nodes,edges));pasteSequence=(pasteSequence+1)%20;
            canvas.placementHint(originals.size()<source.nodes().size()?"已跳过已存在的技能节点，其余节点已提交粘贴":"已提交粘贴，保留参数与内部连线");
        } catch(RuntimeException error) {canvas.placementHint("无法粘贴："+(error.getMessage()==null?"剪贴板数据无效":error.getMessage()));}
    }
    void pasted(PathAbilityDesign.Graph graph) {pastedIds=graph.nodes().stream().map(PathAbilityDesign.Node::id).collect(java.util.stream.Collectors.toSet());pasteWait=100;}
    static boolean isDragArea(UIElement card,UIElement target) {
        for(var current=target;current!=null;current=current.getParent()) {
            if(current instanceof Button && !current.hasClass("graph-node-icon")
                || current instanceof Slider || current instanceof TextField || current instanceof Selector<?> || current instanceof Scroller)return false;
            if(current==card)return true;
        }
        return false;
    }
    private UIElement element(String id) {
        var node=PathAbilityCircuits.graph(player,path).nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElse(null);
        if(node==null)return null;
        String selector=node.kind()==PathAbilityDesign.Kind.AFFIX?"affix-card-"+node.affix().getSerializedName():"graph-node-"+id;
        return canvas.selectId(selector).findFirst().orElse(null);
    }
    private void start(UIEvent e,int mode) {
        canvas.focus();
        var nodes=PathAbilityCircuits.graph(player,path).nodes().stream().filter(n -> selected.contains(n.id())).toList();
        active=new Gesture(new Vector2f(e.x,e.y),canvas.contentRoot.worldToLocalLayoutOffset(new Vector2f(e.x,e.y)),canvas.getOffsetX(),canvas.getOffsetY(),nodes,Set.copyOf(selected),mode);
        canvas.startDrag(active,null);
    }
    boolean begin(UIEvent e) {
        if(e.button!=0 || e.target!=canvas || !canvas.isMouseOverContent(e.x,e.y))return false;
        start(e,0);return true;
    }
    boolean drag(UIEvent e) {
        if(!(e.dragHandler.draggingObject instanceof Gesture g) || active!=g)return false;
        var mouse=canvas.contentRoot.worldToLocalLayoutOffset(new Vector2f(e.x,e.y));
        if(g.mode==0) {
            var a=canvas.getLocalMouse(e.x,e.y);var b=canvas.getLocalMouse(g.screen.x,g.screen.y);
            if(a.distance(b)<=3)return true;
            g.mode=System.nanoTime()-g.started>=350_000_000L?2:1;
        }
        if(g.mode==1) {
            var a=canvas.getLocalMouse(e.x,e.y);var b=canvas.getLocalMouse(g.screen.x,g.screen.y);
            canvas.setOffsetX(g.offsetX+(b.x-a.x)/canvas.getScale());canvas.setOffsetY(g.offsetY+(b.y-a.y)/canvas.getScale());canvas.refreshContentTransform();
        } else if(g.mode==2) {
            float x=Math.min(g.origin.x,mouse.x),y=Math.min(g.origin.y,mouse.y),w=Math.abs(g.origin.x-mouse.x),h=Math.abs(g.origin.y-mouse.y);
            box.layout(l -> l.left(x).top(y).width(w).height(h));box.setDisplay(true);
            selected.clear();
            if(e.isCtrlDown())selected.addAll(g.previousSelection);
            for(var n:PathAbilityCircuits.graph(player,path).nodes()) {
                var element=element(n.id());if(element==null)continue;
                if(n.x()<x+w && n.x()+element.getSizeWidth()>x && n.y()<y+h && n.y()+element.getSizeHeight()>y)selected.add(n.id());
            }
            update();
        } else if(g.mode==3 && !g.nodes.isEmpty()) {
            int minX=g.nodes.stream().mapToInt(PathAbilityDesign.Node::x).min().orElse(0),maxX=g.nodes.stream().mapToInt(PathAbilityDesign.Node::x).max().orElse(0);
            int minY=g.nodes.stream().mapToInt(PathAbilityDesign.Node::y).min().orElse(0),maxY=g.nodes.stream().mapToInt(PathAbilityDesign.Node::y).max().orElse(0);
            g.dx=Math.clamp(Math.round(mouse.x-g.origin.x),-500-minX,1500-maxX);g.dy=Math.clamp(Math.round(mouse.y-g.origin.y),-500-minY,1200-maxY);
            g.nodes.forEach(n -> editor.previewSelection(n,g.dx,g.dy));
        }
        return true;
    }
    private void update() {
        if(!pastedIds.isEmpty()) {
            var ids=PathAbilityCircuits.graph(player,path).nodes().stream().map(PathAbilityDesign.Node::id).collect(java.util.stream.Collectors.toSet());
            if(ids.containsAll(pastedIds)) {selected.clear();selected.addAll(pastedIds);pastedIds=Set.of();}
            else if(--pasteWait<=0)pastedIds=Set.of();
        }
        selected.removeIf(id -> element(id)==null);
        for(var node:PathAbilityCircuits.graph(player,path).nodes()) {
            var element=element(node.id());if(element==null)continue;
            if(selected.contains(node.id()))element.addClass("graph-selected");else element.removeClass("graph-selected");
        }
        for(String id:List.copyOf(borders.keySet()))if(!selected.contains(id) || borders.get(id).getParent()!=element(id))borders.remove(id).removeSelf();
        for(String id:selected)if(!borders.containsKey(id)) {
            var border=new UIElement();border.setAllowHitTest(false);
            border.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(-2).top(-2).right(-2).bottom(-2));
            var owner=PathAbilityCircuits.graph(player,path).nodes().stream().filter(node -> node.id().equals(id)).findFirst().orElseThrow().exclusivePath();
            border.style(s -> s.zIndex(40).overlayTexture(new ColorBorderTexture(1,0xFFE8CC92)));border.setDisplay(owner==null);element(id).addChild(border);borders.put(id,border);
        }
        delete.setText("删除所选 ("+selected.size()+")");toolbar.setDisplay(!selected.isEmpty());
    }
    private void clearSelected() {selected.clear();update();}
    boolean clear() {boolean had=!selected.isEmpty();clearSelected();return had;}
}
