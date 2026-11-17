package net.luoshu.srps.neoforge.system.path.general.ability;

import java.util.*;
import java.util.function.Predicate;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class PathNodeUnlocks {
    public enum BranchType { NODE,TIER,OPTION }
    public record Branch(BranchType type,String id,int level,int price,String prerequisite,Component label,
                         PathAbilityDesign.Node preview,Predicate<PathAbilityDesign.Node> required) {
        public boolean ownedBy(Set<String> owned) {
            String alias=legacyOptions.get(id);
            return owned.contains(id) || alias!=null && owned.contains(alias);
        }
        public Component label() {return label!=null?label:Texts.component("srps.node_unlock.setting",preview.kind().definition().parameterText(preview));}
    }
    public record Plan(PathAbilityDesign.Kind kind,int level,List<Branch> branches,PathAbilityDesign.Node initial) {
        public Plan {branches=List.copyOf(branches);}
        public PathType owner() {return kind.definition().type().exclusivePath();}
        public String id() {return kind.getSerializedName();}
    }
    private static final Map<String,String> legacyOptions=new HashMap<>();
    private static final Map<PathAbilityDesign.Kind,Plan> PLANS=new LinkedHashMap<>();
    private PathNodeUnlocks() {}
    public static void register(PathAbilityDesign.Kind kind,int level,int[] tierPrices,int... optionLevels) {
        if(level<20 || level>100 || PLANS.containsKey(kind))throw Texts.error("srps.node_unlock.invalid_plan");
        var definition=kind.definition();var original=new PathAbilityDesign.Node("unlock",kind,0,0);
        var tier=definition.tier(original);
        var initial=tier==null?original:original.withActionTier(tier.minimum());
        String base=kind.getSerializedName()+"/node";
        var branches=new ArrayList<Branch>();
        branches.add(new Branch(BranchType.NODE,base,level,definition.type().exclusivePath()==null?5:level,null,Texts.component(kind.label()),initial,n -> true));
        int optionIndex=0;
        for(var control:definition.controls(initial)) {
            if(control instanceof PathGraphNode.Choice choice) {
                for(var option:choice.options()) {
                    var variant=option.update().apply(initial);
                    if(variant.configuration().equals(initial.configuration()))continue;
                    int required=optionIndex<optionLevels.length?optionLevels[optionIndex]:level;
                    optionIndex++;
                    if(required==0)continue;
                    boolean selected=option.selected().test(variant);
                    branches.add(new Branch(BranchType.OPTION,base+"/option/"+option.id(),Math.max(level,required),Math.max(10,required/2),base,
                        option.label(),variant,n -> option.selected().test(n)==selected));
                }
            } else if(control instanceof PathGraphNode.NumberControl number) {
                double start=number.value().applyAsDouble(initial);
                boolean rank=tier!=null && definition.tier(number.update().apply(initial,number.max())).current()!=tier.minimum();
                var values=new TreeSet<Float>();
                if(rank)for(float value=number.min();value<=number.max();value+=number.step())values.add(value);
                else {for(float value:number.marks())values.add(value);values.add(number.max());}
                String previous=base;int index=0;
                for(float value:values) {
                    if(value<=start)continue;
                    int price=rank && index<tierPrices.length?tierPrices[index]:Math.min(50,level/2+10*(index+1));
                    double threshold=index==0?start:values.lower(value);
                    String id=base+"/number/"+number.id()+"/"+PathAbilityDesign.Node.number(value);
                    var variant=number.update().apply(initial,value);
                    branches.add(new Branch(BranchType.TIER,id,0,price,previous,
                        rank?Texts.component("srps.node_unlock.tier",PathAbilityDesign.Node.number(value)):null,variant,n -> number.value().applyAsDouble(n)>threshold+1.0E-6));
                    previous=id;index++;
                }
            }
        }
        PLANS.put(kind,new Plan(kind,level,branches,initial));
    }
    public static void option(PathAbilityDesign.Kind kind,String id,int level,Component label,PathAbilityDesign.Node preview,Predicate<PathAbilityDesign.Node> required) {
        var plan=Objects.requireNonNull(plan(kind));var branches=new ArrayList<>(plan.branches());
        branches.add(new Branch(BranchType.OPTION,kind.getSerializedName()+"/option/"+id,level,level/2,branches.getFirst().id(),label,preview,required));
        PLANS.put(kind,new Plan(kind,plan.level(),branches,plan.initial()));
    }
    public static void shareOptions(PathAbilityDesign.Kind kind,String first,String second,Component label) {
        var plan=Objects.requireNonNull(plan(kind));
        String prefix=plan.branches().getFirst().id()+"/option/";
        var branches=new ArrayList<>(plan.branches());
        var common=branches.stream().filter(b -> b.id().equals(prefix+first)).findFirst().orElseThrow();
        var alternative=branches.stream().filter(b -> b.id().equals(prefix+second)).findFirst().orElseThrow();
        branches.set(branches.indexOf(common),new Branch(common.type(),common.id(),common.level(),common.price(),
            common.prerequisite(),label,common.preview(),common.required().or(alternative.required())));
        branches.remove(alternative);
        legacyOptions.put(common.id(),alternative.id());
        PLANS.put(kind,new Plan(kind,plan.level(),branches,plan.initial()));
    }
    public static List<Plan> plans() {return List.copyOf(PLANS.values());}
    public static Plan plan(PathAbilityDesign.Kind kind) {return PLANS.get(kind);}
    public static Set<String> owned(Player player) {return player.getData(SrpsPathData.NODE_UNLOCKS);}
    public static boolean available(Set<String> owned,PathAbilityDesign.Node node) {
        var plan=plan(node.kind());
        return plan!=null && plan.branches().stream().filter(branch -> branch.required().test(node)).allMatch(branch -> branch.ownedBy(owned));
    }
    public static boolean available(Player player,PathAbilityDesign.Node node) {return available(owned(player),node);}
    public static void validate(Player player,PathAbilityDesign.Node node) {
        if(!available(player,node))throw Texts.error("srps.node_unlock.locked",node.kind().label());
    }
    public static List<Branch> tierChain(Plan plan,Branch target) {
        if(target.type()!=BranchType.TIER)throw Texts.error("srps.node_unlock.invalid_plan");
        var chain=new ArrayList<Branch>();
        String next=target.id();
        for(var branch:plan.branches().reversed()) {
            if(branch.type()==BranchType.TIER && branch.id().equals(next)) {
                chain.add(branch);
                next=branch.prerequisite();
            }
        }
        if(!plan.branches().getFirst().id().equals(next))throw Texts.error("srps.node_unlock.invalid_plan");
        return List.copyOf(chain.reversed());
    }
    public static int tierPrice(Set<String> owned,List<Branch> chain) {
        int price=0;
        for(var part:chain)if(!owned.contains(part.id()))price=Math.addExact(price,part.price());
        return price;
    }
    public record Selection(PathType owner,List<Branch> branches,String prerequisite,Component label) {
        public Selection {branches=List.copyOf(branches);}
        public static Selection subtree(List<Plan> plans,Component label) {
            var owner=plans.getFirst().owner();
            var entries=new ArrayList<Branch>();
            for(var plan:plans) {
                if(plan.owner()!=owner)throw Texts.error("srps.node_unlock.invalid_plan");
                entries.addAll(plan.branches());
            }
            return new Selection(owner,entries,null,label);
        }
        public static Selection tier(Plan plan,Branch target) {
            return new Selection(plan.owner(),tierChain(plan,target),plan.branches().getFirst().id(),
                Texts.component("srps.node_unlock.tier_complete",plan.kind().label(),target.label()));
        }
        public int requiredLevel(Set<String> owned) {
            int level=0;
            for(var branch:branches)if(!branch.ownedBy(owned))level=Math.max(level,branch.level());
            return level;
        }
        public int price(Set<String> owned) {
            int total=0;
            for(var branch:branches)if(!branch.ownedBy(owned))total=Math.addExact(total,branch.price());
            return total;
        }
        public boolean available(Set<String> owned,PathType path,long level,double points) {
            if((owner!=null && owner!=path) || (prerequisite!=null && !owned.contains(prerequisite)))return false;
            int cost=0;
            for(var branch:branches)if(!branch.ownedBy(owned)) {
                if(level<branch.level())return false;
                cost=Math.addExact(cost,branch.price());
            }
            return cost>0 && points>=cost;
        }
        public boolean available(Player player,PathType path) {
            return PathAbilitySources.supported(path) && PathData.get(player).selection().unlocked().contains(path)
                && available(owned(player),path,PathData.getLevel(player,path),PathData.getPathExp(player,path));
        }
        void purchase(ServerPlayer player,PathType path) {
            if(!available(player,path))throw Texts.error("srps.node_unlock.purchase_unavailable");
            var previous=owned(player);
            var next=new HashSet<>(previous);
            for(var branch:branches)if(!branch.ownedBy(previous))next.add(branch.id());
            PathData.setPathExp(player,path,PathData.getPathExp(player,path)-price(previous));
            player.setData(SrpsPathData.NODE_UNLOCKS,Set.copyOf(next));
        }
    }
    public static boolean canPurchase(Set<String> owned,Plan plan,Branch branch,PathType path,long level,double points) {
        if((plan.owner()!=null && plan.owner()!=path) || branch.ownedBy(owned))return false;
        if(branch.type()==BranchType.TIER)return owned.contains(plan.branches().getFirst().id())
            && points>=tierPrice(owned,tierChain(plan,branch));
        return level>=branch.level() && points>=branch.price() && (branch.prerequisite()==null || owned.contains(branch.prerequisite()));
    }
    public static boolean canPurchase(Player player,PathType path,Plan plan,Branch branch) {
        return PathAbilitySources.supported(path) && PathData.get(player).selection().unlocked().contains(path)
            && canPurchase(owned(player),plan,branch,path,PathData.getLevel(player,path),PathData.getPathExp(player,path));
    }
    public static void purchase(ServerPlayer player,PathType path,PathAbilityDesign.Kind kind,String id) {
        if(player.getServer()==null || !player.getServer().isSameThread() || !player.isAlive() || player.isSpectator())
            throw Texts.error("srps.node_unlock.purchase_unavailable");
        var plan=Objects.requireNonNull(plan(kind));
        var branch=plan.branches().stream().filter(entry -> entry.id().equals(id)).findFirst().orElseThrow(() -> Texts.error("srps.node_unlock.invalid_plan"));
        if(branch.type()==BranchType.TIER)throw Texts.error("srps.node_unlock.purchase_unavailable");
        if(!canPurchase(player,path,plan,branch))throw Texts.error("srps.node_unlock.purchase_unavailable");
        var next=new HashSet<>(owned(player));
        next.add(branch.id());
        PathData.setPathExp(player,path,PathData.getPathExp(player,path)-branch.price());
        player.setData(SrpsPathData.NODE_UNLOCKS,Set.copyOf(next));
    }
}
