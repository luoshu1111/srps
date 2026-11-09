package net.luoshu.srps.neoforge.path.general.talent;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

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
        Codec.LONG.optionalFieldOf("next_supply",Long.MIN_VALUE).forGetter(s -> s.nextSupply),
        Emission.CODEC.sizeLimitedListOf(512).optionalFieldOf("supply",List.of()).forGetter(s -> List.copyOf(s.supplies)),
        Emission.CODEC.sizeLimitedListOf(512).optionalFieldOf("received",List.of()).forGetter(s -> List.copyOf(s.received)),
        Emission.CODEC.sizeLimitedListOf(512).optionalFieldOf("repaired",List.of()).forGetter(s -> List.copyOf(s.repaired)),
        Emission.CODEC.sizeLimitedListOf(512).optionalFieldOf("food",List.of()).forGetter(s -> List.copyOf(s.food)),
        Codec.LONG.optionalFieldOf("next_phase",Long.MIN_VALUE).forGetter(s -> s.nextPhase),
        Codec.LONG.optionalFieldOf("next_leap",Long.MIN_VALUE).forGetter(s -> s.nextLeap),
        Codec.LONG.optionalFieldOf("next_traversal",Long.MIN_VALUE).forGetter(s -> s.nextTraversal),
        Codec.BOOL.optionalFieldOf("air_dash_used",false).forGetter(s -> s.airDashUsed)
    ).apply(i,PathAbilityCircuitState::restore));
    private final Map<String,Charge> charges=new HashMap<>();
    private final Map<String,Integer> counts=new HashMap<>();
    private final Map<String,Long> windows=new HashMap<>();
    private final Map<String,Double> strengths=new HashMap<>(),distances=new HashMap<>();
    private final Map<String,Long> intervals=new HashMap<>();
    private final Deque<Emission> emissions=new ArrayDeque<>();
    private final Deque<Emission> supplies=new ArrayDeque<>(),received=new ArrayDeque<>();
    private final Deque<Emission> repaired=new ArrayDeque<>(),food=new ArrayDeque<>();
    private PathType path;
    private long nextUse=Long.MIN_VALUE;
    private long nextSupply=Long.MIN_VALUE;
    private long nextPhase=Long.MIN_VALUE,nextLeap=Long.MIN_VALUE,nextTraversal=Long.MIN_VALUE;
    private boolean airDashUsed;
    private long climbUntil=Long.MIN_VALUE;
    private Vec3 lastPosition;
    private net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> lastDimension;
    private double distance,walkDistance,swimDistance;
    private Vec3 travelMotion=Vec3.ZERO;
    private String status="等待触发";
    private PathAbilityDesign.Graph compiledGraph;
    private int compiledSlots=-1;
    private List<PathAbilityDesign.Route> routes=List.of();
    public List<PathAbilityDesign.Route> routes(PathAbilityDesign.Graph graph,int slots) {
        if(compiledSlots!=slots || !graph.equals(compiledGraph)) {var compiled=graph.compile(slots);compiledGraph=graph;compiledSlots=slots;routes=compiled;}
        return routes;
    }
    public void activate(PathType active) {if(path!=active) {path=active;clear();}}
    public void clear() {climbUntil=Long.MIN_VALUE;charges.clear();counts.clear();windows.clear();strengths.clear();intervals.clear();distances.clear();lastPosition=null;distance=0;walkDistance=0;swimDistance=0;travelMotion=Vec3.ZERO;status="等待触发";}
    public void clearPath(PathType changed) {if(path==changed)clear();}
    public double accumulate(String id,double input,long now) {
        return accumulate(id,input,now,2);
    }
    public double accumulate(String id,double input,long now,double capacity) {
        var previous=charges.get(id);double amount=Math.min(2,(previous!=null && previous.expires()>now?previous.amount():0)+input);
        amount=Math.min(capacity,amount);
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
    public void activateEffect(String id,long until) {windows.put(id,until);}
    public void activateEffect(String id,long until,double strength) {activateEffect(id,until);strengths.put(id,Math.clamp(strength,0,1));}
    public double strength(String id) {return strengths.getOrDefault(id,1.0);}
    public boolean active(String id,long now) {return windows.getOrDefault(id,0L)>now;}
    public double allowance(long now) {
        while(!emissions.isEmpty() && emissions.peekFirst().time()<=now-100)emissions.removeFirst();
        return now<nextUse?0:Math.max(0,4-emissions.stream().mapToDouble(Emission::amount).sum());
    }
    public void reserve(long now,double amount) {emissions.addLast(new Emission(now,amount));nextUse=now+20;}
    private static PathAbilityCircuitState restore(long next,List<Emission> spent,long supplyNext,List<Emission> supply,List<Emission> received,List<Emission> repaired,List<Emission> food,long nextPhase,long nextLeap,long nextTraversal,boolean airDashUsed) {
        var state=new PathAbilityCircuitState();state.nextUse=next;state.emissions.addAll(spent);state.nextSupply=supplyNext;
        state.supplies.addAll(supply);state.received.addAll(received);state.repaired.addAll(repaired);state.food.addAll(food);state.nextPhase=nextPhase;state.nextLeap=nextLeap;state.nextTraversal=nextTraversal;state.airDashUsed=airDashUsed;return state;
    }
    private static double remaining(Deque<Emission> entries,long now,double maximum) {
        entries.removeIf(e -> e.time()<=now-100);return Math.max(0,maximum-entries.stream().mapToDouble(Emission::amount).sum());
    }
    public double supply(long now) {
        if(now<nextSupply)return 0;
        double amount=Math.min(.5,remaining(supplies,now,2));
        if(amount>0) {supplies.addLast(new Emission(now,amount));nextSupply=now+20;}
        return amount;
    }
    public double receivable(long now) {return remaining(received,now,4);}
    public void receive(long now,double amount) {received.addLast(new Emission(now,amount));}
    public double repairAllowance(long now) {return remaining(repaired,now,5);}
    public void repaired(long now,double amount) {repaired.addLast(new Emission(now,amount));}
    public double foodAllowance(long now) {return remaining(food,now,2);}
    public void feed(long now,double amount) {food.addLast(new Emission(now,amount));}
    public void climbInput(boolean held,long now) {climbUntil=held?now+10:Long.MIN_VALUE;}
    public boolean climbHeld(long now) {return now<climbUntil;}
    public boolean canAirDash() {return !airDashUsed;}
    public void airDashed() {airDashUsed=true;}
    public void landed() {airDashUsed=false;}
    public boolean canLeap(long now) {return now>=nextLeap;}
    public void leaped(long now) {nextLeap=now+20;}
    public boolean canTraverse(long now) {return now>=nextTraversal;}
    public void traversed(long now,int duration) {nextTraversal=now+duration;}
    public boolean canPhase(long now) {return now>=nextPhase;}
    public void phased(long now) {nextPhase=now+20;}
    public boolean interval(String key,long now) {
        return interval(key,now,20);
    }
    public boolean interval(String key,long now,long duration) {
        if(now<intervals.getOrDefault(key,Long.MIN_VALUE))return false;intervals.put(key,now+duration);return true;
    }
    public void trackMovement(ServerPlayer player) {
        var position=player.position();travelMotion=Vec3.ZERO;
        if(lastPosition!=null && player.level().dimension()==lastDimension && !player.isPassenger() && !player.getAbilities().flying && !player.isFallFlying()) {
            var delta=position.subtract(lastPosition);
            if(delta.horizontalDistance()<=2.5 && Math.abs(delta.y)<=1.5) {
                travelMotion=delta;
                if(player.isInWater())swimDistance+=delta.length();
                else if(player.onGround())walkDistance+=delta.horizontalDistance();
            }
        }
        if(lastPosition!=null && player.level().dimension()==lastDimension && player.isSprinting() && !player.isPassenger()) {
            double moved=position.subtract(lastPosition).horizontalDistance();
            if(moved<=2.5 && Math.abs(position.y-lastPosition.y)<=1.5)distance+=Math.sqrt(Math.pow(position.x-lastPosition.x,2)+Math.pow(position.z-lastPosition.z,2));
        }
        lastPosition=position;lastDimension=player.level().dimension();
    }
    public Vec3 travelMotion() {return travelMotion;}
    public void resetTravelSample() {lastPosition=null;travelMotion=Vec3.ZERO;}
    public boolean travelled(String key,boolean swim,double needed) {
        double total=swim?swimDistance:walkDistance,previous=distances.getOrDefault(key,0.0);
        if(total-previous<needed)return false;distances.put(key,total);return true;
    }
    public boolean moved(String key) {
        return moved(key,10);
    }
    public boolean moved(String key,double needed) {
        double previous=distances.getOrDefault(key,0.0);
        if(distance-previous<needed)return false;distances.put(key,distance);return true;
    }
    public void status(String message) {status=message;}
    public String status() {return status;}
}
