package net.luoshu.srps.neoforge.system.path.abundance;

import java.util.ArrayList;
import java.util.List;
import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.nbt.NbtOps;

// 验证侵蚀档位、曲线、延迟结算、存储和增量回血边界。
public final class ErosionChecks {
    public static void run() {
        var heal=new PathAbilityDesign.Node("heal",SrpsAbilityNodes.HEAL,0,0);
        for(int tier=1;tier<=10;tier++)near(AbundanceErosion.contribution(heal.withActionTier(tier)),tier<5?(tier-1)/4.0:tier-4);
        near(AbundanceErosion.contribution(new PathAbilityDesign.Node("constant",SrpsAbilityNodes.CONSTANT,0,0,19)),1);
        var totals=new ArrayList<Double>();
        var settlement=new PathParameterSettlement(List.of(SrpsPaths.EROSION),(parameter,points) -> totals.add(points));
        settlement.passed(heal.withActionTier(8));settlement.retain();settlement.retain();settlement.release();
        check(totals.isEmpty(),"synchronous completion waits for both delayed branches");
        settlement.passed(heal.withActionTier(3));settlement.release();check(totals.isEmpty(),"first delayed branch cannot settle early");
        settlement.passed(heal);settlement.release();near(totals.getFirst(),6.5);
        var state=new PathAbilityCircuitState();var canceled=new ArrayList<Double>();
        var cancellation=new PathParameterSettlement(List.of(SrpsPaths.EROSION),(parameter,points) -> canceled.add(points));
        cancellation.passed(heal);cancellation.retain();cancellation.release();
        state.defer(SrpsPaths.ABUNDANCE,0,100,() -> {},cancellation::release);state.clearPath(SrpsPaths.ABUNDANCE);state.clear();
        check(canceled.equals(List.of(2.0)),"canceling delayed work settles passed nodes exactly once");
        double previousAttack=0,previousSpeed=0,previousHealing=0;
        for(int points=0;points<=1000;points++) {
            var curve=AbundanceErosion.curve(points);
            check(curve.attackBonus()>=previousAttack && curve.speedLoss()>=previousSpeed && curve.healingLoss()>=previousHealing,"curves are monotonic");
            check(curve.attackBonus()<=.8 && curve.speedLoss()<.55 && curve.healingLoss()<.8 && curve.durationTicks()<=800,"finite gameplay bounds");
            previousAttack=curve.attackBonus();previousSpeed=curve.speedLoss();previousHealing=curve.healingLoss();
        }
        var early=AbundanceErosion.curve(14.5);check(early.attackBonus()>.25 && early.speedLoss()<.02 && early.healingLoss()<.04,"first complex cast feels primarily beneficial");
        var late=AbundanceErosion.curve(87);check(late.attackBonus()>.7 && late.speedLoss()>.28 && late.healingLoss()>.48,"six complex casts have meaningful penalties");
        var saved=new ErosionState(14.5,600);
        check(ErosionState.CODEC.parse(NbtOps.INSTANCE,ErosionState.CODEC.encodeStart(NbtOps.INSTANCE,saved).getOrThrow()).getOrThrow().equals(saved),"erosion round trips through NBT");
        check(saved.at(599)==saved && saved.at(600).equals(ErosionState.EMPTY),"expiry boundary clears all points");
        near(AbundanceErosion.healthAfter(10,6,20,80),6);near(AbundanceErosion.healthAfter(0,20,20,80),20);
        near(AbundanceErosion.healthAfter(10,1000,20,80),10+10*(1-AbundanceErosion.curve(80).healingLoss()));
        near(AbundanceErosion.healthAfter(10,12,20,0),12);
        for(double points:new double[]{14.5,29,43.5,58,72.5,87,145,290}) {
            var curve=AbundanceErosion.curve(points);
            System.out.printf(java.util.Locale.ROOT,"Erosion %.1f: attack +%.2f%%, speed -%.2f%%, healing -%.2f%%, %.2fs%n",
                points,curve.attackBonus()*100,curve.speedLoss()*100,curve.healingLoss()*100,curve.durationTicks()/20.0);
        }
    }
    private static void near(double actual,double expected) {check(Math.abs(actual-expected)<.00001,"Expected "+expected+", got "+actual);}
    private static void check(boolean value,String message) {if(!value)throw new AssertionError(message);}
}
