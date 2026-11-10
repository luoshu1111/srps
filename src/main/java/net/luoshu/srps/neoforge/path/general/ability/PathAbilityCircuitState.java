package net.luoshu.srps.neoforge.path.general.ability;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.luoshu.srps.neoforge.path.general.PathType;

// 按图节点保存积蓄与计数，全部即时动作共用玩家输出预算。
public final class PathAbilityCircuitState {
    public record Charge(double amount,long expires) {}
    private record Emission(long time,double amount) {
        private static final Codec<Emission> CODEC=RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("time").forGetter(Emission::time),
            Codec.doubleRange(0,4).fieldOf("amount").forGetter(Emission::amount)).apply(i,Emission::new));
    }
    public static final Codec<PathAbilityCircuitState> CODEC=RecordCodecBuilder.create(i -> i.group(
        Codec.LONG.optionalFieldOf("next_use",Long.MIN_VALUE).forGetter(s -> s.nextUse),
        Emission.CODEC.sizeLimitedListOf(512).optionalFieldOf("spent",List.of()).forGetter(s -> List.copyOf(s.emissions)),
        Emission.CODEC.sizeLimitedListOf(512).optionalFieldOf("received",List.of()).forGetter(s -> List.copyOf(s.received))
    ).apply(i,PathAbilityCircuitState::restore));
    private final Map<String,Charge> charges=new HashMap<>();
    private final Map<String,Integer> counts=new HashMap<>();
    private final Deque<Emission> emissions=new ArrayDeque<>();
    private final Deque<Emission> received=new ArrayDeque<>();
    private PathType path;
    private long nextUse=Long.MIN_VALUE;
    private String status="等待触发";
    private PathAbilityDesign.Graph compiledGraph;
    private int compiledSlots=-1;
    private List<PathAbilityDesign.Route> routes=List.of();
    public List<PathAbilityDesign.Route> routes(PathAbilityDesign.Graph graph,int slots) {
        if(compiledSlots!=slots || !graph.equals(compiledGraph)) {var compiled=graph.compile(slots);compiledGraph=graph;compiledSlots=slots;routes=compiled;}
        return routes;
    }
    public void activate(PathType active) {if(path!=active) {path=active;clear();}}
    public void clear() {charges.clear();counts.clear();status="等待触发";}
    public void clearPath(PathType changed) {if(path==changed)clear();}
    public double accumulate(String id,double input,long now) {
        return accumulate(id,input,now,2);
    }
    public double accumulate(String id,double input,long now,double capacity) {
        var previous=charges.get(id);double amount=Math.min(capacity,(previous!=null && previous.expires()>now?previous.amount():0)+input);
        charges.put(id,new Charge(amount,now+200));return amount;
    }
    public boolean count(String id) {return count(id,3);}
    public boolean count(String id,int needed) {int count=counts.getOrDefault(id,0)+1;counts.put(id,count%needed);return count%needed==0;}
    public void consume(String id) {charges.remove(id);}
    public void consume(String id,double amount) {
        var previous=charges.get(id);if(previous==null)return;
        double left=Math.max(0,previous.amount()-amount);
        if(left<1e-8)charges.remove(id);else charges.put(id,new Charge(left,previous.expires()));
    }
    public double charge(String id,long now) {var c=charges.get(id);return c!=null && c.expires()>now?c.amount():0;}
    public double allowance(long now) {
        while(!emissions.isEmpty() && emissions.peekFirst().time()<=now-100)emissions.removeFirst();
        return now<nextUse?0:Math.max(0,4-emissions.stream().mapToDouble(Emission::amount).sum());
    }
    public void reserve(long now,double amount) {emissions.addLast(new Emission(now,amount));nextUse=now+20;}
    private static PathAbilityCircuitState restore(long next,List<Emission> spent,List<Emission> received) {
        var state=new PathAbilityCircuitState();state.nextUse=next;state.emissions.addAll(spent);state.received.addAll(received);return state;
    }
    private static double remaining(Deque<Emission> entries,long now,double maximum) {
        entries.removeIf(e -> e.time()<=now-100);return Math.max(0,maximum-entries.stream().mapToDouble(Emission::amount).sum());
    }
    public double receivable(long now) {return remaining(received,now,4);}
    public void receive(long now,double amount) {received.addLast(new Emission(now,amount));}
    public void status(String message) {status=message;}
    public String status() {return status;}
}
