package net.luoshu.srps.neoforge.path.general.talent;

import java.util.*;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.*;

// 依图执行共享上下文，原属性效果和数值动作都由实际连线驱动。
@EventBusSubscriber(modid="srps")
public final class PathAbilityExecutor {
    private record Context(double value,List<LivingEntity> targets,List<String> stores) {}
    private record Execution(LivingEntity target,double maximum) {}
    private static final class Budget {double remaining;Budget(double remaining) {this.remaining=remaining;}}
    private static final ThreadLocal<Execution> EXECUTION=new ThreadLocal<>();
    private PathAbilityExecutor() {}
    public static void signal(ServerPlayer player,PathType only,PathAbilityRule.Trigger trigger,LivingEntity other,double actual) {
        if(ExclusiveTalents.isSecondary())return;
        var path=PathData.get(player).selection().primary().orElse(null);
        if(path==null || only!=null && only!=path || !PathDetectorTalents.eligible(player,path) || !PathAbilityCircuits.managed(player,path))return;
        var state=player.getData(SrpsPathData.CIRCUIT_STATE);state.activate(path);
        List<PathAbilityDesign.Route> routes;
        try {routes=PathAbilityCircuits.routes(player,path);}catch(IllegalArgumentException exception) {state.clear();return;}
        long now=PathRewards.time(player);var memo=new HashMap<String,Optional<Context>>();var budget=new Budget(Math.min(2,state.allowance(now)));
        var branches=new HashMap<Integer,Long>();for(var route:routes)branches.merge(route.root(),1L,Long::sum);
        for(var route:routes) {
            var rule=PathDetectorTalents.slot(player,path,route.root()).rule();
            if(rule.trigger()!=trigger || !rule.matches(player))continue;
            Context context=new Context(actual,List.of(),List.of());
            for(var node:route.steps()) {
                if(node.kind().terminal())break;
                String key=route.root()+"/"+node.id();
                if(!memo.containsKey(key))memo.put(key,Optional.ofNullable(step(player,other,state,key,node,context,now)));
                context=memo.get(key).orElse(null);if(context==null)break;
            }
            if(context==null)continue;
            var output=route.output();
            if(output.kind()==PathAbilityDesign.Kind.AFFIX) {
                state.activateEffect(output.id(),now+PathTalentDurationUpgrades.seconds(player,path)*20L);
            } else emit(player,state,output,context,now,branches.get(route.root()).intValue(),budget);
        }
    }
    private static Context step(ServerPlayer player,LivingEntity other,PathAbilityCircuitState state,String key,PathAbilityDesign.Node node,Context context,long now) {
        double value=context.value();var targets=context.targets();var stores=context.stores();
        switch(node.kind()) {
            case CONDITION -> {if(!node.condition().matches(player))return null;}
            case COUNT -> {if(!state.count(key))return null;}
            case CHANCE -> {if(player.getRandom().nextFloat()>=.2f)return null;}
            case EVENT_VALUE -> {if(!Double.isFinite(value) || value<=0)return null;}
            case RATIO -> value=Math.min(2,value*.2);
            case STORE -> {
                value=state.accumulate(key,value,now);if(value<2-1e-8)return null;
                var copy=new ArrayList<>(stores);copy.add(key);stores=List.copyOf(copy);
            }
            case SELF -> targets=List.of(player);
            case OTHER -> targets=other!=null && other.isAlive() && other.level()==player.level()?List.of(other):List.of();
            case ALLY -> targets=player.getTeam()==null?List.of():player.serverLevel().getEntitiesOfClass(ServerPlayer.class,player.getBoundingBox().inflate(6),
                ally -> ally!=player && ally.isAlive() && !ally.isSpectator() && player.isAlliedTo(ally) && player.distanceToSqr(ally)<=36 && player.hasLineOfSight(ally))
                .stream().sorted(Comparator.comparingDouble(ally -> ally.getHealth()/ally.getMaxHealth())).limit(1).map(ally -> (LivingEntity)ally).toList();
            case ENEMIES -> targets=player.serverLevel().getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(6),
                entity -> entity.isAlive() && entity!=player && (entity==other || entity instanceof Enemy) && !player.isAlliedTo(entity)
                    && !(entity instanceof TamableAnimal pet && pet.isOwnedBy(player)) && player.distanceToSqr(entity)<=36 && player.hasLineOfSight(entity))
                .stream().sorted(Comparator.comparingDouble(player::distanceToSqr)).limit(3).toList();
            default -> throw new IllegalArgumentException("效果不能作为修饰器执行");
        }
        return new Context(value,targets,stores);
    }
    private static void emit(ServerPlayer player,PathAbilityCircuitState state,PathAbilityDesign.Node output,Context context,long now,int branches,Budget budget) {
        var targets=context.targets().stream().filter(target -> target.isAlive() && target.level()==player.level())
            .filter(target -> output.kind()!=PathAbilityDesign.Kind.HARM || target!=player && !player.isAlliedTo(target)
                && (!(target instanceof Player p) || player.canHarmPlayer(p))).toList();
        if(targets.isEmpty())return;
        double total=Math.min(budget.remaining,context.value()/branches);double planned=0;
        var amounts=new ArrayList<Double>();
        for(var target:targets) {
            double amount=total/targets.size();
            if(output.kind()==PathAbilityDesign.Kind.HEAL)amount=Math.min(amount,target.getMaxHealth()-target.getHealth());
            if(output.kind()==PathAbilityDesign.Kind.REPAIR)amount=Math.floor(amount);
            amount=Double.isFinite(amount) && amount>=.01?amount:0;amounts.add(amount);planned+=amount;
        }
        if(planned<.01 || !ExclusiveTalents.spend(player,planned*2))return;
        state.reserve(now,planned);budget.remaining-=planned;double delivered=0;
        for(int i=0;i<targets.size();i++)if(amounts.get(i)>0)delivered+=execute(player,targets.get(i),output.kind(),amounts.get(i));
        if(delivered<planned)PathData.addImaginaryEnergy(player,(planned-delivered)*2);
        boolean consumed=delivered>0;
        if(consumed)for(String id:context.stores())state.consume(id);
    }
    private static double execute(ServerPlayer player,LivingEntity target,PathAbilityDesign.Kind kind,double amount) {
        if(kind==PathAbilityDesign.Kind.REPAIR) {
            int remaining=(int)amount;
            for(var slot:EquipmentSlot.values()) {
                var stack=target.getItemBySlot(slot);
                if(!stack.isDamageableItem() || !stack.isDamaged())continue;
                int repaired=Math.min(remaining,stack.getDamageValue());stack.setDamageValue(stack.getDamageValue()-repaired);remaining-=repaired;
                if(remaining==0)break;
            }
            return amount-remaining;
        }
        var previous=EXECUTION.get();EXECUTION.set(new Execution(target,amount));
        double before=target.getHealth()+(kind==PathAbilityDesign.Kind.HARM?target.getAbsorptionAmount():0);
        try {ExclusiveTalents.secondary(() -> {
            if(kind==PathAbilityDesign.Kind.HARM)target.hurt(player.damageSources().thorns(player),(float)amount);else target.heal((float)amount);
        });}finally {if(previous==null)EXECUTION.remove();else EXECUTION.set(previous);}
        double after=target.getHealth()+(kind==PathAbilityDesign.Kind.HARM?target.getAbsorptionAmount():0);
        return Math.clamp(kind==PathAbilityDesign.Kind.HARM?before-after:after-before,0,amount);
    }
    public static int activeTier(ServerPlayer player,PathType path,AffixType affix) {
        if(!PathDetectorTalents.eligible(player,path))return -1;
        var state=player.getData(SrpsPathData.CIRCUIT_STATE);long now=PathRewards.time(player);
        if(!state.active(PathAbilityDesign.effectId(affix),now))return -1;
        try {
            for(var route:PathAbilityCircuits.routes(player,path))if(route.output().kind()==PathAbilityDesign.Kind.AFFIX && route.output().affix()==affix
                && PathDetectorTalents.slot(player,path,route.root()).rule().matches(player)
                && route.steps().stream().filter(node -> node.kind()==PathAbilityDesign.Kind.CONDITION).allMatch(node -> node.condition().matches(player)))return route.output().tier();
        }catch(IllegalArgumentException exception) {return -1;}
        return -1;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void capHeal(LivingHealEvent event) {
        var execution=EXECUTION.get();if(execution!=null && execution.target()==event.getEntity())event.setAmount((float)Math.min(event.getAmount(),execution.maximum()));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void capDamage(LivingDamageEvent.Pre event) {
        var execution=EXECUTION.get();if(execution!=null && execution.target()==event.getEntity())event.setNewDamage((float)Math.min(event.getNewDamage(),execution.maximum()));
    }
}
