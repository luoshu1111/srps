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
    public enum BranchType { NODE,TIER }
    public record Branch(BranchType type,String id,int level,int price,String prerequisite,Component label,
                         PathAbilityDesign.Node preview,Predicate<PathAbilityDesign.Node> required) {
        public boolean ownedBy(Set<String> owned) {
            return owned.contains(id);
        }
        public Component label() {return label!=null?label:Texts.component("srps.node_unlock.setting",preview.kind().definition().parameterText(preview));}
    }
    public record Plan(PathAbilityDesign.Kind kind,int level,List<Branch> branches,PathAbilityDesign.Node initial) {
        public Plan {branches=List.copyOf(branches);}
        public PathType owner() {return kind.definition().type().exclusivePath();}
        public String id() {return kind.getSerializedName();}
        public Component tierLabel(Branch branch) {
            if(branch.type()==BranchType.TIER)return branch.label();
            var tier=kind.definition().tier(initial);
            return tier==null?Texts.component("srps.node_unlock.setting",kind.definition().parameterText(initial)):
                Texts.component("srps.node_unlock.tier",tier.current());
        }
    }
    private static final Map<PathAbilityDesign.Kind,Plan> PLANS=new LinkedHashMap<>();
    private PathNodeUnlocks() {}
    public record Upgrade(int level, int price, float upperBound, String idSuffix) {
        public Upgrade(int level, int price, float upperBound) {
            this(level, price, upperBound, PathAbilityDesign.Node.number(upperBound));
        }
    }

    public static void registerCommon(PathAbilityDesign.Kind kind, int level, int price, Upgrade... upgrades) {
        if (kind.definition().type().exclusivePath() != null) throw Texts.error("srps.node_unlock.invalid_plan");
        register(kind, level, price, List.of(upgrades), new int[0]);
    }

    public static void registerExclusive(PathAbilityDesign.Kind kind, int level, int... tierPrices) {
        if (kind.definition().type().exclusivePath() == null) throw Texts.error("srps.node_unlock.invalid_plan");
        register(kind, level, level, List.of(), tierPrices);
    }

    private static void register(PathAbilityDesign.Kind kind, int level, int price, List<Upgrade> upgrades, int[] tierPrices) {
        if (level < 20 || level > 100 || price <= 0 || PLANS.containsKey(kind)) throw Texts.error("srps.node_unlock.invalid_plan");
        var definition = kind.definition();
        var original = new PathAbilityDesign.Node("unlock", kind, 0, 0);
        var tier = definition.tier(original);
        var initial = tier == null ? original : original.withActionTier(tier.minimum());
        String base = kind.getSerializedName() + "/node";
        var branches = new ArrayList<Branch>();
        branches.add(new Branch(BranchType.NODE, base, level, price, null, Texts.component(kind.label()), initial, n -> true));
        var numbers = definition.controls(initial).stream().filter(PathGraphNode.NumberControl.class::isInstance)
            .map(PathGraphNode.NumberControl.class::cast).toList();
        if (!upgrades.isEmpty() && numbers.size() != 1) throw Texts.error("srps.node_unlock.invalid_plan");
        for (var number : numbers) {
            boolean rank = tier != null && definition.tier(number.update().apply(initial, number.max())).current() != tier.minimum();
            double start = number.value().applyAsDouble(initial);
            List<Upgrade> steps = upgrades;
            if (definition.type().exclusivePath() != null) {
                if (!rank) throw Texts.error("srps.node_unlock.invalid_plan");
                var ranks = new ArrayList<Upgrade>();
                for (float value = (float) start + number.step(); value <= number.max(); value += number.step()) {
                    if (ranks.size() >= tierPrices.length) throw Texts.error("srps.node_unlock.invalid_plan");
                    ranks.add(new Upgrade(0, tierPrices[ranks.size()], value));
                }
                if (ranks.size() != tierPrices.length) throw Texts.error("srps.node_unlock.invalid_plan");
                steps = ranks;
            }
            if (steps.isEmpty() || steps.getLast().upperBound() != number.max()) throw Texts.error("srps.node_unlock.invalid_plan");
            String prefix = base + "/number/" + number.id() + "/";
            String previous = base;
            double lower = start;
            int lastLevel = definition.type().exclusivePath() == null ? level : 0;
            for (var step : steps) {
                double threshold = lower;
                float upper = step.upperBound();
                if (!(upper > lower && upper <= number.max()) || step.price() <= 0 || step.level() < lastLevel || step.level() > 100)
                    throw Texts.error("srps.node_unlock.invalid_plan");
                String id = prefix + step.idSuffix();
                var variant = number.update().apply(initial, upper);
                branches.add(new Branch(BranchType.TIER, id, step.level(), step.price(), previous,
                    rank ? Texts.component("srps.node_unlock.tier", definition.tier(variant).current()) : null, variant,
                    n -> number.value().applyAsDouble(n) > threshold + 1.0E-6));
                previous = id;
                lower = upper;
                lastLevel = step.level();
            }
        }
        PLANS.put(kind, new Plan(kind, level, branches, initial));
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
        var base=plan.branches().getFirst();
        if(target==base)return List.of(base);
        var chain=new ArrayList<Branch>();
        String next=target.id();
        for(var branch:plan.branches().reversed()) {
            if(branch.type()==BranchType.TIER && branch.id().equals(next)) {
                chain.add(branch);
                next=branch.prerequisite();
            }
        }
        if(!plan.branches().getFirst().id().equals(next))throw Texts.error("srps.node_unlock.invalid_plan");
        chain.add(base);
        return List.copyOf(chain.reversed());
    }
    public record Selection(PathType owner,List<Branch> branches,Component label) implements PathTierPurchases.Target {
        public Selection {branches=List.copyOf(branches);}
        public static Selection subtree(List<Plan> plans,Component label) {
            var owner=plans.getFirst().owner();
            var entries=new ArrayList<Branch>();
            for(var plan:plans) {
                if(plan.owner()!=owner)throw Texts.error("srps.node_unlock.invalid_plan");
                entries.addAll(plan.branches());
            }
            return new Selection(owner,entries,label);
        }
        public static Selection tier(Plan plan,Branch target) {
            return new Selection(plan.owner(),tierChain(plan,target),
                Texts.component("srps.node_unlock.tier_complete",plan.kind().label(),plan.tierLabel(target)));
        }
        public Selection forLevel(long level) {
            if (owner != null) return this;
            return new Selection(owner, branches.stream().filter(branch -> branch.level() <= level).toList(), label);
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
            if(owner!=null && owner!=path)return false;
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
        public void purchase(ServerPlayer player,PathType path) {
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
        if(branch.type()==BranchType.TIER)return Selection.tier(plan,branch).available(owned,path,level,points);
        return level>=branch.level() && points>=branch.price();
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
