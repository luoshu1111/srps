package net.luoshu.srps.neoforge.path.general.ability;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

// 执行共享前缀与独立分支上下文，分别约束战斗和运动输出。
@EventBusSubscriber(modid="srps")
public final class PathAbilityExecution {
    private static final ResourceKey<DamageType> DAMAGE=ResourceKey.create(Registries.DAMAGE_TYPE,ResourceLocation.parse("srps:ability_result"));
    private record Frame(double value,double share,List<LivingEntity> targets,Vec3 direction,String charge,int filters) {
        Frame split(int count) {return new Frame(value/count,share/count,targets,direction,charge,filters);}
    }
    private final ServerPlayer player;
    private final LivingEntity other;
    private final double eventValue;
    private final PathAbilityMovement.Sample movement;
    private final PathAbilityCircuitState state;
    private final long now;
    private final double allowance;
    private final Map<String,PathAbilityDesign.Node> nodes=new HashMap<>();
    private final Map<String,List<String>> next=new HashMap<>();
    private double spent,motionEnergy;
    private final Map<LivingEntity,Vec3> appliedMotion=new HashMap<>();
    private final Map<ServerPlayer,Vec3> playerImpulses=new HashMap<>();
    private record MotionChange(LivingEntity target,Vec3 after,Vec3 impulse) {}

    private PathAbilityExecution(ServerPlayer player,LivingEntity other,double eventValue,PathAbilityMovement.Sample movement) {
        this.player=player;this.other=other;this.eventValue=eventValue;this.movement=movement;
        state=player.getData(SrpsPathData.CIRCUIT_STATE);now=PathRewards.time(player);allowance=state.allowance(now);
    }

    @SubscribeEvent public static void damage(LivingDamageEvent.Post event) {
        if(PathAbilityEffects.isSecondary() || event.getNewDamage()<=0)return;
        if(event.getSource().getEntity() instanceof ServerPlayer player && player!=event.getEntity())
            trigger(player,PathAbilityRule.Trigger.HIT,event.getEntity(),event.getNewDamage());
        if(event.getEntity() instanceof ServerPlayer player)
            trigger(player,PathAbilityRule.Trigger.HURT,event.getSource().getEntity() instanceof LivingEntity living?living:null,event.getNewDamage());
    }

    public static void trigger(ServerPlayer player,PathAbilityRule.Trigger trigger,LivingEntity other,double value) {
        if(trigger==PathAbilityRule.Trigger.MOVE)return;
        trigger(player,trigger,other,value,PathAbilityMovement.Sample.EMPTY);
    }
    public static void move(ServerPlayer player,PathAbilityMovement.Sample movement) {
        trigger(player,PathAbilityRule.Trigger.MOVE,null,movement.distance(),movement);
    }
    private static void trigger(ServerPlayer player,PathAbilityRule.Trigger trigger,LivingEntity other,double value,PathAbilityMovement.Sample movement) {
        if(player.getServer()==null || !player.getServer().isSameThread() || PathAbilityEffects.isSecondary()
            || !PathAbilityRule.Trigger.AVAILABLE.contains(trigger) || !Double.isFinite(value) || value<=0)return;
        var path=PathType.TRAILBLAZE;
        if(!PathAbilitySources.eligible(player,path))return;
        var state=player.getData(SrpsPathData.CIRCUIT_STATE);state.activate(path);
        try {
            var graph=PathAbilityCircuits.graph(player,path);
            state.validate(player,path,graph);
            var roots=new LinkedHashSet<Integer>();var used=new LinkedHashSet<String>();
            for(var route:PathAbilityCircuits.activeRoutes(player,path)) {
                var rule=PathAbilitySources.rule(player,path,route.root());
                if(rule.trigger()!=trigger || !rule.matches(player))continue;
                roots.add(route.root());route.steps().forEach(node -> used.add(node.id()));
            }
            if(roots.isEmpty())return;
            var execution=new PathAbilityExecution(player,other,value,movement);
            for(var node:graph.nodes())if(used.contains(node.id()))execution.nodes.put(node.id(),node);
            for(var edge:graph.edges())if(used.contains(edge.to()))execution.next.computeIfAbsent(edge.from(),key -> new ArrayList<>()).add(edge.to());
            state.status("已触发 · 等待条件或积攒");
            for(int root:roots)execution.walk(PathAbilityDesign.rootId(root),new Frame(0,1.0/roots.size(),List.of(),Vec3.ZERO,null,0));
            execution.playerImpulses.forEach(PathMovementSync::sendImpulse);
            if(execution.spent>0) {
                state.reserve(execution.now,execution.spent);
                state.status("已生效 "+PathAbilityDesign.Node.number(execution.spent)+" · 消耗 "+PathAbilityDesign.Node.number(execution.spent*2+execution.motionEnergy)+" 虚数能");
            } else if(execution.motionEnergy>0)state.status("运动已生效 · 消耗 "+PathAbilityDesign.Node.number(execution.motionEnergy)+" 虚数能");
        } catch(IllegalArgumentException error) {state.status(error.getMessage());}
    }

