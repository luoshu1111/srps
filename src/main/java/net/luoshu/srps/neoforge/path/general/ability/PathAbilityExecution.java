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
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

// 执行少量战斗试用节点，共享前缀只求值一次，分叉平分事件数字。
@EventBusSubscriber(modid="srps")
public final class PathAbilityExecution {
    private static final ResourceKey<DamageType> DAMAGE=ResourceKey.create(Registries.DAMAGE_TYPE,ResourceLocation.parse("srps:ability_result"));
    private record Frame(double value,double share,LivingEntity target,String charge) {
        Frame split(int count) {return new Frame(value/count,share/count,target,charge);}
    }
    private final ServerPlayer player;
    private final LivingEntity other;
    private final double eventValue;
    private final PathAbilityCircuitState state;
    private final long now;
    private final double allowance;
    private final Map<String,PathAbilityDesign.Node> nodes=new HashMap<>();
    private final Map<String,List<String>> next=new HashMap<>();
    private double spent;

    private PathAbilityExecution(ServerPlayer player,LivingEntity other,double eventValue) {
        this.player=player;this.other=other;this.eventValue=eventValue;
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
        if(player.getServer()==null || !player.getServer().isSameThread() || PathAbilityEffects.isSecondary()
            || !PathAbilityRule.Trigger.AVAILABLE.contains(trigger) || !Double.isFinite(value) || value<=0)return;
        var path=PathType.TRAILBLAZE;
        if(!PathAbilitySources.eligible(player,path))return;
        var state=player.getData(SrpsPathData.CIRCUIT_STATE);state.activate(path);
        try {
            var graph=PathAbilityCircuits.graph(player,path);
            PathAbilityCircuits.validate(player,path,graph);
            var roots=new LinkedHashSet<Integer>();var used=new LinkedHashSet<String>();
            for(var route:PathAbilityCircuits.activeRoutes(player,path)) {
                var rule=PathAbilitySources.rule(player,path,route.root());
                if(rule.trigger()!=trigger || !rule.matches(player))continue;
                roots.add(route.root());route.steps().forEach(node -> used.add(node.id()));
            }
            if(roots.isEmpty())return;
            var execution=new PathAbilityExecution(player,other,value);
            for(var node:graph.nodes())if(used.contains(node.id()))execution.nodes.put(node.id(),node);
            for(var edge:graph.edges())if(used.contains(edge.to()))execution.next.computeIfAbsent(edge.from(),key -> new ArrayList<>()).add(edge.to());
            state.status("已触发 · 等待条件或积攒");
            for(int root:roots)execution.walk(PathAbilityDesign.rootId(root),new Frame(0,1.0/roots.size(),null,null));
            if(execution.spent>0) {
                state.reserve(execution.now,execution.spent);
                state.status("已生效 "+PathAbilityDesign.Node.number(execution.spent)+" · 消耗 "+PathAbilityDesign.Node.number(execution.spent*2)+" 虚数能");
            }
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
        double value=input.value();var target=input.target();String charge=input.charge();
        switch(node.kind()) {
            case EVENT_VALUE -> value=eventValue*input.share();
            case RATIO -> value=Math.min(2,value*node.setting());
            case COUNT -> {if(!state.count(node.id(),(int)node.setting()))return null;}
            case STORE -> {
                value=state.accumulate(node.id(),value,now,node.setting());
                if(value+1e-8<node.setting())return null;
                charge=node.id();
            }
            case SELF -> target=player;
            case OTHER -> {if(other==null || !other.isAlive() || other.level()!=player.level())return null;target=other;}
            case HEAL,HARM -> {
                value=apply(node.kind(),value,target);
                if(value<=0)return null;
                if(charge!=null)state.consume(charge,value);
                charge=null;target=null;
            }
            default -> throw new IllegalArgumentException("节点尚未接入执行");
        }
        return new Frame(value,input.share(),target,charge);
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
