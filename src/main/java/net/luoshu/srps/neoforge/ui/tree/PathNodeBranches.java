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
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;
import net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;

public final class PathNodeBranches extends UIElement {
    private record Link(float x1,float y1,float x2,float y2,boolean tier) {
        Link(float x1,float y1,float x2,float y2) {this(x1,y1,x2,y2,false);}
    }
    private long expandedAt;
    private static final class Point {
        final Button button;
        final UIElement box=new UIElement();
        final List<Point> children=new ArrayList<>();
        boolean open,visible,tierColumn;
        float x,y;
        int pitch=108;
        BooleanSupplier offered = () -> true;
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
            float reveal=PathUiSkin.reducedMotion()?1:Math.clamp((System.nanoTime()-expandedAt)/220_000_000f,0,1);
            for(var link:links)PathVisuals.branchElbow(g,x+link.x1(),y-origin+link.y1(),x+link.x2(),y-origin+link.y2(),link.tier()?reveal:1,PathUiSkin.color("wire_normal",0xFF718D9E));
        });
        var commonByLevel = new TreeMap<Integer, List<PathNodeUnlocks.Plan>>();
        PathNodeUnlocks.plans().stream().filter(plan -> plan.owner() == null)
            .forEach(plan -> commonByLevel.computeIfAbsent(plan.level(), ignored -> new ArrayList<>()).add(plan));
        commonByLevel.forEach((start, common) -> {
            var library=group(libraries.computeIfAbsent(start,key -> new ArrayList<>()),"tree-node-library-common-"+start,
                () -> Texts.component("srps.node_unlock.common"),start,common);
            library.pitch=76;
            for(var category:PathGraphNode.Category.values()) {
                var plans=common.stream().filter(plan -> plan.kind().definition().category()==category).toList();
                if(plans.isEmpty())continue;
                var label=categoryLabel(category);
                var categoryPoint=group(library.children,"tree-common-category-"+start+"-"+category.name().toLowerCase(Locale.ROOT),
                    () -> Texts.component(label),start,plans);
                var names=plans.stream().map(plan -> plan.kind().label()).toList();
                tooltips.put(categoryPoint.button,() -> new AbilityNodeTooltip.Content(Texts.resolve(label),
                    Texts.join(" · ",names),List.of(),List.of(),List.of()));
                for(var plan:plans)addPlan(categoryPoint.children,plan);
            }
        });
        var exclusive=new TreeMap<Integer,List<PathNodeUnlocks.Plan>>();
        PathNodeUnlocks.plans().stream().filter(plan -> plan.owner()==path)
            .forEach(plan -> exclusive.computeIfAbsent(plan.level(),key -> new ArrayList<>()).add(plan));
        exclusive.forEach((level,plans) -> {
            var library=group(libraries.computeIfAbsent(level,key -> new ArrayList<>()),"tree-node-library-"+level,
                () -> Texts.component("srps.node_unlock.exclusive",level),level,plans);
            for(var plan:plans)addPlan(library.children,plan);
        });
        for (var item : PathAccessory.registered()) if (item.path == path) addAccessory(root, item);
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
    private Point group(List<Point> siblings,String id,Supplier<Component> label,int level,List<PathNodeUnlocks.Plan> plans) {
        var point=new Point(new Button());
        point.button.setId(id);
        Runnable toggle=toggleBranch(point,siblings);
        var target=PathNodeUnlocks.Selection.subtree(plans,Texts.component("srps.node_unlock.subtree_complete",label.get()));
        var selections = new TreeMap<Long, PathNodeUnlocks.Selection>();
        selections.put(0L, target.forLevel(0));
        for (var branch : target.branches()) {
            selections.computeIfAbsent((long) branch.level(), target::forLevel);
        }
        LongFunction<PathNodeUnlocks.Selection> atLevel = value -> selections.floorEntry(Math.max(0, value)).getValue();
        stylePoint(point,() -> {
            var purchased=owned();
            var current = atLevel.apply(level());
            int price = current.price(purchased);
            if (price == 0 && target.price(purchased) > 0) {
                int next = target.branches().stream().filter(branch -> !branch.ownedBy(purchased))
                    .mapToInt(PathNodeUnlocks.Branch::level).min().orElseThrow();
                return label.get().copy().append("\n").append(Texts.component("srps.node_unlock.price", next, atLevel.apply(next).price(purchased)));
            }
            int required = current.requiredLevel(purchased);
            return label.get().copy().append("\n").append(price==0?Texts.component("srps.node_unlock.owned"):
                level()<required?Texts.component("srps.node_unlock.price",required,price):Texts.component("srps.node_unlock.hold_price",price));
        },() -> level()>=level,() -> target.price(owned())==0,false);
        if(snapshot==null)bindHold(point.button, new PathTierPurchases.Target() {
            public boolean available(Player buyer, PathType path) {
                return atLevel.apply(PathData.getLevel(buyer, path)).available(buyer, path);
            }
            public void purchase(ServerPlayer buyer, PathType path) {
                atLevel.apply(PathData.getLevel(buyer, path)).purchase(buyer, path);
            }
            public Component label() { return target.label(); }
        }, toggle);
        siblings.add(point);
        return point;
    }
    private Runnable toggleBranch(Point point, List<Point> siblings) {
        return () -> {
            boolean open = !point.open;
            for (var sibling : siblings) sibling.open = false;
            point.open = open;
            expandedAt = System.nanoTime();
            relayout();
        };
    }
    private PathTierPurchases.Target accessoryTarget(PathAccessory item, int rank) {
        return new PathTierPurchases.Target() {
            public boolean available(Player buyer, PathType path) { return item.canPurchaseTo(buyer, rank); }
            public void purchase(ServerPlayer buyer, PathType path) { item.purchaseTo(buyer, rank); }
            public Component label() {
                return Texts.component("srps.node_unlock.tier_complete", item.getDescription(),
                    Texts.component("srps.node_unlock.tier", rank));
            }
        };
    }
    private void addAccessory(UIElement root, PathAccessory item) {
        var point = new Point(new Button());
        String id = "tree-accessory-" + item.id().getNamespace() + "-" + item.id().getPath().replace('/', '-');
        point.button.setId(id);
        IntSupplier tier = snapshot == null ? () -> item.progress(player).tier()
            : () -> snapshot.getCompound("accessories").getInt(item.id().toString());
        point.offered = () -> item.pointUnlock || tier.getAsInt() > 0;
        var siblings = libraries.computeIfAbsent(item.nodeLevel, key -> new ArrayList<>());
        siblings.add(point);
        point.tierColumn = true;
        stylePoint(point, () -> item.getDescription().copy().append("\n").append(
            tier.getAsInt() == item.maxTier ? Texts.component("srps.node_unlock.owned") :
                Texts.component("srps.node_unlock.hold_price", (item.maxTier - tier.getAsInt()) * PathAccessory.TIER_COST)),
            () -> level() >= item.nodeLevel, () -> tier.getAsInt() >= item.maxTier, false);
        tooltips.put(point.button, () -> new AbilityNodeTooltip.Content(item.getDescription().getString(),
            item.effect(Math.max(1,tier.getAsInt())).getString(), List.of(), List.of(), List.of()));
        var toggle = toggleBranch(point, siblings);
        if (snapshot == null) bindHold(point.button, accessoryTarget(item, item.maxTier), toggle);
        for (int index = 1; index <= item.maxTier; index++) {
            int rank = index;
            var child = new Point(new Button());
            child.button.setId(id + "-tier-" + rank);
            point.children.add(child);
            var target = accessoryTarget(item, rank);
            var label = Texts.component("srps.node_unlock.tier", rank);
            BooleanSupplier owned = () -> tier.getAsInt() >= rank;
            stylePoint(child, () -> Texts.component("srps.node_unlock.tier_caption", label, owned.getAsBoolean()
                ? Texts.component("srps.node_unlock.owned")
                : Texts.component("srps.node_unlock.cumulative_price", (rank - tier.getAsInt()) * PathAccessory.TIER_COST)),
                () -> level() >= item.nodeLevel, owned, true);
            tooltips.put(child.button, () -> new AbilityNodeTooltip.Content(item.getDescription().getString(),
                item.effect(rank).getString(), List.of(), List.of(), List.of()));
            if (snapshot == null) {
                bindHold(child.button, target, null);
                PathUiSupport.enabled(this, child.button, () -> target.available(player, path));
            }
        }
        if (snapshot == null && player.level().isClientSide() && !item.pointUnlock) {
            boolean[] visible = {point.offered.getAsBoolean()};
            root.addEventListener(UIEvents.TICK, e -> {
                boolean now = point.offered.getAsBoolean();
                if (visible[0] != now) { visible[0] = now; relayout(); }
            });
        }
    }
    private void addPlan(List<Point> siblings,PathNodeUnlocks.Plan plan) {
        var base=plan.branches().getFirst();
        if(plan.branches().size()==1) {
            siblings.add(purchase(plan,base,true));
            return;
        }
        var node=group(siblings,"tree-node-expand-"+plan.kind().elementId(),base::label,plan.level(),List.of(plan));
        node.tierColumn=true;
        tooltip(node.button,plan.initial(),base::label);
        for(var branch:plan.branches())node.children.add(purchase(plan,branch,false));
    }
    private Point purchase(PathNodeUnlocks.Plan plan,PathNodeUnlocks.Branch branch,boolean leaf) {
        var buy=new Button();
        buy.setId("tree-unlock-"+branch.id());
        var point=new Point(buy);
        var target=leaf?PathNodeUnlocks.Selection.subtree(List.of(plan),Texts.component("srps.node_unlock.subtree_complete",branch.label())):
            PathNodeUnlocks.Selection.tier(plan,branch);
        Supplier<Component> label=leaf?branch::label:() -> plan.tierLabel(branch);
        BooleanSupplier purchased=() -> branch.ownedBy(owned());
        stylePoint(point,() -> {
            var owned=owned();
            Component status=Texts.component("srps.node_unlock.owned");
            if(!branch.ownedBy(owned))status=branch.level()>0?Texts.component("srps.node_unlock.price",branch.level(),target.price(owned)):
                Texts.component("srps.node_unlock.cumulative_price",target.price(owned));
            return leaf?label.get().copy().append("\n").append(status):Texts.component("srps.node_unlock.tier_caption",label.get(),status);
        },() -> level()>=target.requiredLevel(owned()),purchased,!leaf);
        if(snapshot==null && !leaf)bindHold(buy,target,null);
        if(snapshot==null && leaf) {
            buy.onMessage("purchase.single",tag -> {
                if(player instanceof ServerPlayer server)try {
                    PathNodeUnlocks.purchase(server,path,plan.kind(),branch.id());
                } catch(IllegalArgumentException error) {message[0]=Texts.message(error);}
            });
            bindHold(buy,target,() -> buy.sendMessage("purchase.single"));
        }
        if(snapshot==null)PathUiSupport.enabled(this,buy,() -> target.available(player,path));
        tooltip(buy,branch.preview(),label);
        return point;
    }
    void bindHold(Button button,PathTierPurchases.Target target,Runnable shortClick) {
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
        var definition=node.kind().definition();
        tooltips.put(button,() -> new AbilityNodeTooltip.Content(title.get().getString(),Texts.resolve(definition.summary(node)),
            List.of(),AbilityParameterFeedback.pathRequirements(path,node,false),definition.details(node)));
    }
    private void stylePoint(Point point,Supplier<Component> text,BooleanSupplier available,BooleanSupplier owned,boolean rank) {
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
        label.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(22).right(1).top(rank?14:0).height(rank?22:32));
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
            var roots=entry.getValue().stream().filter(point -> point.offered.getAsBoolean()).toList();
            for(int index=0;index<roots.size();index++) {
                var root=roots.get(index);
                float x=anchor-90+index*128;
                place(root,x,65,128);
                links.add(new Link(anchor,113,x+9,91));
                links.add(new Link(x+9,91,x+9,74));
                if(root.open) {
                    int next=libraries.keySet().stream().filter(value -> value>level).findFirst().orElse(level+20);
                    float boundary=24+24*(next-1)-90-12;
                    top=Math.min(top,(root.tierColumn ? layoutTiers(root) : layoutChildren(root,x,boundary,root.y))-12);
                    right=Math.max(right,boundary+24);
                }
            }
        }
        float origin=top,width=right;
        wire.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(origin).width(width).height(180-origin));
        for(var point:points) {
            if(point.visible)point.box.layout(l -> l.left(point.x).top(point.y));
            boolean reveal=point.visible && !point.box.isDisplayed() && expandedAt!=0;
            point.box.setDisplay(point.visible);
            if(reveal && player.level().isClientSide())PathUiMotion.reveal(point.box);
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
        if(parent.x!=left)links.add(new Link(parent.x+9,parent.y+9,spine,parent.y-4));
        float start=parent.x==left?parent.y+9:parent.y-4;
        for(int row=Math.ceilDiv(parent.children.size(),columns)-1;row>=0;row--) {
            float y=top-spacing;
            int first=row*columns,count=Math.min(columns,parent.children.size()-first);
            float rail=y+spacing-7;
            links.add(new Link(spine,start,left+inset+9+(count-1)*cellWidth,rail));
            start=rail;top=y;
            Point expanded=null;
            for(int col=0;col<count;col++) {
                var child=parent.children.get(first+col);
                float x=left+inset+col*cellWidth;
                place(child,x,y,cellWidth);
                links.add(new Link(x+9,rail,x+9,y+9));
                if(child.open)expanded=child;
            }
            if(expanded!=null)top=expanded.tierColumn?layoutTiers(expanded):layoutChildren(expanded,left+inset,boundary,top);
        }
        return top;
    }
    private float layoutTiers(Point node) {
        float center=node.x+9,spine=center-16,start=node.y+9,y=node.y-60;
        links.add(new Link(center,start,spine,start,true));
        for(var tier:node.children) {
            place(tier,node.x,y,128);
            links.add(new Link(spine,start,center,y+9,true));
            start=y+9;
            y-=28;
        }
        return y+28;
    }
}
