package net.luoshu.srps.neoforge.ui.tree;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.common.PathUiSupport;

import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth;
import net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowthPlan;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.client.ui.PathUiSkin;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

public final class PathInterfaceBranches extends UIElement {
    private final Player player;
    private final PathTreeCanvas canvas;
    private final CompoundTag snapshot;
    private final net.minecraft.network.chat.Component[] message={Texts.component("srps.path_interface_branches.text_6")};
    private final List<Link> links=new ArrayList<>();
    private record Link(float x1,float y1,float x2,float y2) {}
    private PathInterfaceBranches(UIElement root,PathTreeCanvas canvas,Player player,PathType path,CompoundTag snapshot) {
        this.player=player;this.canvas=canvas;this.snapshot=snapshot;setId("tree-branches");setDisplay(false);
        var wire=new UIElement();wire.setAllowHitTest(false);
        wire.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(-1000).width(PathTreeCanvas.TREE_WIDTH).height(1240));
        canvas.addContentChild(wire);
        if(player.level().isClientSide())wire.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            for(var link:links)PathVisuals.branchElbow(g,x+link.x1(),y+1000+link.y1(),x+link.x2(),y+1000+link.y2(),1,PathUiSkin.color("wire_normal",0xFF718D9E));
        });
        int index=0;
        for(var branch:PathInterfaceGrowthPlan.forPath(path).branches()) {
            var saved=snapshot==null?null:snapshot.getList("branches",Tag.TAG_COMPOUND).getCompound(index++);
            var grow=snapshot==null?PathUiSupport.action(player,"srps.path_interface_branches.text_5",p -> PathInterfaceGrowth.purchase(p,path,branch.id()),message):new Button();
            grow.setId("tree-buy-interface-"+branch.id());
            var growth=glyph(grow,() -> {
                int limit=PathAbilityConfig.interfaceCapacityLimit();
                int amount=saved==null?PathInterfaceGrowthPlan.forPath(path).amount(branch.id(),limit):saved.getInt("amount");
                int grant=saved==null?PathInterfaceGrowth.branchGrant(player,path,branch.id()):saved.getInt("grant");
                return Texts.format("srps.path_interface_branches.text_4", (grant>0?grant:amount), (amount==0?"srps.path_interface_branches.text_3":(saved==null?PathInterfaceGrowth.owned(player,path,branch.id()):saved.getBoolean("owned"))?"srps.path_interface_branches.text_2":
                    Texts.format("srps.path_interface_branches.text_1", (grant==0?amount:grant)*PathInterfaceGrowth.PRICE, branch.level())));
            },() -> (snapshot==null?PathData.getLevel(player,path):snapshot.getInt("level"))>=branch.level(),
                () -> saved==null?PathInterfaceGrowth.owned(player,path,branch.id()):saved.getBoolean("owned"),() -> false,108);
            if(snapshot==null)PathUiSupport.enabled(this,grow,() -> PathData.get(player).selection().unlocked().contains(path) && PathData.getLevel(player,path)>=branch.level()
                && PathInterfaceGrowth.branchGrant(player,path,branch.id())>0
                && PathData.getPathExp(player,path)>=PathInterfaceGrowth.branchGrant(player,path,branch.id())*PathInterfaceGrowth.PRICE);
            growth.layout(l -> l.left(branch.x()-9).top(branch.y()-9));growth.setDisplay(true);
        }
        if(snapshot==null) {
            var feedback=new Label();feedback.setId("tree-branch-status");feedback.addClass("branch-feedback");
            feedback.bind(DataBindingBuilder.componentS2C(() -> Texts.component(message[0])).build());root.addChild(feedback);
        }
        for(var branch:PathInterfaceGrowthPlan.forPath(path).branches()) {
            float x=24+24*(branch.level()-1);links.add(new Link(x,135,branch.x(),branch.y()));
        }
    }
    public static PathInterfaceBranches attach(UIElement root,PathTreeCanvas canvas,Player player,PathType path) {return attach(root,canvas,player,path,null);}
    public static PathInterfaceBranches attach(UIElement root,PathTreeCanvas canvas,Player player,PathType path,CompoundTag snapshot) {return new PathInterfaceBranches(root,canvas,player,path,snapshot);}
    private UIElement glyph(Button button,Supplier<String> text,BooleanSupplier available,BooleanSupplier owned,BooleanSupplier selected,int width) {
        var box=new UIElement();box.setAllowHitTest(false);box.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).width(width+24).height(26));box.setDisplay(false);
        button.removeChild(button.text);button.addClass("branch-node");button.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(18).height(18));
        var label=new Label();label.setText(text.get());label.addClass("inline-branch-label");label.setAllowHitTest(false);
        label.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(22).top(14).width(width).height(22));
        if(snapshot==null && player.level().isClientSide())label.addEventListener(com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents.TICK,e -> label.setText(text.get()));
        box.addChildren(button,label);canvas.addContentChild(box);
        if(player.level().isClientSide())PathVisuals.branch(button,available,owned,selected);
        return box;
    }
}
