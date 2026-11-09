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
    private static final class Gesture {
        final long started=System.nanoTime();
        final Vector2f screen,origin;
        final float offsetX,offsetY;
        final List<PathAbilityDesign.Node> nodes;
        int mode,dx,dy;
        Gesture(Vector2f screen,Vector2f origin,float x,float y,List<PathAbilityDesign.Node> nodes,int mode) {
            this.screen=screen;this.origin=origin;offsetX=x;offsetY=y;this.nodes=nodes;this.mode=mode;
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
        delete.setOnClick(e -> {if(e.button==0 && !selected.isEmpty()) {editor.sendSelection(Set.copyOf(selected),0,0,true);clear();}});
        var cancel=new Button().setText("取消");cancel.setId("graph-selection-clear");cancel.layout(l -> l.width(48).height(20));cancel.setOnClick(e -> {if(e.button==0)clear();});
        toolbar.addChildren(delete,cancel);toolbar.addEventListener(UIEvents.MOUSE_DOWN,UIEvent::stopPropagation);canvas.addChild(toolbar);
        if(player.level().isClientSide()) {
            box.style(s -> s.backgroundTexture(new com.lowdragmc.lowdraglib2.gui.texture.ColorRectTexture(0x304DB4D9)).overlayTexture(new ColorBorderTexture(1,0xFFD8C28C)));
            canvas.addEventListener(UIEvents.MOUSE_DOWN,e -> {
                if(e.button!=0 || selected.isEmpty())return;
                var id=e.target.getId();
                if(id==null)return;
                boolean title=id.startsWith("graph-title-") || id.startsWith("affix-header-");
                if(!title)return;
                for(String node:selected) {
                    var element=element(node);
                    if(element!=null && element.select("#"+id).findAny().isPresent()) {
                        start(e,3);e.stopImmediatePropagation();return;
                    }
                }
            },true);
            canvas.addEventListener(UIEvents.DRAG_END,e -> {
                if(!(e.dragHandler.draggingObject instanceof Gesture g) || g!=active)return;
                if(g.mode==3 && (g.dx!=0 || g.dy!=0))editor.sendSelection(Set.copyOf(selected),g.dx,g.dy,false);
                active=null;box.setDisplay(false);update();
            });
            canvas.addEventListener(UIEvents.TICK,e -> update());
        }
    }
    private UIElement element(String id) {
        var node=PathAbilityCircuits.graph(player,path).nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElse(null);
        if(node==null)return null;
        String selector=node.kind()==PathAbilityDesign.Kind.AFFIX?"affix-card-"+node.affix().getSerializedName():"graph-node-"+id;
        return canvas.select("#"+selector).findFirst().orElse(null);
    }
    private void start(UIEvent e,int mode) {
        var nodes=PathAbilityCircuits.graph(player,path).nodes().stream().filter(n -> selected.contains(n.id())).toList();
        active=new Gesture(new Vector2f(e.x,e.y),canvas.contentRoot.worldToLocalLayoutOffset(new Vector2f(e.x,e.y)),canvas.getOffsetX(),canvas.getOffsetY(),nodes,mode);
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
            if(g.mode==2)clearSelected();
        }
        if(g.mode==1) {
            var a=canvas.getLocalMouse(e.x,e.y);var b=canvas.getLocalMouse(g.screen.x,g.screen.y);
            canvas.setOffsetX(g.offsetX+(b.x-a.x)/canvas.getScale());canvas.setOffsetY(g.offsetY+(b.y-a.y)/canvas.getScale());canvas.refreshContentTransform();
        } else if(g.mode==2) {
            float x=Math.min(g.origin.x,mouse.x),y=Math.min(g.origin.y,mouse.y),w=Math.abs(g.origin.x-mouse.x),h=Math.abs(g.origin.y-mouse.y);
            box.layout(l -> l.left(x).top(y).width(w).height(h));box.setDisplay(true);
            selected.clear();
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
        selected.removeIf(id -> element(id)==null);
        for(String id:List.copyOf(borders.keySet()))if(!selected.contains(id) || borders.get(id).getParent()!=element(id))borders.remove(id).removeSelf();
        for(String id:selected)if(!borders.containsKey(id)) {
            var border=new UIElement();border.setAllowHitTest(false);
            border.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(-2).top(-2).right(-2).bottom(-2));
            border.style(s -> s.zIndex(40).overlayTexture(new ColorBorderTexture(1,0xFFE8CC92)));element(id).addChild(border);borders.put(id,border);
        }
        delete.setText("删除所选 ("+selected.size()+")");toolbar.setDisplay(!selected.isEmpty());
    }
    private void clearSelected() {selected.clear();update();}
    boolean clear() {boolean had=!selected.isEmpty();clearSelected();return had;}
}
