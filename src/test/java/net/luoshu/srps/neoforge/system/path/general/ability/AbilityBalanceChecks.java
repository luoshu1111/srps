package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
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
        for(var kind:PathAbilityDesign.Kind.availableTypes())for(int index=0;index<kind.presets().size();index++) {
            var node=PathAbilityDesign.Node.module("probe",kind,0,0).withPreset(index);
            check(Double.isFinite(node.setting()) && node.setting()>0,"Invalid parameter domain");
            if(kind==SrpsAbilityNodes.RATIO)check(node.setting()<=2,"Ratio preset exceeded amplification cap");
        }
        var path=net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE;
        var constant=PathAbilityDesign.Node.module("constant",SrpsAbilityNodes.CONSTANT,0,0);
        check(constant.kind().configurable() && !constant.kind().discrete(),"Constant has its own numeric slider");
        for(int value=1;value<=20;value++) {
            var node=constant.withPreset(value-1);
            near(value,node.setting(),"Constant output");
            near(2+(value-1)*.5,node.cost(),"Constant charges half a point per increment");
            for(var status:PathNodeAffinities.Status.values())try(var ignored=PathNodeAffinities.register(path,"constant-check",status,n -> n.kind()==constant.kind())) {
                near((value-1)*.5,node.cost(path)-constant.cost(path),"Constant surcharge is independent of affinity");
            }catch(Exception error) {throw new AssertionError(error);}
            var heal=PathAbilityDesign.Node.module("heal",SrpsAbilityNodes.HEAL,0,0);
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
        double[] actionExtra={0,0,0,0,0,.5,1.3,2.58,4.63,7.9};
        for(var kind:PathAbilityDesign.Kind.availableTypes())if(kind.terminal()) {
            var initial=PathAbilityDesign.Node.module("action",kind,0,0);
            if(initial.actionTier()==0)continue;
            check(initial.actionTier()==5 && initial.setting()==1,"Action starts at 100 percent");
            check(initial.initialTarget()==(kind==SrpsAbilityNodes.HARM?SrpsAbilityNodes.OTHER:SrpsAbilityNodes.SELF),"Action initial target");
            near(kind==SrpsAbilityNodes.SUPPORT?2:1,initial.actionValue(null),"Missing input uses initial number");
            near(0,initial.actionValue(0.0),"Explicit zero overrides initial number");
            for(int tier=1;tier<=10;tier++) {
                var node=initial.withActionTier(tier);
                near(tier/5.0,node.setting(),"Ten tiers reach 200 percent");
                near(3*tier/5.0,node.actionValue(3.0),"Input overrides initial number before scaling");
                near(initial.defaultCost()*Math.clamp(tier/5.0,.5,1)+actionExtra[tier-1],node.cost(),"Shared exponential action surcharge keeps low tiers unchanged");
                for(var status:PathNodeAffinities.Status.values())try(var ignored=PathNodeAffinities.register(path,"action-check",status,n -> n.kind()==kind)) {
                    double difference=node.cost(path)-initial.cost(path);
                    near(node.cost()-initial.cost(),difference,"Affinity does not multiply action refunds or tier surcharge");
                }catch(Exception error) {throw new AssertionError(error);}
                var direction=PathAbilityDesign.Node.module("direction",SrpsAbilityNodes.DIRECTION,0,0).withPreset(1);
                PathAbilityDesign.Graph.validateRoute(kind==SrpsAbilityNodes.MOTION?List.of(direction,node):List.of(node));
                var graph=new PathAbilityDesign.Graph(List.of(node),List.of());
                var snapshot=new PathAbilityPresets.Snapshot(graph,Collections.nCopies(5,PathAbilityRule.DEFAULT));
                check(PathAbilityPresets.unshare(path,PathAbilityPresets.share(path,snapshot)).equals(snapshot),"Every action tier survives sharing");
            }
        }
        var ratio=PathAbilityDesign.Node.module("ratio",SrpsAbilityNodes.RATIO,0,0);
        double[] ratioCosts={10,12.15,14.39,16.77,19.39,22.37};
        for(int i=0;i<ratioCosts.length;i++)near(ratioCosts[i],ratio.withPreset(1500+i*100).cost(),"Ratio gains a lighter surcharge above 100 percent");
        double previous=0;
        for(int preset=1000;preset<=2000;preset++) {
            var node=ratio.withPreset(preset);double base=2*Math.max(.5,node.setting()/.2);
            check(node.cost()>=previous,"Ratio cost never falls as strength increases");previous=node.cost();
            if(node.setting()<=1)near(Math.round(base*100)/100.0,node.cost(),"Ratio at or below 100 percent retains its cost");
            else check(node.cost()+1e-8>=base,"Amplification never becomes cheaper than the old curve");
        }
        near(28.37,ratio.withPreset(2000).cost(path),"Ratio surcharge is not multiplied by affinity");
        var motion=PathAbilityDesign.Node.module("motion",SrpsAbilityNodes.MOTION,0,0);
        var direction=PathAbilityDesign.Node.module("direction",SrpsAbilityNodes.DIRECTION,0,0);
        var read=PathAbilityDesign.Node.module("read",SrpsAbilityNodes.READ,0,0);
        double maximumAction=motion.withActionTier(10).cost(path)+direction.cost(path)+read.cost(path)+ratio.cost(path);
        double combined=motion.withActionTier(7).cost(path)+direction.cost(path)+read.cost(path)+ratio.withPreset(1700).cost(path);
        check(maximumAction<30 && combined<30,"Full-strength motion and combined 140 percent builds fit a default mature interface");
        check(motion.withActionTier(6).cost(path)+direction.cost(path)+read.cost(path)+ratio.cost(path)<=12,"First amplified tier remains affordable on the initial interface");
        duplicateActionChecks();
        var report=Map.of("sixtySecondEnvelopes",simulations);
        try {
            var target=Path.of("build/reports/ability-balance/balance.json");Files.createDirectories(target.getParent());
            Files.writeString(target,new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(report));
        }catch(java.io.IOException error) {throw new AssertionError("Could not write balance report",error);}
        System.out.println("Ability balance checks passed: independent node cooldowns and uncapped outputs.");
    }
    private static void duplicateActionChecks() {
        var path=net.luoshu.srps.neoforge.registry.SrpsPaths.TRAILBLAZE;
        for(var kind:PathAbilityDesign.Kind.availableTypes())if(kind.terminal()) {
            var first=PathAbilityDesign.Node.module("first",kind,0,0);
            var second=first.relocated("second",100,0);
            if(first.actionTier()>0)second=second.withActionTier(10);
            if(kind==SrpsAbilityNodes.MOTION)second=second.withMotion(1,10);
            var third=first.relocated("third",200,0);
            if(first.actionTier()>0)third=third.withActionTier(1);
            var nodes=List.of(first,second,third);
            var edges=List.of(new PathAbilityDesign.Edge("root.0","first"),new PathAbilityDesign.Edge("root.1","second"),new PathAbilityDesign.Edge("root.1","third"));
            var graph=new PathAbilityDesign.Graph(nodes,edges);
            near(first.cost(path),PathAbilityCircuits.nodeCost(graph,path,first),"First action retains its fee");
            near(Math.round(second.cost(path)*1.5*100)/100.0,PathAbilityCircuits.nodeCost(graph,path,second),"Second action multiplies the full configured fee including affinity");
            near(third.cost(path)*2,PathAbilityCircuits.nodeCost(graph,path,third),"Third action doubles its own discounted fee");
            near(2.5,PathAbilityCircuits.duplicateMultiplier(graph,first.relocated("preview",0,0)),"New action preview includes every existing copy");
            near(1.5,PathAbilityCircuits.duplicateMultiplier(graph,first.actionTier()>0?second.withActionTier(6):second),"Editing strength retains insertion order");
            near(first.cost(path),PathAbilityCircuits.descendantsCost(graph,path,"root.0"),"Adding later copies does not reprice the first interface");
            near(PathAbilityCircuits.nodeCost(graph,path,second)+PathAbilityCircuits.nodeCost(graph,path,third),PathAbilityCircuits.descendantsCost(graph,path,"root.1"),"Duplicate count spans interfaces");
            var reordered=new PathAbilityDesign.Graph(nodes,edges.reversed());
            near(PathAbilityCircuits.descendantsCost(graph,path,"root.1"),PathAbilityCircuits.descendantsCost(reordered,path,"root.1"),"Edge order cannot change duplicate prices");
            var removed=new PathAbilityDesign.Graph(List.of(second,third),edges.subList(1,3));
            near(second.cost(path),PathAbilityCircuits.nodeCost(removed,path,second),"Removing the first copy restores the next copy to original price");
            near(1.5,PathAbilityCircuits.duplicateMultiplier(removed,third),"Deletion recalculates following copies");
            var moved=new PathAbilityDesign.Graph(nodes.stream().map(n -> n.relocated(n.id(),n.x()+10,20)).toList(),edges);
            near(PathAbilityCircuits.nodeCost(graph,path,second),PathAbilityCircuits.nodeCost(moved,path,second),"Moving nodes does not reorder their fees");
            var data=PathAbilityDesign.Graph.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE,graph).getOrThrow();
            var restored=PathAbilityDesign.Graph.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,data).getOrThrow();
            near(PathAbilityCircuits.nodeCost(graph,path,third),PathAbilityCircuits.nodeCost(restored,path,third),"Stored node order retains duplicate fees");
        }
        var heal=PathAbilityDesign.Node.module("heal",SrpsAbilityNodes.HEAL,0,0);
        var support=PathAbilityDesign.Node.module("support",SrpsAbilityNodes.SUPPORT,0,0);
        var ratio=PathAbilityDesign.Node.module("ratio",SrpsAbilityNodes.RATIO,0,0);
        var mixed=new PathAbilityDesign.Graph(List.of(heal,support,ratio,ratio.relocated("ratio2",0,0)),List.of());
        near(1,PathAbilityCircuits.duplicateMultiplier(mixed,support),"Different action kinds do not share a penalty");
        near(1,PathAbilityCircuits.duplicateMultiplier(mixed,ratio.relocated("ratio3",0,0)),"Parameter nodes have no duplicate penalty");
        var shared=new PathAbilityDesign.Graph(List.of(heal,support,support.relocated("support2",0,0)),List.of(
            new PathAbilityDesign.Edge("root.0","heal"),new PathAbilityDesign.Edge("heal","support"),new PathAbilityDesign.Edge("heal","support2")));
        near(heal.cost(path)+support.cost(path)*2.5,PathAbilityCircuits.descendantsCost(shared,path,"root.0"),"Shared prefix is charged once and support copies are penalized");
    }
    private static double window(double[] values,int size) {
        double sum=0,max=0;for(int i=0;i<values.length;i++) {sum+=values[i];if(i>=size)sum-=values[i-size];max=Math.max(max,sum);}return max;
    }
    private static void near(double expected,double actual,String message) {check(Math.abs(expected-actual)<1e-7,message+": "+actual);}
    private static void check(boolean passed,String message) {if(!passed)throw new AssertionError(message);}
}
