package net.luoshu.srps.neoforge.path.general.talent;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.progression.PathGrowth;

// 离线核对各档位及六十秒输出包络，生成可复查的平衡报告。
public final class AbilityBalanceChecks {
    private AbilityBalanceChecks() {}
    public static void run() {
        var report=new LinkedHashMap<String,Object>();var curves=new ArrayList<Map<String,Object>>();
        for(var affix:AffixType.COMMON) {
            int maximum=affix==AffixType.SPEED?8:affix==AffixType.DEFENSE?4:affix==AffixType.DAMAGE || affix==AffixType.HEALING?6:affix.isRepair()?9:2;
            double previous=-1;
            for(int rank=0;rank<=maximum;rank++) {
                double value=affix.value(rank);check(Double.isFinite(value) && value>=previous,"Non-monotonic tier: "+affix);previous=value;
                curves.add(Map.of("effect",affix.getSerializedName(),"rank",rank,"value",value));
            }
        }
        near(1.8,AffixType.SPEED.value(10000),"Speed hard cap");near(1.3,AffixType.DAMAGE.value(10000),"Damage hard cap");
        near(1.3,AffixType.HEALING.value(10000),"Healing hard cap");near(.5,AffixType.WEAPON_REPAIR.value(10000),"Repair rate cap");
        near(.3,AffixType.FOOD.value(10000),"Food rate cap");
        for(int base=0;base<=9000;base+=25)for(int rank=0;rank<=4;rank++) {
            double result=PathTalentRules.boostedDefense(base,AffixType.DEFENSE.value(rank));
            check(result>=base && result<=9000 && (10000-result)>=(10000-base)*.8-1e-8,"Defense exceeded remaining-damage limit");
        }
        var levels=new ArrayList<Map<String,Object>>();
        for(int level:List.of(20,40,100)) {
            double defense=PathGrowth.total(PathType.TRAILBLAZE,level).defense();
            levels.add(Map.of("level",level,"slots",PathTalentRules.slotCount(level),"speedFirst",AffixType.SPEED.value(1),"speedMax",AffixType.SPEED.value(8),
                "damageMax",level<30?1:AffixType.DAMAGE.value(2),"baseDefense",defense,"boostedDefense",PathTalentRules.boostedDefense(defense,AffixType.DEFENSE.value(1))));
        }
        var simulations=new ArrayList<Map<String,Object>>();
        for(double hit:List.of(1.0,5.0,10000.0))for(int interfaces:List.of(1,5)) {
            var state=new PathAbilityCircuitState();double[] output=new double[1200];
            for(int tick=0;tick<output.length;tick++) {
                double amount=Math.min(state.allowance(tick),Math.min(2,hit*.2));
                if(amount>0)for(int branch=0;branch<interfaces;branch++) {state.reserve(tick,amount/interfaces);output[tick]+=amount/interfaces;}
            }
            check(window(output,100)<=4.000001,"Combat output exceeded five-second total");
            simulations.add(Map.of("kind","combat","hit",hit,"interfaces",interfaces,"seconds",60,"output",Arrays.stream(output).sum(),"windowMax",window(output,100)));
        }
        var supply=new PathAbilityCircuitState();double[] supports=new double[1200];
        for(int tick=0;tick<supports.length;tick++)supports[tick]=supply.supply(tick);
        near(24,Arrays.stream(supports).sum(),"Support minute output");check(window(supports,100)<=2.000001,"Support window cap");
        simulations.add(Map.of("kind","support","seconds",60,"output",24,"energy",48));
        var repairs=new PathAbilityCircuitState();double[] repaired=new double[1200];
        for(int tick=0;tick<repaired.length;tick++)if(tick%20==0) {
            double instant=Math.min(2,Math.min(repairs.allowance(tick),repairs.repairAllowance(tick)));
            if(instant>0) {repairs.reserve(tick,instant);repairs.repaired(tick,instant);repaired[tick]+=instant;}
            double passive=Math.min(1,repairs.repairAllowance(tick));
            if(passive>0) {repairs.repaired(tick,passive);repaired[tick]+=passive;}
        }
        near(60,Arrays.stream(repaired).sum(),"Combined repair minute cap");check(window(repaired,100)<=5.000001,"Combined repair rolling cap");
        for(double durability:List.of(59.0,250.0,2031.0,1000000.0))check(PathTalentRules.repairRate(durability,.5,1)<=1,"Large item durability escaped rate cap");
        simulations.add(Map.of("kind","instant_and_passive_repair","seconds",60,"output",60,"energy",120));
        var food=new PathAbilityCircuitState();double remainder=0,total=0;
        for(int tick=0;tick<1200;tick+=20) {
            remainder+=AffixType.FOOD.value(2);int whole=Math.min((int)Math.floor(remainder+1e-9),(int)food.foodAllowance(tick));
            if(whole>0) {food.feed(tick,whole);remainder-=whole;total+=whole;}
        }
        near(18,total,"Food minute cap");simulations.add(Map.of("kind","food","seconds",60,"output",total,"energy",total*2));
        for(var kind:PathAbilityDesign.Kind.values())for(int index=0;index<kind.presets().size();index++) {
            var node=PathAbilityDesign.Node.module("probe",kind,0,0).withPreset(index);
            check(Double.isFinite(node.setting()) && node.setting()>0,"Invalid parameter domain");
            if(kind==PathAbilityDesign.Kind.RATIO)check(node.setting()<=.2,"Ratio preset exceeded conversion cap");
            if(kind==PathAbilityDesign.Kind.STRENGTH)check(node.setting()<=1,"Strength preset exceeded 100%");
        }
        report.put("tiers",curves);report.put("levelProfiles",levels);report.put("sixtySecondEnvelopes",simulations);
        try {
            var target=Path.of("build/reports/ability-balance/balance.json");Files.createDirectories(target.getParent());
            Files.writeString(target,new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(report));
        }catch(java.io.IOException error) {throw new AssertionError("Could not write balance report",error);}
        System.out.println("Ability balance checks passed: tier curves, level 20/40/100, 60-second envelopes, 1/5 interfaces, mixed repair, food and preset limits.");
    }
    private static double window(double[] values,int size) {
        double sum=0,max=0;for(int i=0;i<values.length;i++) {sum+=values[i];if(i>=size)sum-=values[i-size];max=Math.max(max,sum);}return max;
    }
    private static void near(double expected,double actual,String message) {check(Math.abs(expected-actual)<1e-7,message+": "+actual);}
    private static void check(boolean passed,String message) {if(!passed)throw new AssertionError(message);}
}
