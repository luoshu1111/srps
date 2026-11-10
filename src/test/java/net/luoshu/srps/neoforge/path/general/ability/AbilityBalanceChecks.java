package net.luoshu.srps.neoforge.path.general.ability;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

// 离线核对各档位及六十秒输出包络，生成可复查的平衡报告。
public final class AbilityBalanceChecks {
    private AbilityBalanceChecks() {}
    public static void run() {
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
        for(var kind:PathAbilityDesign.Kind.AVAILABLE)for(int index=0;index<kind.presets().size();index++) {
            var node=PathAbilityDesign.Node.module("probe",kind,0,0).withPreset(index);
            check(Double.isFinite(node.setting()) && node.setting()>0,"Invalid parameter domain");
            if(kind==PathAbilityDesign.Kind.RATIO)check(node.setting()<=2,"Ratio preset exceeded amplification cap");
        }
        var report=Map.of("sixtySecondEnvelopes",simulations);
        try {
            var target=Path.of("build/reports/ability-balance/balance.json");Files.createDirectories(target.getParent());
            Files.writeString(target,new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(report));
        }catch(java.io.IOException error) {throw new AssertionError("Could not write balance report",error);}
        System.out.println("Ability balance checks passed: 60-second output envelopes, 1/5 interfaces and enabled preset limits.");
    }
    private static double window(double[] values,int size) {
        double sum=0,max=0;for(int i=0;i<values.length;i++) {sum+=values[i];if(i>=size)sum-=values[i-size];max=Math.max(max,sum);}return max;
    }
    private static void near(double expected,double actual,String message) {check(Math.abs(expected-actual)<1e-7,message+": "+actual);}
    private static void check(boolean passed,String message) {if(!passed)throw new AssertionError(message);}
}
