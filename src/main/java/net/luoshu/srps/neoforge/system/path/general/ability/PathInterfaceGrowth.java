package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import java.util.*;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.network.chat.Component;

public final class PathInterfaceGrowth {
    public static final int PRICE=10;
    public record View(List<Integer> capacities,int count) {
        public int totalCapacity() {return capacities.stream().mapToInt(Integer::intValue).sum();}
        public int capacity(int root) {return root<0 || root>=count?0:capacities.get(root);}
    }
    private PathInterfaceGrowth() {}
    public static View project(long level,int purchased,int retained,int limit) {
        return project(level,purchased,retained,limit,PathInterfaceGrowthPlan.DEFAULT);
    }
    public static View project(long level,int purchased,int retained,int limit,PathInterfaceGrowthPlan plan) {
        if(limit<1 || limit>1000 || purchased<0 || purchased>5000 || retained<0 || retained>5)
            throw Texts.error("srps.path_interface_growth.text_8");
        if(level<20)return new View(List.of(0,0,0,0,0),0);
        long growth=plan.levelCapacity(level,limit)+Math.min(purchased,branchBudget(limit));
        var capacities=new ArrayList<Integer>();int count=1;
        for(int root=0;root<5;root++) {
            if(root>=count && root>=retained) {capacities.add(0);continue;}
            int capacity=(int)Math.min(growth,limit);growth-=capacity;
            capacities.add(capacity);count=Math.max(count,root+1);
            if(capacity>=limit && root<4)count=root+2;
        }
        return new View(List.copyOf(capacities),count);
    }
    public static int upgradeGrowth(long level,int limit) {return PathInterfaceGrowthPlan.DEFAULT.upgradeGrowth(level,limit);}
    public static int branchBudget(int limit) {return limit-Math.min(12,limit);}
    public static int purchased(Player player,PathType path) {return player.getData(SrpsPathData.INTERFACE_PROGRESS).entry(path).purchased();}
    public static boolean owned(Player player,PathType path,String id) {
        return purchased(player,path)>=PathInterfaceGrowthPlan.forPath(path).cumulative(id,PathAbilityConfig.interfaceCapacityLimit(),true);
    }
    public static int branchGrant(Player player,PathType path,String id) {
        var plan=PathInterfaceGrowthPlan.forPath(path);int limit=PathAbilityConfig.interfaceCapacityLimit(),purchased=purchased(player,path);
        return purchased<plan.cumulative(id,limit,false)?0:Math.max(0,plan.cumulative(id,limit,true)-purchased);
    }
    public static PathInterfaceGrowthPlan.Branch nextBranch(Player player,PathType path) {
        return PathInterfaceGrowthPlan.forPath(path).next(purchased(player,path),PathAbilityConfig.interfaceCapacityLimit());
    }
    public static View view(Player player,PathType path) {return view(player,path,PathData.getLevel(player,path));}
    public static View view(Player player,PathType path,long level) {
        var progress=player.getData(SrpsPathData.INTERFACE_PROGRESS);
        var entry=progress.entry(path);
        int retained=entry.unlocked();
        return project(level,entry.purchased(),retained,PathAbilityConfig.interfaceCapacityLimit(),PathInterfaceGrowthPlan.forPath(path));
    }
    public static int slotCount(Player player,PathType path) {return view(player,path).count();}
    public static int capacity(Player player,PathType path,int root) {return view(player,path).capacity(root);}
    public static void reconcile(ServerPlayer player) {
        var progress=player.getData(SrpsPathData.INTERFACE_PROGRESS);var updated=progress;
        var refunds=new LinkedHashMap<PathType,Integer>();
        for(var path:PathType.values()) {
            long level=PathData.getLevel(player,path);
            if(level<20 && !progress.paths().containsKey(path))continue;
            var entry=progress.entry(path);int count=Math.max(entry.unlocked(),view(player,path).count());
            int purchased=path.enabled()?Math.min(entry.purchased(),branchBudget(PathAbilityConfig.interfaceCapacityLimit())):entry.purchased();
            if(purchased<entry.purchased())refunds.put(path,(entry.purchased()-purchased)*PRICE);
            if(!progress.paths().containsKey(path) || entry.unlocked()!=count || purchased!=entry.purchased())
                updated=updated.with(path,new PathInterfaceProgress.Entry(purchased,count));
        }
        if(!updated.equals(progress))player.setData(SrpsPathData.INTERFACE_PROGRESS,updated);
        refunds.forEach((path,points) -> {
            if(path.enabled())PathData.addPathExp(player,path,points);
        });
    }
    public static void purchase(ServerPlayer player,PathType path,String id) {
        if(player.getServer()==null || !player.getServer().isSameThread())throw Texts.error("srps.path_ability_sources.text_4");
        if(!player.isAlive() || player.isSpectator() || !PathAbilitySources.supported(path)
            || !PathData.get(player).selection().unlocked().contains(path) || PathData.getLevel(player,path)<20)
            throw Texts.error("srps.path_interface_growth.text_7");
        int level=PathInterfaceGrowthPlan.forPath(path).branch(id).level();
        int amount=branchGrant(player,path,id);
        if(PathData.getLevel(player,path)<level)throw Texts.error("srps.path_interface_growth.text_6", level);
        if(amount<=0)throw Texts.error("srps.path_interface_growth.text_5");
        int cost=amount*PRICE;
        double points=PathData.getPathExp(player,path);
        if(!Double.isFinite(points) || points<cost)throw Texts.error("srps.path_interface_growth.text_4", cost);
        reconcile(player);
        var progress=player.getData(SrpsPathData.INTERFACE_PROGRESS);var entry=progress.entry(path);
        var next=new PathInterfaceProgress.Entry(entry.purchased()+amount,entry.unlocked());
        PathData.setPathExp(player,path,points-cost);
        player.setData(SrpsPathData.INTERFACE_PROGRESS,progress.with(path,next));reconcile(player);
        PathAbilitySources.clearRuntime(player,path);PathAbilitySources.refresh(player);
    }
    public static Component nextDescription(Player player,PathType path) {
        var view=view(player,path);
        if(view.count()==0)return Texts.component("srps.path_interface_growth.text_3");
        if(view.count()>=5)return Texts.component("srps.path_interface_growth.text_2", PathAbilityConfig.interfaceCapacityLimit());
        return Texts.component("srps.path_interface_growth.text_1", view.count(), PathAbilityConfig.interfaceCapacityLimit());
    }
}
