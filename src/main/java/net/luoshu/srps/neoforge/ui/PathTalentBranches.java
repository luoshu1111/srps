package net.luoshu.srps.neoforge.ui;

import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.client.ui.PathUiMotion;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

// 词条与档位在同一画布展开，拐角节点和旁置标签保持连线清晰。
public final class PathTalentBranches extends UIElement {
    private final Player player;
    private final PathType path;
    private final PathTreeCanvas canvas;
    private final String[] message={"词条档位按住1.5秒解锁；分支按顺序购买。"};
    private final Map<AffixType,Glyph> common=new EnumMap<>(AffixType.class);
    private final Map<AffixType,List<Glyph>> tiers=new EnumMap<>(AffixType.class);
    private final List<Link> links=new ArrayList<>();
    private boolean libraryOpen,exclusiveOpen,specialtyAnchor;
    private AffixType expanded;
    private long openedAt;
    private record Link(float x1,float y1,float x2,float y2,boolean reveal) {}
    private static final class Glyph {
        final UIElement box;
        final Label label;
        float x,y;
        Glyph(UIElement box,Label label) {this.box=box;this.label=label;}
        Glyph captionAbove() {label.layout(l -> l.top(-16));return this;}
        void place(float x,float y,boolean show,boolean animate) {
            this.x=x;this.y=y;box.layout(l -> l.left(x-9).top(y-9));
            boolean was=box.isDisplayed();box.setDisplay(show);
            if(show && !was && animate)PathUiMotion.reveal(box);
        }
    }
    private PathTalentBranches(UIElement root,PathTreeCanvas canvas,Player player,PathType path) {
        this.player=player;this.path=path;this.canvas=canvas;setId("tree-branches");setDisplay(false);
        onMessage("purchase.cancel",tag -> {if(player instanceof net.minecraft.server.level.ServerPlayer server)PathTalentPurchases.cancel(server);});
        var wire=new UIElement();wire.setAllowHitTest(false);
        wire.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(-1000).width(PathTreeCanvas.TREE_WIDTH).height(1240));
        canvas.addContentChild(wire);
        if(player.level().isClientSide())wire.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            float progress=Boolean.getBoolean("srps.ui.reducedMotion")?1:Math.clamp((System.nanoTime()-openedAt)/220000000f,0,1);
            for(var link:links)PathVisuals.branchElbow(g,x+link.x1(),y+1000+link.y1(),x+link.x2(),y+1000+link.y2(),link.reveal()?progress:1,0xFF718D9E);
        });
        for(int level=20;level<=100;level+=10) {
            int required=level;float x=24+24*(level-1);
            var buy=PathMenu.action(player,"时长＋5秒",p -> PathTalentDurationUpgrades.purchase(p,path,required),message);
            buy.setId("tree-buy-duration-"+required);
            var node=glyph(buy,() -> "持续时间 ＋5秒\n"+(PathTalentDurationUpgrades.owned(player,path)>=PathTalentDurationUpgrades.index(required)?"已解锁":PathTalentDurationUpgrades.price(required)+"点 · "+required+"级"),
                () -> PathData.getLevel(player,path)>=required,() -> PathTalentDurationUpgrades.owned(player,path)>=PathTalentDurationUpgrades.index(required),() -> false,108);
            PathMenu.enabled(this,buy,() -> PathData.get(player).selection().unlocked().contains(path) && PathData.getLevel(player,path)>=required
                && PathTalentDurationUpgrades.owned(player,path)+1==PathTalentDurationUpgrades.index(required));
            node.place(x+54,88,true,false);

        }
        for(var branch:PathInterfaceGrowthPlan.forPath(path).branches()) {
            var grow=PathMenu.action(player,"解锁费用成长",p -> PathInterfaceGrowth.purchase(p,path,branch.id()),message);
            grow.setId("tree-buy-interface-"+branch.id());
            var growth=glyph(grow,() -> {
                int limit=PathAbilityConfig.interfaceCapacityLimit();
                int amount=PathInterfaceGrowthPlan.forPath(path).amount(branch.id(),limit),grant=PathInterfaceGrowth.branchGrant(player,path,branch.id());
                return "接口费用 ＋"+(grant>0?grant:amount)+"\n"+(amount==0?"本档无需购买":PathInterfaceGrowth.owned(player,path,branch.id())?"已解锁":
                    (grant==0?amount:grant)*PathInterfaceGrowth.PRICE+"点 · "+branch.level()+"级");
            },() -> PathData.getLevel(player,path)>=branch.level(),() -> PathInterfaceGrowth.owned(player,path,branch.id()),() -> false,108);
            PathMenu.enabled(this,grow,() -> PathData.get(player).selection().unlocked().contains(path) && PathData.getLevel(player,path)>=branch.level()
                && PathInterfaceGrowth.branchGrant(player,path,branch.id())>0
                && PathData.getPathExp(player,path)>=PathInterfaceGrowth.branchGrant(player,path,branch.id())*PathInterfaceGrowth.PRICE);
            growth.place(branch.x(),branch.y(),true,false);
        }
        var specialties=PathTalentRules.specialtyAffixes(path);
        for(int i=0;i<specialties.size();i++) {
            var affix=specialties.get(i);
            var specialty=new Button().setText("");specialty.setId(i==0?"tree-specialty-affix":"tree-specialty-affix-"+affix.getSerializedName());
            specialty.setOnClick(e -> {if(e.button==0) {expanded=expanded==affix && specialtyAnchor?null:affix;specialtyAnchor=true;relayout(true);}});
            glyph(specialty,() -> affix.displayName()+" · 专长\n"+(expanded==affix && specialtyAnchor?"点击收起":"点击展开档位"),
                () -> PathData.getLevel(player,path)>=20,() -> PathData.getLevel(player,path)>=20,() -> expanded==affix && specialtyAnchor,86).captionAbove().place(426-i*124,88,true,false);
        }
        var library=new Button().setText("");library.setId("tree-common-library");
        library.addClass("branch-library-node");
        library.setOnClick(e -> {if(e.button==0) {libraryOpen=!libraryOpen;if(!libraryOpen && !specialtyAnchor)expanded=null;relayout(true);}});
        glyph(library,() -> "通用词条库\n"+(libraryOpen?"点击收起":"展开全部词条"),() -> PathData.getLevel(player,path)>=30,() -> false,() -> libraryOpen,86).captionAbove().place(666,88,true,false);
        var exclusiveLibrary=new Button().setText("");exclusiveLibrary.setId("tree-exclusive-library");
        exclusiveLibrary.addClass("branch-library-node");
        exclusiveLibrary.setOnClick(e -> {if(e.button==0) {exclusiveOpen=!exclusiveOpen;if(!exclusiveOpen && expanded!=null && expanded.exclusive())expanded=null;relayout(true);}});
        glyph(exclusiveLibrary,() -> "专有词条库\n"+(exclusiveOpen?"点击收起":"40级 · 展开专有词条"),() -> PathData.getLevel(player,path)>=40,() -> false,() -> exclusiveOpen,104).captionAbove().place(906,88,true,false);
        for(var affix:PathTalentRules.configurableAffixes(path)) {
            var node=new Button().setText("");node.setId("tree-affix-"+affix.getSerializedName());
            node.addClass("branch-affix-node");
            if(affix.exclusive())node.style(style -> style.tooltips(Component.literal(ExclusiveTalents.description(affix,1))));
            node.setOnClick(e -> {if(e.button==0) {expanded=expanded==affix && !specialtyAnchor?null:affix;specialtyAnchor=false;relayout(true);}});
            common.put(affix,glyph(node,() -> affix.displayName()+(PathTalentRules.isSpecialty(path,affix)?" · 专长":"")+"\n"+(PathDetectorTalents.unlockedTier(player,path,affix)<0?"未解锁":"已解锁至 "+affix.tierLabel(PathDetectorTalents.unlockedTier(player,path,affix))),
                () -> PathData.getLevel(player,path)>=PathTalentRules.requiredLevel(path,affix),() -> PathDetectorTalents.unlockedTier(player,path,affix)>=0,
                () -> expanded==affix && !specialtyAnchor,104));
            if(player.level().isClientSide())PathVisuals.exclusiveState(node,affix.owner(),() -> PathDetectorTalents.unlockedTier(player,path,affix)>=0,() -> expanded==affix && !specialtyAnchor);
            var ranks=new ArrayList<Glyph>();tiers.put(affix,ranks);
            for(int tier=0;tier<=PathTalentRules.maxTier(path,affix);tier++) {
                int rank=tier;var buy=PathMenu.purchaseAction(player,path,affix,rank,message);
                buy.setId("tree-buy-"+affix.getSerializedName()+"-"+rank);
                buy.addClass("branch-rank-node");
                if(affix.exclusive())buy.style(style -> style.tooltips(Component.literal(ExclusiveTalents.description(affix,rank+1))));
                ranks.add(glyph(buy,() -> affix.tierLabel(rank)+" · "+(PathDetectorTalents.unlockedTier(player,path,affix)>=rank?"已解锁":PathDetectorTalents.bulkPrice(player,path,affix,rank)+"点累计"),
                    () -> PathData.getLevel(player,path)>=PathTalentRules.requiredLevel(path,affix),
                    () -> PathDetectorTalents.unlockedTier(player,path,affix)>=rank,() -> false,104));
                if(player.level().isClientSide())PathVisuals.exclusiveState(buy,affix.owner(),() -> PathDetectorTalents.unlockedTier(player,path,affix)>=rank,() -> false);
                PathMenu.enabled(this,buy,() -> PathData.get(player).selection().unlocked().contains(path) && PathData.getLevel(player,path)>=PathTalentRules.requiredLevel(path,affix)
                    && PathDetectorTalents.unlockedTier(player,path,affix)<rank);
            }
        }
        var feedback=new Label();feedback.setId("tree-branch-status");feedback.addClass("branch-feedback");
        feedback.bind(DataBindingBuilder.componentS2C(() -> Component.literal(message[0])).build());root.addChild(feedback);
        relayout(false);
    }
    public static PathTalentBranches attach(UIElement root,PathTreeCanvas canvas,Player player,PathType path) {return new PathTalentBranches(root,canvas,player,path);}
    private Glyph glyph(Button button,Supplier<String> text,BooleanSupplier available,BooleanSupplier owned,BooleanSupplier selected,int width) {
        var box=new UIElement();box.setAllowHitTest(false);box.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).width(width+24).height(26));box.setDisplay(false);
        button.removeChild(button.text);button.addClass("branch-node");button.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0).width(18).height(18));
        var label=new Label();label.setText(text.get());label.addClass("inline-branch-label");label.setAllowHitTest(false);
        label.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(22).top(14).width(width).height(22));
        if(player.level().isClientSide())label.addEventListener(com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents.TICK,e -> label.setText(text.get()));
        box.addChildren(button,label);canvas.addContentChild(box);
        if(player.level().isClientSide())PathVisuals.branch(button,available,owned,selected);
        return new Glyph(box,label);
    }
    private void relayout(boolean animate) {
        if(animate && player.level().isClientSide())sendMessage("purchase.cancel",new net.minecraft.nbt.CompoundTag());
        openedAt=System.nanoTime();links.clear();
        for(int level=20;level<=100;level+=10) {
            float x=24+24*(level-1);links.add(new Link(x,113,x+54,88,false));

            if(level==20 || level==30 || level==40)links.add(new Link(x,113,x-54,88,false));
        }
        for(var branch:PathInterfaceGrowthPlan.forPath(path).branches()) {
            float x=24+24*(branch.level()-1);links.add(new Link(x,135,branch.x(),branch.y(),false));
        }
        tiers.values().forEach(list -> list.forEach(node -> node.place(node.x,node.y,false,false)));
        for(int i=1;i<PathTalentRules.specialtyAffixes(path).size();i++)links.add(new Link(426,88,426-i*124,88,false));
        float rowY=16;var values=PathTalentRules.availableAffixes(path);
        for(int row=0;row<4;row++) {
            float extra=0;
            for(int col=0;col<2;col++) {
                var affix=values.get(row*2+col);var node=common.get(affix);float x=632+col*124;
                node.place(x,rowY,libraryOpen,animate && player.level().isClientSide());
                if(libraryOpen) {
                    links.add(new Link(666,56,x-18,56,true));
                    links.add(new Link(x-18,56,x,rowY,true));
                }
                if(libraryOpen && expanded==affix && !specialtyAnchor) {
                    showRanks(affix,x,rowY,animate);extra=(tiers.get(affix).size()+2)*28;
                }
            }
            rowY-=48+extra;
        }
        if(libraryOpen)links.add(new Link(666,88,666,56,true));
        var exclusives=PathTalentRules.exclusiveAffixes(path);
        for(int i=0;i<exclusives.size();i++) {
            var affix=exclusives.get(i);var node=common.get(affix);float x=906+i*150;
            node.place(x,16,exclusiveOpen,animate && player.level().isClientSide());
            if(exclusiveOpen) {
                links.add(new Link(906,88,x-18,56,true));links.add(new Link(x-18,56,x,16,true));
                if(expanded==affix && !specialtyAnchor)showRanks(affix,x,16,animate);
            }
        }
        if(expanded!=null && specialtyAnchor)showRanks(expanded,426-PathTalentRules.specialtyAffixes(path).indexOf(expanded)*124,88,animate);
    }
    private void showRanks(AffixType affix,float x,float y,boolean animate) {
        var list=tiers.get(affix);links.add(new Link(x,y,x-16,y,true));
        for(int i=0;i<list.size();i++) {
            float tierY=y-60-i*28;list.get(i).place(x,tierY,true,animate && player.level().isClientSide());
            links.add(new Link(x-16,y,x,tierY,true));
        }
    }
    public boolean collapse() {
        if(player.level().isClientSide())sendMessage("purchase.cancel",new net.minecraft.nbt.CompoundTag());
        if(expanded!=null) {expanded=null;relayout(false);return true;}
        if(exclusiveOpen) {exclusiveOpen=false;relayout(false);return true;}
        if(libraryOpen) {libraryOpen=false;relayout(false);return true;}
        return false;
    }
}
