package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.ui.common.PathEllipsisLabel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.Minecraft;

final class ReferenceGraphPreview {
    private static final int GAP=7,CELL_H=33,TILE_H=27;
    private record Tile(String id,ResourceLocation icon,String label,PathAbilityDesign.Node node) {}
    private record Cell(int column,int row) {}
    private final Map<String,Tile> tiles=new LinkedHashMap<>();
    private final Map<String,List<String>> children=new LinkedHashMap<>();
    private final Map<String,Integer> tileWidths=new HashMap<>();
    private final Map<String,Cell> positions=new LinkedHashMap<>();
    private final List<PathAbilityDesign.Edge> edges=new ArrayList<>();
    private int rows,columns;

    ReferenceGraphPreview(PathAbilityPresets.Snapshot snapshot) {
        var graph=snapshot.graph();
        var tails=new HashMap<String,String>();
        for(int i=0;i<snapshot.rules().size();i++) {
            var rule=snapshot.rules().get(i);
            String root=PathAbilityDesign.rootId(i);
            if(rule.trigger()==SrpsTriggers.NONE && graph.edges().stream().noneMatch(e -> e.from().equals(root)))continue;
            tiles.put(root,new Tile(root,rule.trigger().icon(),rule.trigger().displayName(),null));
            String tail=root;
            for(var modifier:rule.modifiers()) {
                String id=tail+".m";
                addNode(id,modifier.node());
                link(tail,id);
                tail=id;
            }
            tails.put(root,tail);
        }
        for(var node:graph.nodes())addNode(node.id(),node);
        for(var edge:graph.edges())link(tails.getOrDefault(edge.from(),edge.from()),edge.to());
        var font=Minecraft.getInstance().font;
        for(var tile:tiles.values()) {
            int labelWidth=(int)Math.ceil(font.width(Texts.component(tile.label))*7f/font.lineHeight);
            boolean hasTier=tile.node!=null && tile.node.kind().definition().tier(tile.node)!=null;
            tileWidths.put(tile.id,Math.clamp(labelWidth+5,hasTier?40:30,92));
        }
        var attached=new HashSet<String>();
        for(var edge:edges)attached.add(edge.to());
        for(var id:tiles.keySet())if(!attached.contains(id))place(id,0);
    }
    private void addNode(String id,PathAbilityDesign.Node node) {
        tiles.put(id,new Tile(id,node.kind().definition().icon(),node.label(),node));
    }
    private void link(String from,String to) {
        children.computeIfAbsent(from,key -> new ArrayList<>()).add(to);
        edges.add(new PathAbilityDesign.Edge(from,to));
    }
    private int place(String id,int depth) {
        var next=children.getOrDefault(id,List.of());
        int row=next.isEmpty()?rows++:place(next.getFirst(),depth+1);
        for(int i=1;i<next.size();i++)place(next.get(i),depth+1);
        positions.put(id,new Cell(depth,row));
        columns=Math.max(columns,depth+1);
        return row;
    }

    private record Layout(Map<String,Cell> cells,int[] starts,int[] widths,int width,int height,float scale) {}
    private Layout fold(int span,boolean transpose,int maxWidth,int maxHeight) {
        var bands=new TreeMap<Integer,SortedSet<Integer>>();
        for(var cell:positions.values()) {
            int x=transpose?cell.row:cell.column,y=transpose?cell.column:cell.row;
            bands.computeIfAbsent(x/span,key -> new TreeSet<>()).add(y);
        }
        var offsets=new HashMap<Integer,Map<Integer,Integer>>();
        int height=0;
        int[] widths=new int[span],starts=new int[span];
        for(var band:bands.entrySet()) {
            var remap=new HashMap<Integer,Integer>();
            for(int y:band.getValue())remap.put(y,height++);
            offsets.put(band.getKey(),remap);
        }
        var result=new LinkedHashMap<String,Cell>();
        for(var entry:positions.entrySet()) {
            var cell=entry.getValue();
            int x=transpose?cell.row:cell.column,y=transpose?cell.column:cell.row;
            int band=x/span;
            x=band%2==0?x%span:span-1-x%span;
            result.put(entry.getKey(),new Cell(x,offsets.get(band).get(y)));
            widths[x]=Math.max(widths[x],tileWidths.get(entry.getKey()));
        }
        int width=0;
        for(int i=0;i<span;i++) {
            starts[i]=width;
            width+=widths[i]+GAP;
        }
        width-=GAP;
        height=height*CELL_H- (CELL_H-TILE_H);
        return new Layout(result,starts,widths,width,height,Math.min(1,Math.min((float)maxWidth/width,(float)maxHeight/height)));
    }

