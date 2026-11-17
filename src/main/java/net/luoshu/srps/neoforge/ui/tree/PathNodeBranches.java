package net.luoshu.srps.neoforge.ui.tree;

import java.util.*;
import java.util.function.*;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import dev.vfyjxf.taffy.style.TaffyPosition;
import net.luoshu.srps.neoforge.client.ui.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;

public final class PathNodeBranches extends UIElement {
    private record Link(float x1,float y1,float x2,float y2) {}
    private static final class Point {
        final Button button;
        final UIElement box=new UIElement();
        final List<Point> children=new ArrayList<>();
        boolean open,visible;
        float x,y;
        int pitch=108;
        Point(Button button) {this.button=button;}
    }
    private final PathTreeCanvas canvas;
    private final Player player;
    private final PathType path;
    private final CompoundTag snapshot;
    private final Component[] message={Texts.component("srps.node_unlock.feedback")};
    private final Map<Integer,List<Point>> libraries=new TreeMap<>();
    private final List<Point> points=new ArrayList<>();
    private final List<Link> links=new ArrayList<>();
    private final Map<UIElement,Supplier<AbilityNodeTooltip.Content>> tooltips=new HashMap<>();
    private final UIElement wire=new UIElement();
    public PathNodeBranches(UIElement root,PathTreeCanvas canvas,Player player,PathType path,CompoundTag snapshot) {
        this.canvas=canvas;this.player=player;this.path=path;this.snapshot=snapshot;
        setDisplay(false);
        wire.setAllowHitTest(false);canvas.addContentChild(wire);
        if(player.level().isClientSide())wire.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            float origin=wire.getLayoutY();
            for(var link:links)PathVisuals.branchElbow(g,x+link.x1(),y-origin+link.y1(),x+link.x2(),y-origin+link.y2(),1,PathUiSkin.color("wire_normal",0xFF718D9E));
        });
        var common=PathNodeUnlocks.plans().stream().filter(plan -> plan.owner()==null).toList();
        if(!common.isEmpty()) {
            int start=common.stream().mapToInt(PathNodeUnlocks.Plan::level).min().orElseThrow();
            var library=group(libraries.computeIfAbsent(start,key -> new ArrayList<>()),"tree-node-library-common",
                () -> Texts.component("srps.node_unlock.common"),start,() -> false,common);
            library.pitch=76;
            for(var category:PathGraphNode.Category.values()) {
                var plans=common.stream().filter(plan -> plan.kind().definition().category()==category).toList();
                if(plans.isEmpty())continue;
                var label=categoryLabel(category);
                var categoryPoint=group(library.children,"tree-common-category-"+category.name().toLowerCase(Locale.ROOT),
                    () -> Texts.component(label),start,() -> false,plans);
                var names=plans.stream().map(plan -> plan.kind().label()).toList();
                tooltips.put(categoryPoint.button,() -> new AbilityNodeTooltip.Content(Texts.resolve(label),
                    Texts.join(" · ",names),List.of(),List.of(),List.of()));
                for(var plan:plans)addPlan(categoryPoint.children,plan);
            }
        }
        var exclusive=new TreeMap<Integer,List<PathNodeUnlocks.Plan>>();
        PathNodeUnlocks.plans().stream().filter(plan -> plan.owner()==path)
            .forEach(plan -> exclusive.computeIfAbsent(plan.level(),key -> new ArrayList<>()).add(plan));
        exclusive.forEach((level,plans) -> {
            var library=group(libraries.computeIfAbsent(level,key -> new ArrayList<>()),"tree-node-library-"+level,
                () -> Texts.component("srps.node_unlock.exclusive",level),level,() -> false,plans);
            for(var plan:plans)addPlan(library.children,plan);
        });
        if(snapshot==null) {
            var feedback=new Label();feedback.addClass("branch-feedback");
            feedback.bind(DataBindingBuilder.componentS2C(() -> message[0]).build());root.addChild(feedback);
            if(player.level().isClientSide())AbilityNodeTooltip.install(root,element -> {
                for(var current=element;current!=null;current=current.getParent()) {var value=tooltips.get(current);if(value!=null)return value.get();if(current==canvas.contentRoot)break;}return null;
            });
        }
        canvas.addEventListener(UIEvents.LAYOUT_CHANGED,e -> {if(layoutWidth!=canvas.getContentWidth())relayout();});
        relayout();
    }
    private Point group(List<Point> siblings,String id,Supplier<Component> label,int level,BooleanSupplier owned,List<PathNodeUnlocks.Plan> plans) {
        var point=new Point(new Button());
        point.button.setId(id);
        Runnable toggle=() -> {
            boolean open=!point.open;
            for(var sibling:siblings)sibling.open=false;
            point.open=open;
            relayout();
        };
        if(plans.isEmpty()) {
            point.button.setOnClick(e -> {if(e.button==0)toggle.run();});
            stylePoint(point,label,() -> level()>=level,owned);
        } else {
            var target=PathNodeUnlocks.Selection.subtree(plans,Texts.component("srps.node_unlock.subtree_complete",label.get()));
            stylePoint(point,() -> {
                var purchased=owned();
                int price=target.price(purchased),required=target.requiredLevel(purchased);
                return label.get().copy().append("\n").append(price==0?Texts.component("srps.node_unlock.owned"):
                    level()<required?Texts.component("srps.node_unlock.price",required,price):Texts.component("srps.node_unlock.hold_price",price));
            },() -> level()>=level,() -> target.price(owned())==0);
            if(snapshot==null)bindHold(point.button,target,toggle);
        }
        siblings.add(point);
        return point;
    }
    private void addPlan(List<Point> siblings,PathNodeUnlocks.Plan plan) {
        var base=plan.branches().getFirst();
        if(plan.branches().size()==1) {
            siblings.add(purchase(plan,base,base::label));
            return;
        }
        var node=group(siblings,"tree-node-expand-"+plan.kind().elementId(),base::label,plan.level(),() -> owned().contains(base.id()),List.of(plan));
        tooltip(node.button,plan.initial(),base::label);
        node.children.add(purchase(plan,base,() -> Texts.component("srps.node_unlock.base")));
        for(var type:List.of(PathNodeUnlocks.BranchType.TIER,PathNodeUnlocks.BranchType.OPTION)) {
            var entries=plan.branches().stream().filter(branch -> branch.type()==type).toList();
            if(entries.isEmpty())continue;
            String name=type==PathNodeUnlocks.BranchType.TIER?"srps.node_unlock.tiers":"srps.node_unlock.options";
            var section=group(node.children,"tree-node-group-"+plan.kind().elementId()+"-"+type.name().toLowerCase(Locale.ROOT),
                () -> Texts.component(name),plan.level(),() -> false,List.of());
            section.pitch=124;
            for(var branch:entries)section.children.add(purchase(plan,branch,branch::label));
        }
    }
    private Point purchase(PathNodeUnlocks.Plan plan,PathNodeUnlocks.Branch branch,Supplier<Component> label) {
        boolean tier=branch.type()==PathNodeUnlocks.BranchType.TIER;
        var chain=tier?PathNodeUnlocks.tierChain(plan,branch):List.<PathNodeUnlocks.Branch>of();
        boolean leaf=plan.branches().size()==1;
        var buy=snapshot==null && !tier && !leaf?PathUiSupport.action(player,"srps.node_unlock.purchase",
            p -> PathNodeUnlocks.purchase(p,path,plan.kind(),branch.id()),message):new Button();
        buy.setId("tree-unlock-"+branch.id());
        var point=new Point(buy);
        BooleanSupplier purchased=() -> branch.ownedBy(owned());
        stylePoint(point,() -> label.get().copy().append("\n").append(purchased.getAsBoolean()?Texts.component("srps.node_unlock.owned"):
            tier?Texts.component("srps.node_unlock.hold_price",PathNodeUnlocks.tierPrice(owned(),chain)):
            Texts.component("srps.node_unlock.price",branch.level(),branch.price())),() -> tier?owned().contains(plan.branches().getFirst().id()):level()>=branch.level(),purchased);
        if(snapshot==null && tier)bindHold(buy,PathNodeUnlocks.Selection.tier(plan,branch),null);
        if(snapshot==null && leaf) {
            buy.onMessage("purchase.single",tag -> {
                if(player instanceof ServerPlayer server)try {
                    PathNodeUnlocks.purchase(server,path,plan.kind(),branch.id());
                } catch(IllegalArgumentException error) {message[0]=Texts.message(error);}
            });
            var target=PathNodeUnlocks.Selection.subtree(List.of(plan),Texts.component("srps.node_unlock.subtree_complete",branch.label()));
            bindHold(buy,target,() -> buy.sendMessage("purchase.single"));
        }
        if(snapshot==null)PathUiSupport.enabled(this,buy,() -> PathNodeUnlocks.canPurchase(player,path,plan,branch));
        tooltip(buy,branch.preview(),branch::label);
        return point;
    }
    private void bindHold(Button button,PathNodeUnlocks.Selection target,Runnable shortClick) {
        button.onMessage("purchase.begin",tag -> {
            if(player instanceof ServerPlayer server)try {
                PathTierPurchases.begin(server,path,target,tag.getString("token"));
            } catch(IllegalArgumentException error) {message[0]=Texts.message(error);}
        });
        button.onMessage("purchase.heartbeat",tag -> {
            if(player instanceof ServerPlayer server)PathTierPurchases.heartbeat(server,tag.getString("token"));
        });
        button.onMessage("purchase.end",tag -> {
            if(player instanceof ServerPlayer server)PathTierPurchases.cancel(server,tag.getString("token"));
        });
        var progress=new BindableValue<Integer>(0);
        progress.setDisplay(false);
        progress.bind(DataBindingBuilder.intValS2C(() -> player instanceof ServerPlayer server
            ?PathTierPurchases.progress(server,target):0).build());
        button.addChild(progress);
        var ring=new UIElement();ring.setAllowHitTest(false);
        ring.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).widthPercent(100).heightPercent(100));
        button.addChild(ring);
        if(player.level().isClientSide()) {
            long[] pressedAt={0};
            button.addEventListener(UIEvents.MOUSE_DOWN,e -> {
                if(e.button!=0 || !button.isActive())return;
                pressedAt[0]=System.nanoTime();
                if(target.available(player,path))PurchaseHoldClient.start(button,() -> target.available(player,path),shortClick!=null);
            });
            button.addEventListener(UIEvents.MOUSE_UP,e -> {
                if(e.button!=0)return;
                PurchaseHoldClient.release(button);
                if(shortClick!=null && pressedAt[0]!=0 && System.nanoTime()-pressedAt[0]<350_000_000L)shortClick.run();
                pressedAt[0]=0;
            });
            button.addEventListener(UIEvents.MOUSE_LEAVE,e -> {pressedAt[0]=0;PurchaseHoldClient.release(button);});
            ring.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
                if(progress.getValue()<=0)return;
                float radius=Math.min(w,h)/2+2;
                PathVisuals.arc(g,x+w/2,y+h/2,radius,-90,360,1,PathUiSkin.color("wire_normal",0xFF30414E));
                PathVisuals.arc(g,x+w/2,y+h/2,radius,-90,360f*progress.getValue()/PathTierPurchases.DURATION,1.8f,PathUiSkin.color("accent",0xFFE5EFC3));
            });
        }
    }
    private long level() {return snapshot==null?PathData.getLevel(player,path):snapshot.getInt("level");}
    static String categoryLabel(PathGraphNode.Category category) {
        return switch(category) {
            case NUMBER -> "srps.parameter.number";
            case TARGET -> "srps.path_ability_graph_editor.text_48";
            case JUDGMENT -> "srps.path_ability_graph_editor.text_47";
            case ACTION -> "srps.path_ability_graph_editor.text_46";
            case OPERATOR -> "srps.path_ability_graph_editor.text_49";
        };
    }
    private Set<String> owned() {
        if(snapshot==null)return PathNodeUnlocks.owned(player);
        return new HashSet<>(Arrays.asList(snapshot.getString("node_unlocks").split(";")));
    }
    private void tooltip(Button button,PathAbilityDesign.Node node,Supplier<Component> title) {
        tooltips.put(button,() -> new AbilityNodeTooltip.Content(title.get().getString(),Texts.resolve(node.kind().definition().summary(node)),List.of(),List.of(),node.kind().definition().details(node)));
    }
    private void stylePoint(Point point,Supplier<Component> text,BooleanSupplier available,BooleanSupplier owned) {
        var box=point.box;
        var button=point.button;
        box.setAllowHitTest(false);
        box.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).height(32));
        button.removeChild(button.text);
        button.addClass("branch-node");
        button.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).width(18).height(18));
        var label=new Label().setText(text.get());
        label.addClass("inline-branch-label");
        label.setAllowHitTest(false);
        label.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(22).right(1).height(32));
        if(snapshot==null && player.level().isClientSide())label.addEventListener(UIEvents.TICK,e -> {
            if(point.visible)label.setText(text.get());
        });
        box.addChildren(button,label);
        box.addClass("tooltip-icon-list");
        canvas.addContentChild(box);
        points.add(point);
        if(player.level().isClientSide())PathVisuals.branch(button,available,owned,() -> point.open);
    }

    private float layoutWidth=-1;
    private void relayout() {
        layoutWidth=canvas.getContentWidth();
        links.clear();
        for(var point:points)point.visible=false;
        float top=0,right=PathTreeCanvas.TREE_WIDTH;
        for(var entry:libraries.entrySet()) {
            int level=entry.getKey();
            float anchor=24+24*(level-1);
            var roots=entry.getValue();
            for(int index=0;index<roots.size();index++) {
                var root=roots.get(index);
                float x=anchor-90+index*128;
                place(root,x,65,128);
                links.add(new Link(anchor,113,x+9,91));
                links.add(new Link(x+9,91,x+9,74));
                if(root.open) {
                    int next=libraries.keySet().stream().filter(value -> value>level).findFirst().orElse(level+20);
                    float boundary=24+24*(next-1)-90-12;
                    top=Math.min(top,layoutChildren(root,x,boundary,root.y)-12);
                    right=Math.max(right,boundary+24);
                }
            }
        }
        float origin=top,width=right;
        wire.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(origin).width(width).height(180-origin));
        for(var point:points) {
            if(point.visible)point.box.layout(l -> l.left(point.x).top(point.y));
            point.box.setDisplay(point.visible);
        }
        canvas.branchBounds(top,right);
    }
    private void place(Point point,float x,float y,float width) {
        point.visible=true;point.x=x;point.y=y;
        point.box.layout(l -> l.width(width));
    }
    private float layoutChildren(Point parent,float left,float boundary,float ceiling) {
        float inset=24,spacing=parent.pitch==76?32:40;
        float available=Math.max(76,Math.min(layoutWidth-24,boundary-left)-inset);
        int columns=Math.clamp((int)(available/(parent.pitch*.9f)),1,parent.children.size());
        float cellWidth=Math.min(parent.pitch,available/columns);
        float spine=left+9,top=ceiling;
        Point expanded=null;
        if(parent.x!=left)links.add(new Link(parent.x+9,parent.y+9,spine,parent.y-4));
        float start=parent.x==left?parent.y+9:parent.y-4;
        for(int row=Math.ceilDiv(parent.children.size(),columns)-1;row>=0;row--) {
            float y=top-spacing;
            int first=row*columns,count=Math.min(columns,parent.children.size()-first);
            float rail=y+spacing-7;
            links.add(new Link(spine,start,left+inset+9+(count-1)*cellWidth,rail));
            start=rail;top=y;
            for(int col=0;col<count;col++) {
                var child=parent.children.get(first+col);
                float x=left+inset+col*cellWidth;
                place(child,x,y,cellWidth);
                links.add(new Link(x+9,rail,x+9,y+9));
                if(child.open)expanded=child;
            }
        }
        return expanded==null?top:layoutChildren(expanded,left+inset,boundary,top);
    }
}
