package net.luoshu.srps.neoforge.path.general.talent;

import java.util.List;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

// 将升级与购买成长依次分配给接口，满额自动开放下一接口并保留既有开放记录。
public final class PathInterfaceGrowth {
    public static final int PRICE=10;
    public record View(List<Integer> capacities,int count) {
        public int capacity(int root) {return root<0 || root>=count?0:capacities.get(root);}
    }
    private PathInterfaceGrowth() {}
    public static View project(long level,int purchased,int retained,int limit) {
        return project(level,purchased,retained,limit,PathInterfaceGrowthPlan.DEFAULT);
    }
    public static View project(long level,int purchased,int retained,int limit,PathInterfaceGrowthPlan plan) {
        if(limit<1 || limit>1000 || purchased<0 || purchased>5000 || retained<0 || retained>5)
            throw new IllegalArgumentException("接口成长参数无效");
        if(level<20)return new View(List.of(0,0,0,0,0),0);
        long growth=Math.min(12,limit)+plan.upgradeGrowth(level,limit)+Math.min(purchased,branchBudget(limit));
        var capacities=new java.util.ArrayList<Integer>();int count=1;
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
        int retained=progress.paths().containsKey(path)?entry.unlocked():(int)Math.clamp(PathData.getLevel(player,path)/20,0,5);
        return project(level,entry.purchased(),retained,PathAbilityConfig.interfaceCapacityLimit(),PathInterfaceGrowthPlan.forPath(path));
    }
    public static int slotCount(Player player,PathType path) {return view(player,path).count();}
    public static int capacity(Player player,PathType path,int root) {return view(player,path).capacity(root);}
    public static void reconcile(ServerPlayer player) {
        var progress=player.getData(SrpsPathData.INTERFACE_PROGRESS);var updated=progress;
        var refunds=new java.util.EnumMap<PathType,Integer>(PathType.class);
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
        if(player.getServer()==null || !player.getServer().isSameThread())throw new IllegalArgumentException("请在服务端操作");
        if(!player.isAlive() || player.isSpectator() || !PathTalentRules.supported(path)
            || !PathData.get(player).selection().unlocked().contains(path) || PathData.getLevel(player,path)<20)
            throw new IllegalArgumentException("达到20级并开启命途后可提升接口费用");
        int level=PathInterfaceGrowthPlan.forPath(path).branch(id).level();
        int amount=branchGrant(player,path,id);
        if(PathData.getLevel(player,path)<level)throw new IllegalArgumentException("达到"+level+"级后可解锁此费用成长分支");
        if(amount<=0)throw new IllegalArgumentException("请依次解锁尚未完成的费用成长分支");
        int cost=amount*PRICE;
        double points=PathData.getPathExp(player,path);
        if(!Double.isFinite(points) || points<cost)throw new IllegalArgumentException("命途点数不足：需要"+cost+"点");
        reconcile(player);
        var progress=player.getData(SrpsPathData.INTERFACE_PROGRESS);var entry=progress.entry(path);
        var next=new PathInterfaceProgress.Entry(entry.purchased()+amount,entry.unlocked());
        PathData.setPathExp(player,path,points-cost);
        player.setData(SrpsPathData.INTERFACE_PROGRESS,progress.with(path,next));reconcile(player);
        PathDetectorTalents.clearRuntime(player,path);PathDetectorTalents.refresh(player);
    }
    public static String nextDescription(Player player,PathType path) {
        var view=view(player,path);
        if(view.count()==0)return "20级开放首个接口";
        if(view.count()>=5)return "全部接口已开放 · 上限"+PathAbilityConfig.interfaceCapacityLimit();
        return "接口"+view.count()+"达到"+PathAbilityConfig.interfaceCapacityLimit()+"点开放下一接口";
    }
}
