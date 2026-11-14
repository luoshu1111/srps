package net.luoshu.srps.neoforge.ui.tree;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilitySources;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth;
import net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowthPlan;

import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.progression.PathGrowth;
import net.luoshu.srps.neoforge.system.path.general.PathType;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.List;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.client.ui.PathUiSkin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.nbt.CompoundTag;

public final class PathSkillTreeUI {
    public record Node(long level,String title,String description) {}
    private PathSkillTreeUI() {}
    public static UIElement create(Player player,PathType path,List<Node> nodes) {
        return create(player,path,nodes,null);
    }
    public static UIElement create(Player player,PathType path,List<Node> nodes,CompoundTag snapshot) {
        var root=new UIElement().addClass("tree-workspace");
        var detail=new Label().setText(Texts.component("srps.path_skill_tree_u_i.text_15"));detail.addClass("node-inspector");
        var canvas=new PathTreeCanvas(snapshot!=null);
        var level=new BindableValue<Integer>(snapshot==null?(int)PathData.getLevel(player,path):snapshot.getInt("level"));level.setDisplay(false);
        if(snapshot==null)level.bind(DataBindingBuilder.intValS2C(() -> (int)PathData.getLevel(player,path)).build());
        var active=new BindableValue<Boolean>(PathGrowth.isActive(PathData.get(player),path));active.setDisplay(false);
        if(snapshot==null)active.bind(DataBindingBuilder.boolS2C(() -> PathGrowth.isActive(PathData.get(player),path)).build());
        int[] selected={Math.max(1,level.getValue())};
        String[] lastDescription={describe(path,selected[0],(int)PathData.getLevel(player,path),PathGrowth.isActive(PathData.get(player),path),nodes)};
        detail.setText(lastDescription[0]);
        if(snapshot==null && player.level().isClientSide()) root.addEventListener(UIEvents.TICK,e -> {
            String text=describe(path,selected[0],level.getValue(),Boolean.TRUE.equals(active.getValue()),nodes);
            if(!text.equals(lastDescription[0])) {detail.setText(text);lastDescription[0]=text;}
        });
        var decoration=new UIElement();decoration.setAllowHitTest(false);
        decoration.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).width(PathTreeCanvas.TREE_WIDTH).height(170));
        canvas.addContentChild(decoration);
        if(player.level().isClientSide()) {
            decoration.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
                PathVisuals.line(g,x+24,y+124,x+2400,y+124,.75f,PathUiSkin.color("wire_normal",0xFF46525D));
                PathVisuals.line(g,x+24,y+124,x+24+24*Math.max(0,level.getValue()-1),y+124,1.1f,PathUiSkin.color("wire_normal",0xFFD9E4EE));
                if(snapshot==null && level.getValue()>0) {
                    float head=(float)(PathVisuals.time()*.23%1)*Math.min(2376,level.getValue()*24);
                    PathVisuals.line(g,x+24+Math.max(0,head-12),y+124,x+24+head,y+124,1.5f,PathUiSkin.color("wire_normal",0xFFFFFFFF));
                }
            });
            canvas.focusLevel(Math.max(1,level.getValue()));
            PathVisuals.frame(canvas,false);
        }
        for(int i=1;i<=100;i++) {
            final int n=i;boolean major=n%10==0;
            var button=new Button().setText("");button.removeChild(button.text);
            button.setId("skill-level-"+n);button.addClass("level-node");if(major)button.addClass("major-node");
            button.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(24+24*(n-1)-11).top(113).width(22).height(22));
            button.setOnClick(e -> {if(e.button==0) selected[0]=n;});
            canvas.addContentChild(button);
            var label=new Label().setText(major?Texts.format("srps.path_skill_tree_u_i.format_4", n):Integer.toString(n));label.addClass(major?"milestone-label":"level-label");label.setAllowHitTest(false);
            label.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(24+24*(n-1)-16).top(141).width(36));canvas.addContentChild(label);
            if(player.level().isClientSide()) PathVisuals.node(button,level::getValue,n,major,() -> selected[0]==n);
        }
        if(snapshot!=null) {
            if(PathAbilitySources.supported(path))PathInterfaceBranches.attach(root,canvas,player,path,snapshot);
            freeze(canvas);return canvas;
        }
        var navigation=new UIElement().addClass("tree-navigation");
        var home=new Button().setText(Texts.component("srps.path_skill_tree_u_i.text_14")).setOnClick(e -> {if(e.button==0)canvas.focusLevel(Math.max(1,level.getValue()));});home.setId("tree-focus");
        var begin=new Button().setText(Texts.component("srps.path_skill_tree_u_i.text_13")).setOnClick(e -> {if(e.button==0)canvas.focusLevel(1);});
        var end=new Button().setText(Texts.component("srps.path_skill_tree_u_i.text_12")).setOnClick(e -> {if(e.button==0)canvas.focusLevel(100);});end.setId("tree-end");
        navigation.addChildren(home,begin,end,new Label().setText(Texts.component("srps.path_skill_tree_u_i.text_11")).addClass("micro"));
        if(PathAbilitySources.supported(path)) {
            var growth=new Button().setText(Texts.component("srps.path_skill_tree_u_i.text_10")).setOnClick(e -> {if(e.button==0) {var branch=net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth.nextBranch(player,path);canvas.setScale(1);canvas.panTo(branch.x()-134,Math.clamp(branch.y()-115,-1000,80));}});
            growth.setId("tree-interface-growth");navigation.addChild(growth);
        }
        root.addChildren(detail,canvas,navigation,level,active);
        if(PathAbilitySources.supported(path)) {
            root.addChild(PathInterfaceBranches.attach(root,canvas,player,path));
        }
        return root;
    }
    private static void freeze(UIElement element) {
        element.setAllowHitTest(false);element.setFocusable(false);
        for(var child:element.getChildren())freeze(child);
    }
    public static String describe(PathType path,int n,int current,boolean active,List<Node> nodes) {
        String reward=n%10==0?"":PathGrowth.smallNode(path,n).description();
        String status=n>current?"srps.path_skill_tree_u_i.text_9":active?"srps.path_skill_tree_u_i.text_8":"srps.path_skill_tree_u_i.text_7";
        String abilities=nodes.stream().filter(v -> v.level()==n).map(v -> Texts.format("srps.path_skill_tree_u_i.format_3", v.title(), v.description()))
            .collect(java.util.stream.Collectors.joining("；"));
        return Texts.format("srps.path_skill_tree_u_i.format_2", n, (n%10==0?"srps.path_skill_tree_u_i.text_6":"srps.path_skill_tree_u_i.text_5"), status, allowanceGrowth(path,n), (reward.isEmpty()?"":"\n"+Texts.resolve(reward)), (abilities.isEmpty()?"":"\n"+abilities));
    }
    private static String allowanceGrowth(PathType path,int level) {
        var text=new java.util.ArrayList<String>();int total=0;
        var plan=PathInterfaceGrowthPlan.forPath(path);int limit=PathAbilityConfig.interfaceCapacityLimit();
        var now=PathInterfaceGrowth.project(level,0,0,limit,plan);
        var before=PathInterfaceGrowth.project(level-1,0,0,limit,plan);
        for(int root=0;root<5;root++) {
            int current=now.capacity(root),previous=before.capacity(root);
            total+=current-previous;
            if(root<now.count())text.add(Texts.format("srps.path_skill_tree_u_i.text_4", (root+1), current, (current>previous?" +"+(current-previous):"")));
        }
        String parameters=path.definition().parameters().stream().map(parameter -> {
            String description=parameter.levelDescription().apply(level);if(!description.isBlank())return description;
            if(level<20)return "";
            double points=parameter.sourcePoints(level),increase=points-parameter.sourcePoints(level-1);
            return Texts.format("srps.path_skill_tree_u_i.text_3", parameter.label(), net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Node.number(points), (increase>0?Texts.format("srps.path_skill_tree_u_i.text_2", net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Node.number(increase)):""));
        }).collect(java.util.stream.Collectors.joining("\n"));
        return Texts.format("srps.path_skill_tree_u_i.format_1", (total>0?Texts.format("srps.path_skill_tree_u_i.text_1", total):""), (text.isEmpty()?"srps.path_interface_growth.text_3":String.join(" · ",text)), (parameters.isEmpty()?"":"\n"+parameters));
    }

}

