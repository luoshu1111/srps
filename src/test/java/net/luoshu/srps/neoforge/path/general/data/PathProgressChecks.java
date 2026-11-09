package net.luoshu.srps.neoforge.path.general.data;

import net.luoshu.srps.neoforge.path.general.talent.PathTalentRules;

import net.luoshu.srps.neoforge.path.general.progression.PathGrowth;
import net.luoshu.srps.neoforge.path.general.data.PathHistory;
import net.luoshu.srps.neoforge.path.general.progression.PathLeveling;
import net.luoshu.srps.neoforge.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.data.PathSelection;
import net.luoshu.srps.neoforge.path.general.data.PathState;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentLoadout;
import net.luoshu.srps.neoforge.path.general.talent.PathAbilityRule;
import net.luoshu.srps.neoforge.path.general.talent.AffixType;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.progression.PathUnlocks;

import io.netty.buffer.Unpooled;
import net.luoshu.srps.neoforge.path.nihility.NihilityConversion;
import net.luoshu.srps.neoforge.path.general.gameplay.PathCombat;
import net.luoshu.srps.neoforge.path.general.progression.ImaginaryEnergyRecovery;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;

// 验证独立等级、升级消费、九命途隔离与存档同步。
public final class PathProgressChecks {
    private static void interfaceGrowthChecks() {
        var alternative=new net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowthPlan(
            java.util.List.of(new net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowthPlan.Upgrade(21,1),
                new net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowthPlan.Upgrade(44,2),
                new net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowthPlan.Upgrade(77,3),
                new net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowthPlan.Upgrade(100,2)),
            java.util.List.of(new net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowthPlan.Branch("early",20,1,-54,190),
                new net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowthPlan.Branch("middle",51,2,0,220),
                new net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowthPlan.Branch("late",97,4,54,170)));
        for(int limit:new int[]{1,13,30,1000}) {
            int amount=alternative.branches().stream().mapToInt(branch -> alternative.amount(branch.id(),limit)).sum();
            check(amount==net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowth.branchBudget(limit),"nonuniform three-branch plan preserves purchase total");
            for(int level=20;level<=100;level++) {
                var view=net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowth.project(level,amount,0,limit,alternative);
                int total=Math.min(12,limit)+alternative.upgradeGrowth(level,limit)+amount;
                check(view.capacities().stream().mapToInt(Integer::intValue).sum()==total && total<=5*limit,"nonuniform upgrade and branch plan conserves all growth");
                if(level==100)check(view.capacity(4)==limit,"alternative plan finishes every interface exactly full");
            }
        }
        for(int limit:new int[]{1,12,13,30,60,1000})for(int level=0;level<=100;level++)for(int purchased:new int[]{0,1,18,80,5000}) {
            var view=net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowth.project(level,purchased,0,limit);
            check(view.count()>=0 && view.count()<=5,"interface count bounds");
            int sum=view.capacities().stream().mapToInt(Integer::intValue).sum();
            int total=level<20?0:Math.min(12,limit)+net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowth.upgradeGrowth(level,limit)+Math.min(purchased,net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowth.branchBudget(limit));
            check(sum==total && sum<=5*limit,"all earned growth is allocated without overflow");
            if(level<20)check(view.count()==0,"purchased growth cannot bypass level twenty");
            for(int root=0;root<5;root++) {
                int capacity=view.capacity(root);
                check(capacity>=0 && capacity<=limit,"configured capacity bounds");
                if(root<view.count()-1)check(capacity==limit,"previous interface is full before auto-unlock");
            }
        }
        for(int limit=1;limit<=1000;limit++) {
            int branches=0;
            for(var branch:net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowthPlan.DEFAULT.branches())branches+=net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowthPlan.DEFAULT.amount(branch.id(),limit);
            check(branches==net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowth.branchBudget(limit),"nine branches exactly exhaust purchase budget");
            var all=net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowth.project(100,branches,0,limit);
            check(all.capacities().stream().allMatch(value -> value==all.capacity(0)) && all.capacity(4)==limit,"all configurations finish exactly full");
            var natural=net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowth.project(100,0,0,limit);
            check(natural.count()==5 && natural.capacity(4)==Math.min(12,limit),"upgrades give every interface capacity");
        }
        var full=net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowth.project(100,18,0,30);
        check(full.capacities().equals(java.util.List.of(30,30,30,30,30)),"level one hundred can finish final interface with eighteen branch growth");
        for(int level=20;level<=100;level++)for(int root=0;root<level/20;root++) {
            int legacy=12+(int)Math.clamp(level-(root+1)*20,0,18);
            check(net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowth.project(level,0,level/20,30).capacity(root)>=legacy,"default migration cannot reduce old capacity");
        }
        var retained=net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowth.project(20,18,5,60);
        check(retained.count()==5 && retained.capacity(0)==30 && retained.capacity(4)==0,"raised limit retains interfaces and purchased growth");
        var data=net.luoshu.srps.neoforge.path.general.talent.PathInterfaceProgress.EMPTY.with(PathType.TRAILBLAZE,
            new net.luoshu.srps.neoforge.path.general.talent.PathInterfaceProgress.Entry(18,2));
        var codec=net.luoshu.srps.neoforge.path.general.talent.PathInterfaceProgress.CODEC;
        check(codec.parse(NbtOps.INSTANCE,codec.encodeStart(NbtOps.INSTANCE,data).getOrThrow()).getOrThrow().equals(data),"interface growth NBT round trip");
        var buffer=Unpooled.buffer();
        try {
            var stream=net.luoshu.srps.neoforge.path.general.talent.PathInterfaceProgress.STREAM_CODEC;
            stream.encode(buffer,data);check(stream.decode(buffer).equals(data) && !buffer.isReadable(),"interface growth network isolation");
        } finally {buffer.release();}
        check(codec.parse(NbtOps.INSTANCE,new CompoundTag()).getOrThrow().equals(net.luoshu.srps.neoforge.path.general.talent.PathInterfaceProgress.EMPTY),"missing old progress is empty");
    }
    private static void abilityRuleChecks() {
        var rule=new PathAbilityRule(PathAbilityRule.Trigger.HIT,java.util.List.of(PathAbilityRule.Modifier.LOW_HEALTH,PathAbilityRule.Modifier.DRY));
        var entry=PathTalentLoadout.EMPTY.entry(PathType.TRAILBLAZE).withUnlocked(AffixType.DAMAGE,2)
            .withSlot(0,new PathTalentLoadout.Slot(AffixType.DAMAGE,1,rule));
        var loadout=PathTalentLoadout.EMPTY.with(PathType.TRAILBLAZE,entry);
        var tag=PathTalentLoadout.CODEC.encodeStart(NbtOps.INSTANCE,loadout).getOrThrow();
        check(PathTalentLoadout.CODEC.parse(NbtOps.INSTANCE,tag).getOrThrow().equals(loadout),"ability rules survive NBT");
        var buffer=Unpooled.buffer();
        try {
            PathTalentLoadout.STREAM_CODEC.encode(buffer,loadout);
            var synced=PathTalentLoadout.STREAM_CODEC.decode(buffer);
            for(var path:PathType.values())check(synced.entry(path).equals(loadout.entry(path)),"ability rules network isolation");
        } finally {buffer.release();}
        var legacySlot=new CompoundTag();legacySlot.putString("affix","speed");legacySlot.putInt("tier",1);
        check(PathTalentLoadout.Slot.CODEC.parse(NbtOps.INSTANCE,legacySlot).getOrThrow().rule().equals(PathAbilityRule.DEFAULT),"old connections retain path detector");
        rejects(() -> new PathAbilityRule(PathAbilityRule.Trigger.PATH,java.util.List.of(PathAbilityRule.Modifier.GROUNDED,PathAbilityRule.Modifier.AIRBORNE)));
        rejects(() -> new PathAbilityRule(PathAbilityRule.Trigger.PATH,java.util.List.of(PathAbilityRule.Modifier.IN_WATER,PathAbilityRule.Modifier.DRY)));
        rejects(() -> new PathAbilityRule(PathAbilityRule.Trigger.SPRINT,java.util.List.of(PathAbilityRule.Modifier.SNEAKING)));
        rejects(() -> new PathAbilityRule(PathAbilityRule.Trigger.HIT,java.util.List.of(PathAbilityRule.Modifier.DRY,PathAbilityRule.Modifier.DRY)));
        rejects(() -> rule.toggle(PathAbilityRule.Modifier.SNEAKING).toggle(PathAbilityRule.Modifier.GROUNDED));
        rejects(() -> new PathTalentLoadout.Slot(AffixType.WATER_WALK,0,rule));
        check(new PathTalentLoadout.Slot(AffixType.SPEED,0,new PathAbilityRule(PathAbilityRule.Trigger.PATH,java.util.List.of(PathAbilityRule.Modifier.SNEAKING))).rule().modifiers().contains(PathAbilityRule.Modifier.SNEAKING),"movement speed permits sneaking modifier");
        var malformed=(CompoundTag)PathAbilityRule.CODEC.encodeStart(NbtOps.INSTANCE,rule).getOrThrow();malformed.putString("trigger","unknown");
        check(PathAbilityRule.CODEC.parse(NbtOps.INSTANCE,malformed).error().isPresent(),"unknown trigger rejected");
    }
    public static void main(String[] args) {
        net.luoshu.srps.neoforge.path.general.talent.AbilityBalanceChecks.run();
        for (var path : PathType.values()) {
            String[] conditions=PathUnlocks.condition(path).split("\n");
            check(conditions.length==PathUnlocks.specialConditions(path).size()+(PathUnlocks.hasFallback(path)?1:0),"numbered conditions include applicable fallback");
            for(int i=0;i<conditions.length;i++)
                check(conditions[i].startsWith((i+1)+"，") && !conditions[i].contains("或"),"one numbered unlock condition per line");
            double threshold=path==PathType.ELATION?225:625;
            var below=PathState.EMPTY.withProgress(path,new PathProgress(threshold-0.01,0));
            check(!PathUnlocks.apply(below).selection().unlocked().contains(path), "below fallback threshold");
            var reached=PathUnlocks.apply(below.withProgress(path,new PathProgress(threshold,0)));
            if (!path.enabled()) {
                check(!reached.selection().unlocked().contains(path), "disabled path cannot unlock from points");
                check(!PathTalentRules.supported(path), "disabled path has no usable talents");
                rejects(path::requireEnabled);
                continue;
            }
            if(path==PathType.NIHILITY) {
                check(!reached.selection().unlocked().contains(path),"nihility has no point fallback");
                check(!PathUnlocks.apply(below.withProgress(path,new PathProgress(10000,100))).selection().unlocked().contains(path),"nihility high points and level cannot unlock");
                check(conditions.length==3 && !PathUnlocks.condition(path).contains("625"),"nihility lists only three special conditions");
                continue;
            }
            check(reached.selection().unlocked().contains(path), "625 unlocks at level zero");
            check(reached.selection().unlocked().size()==1, "fallback isolated by path");
            check(reached.progress(path).pathExp()==threshold, "unlock does not spend points");
            check(PathUnlocks.apply(reached.withProgress(path,new PathProgress(0,0))).selection().unlocked().contains(path), "unlock persists after spending");
            check(!PathUnlocks.apply(PathState.EMPTY.withProgress(path,new PathProgress(0,25))).selection().unlocked().contains(path), "level alone no longer grants fallback");
        }
        var original = new PathProgress(100, 10);
        check(original.add(-100).equals(new PathProgress(0, 10)), "spending does not downgrade");
        check(new PathProgress(10000).level() == 0, "points do not auto-level");
        check(original.withLevel(15).pathExp() == 100, "admin level changes preserve balance");
        check(PathLeveling.upgrade(new PathProgress(25, 4)).equals(new PathProgress(16, 5)), "square difference upgrade");
        rejects(() -> PathLeveling.upgrade(new PathProgress(8, 4)));
        try {
            PathLeveling.upgrade(new PathProgress(5,8));
            throw new AssertionError("Insufficient points accepted");
        } catch(IllegalArgumentException expected) {
            check(expected.getMessage().equals("命途点数不足：升至9级需要17点，当前5.0点"),"upgrade error is useful Chinese text");
        }
        long total = 0;
        for (long level = 0; level < PathProgress.MAX_LEVEL; level++) {
            total += PathLeveling.nextCost(level);
            check(total == (level + 1) * (level + 1), "upgrade costs telescope to square total");
        }
        rejects(() -> PathLeveling.nextCost(PathProgress.MAX_LEVEL));
        rejects(() -> new PathProgress(-1, 0));
        rejects(() -> new PathProgress(0, -1));
        rejects(() -> new PathProgress(0, PathProgress.MAX_LEVEL + 1));
        rejects(() -> new PathProgress(Double.NaN));
        rejects(() -> original.add(Double.POSITIVE_INFINITY));
        rejects(() -> original.add(-101));
        rejects(() -> new PathProgress(PathProgress.MAX_PATH_EXP).add(1));
        var fractional = PathProgress.EMPTY;
        for (int i = 0; i < 2000; i++) fractional = fractional.add(0.05);
        check(fractional.equals(new PathProgress(100, 0)), "exact fractional accumulation without auto-level");
        check(new PathProgress(0.3, 4).add(-0.1).equals(new PathProgress(0.2, 4)), "decimal subtraction");
        CompoundTag tag = (CompoundTag) PathProgress.CODEC.encodeStart(NbtOps.INSTANCE, original).getOrThrow();
        check(PathProgress.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow().equals(original), "progress NBT");
        tag.putLong("level", 999);
        var migrated = PathProgress.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        check(migrated.level() == 100 && migrated.pathExp() == original.pathExp(), "legacy levels cap at 100 without losing points");
        check(PathProgress.MAX_LEVEL == 100 && total == 10000, "formal level cap and full upgrade cost");
        growthChecks();
        var talents=PathTalentLoadout.EMPTY.with(PathType.TRAILBLAZE,new PathTalentLoadout.Entry(8,java.util.List.of(2,-1,-1,-1,-1)))
            .with(PathType.PRESERVATION,new PathTalentLoadout.Entry(4,java.util.List.of(-1,1,-1,-1,-1)));
        var talentTag=PathTalentLoadout.CODEC.encodeStart(NbtOps.INSTANCE,talents).getOrThrow();
        check(PathTalentLoadout.CODEC.parse(NbtOps.INSTANCE,talentTag).getOrThrow().equals(talents),"talent NBT keeps owned tiers and installed lower selection");
        var talentBuffer=Unpooled.buffer();
        try {
            PathTalentLoadout.STREAM_CODEC.encode(talentBuffer,talents);
            var synced=PathTalentLoadout.STREAM_CODEC.decode(talentBuffer);
            for(var path:PathType.values())check(synced.entry(path).equals(talents.entry(path)),"talent network isolation");
        } finally {talentBuffer.release();}
        abilityRuleChecks();
        int talentTotal=0;
        for(int tier=1;tier<=8;tier++) {check(PathTalentRules.price(tier)==tier*10,"tier cost rises by ten");talentTotal+=PathTalentRules.price(tier);}
        check(talentTotal==360,"full sprint unlock cost");
        for(int level=0;level<=100;level++)check(PathTalentRules.slotCount(level)==(level<20?0:Math.min(5,1+(12+3*(level-20)/2)/30)),"full capacity unlocks the next interface");
        interfaceGrowthChecks();
        var state = PathState.EMPTY;
        for (var path : PathType.values()) state = state.withProgress(path, new PathProgress(100 + path.ordinal(), path.ordinal()));
        state = state.withMaxImaginaryEnergy(750).withImaginaryEnergy(749.5)
            .withSelection(PathSelection.EMPTY.unlock(PathType.HUNT).select(PathType.HUNT));
        var changed = state.withProgress(PathType.HUNT, state.progress(PathType.HUNT).add(-100));
        for (var path : PathType.values()) if (path != PathType.HUNT)
            check(changed.progress(path).equals(state.progress(path)), "path balances isolated");
        check(changed.progress(PathType.HUNT).level() == state.progress(PathType.HUNT).level(), "consumption preserves level");
        check(ImaginaryEnergyRecovery.recover(state).imaginaryEnergy() == 750, "energy cap");
        check(ImaginaryEnergyRecovery.recover(PathState.EMPTY).imaginaryEnergy() == 1, "base energy recovery");
        rejects(() -> PathState.EMPTY.withImaginaryEnergy(501));
        rejects(() -> PathState.EMPTY.withMaxImaginaryEnergy(-1));
        check(PathState.CODEC.parse(NbtOps.INSTANCE, PathState.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow())
            .getOrThrow().equals(state), "full state save");
        CompoundTag legacy = new CompoundTag();
        legacy.putInt("path_exp", 100);
        check(PathState.CODEC.parse(NbtOps.INSTANCE, legacy).getOrThrow().equals(PathState.EMPTY), "obsolete single balance discarded");
        for (var value : new PathState[] {PathState.EMPTY, state, changed}) {
            var buffer = Unpooled.buffer();
            try {
                PathState.STREAM_CODEC.encode(buffer, value);
                check(PathState.STREAM_CODEC.decode(buffer).equals(value) && !buffer.isReadable(), "network round trip");
            } finally { buffer.release(); }
        }
        var selection = PathSelection.EMPTY.unlock(PathType.HUNT).unlock(PathType.DESTRUCTION).select(PathType.HUNT);
        check(selection.select(PathType.DESTRUCTION).primary().orElseThrow() == PathType.DESTRUCTION, "switch selection");
        check(selection.abandon(PathType.HUNT).primary().isEmpty(), "abandon selection");
        rejects(() -> selection.abandon(PathType.DESTRUCTION));
        rejects(() -> selection.select(PathType.NIHILITY));
        check(PathRewards.amount(selection, PathType.HUNT, 100, 100) == 100, "boss cap after multiplier");
        check(PathRewards.amount(selection, PathType.DESTRUCTION, 0.05, 100) == 0.05, "disabled primary does not reduce rewards");
        check(NihilityConversion.output(100) == 50 && NihilityConversion.healthCost(50) == 10, "conversion 100 unit");
        rejects(() -> NihilityConversion.output(20));
        rejects(() -> NihilityConversion.output(100.5));
        rejects(() -> NihilityConversion.output(Double.NaN));
        check(PathCombat.attackMultiplier(1) == 1 && PathCombat.attackMultiplier(5000) == 5, "attack endpoints");
        check(PathCombat.damageReduction(0) == 0 && PathCombat.damageReduction(8000) == 0.8, "defense endpoints");
        check(PathCombat.damageReduction(9000)==0.9 && PathCombat.damageReduction(18000)==0.9,"new defense cap");
        var history = PathHistory.EMPTY.remember("a", "one").withCounter("ready", 100);
        var legacyHistory=(CompoundTag)PathHistory.CODEC.encodeStart(NbtOps.INSTANCE,history).getOrThrow();
        legacyHistory.getCompound("counters").putLong("voracity/bite_ready",1234);
        legacyHistory.getCompound("counters").putLong("propagation/summon_ready",5678);
        var migratedHistory=PathHistory.CODEC.parse(NbtOps.INSTANCE,legacyHistory).getOrThrow();
        check(migratedHistory.equals(history),"retired cooldowns removed while other history survives");
        check(PathHistory.CODEC.parse(NbtOps.INSTANCE, PathHistory.CODEC.encodeStart(NbtOps.INSTANCE, history).getOrThrow())
            .getOrThrow().equals(history), "personal history");
        System.out.println("Path checks passed: independent levels, square-difference spending, conversion, attributes, NBT and network.");
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    private static void growthChecks() {
        int[][] expected = {
            {60,1800,1500,0,0}, {30,2400,0,0,45}, {90,0,0,0,135},
            {0,0,0,2250,45}, {20,0,6000,600,0}, {0,0,0,450,225},
            {90,1200,0,450,0}, {100,0,2000,600,0}, {60,800,2000,0,60}
        };
        for (var path : PathType.values()) {
            var wanted = expected[path.ordinal()];
            check(PathGrowth.total(path,100).equals(new PathGrowth.Bonus(wanted[0],wanted[1],wanted[2],wanted[3],wanted[4])),
                "approved full growth for " + path);
            check(PathGrowth.total(path,0).equals(PathGrowth.NONE), "no growth at zero");
            int small = 0;
            for (int level = 1; level <= 100; level++) {
                var delta = PathGrowth.node(path,level);
                if (level % 10 == 0) check(delta.equals(PathGrowth.NONE), "other milestones do not grant stats");
                else { small++; check(!delta.equals(PathGrowth.NONE), "small node must grant stats"); }
                check(PathGrowth.total(path,level-1).add(delta).equals(PathGrowth.total(path,level)), "level boundary reward");
            }
            check(small == 90, "exactly ninety attribute nodes");
        }
        var reserve = PathState.EMPTY.withMaxImaginaryEnergy(750).withProgress(PathType.NIHILITY,new PathProgress(123,100));
        check(reserve.maxImaginaryEnergy()==750, "inactive path must not grant capacity");
        var active = reserve.withSelection(PathSelection.EMPTY.unlock(PathType.NIHILITY).select(PathType.NIHILITY))
            .withImaginaryEnergy(700);
        check(active.maxImaginaryEnergy()==750 && active.baseMaxImaginaryEnergy()==750, "disabled path grants no capacity despite saved primary");
        var encoded = PathState.CODEC.encodeStart(NbtOps.INSTANCE,active).getOrThrow();
        var restored = PathState.CODEC.parse(NbtOps.INSTANCE,encoded).getOrThrow();
        check(restored.equals(active) && restored.maxImaginaryEnergy()==750, "save reload does not duplicate capacity");
        var buffer=Unpooled.buffer();
        try {
            PathState.STREAM_CODEC.encode(buffer,active);
            check(PathState.STREAM_CODEC.decode(buffer).equals(active) && !buffer.isReadable(), "active capacity network round trip");
        } finally { buffer.release(); }
        var abandoned=active.withSelection(active.selection().abandon(PathType.NIHILITY));
        check(abandoned.maxImaginaryEnergy()==750 && abandoned.imaginaryEnergy()==700, "abandoning disabled path keeps energy and baseline");
        check(active.withProgress(PathType.NIHILITY,new PathProgress(123,0)).maxImaginaryEnergy()==750, "admin downgrade removes capacity");
        check(active.withMaxImaginaryEnergy(900).maxImaginaryEnergy()==900, "baseline changes preserve growth");
        var legacy=(CompoundTag)PathState.CODEC.encodeStart(NbtOps.INSTANCE,reserve).getOrThrow();
        legacy.getCompound("paths").getCompound("nihility").putLong("level",46340);
        var legacyState=PathState.CODEC.parse(NbtOps.INSTANCE,legacy).getOrThrow();
        check(legacyState.progress(PathType.NIHILITY).level()==100 && legacyState.progress(PathType.NIHILITY).pathExp()==123,
            "full legacy state migration preserves balance");
    }
    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException | ArithmeticException expected) { return; }
        throw new AssertionError("Invalid value accepted");
    }
}
