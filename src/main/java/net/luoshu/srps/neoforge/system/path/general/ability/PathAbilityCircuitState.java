package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.Codec;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.content.BoxSelection;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

public final class PathAbilityCircuitState {
    public record Charge(double amount,long expires) {}
    public static final Codec<PathAbilityCircuitState> CODEC=Codec.unboundedMap(Codec.STRING,Codec.LONG).xmap(PathAbilityCircuitState::restore,s -> Map.copyOf(s.cooldowns));
    private final Map<String,Long> cooldowns=new HashMap<>();
    private final Map<String,Charge> charges=new HashMap<>();
    private record BoxKey(PathType path,int root,String node,ResourceKey<Level> dimension) {}
    private final Map<BoxKey,BoxSelection> selections=new HashMap<>();
    private long activation;
    long nextActivation() {return ++activation;}
    BoxSelection selection(int root,String node,ResourceKey<Level> dimension) {
        return selections.computeIfAbsent(new BoxKey(path,root,node,dimension),key -> new BoxSelection());
    }
    List<BoxSelection> previousSelections(int root,String producer,long activation,ResourceKey<Level> dimension) {
        if(selections.isEmpty())return List.of();
        return selections.entrySet().stream().filter(entry -> {
            var key=entry.getKey();
            return key.path==path && key.root==root && key.dimension.equals(dimension) && entry.getValue().matches(producer,activation);
        }).map(Map.Entry::getValue).toList();
    }
    public BoxSelection selected(PathType path,int root,String node,ResourceKey<Level> dimension) {
        return selections.get(new BoxKey(path,root,node,dimension));
    }
    private final Map<String,Integer> counts=new HashMap<>();
    private record Pending(PathType path,int root,long due,Runnable resume,Runnable cancel,boolean sourceCooldown) {}
    private final List<Pending> pending=new ArrayList<>();
    private final Map<String,Long> sourceCooldowns=new HashMap<>();
    private PathType path;
    private Component status=Texts.component("srps.wait_trigger_node.text_8");
    private PathAbilityDesign.Graph compiledGraph;
    private int compiledSlots=-1;
    private List<PathAbilityDesign.Route> routes=List.of();
    private PathAbilityDesign.Graph validatedGraph;
    private PathAbilitySourceConfig validatedSources;
    private int validatedSlots=-1;
    public void validate(ServerPlayer player,PathType active,PathAbilityDesign.Graph graph) {
        var sources=player.getData(SrpsPathData.ABILITY_SOURCES);
        int slots=PathInterfaceGrowth.slotCount(player,active);
        if(!graph.equals(validatedGraph) || !sources.equals(validatedSources) || slots!=validatedSlots) {
            PathAbilityCircuits.validate(player,active,graph);
            validatedGraph=graph;validatedSources=sources;validatedSlots=slots;
        }
    }
    public boolean ready(String node,long now) {return now>=Math.max(cooldowns.getOrDefault(key(node),Long.MIN_VALUE),cooldowns.getOrDefault(node,Long.MIN_VALUE));}
    public void cooldown(String node,long now) {cooldown(node,now,20);}
    public void cooldown(String node,long now,int ticks) {
        if(ticks<=0)throw Texts.error("srps.path_ability_circuit_state.text_2");
        cooldowns.put(key(node),Math.addExact(now,ticks));
    }
    public List<PathAbilityDesign.Route> routes(PathAbilityDesign.Graph graph,int slots) {
        if(compiledSlots!=slots || !graph.equals(compiledGraph)) {var compiled=graph.compile(slots);compiledGraph=graph;compiledSlots=slots;routes=compiled;}
        return routes;
    }
    public void activate(PathType active) {if(path!=active) {path=active;validatedGraph=null;}}
    public void clear() {
        selections.clear();charges.clear();counts.clear();var canceled=List.copyOf(pending);pending.clear();
        canceled.forEach(task -> task.cancel().run());sourceCooldowns.clear();status=Texts.component("srps.wait_trigger_node.text_8");
    }
    public void clearPath(PathType changed) {
        selections.keySet().removeIf(key -> key.path==changed);
        String prefix=changed.getSerializedName()+":";
        charges.keySet().removeIf(id -> id.startsWith(prefix));
        counts.keySet().removeIf(id -> id.startsWith(prefix));
        var canceled=pending.stream().filter(task -> task.path()==changed).toList();pending.removeAll(canceled);
        canceled.forEach(task -> task.cancel().run());
        sourceCooldowns.keySet().removeIf(id -> id.startsWith(prefix));
        if(path==changed) {validatedGraph=null;status=Texts.component("srps.wait_trigger_node.text_8");}
    }
    private String key(String id) {return path==null?id:path.getSerializedName()+":"+id;}
    public boolean sourceReady(PathType path,int root,long now) {
        return now>=sourceCooldowns.getOrDefault(path.getSerializedName()+":"+root,Long.MIN_VALUE);
    }
    public boolean defer(PathType path,int root,long due,Runnable resume) {
        return defer(path,root,due,resume,() -> {});
    }
    public boolean defer(PathType path,int root,long due,Runnable resume,Runnable cancel) {
        return defer(path,root,due,resume,cancel,true);
    }
    boolean defer(PathType path,int root,long due,Runnable resume,Runnable cancel,boolean sourceCooldown) {
        if(pending.size()>=128) {status("srps.path_ability_circuit_state.text_1");return false;}
        pending.add(new Pending(path,root,due,resume,cancel,sourceCooldown));return true;
    }
    private int continuations;
    void retainContinuation() {continuations++;}
    void releaseContinuation() {continuations--;}
    public boolean hasPending() {return continuations>0 || !pending.isEmpty();}
    public void resume(long now) {
        var due=pending.stream().filter(task -> task.due()<=now).toList();
        for(var task:due) {
            if(!pending.remove(task))continue;
            activate(task.path());
            if(task.sourceCooldown())sourceCooldowns.merge(task.path().getSerializedName()+":"+task.root(),now+20,Math::max);
            task.resume().run();
        }
        sourceCooldowns.values().removeIf(until -> until<=now);
    }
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
    public void status(String key) {status=Texts.component(key);}
    public void status(Component message) {status=message;}
    public Component status() {return status;}
}
