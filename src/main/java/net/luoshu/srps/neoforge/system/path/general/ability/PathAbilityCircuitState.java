package net.luoshu.srps.neoforge.system.path.general.ability;

import com.mojang.serialization.Codec;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;

// 按图节点保存积蓄与计数，并按节点独立记录动作冷却。
public final class PathAbilityCircuitState {
    public record Charge(double amount,long expires) {}
    public static final Codec<PathAbilityCircuitState> CODEC=Codec.unboundedMap(Codec.STRING,Codec.LONG).xmap(PathAbilityCircuitState::restore,s -> Map.copyOf(s.cooldowns));
    private final Map<String,Long> cooldowns=new HashMap<>();
    private final Map<String,Charge> charges=new HashMap<>();
    private final Map<String,Integer> counts=new HashMap<>();
    private PathType path;
    private String status="等待触发";
    private PathAbilityDesign.Graph compiledGraph;
    private int compiledSlots=-1;
    private List<PathAbilityDesign.Route> routes=List.of();
    private PathAbilityDesign.Graph validatedGraph;
    private PathAbilitySourceConfig validatedSources;
    private int validatedSlots=-1;
    public void validate(net.minecraft.server.level.ServerPlayer player,PathType active,PathAbilityDesign.Graph graph) {
        var sources=player.getData(net.luoshu.srps.neoforge.registry.SrpsPathData.ABILITY_SOURCES);
        int slots=PathInterfaceGrowth.slotCount(player,active);
        if(!graph.equals(validatedGraph) || !sources.equals(validatedSources) || slots!=validatedSlots) {
            PathAbilityCircuits.validate(player,active,graph);
            validatedGraph=graph;validatedSources=sources;validatedSlots=slots;
        }
    }
    public boolean ready(String node,long now) {return now>=Math.max(cooldowns.getOrDefault(key(node),Long.MIN_VALUE),cooldowns.getOrDefault(node,Long.MIN_VALUE));}
    public void cooldown(String node,long now) {cooldowns.put(key(node),now+20);}
    public List<PathAbilityDesign.Route> routes(PathAbilityDesign.Graph graph,int slots) {
        if(compiledSlots!=slots || !graph.equals(compiledGraph)) {var compiled=graph.compile(slots);compiledGraph=graph;compiledSlots=slots;routes=compiled;}
        return routes;
    }
    public void activate(PathType active) {if(path!=active) {path=active;validatedGraph=null;}}
    public void clear() {charges.clear();counts.clear();status="等待触发";}
    public void clearPath(PathType changed) {
        String prefix=changed.getSerializedName()+":";
        charges.keySet().removeIf(id -> id.startsWith(prefix));
        counts.keySet().removeIf(id -> id.startsWith(prefix));
        if(path==changed) {validatedGraph=null;status="等待触发";}
    }
    private String key(String id) {return path==null?id:path.getSerializedName()+":"+id;}
    public double accumulate(String id,double input,long now) {
        return accumulate(id,input,now,2);
    }
    public double accumulate(String id,double input,long now,double capacity) {
        var previous=charges.get(key(id));double amount=(previous!=null && previous.expires()>now?previous.amount():0)+input;
        charges.put(key(id),new Charge(amount,now+200));return amount;
    }
    public boolean count(String id) {return count(id,3);}
    public boolean count(String id,int needed) {int count=counts.getOrDefault(key(id),0)+1;counts.put(key(id),count%needed);return count%needed==0;}
    public void consume(String id) {charges.remove(key(id));}
    public void consume(String id,double amount) {
        var previous=charges.get(key(id));if(previous==null)return;
        double left=Math.max(0,previous.amount()-amount);
        if(left<1e-8)charges.remove(key(id));else charges.put(key(id),new Charge(left,previous.expires()));
    }
    public double charge(String id,long now) {var c=charges.get(key(id));return c!=null && c.expires()>now?c.amount():0;}
    private static PathAbilityCircuitState restore(Map<String,Long> cooldowns) {
        var state=new PathAbilityCircuitState();state.cooldowns.putAll(cooldowns);return state;
    }
    public void status(String message) {status=message;}
    public String status() {return status;}
}
