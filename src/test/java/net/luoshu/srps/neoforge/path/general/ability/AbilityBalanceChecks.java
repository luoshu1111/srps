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
                for(int branch=0;branch<interfaces;branch++)if(state.ready("node."+branch,tick)) {state.cooldown("node."+branch,tick);output[tick]+=hit*.2;}
            }
            near(hit*.2*interfaces*60,Arrays.stream(output).sum(),"Each node executes independently once per second without output cap");
            simulations.add(Map.of("kind","combat","hit",hit,"interfaces",interfaces,"seconds",60,"output",Arrays.stream(output).sum(),"windowMax",window(output,100)));
        }
        for(var kind:PathAbilityDesign.Kind.AVAILABLE)for(int index=0;index<kind.presets().size();index++) {
            var node=PathAbilityDesign.Node.module("probe",kind,0,0).withPreset(index);
            check(Double.isFinite(node.setting()) && node.setting()>0,"Invalid parameter domain");
            if(kind==PathAbilityDesign.Kind.RATIO)check(node.setting()<=2,"Ratio preset exceeded amplification cap");
        }
        var path=net.luoshu.srps.neoforge.path.general.PathType.TRAILBLAZE;
        var constant=PathAbilityDesign.Node.module("constant",PathAbilityDesign.Kind.CONSTANT,0,0);
        check(constant.kind().configurable() && !constant.kind().discrete(),"Constant has its own numeric slider");
        for(int value=1;value<=20;value++) {
            var node=constant.withPreset(value-1);
            near(value,node.setting(),"Constant output");
            near(2+(value-1)*.5,node.cost(),"Constant charges half a point per increment");
            for(var status:PathNodeAffinities.Status.values())try(var ignored=PathNodeAffinities.register(path,"constant-check",status,n -> n.kind()==constant.kind())) {
                near((value-1)*.5,node.cost(path)-constant.cost(path),"Constant surcharge is independent of affinity");
            }catch(Exception error) {throw new AssertionError(error);}
            var heal=PathAbilityDesign.Node.module("heal",PathAbilityDesign.Kind.HEAL,0,0);
            var graph=new PathAbilityDesign.Graph(List.of(node,heal),List.of(new PathAbilityDesign.Edge("root.0",node.id()),new PathAbilityDesign.Edge(node.id(),heal.id())));
            check(graph.compile(1).size()==1,"Constant supplies an action without movement input");
            var snapshot=new PathAbilityPresets.Snapshot(graph,Collections.nCopies(5,PathAbilityRule.DEFAULT));
            check(PathAbilityPresets.unshare(path,PathAbilityPresets.share(path,snapshot)).equals(snapshot),"Constant survives sharing");
            var design=PathAbilityDesign.EMPTY.with(path,graph);var buffer=io.netty.buffer.Unpooled.buffer();
            try {
                PathAbilityDesign.STREAM_CODEC.encode(buffer,design);
                check(PathAbilityDesign.STREAM_CODEC.decode(buffer).equals(design),"Constant survives network roundtrip");
            }finally {buffer.release();}
        }
        for(var kind:PathAbilityDesign.Kind.AVAILABLE)if(kind.terminal()) {
            var initial=PathAbilityDesign.Node.module("action",kind,0,0);
            check(initial.actionTier()==5 && initial.setting()==1,"Action starts at 100 percent");
            check(initial.initialTarget()==(kind==PathAbilityDesign.Kind.HARM?PathAbilityDesign.Kind.OTHER:PathAbilityDesign.Kind.SELF),"Action initial target");
            near(kind==PathAbilityDesign.Kind.SUPPORT?2:1,initial.actionValue(null),"Missing input uses initial number");
            near(0,initial.actionValue(0.0),"Explicit zero overrides initial number");
            for(int tier=1;tier<=10;tier++) {
                var node=initial.withActionTier(tier);
                near(tier/5.0,node.setting(),"Ten tiers reach 200 percent");
                near(3*tier/5.0,node.actionValue(3.0),"Input overrides initial number before scaling");
                near(initial.defaultCost()*Math.clamp(tier/5.0,.5,1)+Math.max(0,tier-5)*.5,node.cost(),"Shared action cost curve");
                for(var status:PathNodeAffinities.Status.values())try(var ignored=PathNodeAffinities.register(path,"action-check",status,n -> n.kind()==kind)) {
                    double difference=node.cost(path)-initial.cost(path);
                    near(node.cost()-initial.cost(),difference,"Affinity does not multiply action refunds or tier surcharge");
                }catch(Exception error) {throw new AssertionError(error);}
                var direction=PathAbilityDesign.Node.module("direction",PathAbilityDesign.Kind.DIRECTION,0,0).withPreset(1);
                PathAbilityDesign.Graph.validateRoute(kind==PathAbilityDesign.Kind.MOTION?List.of(direction,node):List.of(node));
                var graph=new PathAbilityDesign.Graph(List.of(node),List.of());
                var snapshot=new PathAbilityPresets.Snapshot(graph,Collections.nCopies(5,PathAbilityRule.DEFAULT));
                check(PathAbilityPresets.unshare(path,PathAbilityPresets.share(path,snapshot)).equals(snapshot),"Every action tier survives sharing");
            }
        }
        var report=Map.of("sixtySecondEnvelopes",simulations);
        try {
            var target=Path.of("build/reports/ability-balance/balance.json");Files.createDirectories(target.getParent());
            Files.writeString(target,new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(report));
        }catch(java.io.IOException error) {throw new AssertionError("Could not write balance report",error);}
        System.out.println("Ability balance checks passed: independent node cooldowns and uncapped outputs.");
    }
    private static double window(double[] values,int size) {
        double sum=0,max=0;for(int i=0;i<values.length;i++) {sum+=values[i];if(i>=size)sum-=values[i-size];max=Math.max(max,sum);}return max;
    }
    private static void near(double expected,double actual,String message) {check(Math.abs(expected-actual)<1e-7,message+": "+actual);}
    private static void check(boolean passed,String message) {if(!passed)throw new AssertionError(message);}
}