    UIElement create(int maxWidth,int maxHeight) {
        Layout best=null;
        for(boolean transpose:new boolean[]{false,true}) {
            int size=transpose?rows:columns;
            for(int span=1;span<=size;span++) {
                var candidate=fold(span,transpose,maxWidth,maxHeight);
                if(best==null || candidate.scale>best.scale || candidate.scale==best.scale && (candidate.height<best.height || candidate.height==best.height && candidate.width<best.width))best=candidate;
            }
        }
        var layout=Objects.requireNonNull(best);
        var viewport=new UIElement().layout(l -> l.width(layout.width*layout.scale).height(layout.height*layout.scale).flexShrink(0));
        var canvas=new UIElement().layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(layout.width).height(layout.height));
        canvas.transform(t -> t.pivot(0,0).scale(layout.scale));
        canvas.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            int color=PathUiSkin.color("port",0xFF9DB4C5);
            for(var edge:edges) {
                var from=layout.cells.get(edge.from());var to=layout.cells.get(edge.to());
                float ax=x+layout.starts[from.column]+layout.widths[from.column]/2f,ay=y+from.row*CELL_H+TILE_H/2f;
                float bx=x+layout.starts[to.column]+layout.widths[to.column]/2f,by=y+to.row*CELL_H+TILE_H/2f;
                float dx=Math.signum(bx-ax),dy=dx==0?Math.signum(by-ay):0;
                if(dx==0) {
                    by-=dy*(TILE_H/2f+1);
                    PathVisuals.line(g,ax,ay,bx,by,1,color);
                } else {
                    float bend=ax+dx*(layout.widths[from.column]+GAP)/2f;
                    bx-=dx*(layout.widths[to.column]/2f+1);
                    PathVisuals.line(g,ax,ay,bend,ay,1,color);
                    PathVisuals.line(g,bend,ay,bend,by,1,color);
                    PathVisuals.line(g,bend,by,bx,by,1,color);
                }
                PathVisuals.line(g,bx-2*dx-dy,by-2*dy+dx,bx,by,1,color);
                PathVisuals.line(g,bx-2*dx+dy,by-2*dy-dx,bx,by,1,color);
            }
        });
        for(var tile:tiles.values()) {
            var cell=layout.cells.get(tile.id);
            var card=new UIElement().addClass("graph-node").addClass("reference-preview-node");
            card.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(layout.starts[cell.column]).top(cell.row*CELL_H).width(layout.widths[cell.column]).height(TILE_H).paddingAll(0));
            var icon=new UIElement().layout(l -> l.widthPercent(100).height(17));
            PathVisuals.pixelIcon(icon,tile.icon,0);
            var label=new PathEllipsisLabel().setText(Texts.component(tile.label));
            label.addClass("reference-preview-caption");
            card.addChildren(icon,label);
            if(tile.node!=null) {
                AbilityGraphVisuals.exclusive(card,tile.node);
                var tier=tile.node.kind().definition().tier(tile.node);
                if(tier!=null) {
                    var badge=new Label().setText(Integer.toString(tier.current())).addClass("reference-preview-tier");
                    badge.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).right(2).top(1).width(10));
                    card.addChild(badge);
                }
            }
            canvas.addChild(card);
        }
        viewport.addChild(canvas);
        return viewport;
    }
}
