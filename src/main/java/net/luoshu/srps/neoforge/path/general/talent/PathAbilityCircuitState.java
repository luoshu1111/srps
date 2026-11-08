package net.luoshu.srps.neoforge.path.general.talent;

import java.util.*;
import net.luoshu.srps.neoforge.path.general.PathType;

// 按图节点保存积蓄与计数，全部即时动作共用玩家输出预算。
public final class PathAbilityCircuitState {
    public record Charge(double amount,long expires) {}
    private record Emission(long time,double amount) {}
    private final Map<String,Charge> charges=new HashMap<>();
    private final Map<String,Integer> counts=new HashMap<>();
    private final Map<String,Long> windows=new HashMap<>();
    private final Deque<Emission> emissions=new ArrayDeque<>();
    private PathType path;
    private long nextUse=Long.MIN_VALUE;
    private PathAbilityDesign.Graph compiledGraph;
    private int compiledSlots=-1;
    private List<PathAbilityDesign.Route> routes=List.of();
    public List<PathAbilityDesign.Route> routes(PathAbilityDesign.Graph graph,int slots) {
        if(compiledSlots!=slots || !graph.equals(compiledGraph)) {var compiled=graph.compile(slots);compiledGraph=graph;compiledSlots=slots;routes=compiled;}
        return routes;
    }
    public void activate(PathType active) {if(path!=active) {path=active;clear();}}
    public void clear() {charges.clear();counts.clear();windows.clear();}
    public void clearPath(PathType changed) {if(path==changed)clear();}
    public double accumulate(String id,double input,long now) {
        var previous=charges.get(id);double amount=Math.min(2,(previous!=null && previous.expires()>now?previous.amount():0)+input);
        charges.put(id,new Charge(amount,now+200));return amount;
    }
    public boolean count(String id) {int count=counts.getOrDefault(id,0)+1;counts.put(id,count%3);return count%3==0;}
    public void consume(String id) {charges.remove(id);}
    public void activateEffect(String id,long until) {windows.put(id,until);}
    public boolean active(String id,long now) {return windows.getOrDefault(id,0L)>now;}
    public double allowance(long now) {
        while(!emissions.isEmpty() && emissions.peekFirst().time()<=now-100)emissions.removeFirst();
        return now<nextUse?0:Math.max(0,4-emissions.stream().mapToDouble(Emission::amount).sum());
    }
    public void reserve(long now,double amount) {emissions.addLast(new Emission(now,amount));nextUse=now+20;}
}
