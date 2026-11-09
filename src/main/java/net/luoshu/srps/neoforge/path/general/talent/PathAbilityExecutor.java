package net.luoshu.srps.neoforge.path.general.talent;

import net.luoshu.srps.neoforge.path.trailblaze.TrailblazeNode;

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
    private record Context(double actual,double value,double maximum,double credit,double share,boolean support,double strength,List<LivingEntity> targets,List<String> stores) {
        Context share(double next) {return new Context(actual,value,maximum,share>0?credit*next/share:0,next,support,strength,targets,stores);}
    }
    private record Execution(LivingEntity target,double maximum) {}
    private static final class Budget {double remaining;Double supply;Budget(double remaining) {this.remaining=remaining;}}
    private static final ThreadLocal<Execution> EXECUTION=new ThreadLocal<>();
    private PathAbilityExecutor() {}
    public static void signal(ServerPlayer player,PathType only,PathAbilityRule.Trigger trigger,LivingEntity other,double actual) {
        if(ExclusiveTalents.isSecondary())return;
        var path=PathData.get(player).selection().primary().orElse(null);
        if(path==null || only!=null && only!=path || !PathDetectorTalents.eligible(player,path) || !PathAbilityCircuits.managed(player,path))return;
        var state=player.getData(SrpsPathData.CIRCUIT_STATE);state.activate(path);
        List<PathAbilityDesign.Route> routes;
        try {routes=PathAbilityCircuits.activeRoutes(player,path);}catch(IllegalArgumentException exception) {state.clear();return;}
        long now=PathRewards.time(player);var memo=new HashMap<String,Optional<Context>>();var budget=new Budget(Math.min(2,state.allowance(now)));
        var descendants=new HashMap<String,Integer>();var roots=new HashMap<Integer,Integer>();int numeric=0;
        for(var route:routes)if(route.output().kind()!=PathAbilityDesign.Kind.AFFIX && !route.output().kind().trailblaze() && PathDetectorTalents.slot(player,path,route.root()).rule().trigger()==trigger) {
            numeric++;roots.merge(route.root(),1,Integer::sum);for(var node:route.steps())descendants.merge(node.id(),1,Integer::sum);
        }
        for(var route:routes) {
            var rule=PathDetectorTalents.slot(player,path,route.root()).rule();
            if(rule.trigger()!=trigger || !rule.matches(player))continue;
            Context context=new Context(actual,actual,10,0,numeric==0?0:(double)roots.getOrDefault(route.root(),0)/numeric,false,1,List.of(),List.of());
            for(var node:route.steps()) {
                context=context.share(numeric==0?0:(double)descendants.getOrDefault(node.id(),0)/numeric);
                String key=route.root()+"/"+node.id();
                if(!memo.containsKey(key)) {
                    Context next;
                    if(node.kind()==PathAbilityDesign.Kind.AFFIX) {
                        state.activateEffect(node.id(),now+PathTalentDurationUpgrades.seconds(player,path)*20L,context.strength());state.status("技能已触发");
                        next=new Context(context.actual(),0,10,0,context.share(),false,1,List.of(player),List.of());
                    } else if(node.kind().trailblaze() && node.kind().terminal()) {
                        boolean success=TrailblazeNode.of(node.kind()).execute(player,node);
                        state.status(success?"探索动作已生效":"等待探索条件、冷却或虚数能");
                        next=success?new Context(context.actual(),0,10,0,context.share(),false,1,List.of(player),List.of()):null;
                    } else if(node.kind().terminal()) {
                        double delivered=emit(player,state,node,context,now,budget);
                        next=delivered<=0?null:new Context(context.actual(),delivered,2,0,context.share(),false,1,List.of(),List.of());
                    } else next=step(player,other,state,key,node,context,now,budget);
                    memo.put(key,Optional.ofNullable(next));
                }
                context=memo.get(key).orElse(null);if(context==null)break;
            }
        }
    }
    private static Context step(ServerPlayer player,LivingEntity other,PathAbilityCircuitState state,String key,PathAbilityDesign.Node node,Context context,long now,Budget budget) {
        double value=context.value(),maximum=context.maximum(),credit=context.credit(),strength=context.strength();boolean support=context.support();var targets=context.targets();var stores=context.stores();
        if(node.kind().stateNumber())maximum=1;
        if(node.kind().trailblaze()) {
            var type=TrailblazeNode.of(node.kind());
            if(type.number())value=type.read(player);
            else if(type.category()==2) {
                if(!state.travelled(key,type==TrailblazeNode.TB_SWIM_DISTANCE,node.setting())) {state.status("继续行进，累计"+node.presetLabel());return null;}
            } else if(!type.matches(player)) {state.status("等待"+type.label());return null;}
            return new Context(context.actual(),value,maximum,credit,context.share(),support,strength,targets,stores);
        }
        switch(node.kind()) {
            case CONDITION -> {if(!node.condition().matches(player)) {state.status("等待满足条件");return null;}}
            case COUNT -> {if(!state.count(key,(int)node.setting())) {state.status("次数还不够（每"+node.presetLabel()+"）");return null;}}
            case CHANCE -> {if(player.getRandom().nextFloat()>=node.setting()) {state.status("本次概率未通过");return null;}}
            case INTERVAL -> {if(!state.interval(key,now,(long)node.setting())) {state.status("等待"+node.presetLabel()+"间隔");return null;}}
            case DISTANCE -> {if(!state.moved(key,node.setting())) {state.status("继续疾跑，累计"+node.presetLabel());return null;}}
            case EVENT_VALUE -> {value=context.actual();maximum=10;if(!Double.isFinite(value) || value<=0)return null;}
            case TB_FOOD -> value=player.getFoodData().getFoodLevel()/20.0;
            case HEALTH -> value=player.getHealth()/Math.max(1,player.getMaxHealth());
            case MISSING_HEALTH -> value=1-player.getHealth()/Math.max(1,player.getMaxHealth());
            case ENERGY -> value=PathData.getImaginaryEnergy(player)/Math.max(1,PathData.getMaxImaginaryEnergy(player));
            case TARGET_HEALTH,TARGET_MISSING -> {
                if(targets.isEmpty()) {state.status("没有合适的生物");return null;}
                var target=targets.getFirst();value=target.getHealth()/Math.max(1,target.getMaxHealth());
                if(node.kind()==PathAbilityDesign.Kind.TARGET_MISSING)value=1-value;
            }
            case EQUIPMENT -> {
                value=0;for(var slot:EquipmentSlot.values()) {var stack=player.getItemBySlot(slot);if(stack.isDamageableItem())value=Math.max(value,(double)stack.getDamageValue()/stack.getMaxDamage());}
            }
            case BASE_VALUE -> {
                if(budget.supply==null)budget.supply=state.supply(now);
                value=Math.min(budget.supply,node.setting());maximum=2;credit=value*context.share();support=true;
                if(value<=0) {state.status("基础数字正在恢复");return null;}
            }
            case STRENGTH -> strength=Math.clamp(value/maximum,0,1)*node.setting();
            case BELOW -> {if(value>node.setting()) {state.status("数字高于"+node.presetLabel());return null;}value=0;maximum=10;}
            case ABOVE -> {if(value<node.setting()) {state.status("数字不足"+node.presetLabel());return null;}value=0;maximum=10;}
            case RATIO -> {value=Math.min(2,value*node.setting());maximum=2;credit=value*context.share();}
            case STORE -> {
                value=state.accumulate(key,credit,now,node.setting());maximum=2;credit=value;if(value<node.setting()-1e-8) {state.status("数字还在积攒");return null;}
                var copy=new ArrayList<>(stores);copy.add(key);stores=List.copyOf(copy);
            }
            case SELF -> targets=List.of(player);
            case OTHER -> targets=other!=null && other.isAlive() && other.level()==player.level()?List.of(other):List.of();
            case ALLY -> targets=player.getTeam()==null?List.of():player.serverLevel().getEntitiesOfClass(ServerPlayer.class,player.getBoundingBox().inflate(node.setting()),
                ally -> ally!=player && ally.isAlive() && !ally.isSpectator() && player.isAlliedTo(ally) && player.distanceToSqr(ally)<=node.setting()*node.setting() && player.hasLineOfSight(ally))
                .stream().sorted(Comparator.comparingDouble(ally -> ally.getHealth()/ally.getMaxHealth())).limit(1).map(ally -> (LivingEntity)ally).toList();
            case ENEMIES -> targets=player.serverLevel().getEntitiesOfClass(LivingEntity.class,player.getBoundingBox().inflate(node.setting()),
                entity -> entity.isAlive() && entity!=player && (entity==other || entity instanceof Enemy) && !player.isAlliedTo(entity)
                    && !(entity instanceof TamableAnimal pet && pet.isOwnedBy(player)) && player.distanceToSqr(entity)<=node.setting()*node.setting() && player.hasLineOfSight(entity))
                .stream().sorted(Comparator.comparingDouble(player::distanceToSqr)).limit(3).toList();
            default -> throw new IllegalArgumentException("效果不能作为修饰器执行");
        }
        if(!Double.isFinite(value) || !Double.isFinite(credit) || !Double.isFinite(strength)) {state.status("数字无效，已停止本次效果");return null;}
        return new Context(context.actual(),value,maximum,credit,context.share(),support,strength,targets,stores);
    }
    private static double emit(ServerPlayer player,PathAbilityCircuitState state,PathAbilityDesign.Node output,Context context,long now,Budget budget) {
        var targets=context.targets().stream().filter(target -> target.isAlive() && target.level()==player.level())
            .filter(target -> output.kind()!=PathAbilityDesign.Kind.HARM || target!=player && !player.isAlliedTo(target)
                && (!(target instanceof Player p) || player.canHarmPlayer(p))).toList();
        if(targets.isEmpty()) {state.status("没有合适的生物");return 0;}
        if(output.kind()==PathAbilityDesign.Kind.HARM && context.support())return 0;
        double total=Math.min(budget.remaining,context.credit());double planned=0;
        if(output.kind()==PathAbilityDesign.Kind.REPAIR)total=Math.min(total,state.repairAllowance(now));
        for(String id:context.stores())total=Math.min(total,state.charge(id,now));
        var amounts=new ArrayList<Double>();
        for(var target:targets) {
            double amount=total/targets.size();
            if(output.kind()==PathAbilityDesign.Kind.HEAL)amount=Math.min(amount,target.getMaxHealth()-target.getHealth());
            if(output.kind()==PathAbilityDesign.Kind.HEAL && target instanceof ServerPlayer recipient)amount=Math.min(amount,recipient.getData(SrpsPathData.CIRCUIT_STATE).receivable(now));
            if(output.kind()==PathAbilityDesign.Kind.REPAIR) {
                double missing=0;for(var slot:EquipmentSlot.values()) {var stack=target.getItemBySlot(slot);if(stack.isDamageableItem())missing+=stack.getDamageValue();}
                amount=Math.min(Math.floor(amount),missing);
            }
            amount=Double.isFinite(amount) && amount>=.01?amount:0;amounts.add(amount);planned+=amount;
        }
        if(planned<.01) {state.status(budget.remaining<=0?"等待冷却或费用恢复":output.kind()==PathAbilityDesign.Kind.REPAIR && total>0 && total<1?"数字不足1，先接积攒":"暂时无需恢复");return 0;}
        if(!ExclusiveTalents.spend(player,planned*2)) {state.status("虚数能不足");return 0;}
        state.reserve(now,planned);budget.remaining-=planned;double delivered=0;
        if(output.kind()==PathAbilityDesign.Kind.REPAIR)state.repaired(now,planned);
        for(int i=0;i<targets.size();i++)if(amounts.get(i)>0) {
            var target=targets.get(i);double amount=amounts.get(i);
            if(output.kind()==PathAbilityDesign.Kind.HEAL && target instanceof ServerPlayer recipient)recipient.getData(SrpsPathData.CIRCUIT_STATE).receive(now,amount);
            delivered+=execute(player,target,output.kind(),amount);
        }
        if(delivered<planned)PathData.addImaginaryEnergy(player,(planned-delivered)*2);
        boolean consumed=delivered>0;
        if(consumed) {for(String id:context.stores())state.consume(id,delivered);state.status("效果已生效");}
        return delivered;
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
            for(var route:PathAbilityCircuits.activeRoutes(player,path))if(route.output().kind()==PathAbilityDesign.Kind.AFFIX && route.output().affix()==affix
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
