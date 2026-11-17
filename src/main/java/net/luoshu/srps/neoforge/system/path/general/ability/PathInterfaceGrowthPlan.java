package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import java.util.*;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.system.path.general.PathType;

public record PathInterfaceGrowthPlan(List<Upgrade> upgrades,List<Branch> branches) {
    public record Upgrade(int level,int weight) {
        public Upgrade {
            if(level<21 || level>100 || weight<=0)throw Texts.error("srps.path_interface_growth_plan.text_6");
        }
    }
    public record Branch(String id,int level,int weight,int offsetX,int y) {
        public Branch {
            if(id==null || !id.matches("[a-z0-9_.-]{1,64}") || level<20 || level>100 || weight<=0)
                throw Texts.error("srps.path_interface_growth_plan.text_5");
        }
        public int x() {return 24+24*(level-1)+offsetX;}
    }
    public static final PathInterfaceGrowthPlan DEFAULT=new PathInterfaceGrowthPlan(
        IntStream.rangeClosed(21,100).mapToObj(level -> new Upgrade(level,1)).toList(),
        IntStream.range(0,9).mapToObj(index -> new Branch("growth_"+(index+1),20+index*10,1,54,195)).toList());
    public PathInterfaceGrowthPlan {
        upgrades=List.copyOf(upgrades);branches=List.copyOf(branches);
        if(upgrades.isEmpty() || branches.isEmpty())throw Texts.error("srps.path_interface_growth_plan.text_4");
        int previous=20,total=0;
        for(var upgrade:upgrades) {
            if(upgrade.level()<previous)throw Texts.error("srps.path_interface_growth_plan.text_3");
            previous=upgrade.level();total=Math.addExact(total,upgrade.weight());
        }
        previous=20;total=0;var ids=new HashSet<String>();
        for(var branch:branches) {
            if(branch.level()<previous || !ids.add(branch.id()))throw Texts.error("srps.path_interface_growth_plan.text_2");
            previous=branch.level();total=Math.addExact(total,branch.weight());
        }
    }
    public static PathInterfaceGrowthPlan forPath(PathType path) {Objects.requireNonNull(path);return DEFAULT;}
    public int levelCapacity(long level,int limit) {
        return level<20?0:Math.min(12,limit)+upgradeGrowth(level,limit);
    }
    public int upgradeGrowth(long level,int limit) {
        int total=0,earned=0;
        for(var upgrade:upgrades) {total+=upgrade.weight();if(level>=upgrade.level())earned+=upgrade.weight();}
        return (int)(4L*limit*earned/total);
    }
    public Branch branch(String id) {return branches.stream().filter(branch -> branch.id().equals(id)).findFirst().orElseThrow(() -> Texts.error("srps.path_interface_growth_plan.text_1"));}
    public int cumulative(String id,int limit,boolean include) {
        branch(id);long total=0,before=0;boolean found=false;
        for(var branch:branches) {
            total+=branch.weight();
            if(!found && (!branch.id().equals(id) || include))before+=branch.weight();
            if(branch.id().equals(id))found=true;
        }
        return (int)(PathInterfaceGrowth.branchBudget(limit)*before/total);
    }
    public int amount(String id,int limit) {return cumulative(id,limit,true)-cumulative(id,limit,false);}
    public Branch next(int purchased,int limit) {
        return branches.stream().filter(branch -> cumulative(branch.id(),limit,true)>purchased).findFirst().orElse(branches.getLast());
    }
}