    private void walk(String from,Frame input) {
        var children=next.getOrDefault(from,List.of());
        for(String id:children) {
            var node=nodes.get(id);var frame=step(node,input.split(children.size()));
            if(frame!=null)walk(id,frame);
        }
    }

    private Frame step(PathAbilityDesign.Node node,Frame input) {
        double value=input.value();var targets=input.targets();var direction=input.direction();String charge=input.charge();int filters=input.filters();
        switch(node.kind()) {
            case EVENT_VALUE -> value=eventValue*input.share();
            case READ -> value=(switch(node.preset()) {
                case 0 -> movement.distance();case 1 -> player.getHealth();
                case 2 -> player.getMaxHealth()-player.getHealth();default -> 1;
            })*input.share();
            case DIRECTION -> direction=switch(node.preset()) {
                case 0 -> movement.movement().normalize();case 1 -> player.getLookAngle();
                case 2 -> movement.movement().multiply(1,0,1).normalize();
                case 3 -> new Vec3(0,1,0);case 4 -> new Vec3(0,-1,0);default -> movement.movement().normalize().scale(-1);
            };
            case RATIO -> value=Math.min(2,value*node.setting());
            case COUNT -> {if(!state.count(node.id(),(int)node.setting()))return null;}
            case STORE -> {
                value=state.accumulate(node.id(),value,now,node.setting());
                if(value+1e-8<node.setting())return null;
                charge=node.id();
            }
            case SELF -> targets=List.of(player);
            case OTHER -> {if(other==null || !other.isAlive() || other.level()!=player.level())return null;targets=List.of(other);}
            case RANGE -> {
                double radius=Math.min(6,node.setting());
                var found=new ArrayList<LivingEntity>();
                player.level().getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(LivingEntity.class),player.getBoundingBox().inflate(radius),
                    target -> target!=player && target.isAlive() && !target.isSpectator() && target.distanceToSqr(player)<=radius*radius,found,64);
                targets=found.stream().sorted(java.util.Comparator.comparingDouble((LivingEntity target) -> target.distanceToSqr(player)).thenComparingInt(LivingEntity::getId)).limit(16).toList();
                if(targets.isEmpty())return null;
            }
            case FILTER -> {
                targets=targets.stream().filter(target -> PathAbilityMovement.matches(target,node.preset(),movement)).toList();
                if(targets.isEmpty())return null;
                filters|=1<<node.preset();
            }
            case HEAL,HARM,MOTION,SUPPORT -> {
                double actual=0,each=targets.isEmpty()?0:value/targets.size();
                if(node.kind()==PathAbilityDesign.Kind.MOTION)actual=applyMotion(value*node.setting(),targets,direction,node.motionMode()==1,input.share());
                else if(node.kind()==PathAbilityDesign.Kind.SUPPORT) {
                    actual=PathAbilityMovement.support(player,targets,node.setting(),filters);motionEnergy+=actual*2;
                } else for(var target:targets)actual+=apply(node.kind(),each,target);
                value=actual;
                if(value<=0)return null;
                if(charge!=null)state.consume(charge,value);
                charge=null;targets=List.of();filters=0;
            }
            default -> throw new IllegalArgumentException("节点尚未接入执行");
        }
        return new Frame(value,input.share(),targets,direction,charge,filters);
    }

    private double applyMotion(double amount,List<LivingEntity> targets,Vec3 direction,boolean replace,double share) {
        if(targets.isEmpty() || !PathAbilityMovement.finite(direction) || direction.lengthSqr()<1e-10)return 0;
        var changes=new ArrayList<MotionChange>();double total=0;
        double budget=Math.min(state.motionAllowance(now),.25*share)/targets.size();
        double allowed=Math.min(budget,PathData.getImaginaryEnergy(player)/2/targets.size());
        Vec3 requested=direction.normalize().scale(Math.min(2,amount/targets.size()));
        for(var target:targets) {
            if(target.isPassenger() || !PathAbilityMovement.canAffect(player,target))continue;
            Vec3 before=appliedMotion.getOrDefault(target,target==player && movement.distance()>0?movement.movement():target.getKnownMovement());
            Vec3 change=replace?requested.subtract(before):requested;
            double length=change.length();
            if(length>allowed && length>0)change=change.scale(allowed/length);
            Vec3 after=before.add(change);
            if(after.length()>2)after=after.normalize().scale(2);
            double actual=after.subtract(before).length();
            if(actual<=1e-8 || actual>allowed+1e-8)continue;
            changes.add(new MotionChange(target,after,after.subtract(before)));total+=actual;
        }
        if(total<=0 || !PathAbilityEffects.spend(player,total*2))return 0;
        for(var change:changes) {
            var target=change.target();appliedMotion.put(target,change.after());
            if(target instanceof ServerPlayer receiver) {
                playerImpulses.merge(receiver,change.impulse(),Vec3::add);
                PathAbilityMovement.flight(player,receiver);
            } else {target.setDeltaMovement(change.after());target.hurtMarked=true;}
        }
        state.spendMotion(now,total);motionEnergy+=total*2;return total;
    }

    private double apply(PathAbilityDesign.Kind kind,double value,LivingEntity target) {
        if(target==null || !target.isAlive() || target.isSpectator() || target.level()!=player.level())return 0;
        double amount=Math.min(Math.min(2,value),Math.min(allowance-spent,PathData.getImaginaryEnergy(player)/2));
        boolean heal=kind==PathAbilityDesign.Kind.HEAL;
        if(heal) {
            amount=Math.min(amount,target.getMaxHealth()-target.getHealth());
            if(target instanceof ServerPlayer receiver)amount=Math.min(amount,receiver.getData(SrpsPathData.CIRCUIT_STATE).receivable(now));
        } else if(!canHarm(player,target))return 0;
        if(amount<=1e-8)return 0;
        float before=target.getHealth();double requested=amount;
        if(!PathAbilityEffects.spend(player,requested*2))return 0;
        PathAbilityEffects.secondary(() -> {
            if(heal)target.heal((float)requested);
            else target.hurt(new DamageSource(player.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE),player),(float)requested);
        });
        double actual=Math.clamp(heal?target.getHealth()-before:before-target.getHealth(),0,requested);
        PathData.addImaginaryEnergy(player,(requested-actual)*2);
        spent+=actual;
        if(heal && target instanceof ServerPlayer receiver)receiver.getData(SrpsPathData.CIRCUIT_STATE).receive(now,actual);
        return actual;
    }

    public static boolean canHarm(ServerPlayer player,LivingEntity target) {
        return target!=player && target.isAlive() && !target.isSpectator() && !target.isInvulnerable()
            && target.level()==player.level() && !player.isAlliedTo(target) && !target.isAlliedTo(player)
            && !(target instanceof TamableAnimal pet && player.getUUID().equals(pet.getOwnerUUID()))
            && (!(target instanceof ServerPlayer opponent) || !opponent.getAbilities().invulnerable
                && player.serverLevel().getServer().isPvpAllowed() && player.canHarmPlayer(opponent));
    }
}
