package net.luoshu.srps.neoforge.system.path.abundance;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.network.ErosionDarknessSync;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.registry.SrpsMobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid="srps")
public final class AbundanceErosion {
    public static final ResourceLocation MODIFIER=ResourceLocation.parse("srps:erosion");
    public static final double DARKNESS_THRESHOLD=650;
    public static final double TERMINAL_THRESHOLD=1000;
    private static final java.util.Map<ServerPlayer,Long> DARKNESS_SENT=new java.util.WeakHashMap<>();
    public record Curve(double attackBonus,double speedLoss,double healingLoss,int durationTicks) {}
    private AbundanceErosion() {}
    public static int stage(double points,boolean terminal) {
        return terminal || points>=TERMINAL_THRESHOLD?4:points>=DARKNESS_THRESHOLD?3:points>=350?2:points>0?1:0;
    }
    public static double fixedBase(long level) {return Math.round(ErosionState.MAX_LEVEL_BASE*100*Math.expm1(Math.clamp(level,0,100)*Math.log(2)/20)/31)/100.0;}
    public static String levelDescription(long level) {return Texts.format("srps.abundance_erosion.text_8",String.format(java.util.Locale.ROOT,"%.2f",fixedBase(level)),String.format(java.util.Locale.ROOT,"%.2f",fixedBase(level)-fixedBase(level-1)));}
    public static ErosionState syncLevel(ServerPlayer player) {
        requireServer(player);
        var previous=snapshot(player);var current=previous.withLevel(PathData.getLevel(player,SrpsPaths.ABUNDANCE));
        if(current!=previous)player.setData(SrpsPathData.EROSION,current);
        return current;
    }
    public static boolean terminal(net.minecraft.world.entity.player.Player player) {
        return player.isAlive() && player.hasData(SrpsPathData.EROSION) && player.getData(SrpsPathData.EROSION).terminal()
            && !player.hasEffect(SrpsMobEffects.LAST_REPRIEVE);
    }
    public static double contribution(PathAbilityDesign.Node node) {
        var tier=node.kind().definition().tier(node);
        if(tier==null)return 1;
        if(tier.current()>=tier.baseline())return 1+tier.current()-tier.baseline();
        return 1-(double)(tier.baseline()-tier.current())/(tier.baseline()-tier.minimum());
    }
    public static Curve curve(double points) {
        if(!Double.isFinite(points) || points<0)throw Texts.error("srps.abundance_erosion.text_7");
        double p=Math.min(points,ErosionState.MAX_POINTS),cube=p*p*p;
        return new Curve(.85*-Math.expm1(-p/100),.55*cube/(cube+125000000),.8*cube/(cube+91125000),
            p==0?0:(int)Math.round(20*Math.min(40,12+.04*p)));
    }
    public static ErosionState snapshot(ServerPlayer player) {
        return player.hasData(SrpsPathData.EROSION)?player.getData(SrpsPathData.EROSION):ErosionState.EMPTY;
    }
    public static double activePoints(ServerPlayer player) {return snapshot(player).activePoints(PathRewards.time(player));}
    public static ErosionState accumulate(ErosionState state,double raw,long now,long level) {
        if(!Double.isFinite(raw) || raw<0 || now<0)throw Texts.error("srps.abundance_erosion.text_6");
        state=state.withLevel(level);
        if(raw==0)return state;
        double workload=Math.min(ErosionState.MAX_WORKLOAD,state.workloadAt(now)+raw);
        double points=Math.min(ErosionState.MAX_POINTS,state.points()+raw*state.multiplier());
        boolean terminal=state.terminal() || points>=TERMINAL_THRESHOLD;
        long expires=points==0?0:Math.max(state.expires(),now+curve(points).durationTicks());
        return new ErosionState(points,expires,terminal,workload,now,state.multiplier(),state.levelBase());
    }
    public static void multiplier(ServerPlayer player,double value) {
        requireServer(player);player.setData(SrpsPathData.EROSION,snapshot(player).withMultiplier(value));
    }
    private static void requireServer(ServerPlayer player) {
        if(player.getServer()==null || !player.getServer().isSameThread())throw Texts.error("srps.abundance_erosion.text_5");
    }
    public static void replace(ServerPlayer player,double points,int durationTicks) {
        requireServer(player);
        if(!Double.isFinite(points) || points<0 || points>ErosionState.MAX_POINTS || durationTicks<0 || durationTicks>800)
            throw Texts.error("srps.abundance_erosion.text_4");
        var previous=syncLevel(player);
        points=Math.max(points,previous.levelBase());
        var state=new ErosionState(points,points==0 || durationTicks==0?0:PathRewards.time(player)+durationTicks,
            points>=TERMINAL_THRESHOLD,0,PathRewards.time(player),previous.multiplier(),previous.levelBase());
        player.setData(SrpsPathData.EROSION,state);refresh(player,state);
        if(!state.terminal())player.removeEffect(SrpsMobEffects.LAST_REPRIEVE);
        if(previous.points()>=DARKNESS_THRESHOLD && state.points()<DARKNESS_THRESHOLD) {ErosionDarknessSync.send(player,0);DARKNESS_SENT.remove(player);}
    }
    public static void add(ServerPlayer player,double points) {
        add(player,points,snapshot(player).multiplier());
    }
    public static void receive(ServerPlayer player,double points) {
        add(player,points,1);
    }
    public static void queueSummonReturn(net.minecraft.server.level.ServerLevel level,java.util.UUID owner,double points) {
        if(!Double.isFinite(points) || points<0)throw Texts.error("srps.srps_path_data.text_1");
        if(points==0)return;
        var world=level.getServer().overworld();
        var returns=new java.util.HashMap<>(world.getData(SrpsPathData.SUMMON_EROSION_RETURNS));
        returns.merge(owner.toString(),Math.min(ErosionState.MAX_POINTS,points),(before,added) -> Math.min(ErosionState.MAX_POINTS,before+added));
        world.setData(SrpsPathData.SUMMON_EROSION_RETURNS,java.util.Map.copyOf(returns));
    }
    public static void collectSummonReturns(ServerPlayer player) {
        if(!player.isAlive())return;
        var world=player.serverLevel().getServer().overworld();
        if(!world.hasData(SrpsPathData.SUMMON_EROSION_RETURNS))return;
        var pending=world.getData(SrpsPathData.SUMMON_EROSION_RETURNS);var points=pending.get(player.getStringUUID());
        if(points==null)return;
        receive(player,points);
        var returns=new java.util.HashMap<>(pending);returns.remove(player.getStringUUID());
        world.setData(SrpsPathData.SUMMON_EROSION_RETURNS,java.util.Map.copyOf(returns));
    }
    public static double withdraw(ServerPlayer player,double points) {
        requireServer(player);
        if(!Double.isFinite(points) || points<0)throw Texts.error("srps.abundance_erosion.text_3");
        var previous=syncLevel(player);double actual=Math.min(points,Math.max(0,previous.points()-previous.levelBase()));
        if(actual==0)return 0;
        var state=new ErosionState(previous.points()-actual,previous.expires(),previous.terminal(),previous.workload(),previous.updated(),previous.multiplier(),previous.levelBase());
        player.setData(SrpsPathData.EROSION,state);refresh(player,state);
        if(previous.points()>=DARKNESS_THRESHOLD && state.points()<DARKNESS_THRESHOLD) {ErosionDarknessSync.send(player,0);DARKNESS_SENT.remove(player);}
        return actual;
    }
    public static void add(ServerPlayer player,double points,double multiplier) {
        if(!Double.isFinite(points) || points<0)throw Texts.error("srps.abundance_erosion.text_2");
        if(!Double.isFinite(multiplier) || multiplier<0 || multiplier>ErosionState.MAX_MULTIPLIER)throw Texts.error("srps.abundance_erosion.text_1");
        if(points==0)return;
        requireServer(player);
        var current=syncLevel(player);var state=accumulate(current.withMultiplier(multiplier),points,PathRewards.time(player),PathData.getLevel(player,SrpsPaths.ABUNDANCE)).withMultiplier(current.multiplier());
        player.setData(SrpsPathData.EROSION,state);refresh(player,state);
        long now=PathRewards.time(player);
        if(player.isAlive() && state.points()>=DARKNESS_THRESHOLD && !terminal(player) && now>=DARKNESS_SENT.getOrDefault(player,Long.MIN_VALUE)) {
            ErosionDarknessSync.send(player,60);DARKNESS_SENT.put(player,now+20);
        }
    }
    public static float healthAfter(float before,float requested,float maximum,double points) {
        if(points==0 || before<=0 || !Float.isFinite(requested) || requested<=before)return requested;
        float increase=Math.max(0,Math.min(maximum,requested)-before);
        return before+(float)(increase*(1-curve(points).healingLoss()));
    }
    public static float adjustHealth(ServerPlayer player,float requested) {
        if(player.tickCount==0 || !player.isAlive())return requested;
        return healthAfter(player.getHealth(),requested,player.getMaxHealth(),activePoints(player));
    }
    private static void refresh(ServerPlayer player,ErosionState state) {
        MobErosion.syncVisualStage(player);
        var curve=curve(player.isAlive()?state.activePoints(PathRewards.time(player)):0);
        boolean terminal=terminal(player);
        modifier(player,Attributes.ATTACK_DAMAGE,terminal?3:curve.attackBonus());
        modifier(player,Attributes.MOVEMENT_SPEED,-curve.speedLoss());
    }
    private static void modifier(ServerPlayer player,Holder<Attribute> type,double amount) {
        var attribute=player.getAttribute(type);if(attribute==null)return;
        var previous=attribute.getModifier(MODIFIER);
        if(previous==null && amount==0)return;
        if(previous!=null && previous.amount()==amount)return;
        attribute.removeModifier(MODIFIER);
        if(amount!=0)attribute.addTransientModifier(new AttributeModifier(MODIFIER,amount,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if(event.getEntity() instanceof ServerPlayer player) {
            collectSummonReturns(player);
            var state=syncLevel(player);
            if(state.equals(ErosionState.EMPTY))return;
            refresh(player,state);
            ErosionParticles.tick(player);
        }
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if(event.getEntity() instanceof ServerPlayer player) {collectSummonReturns(player);refresh(player,syncLevel(player));}
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if(event.getEntity() instanceof ServerPlayer player) {
            var state=syncLevel(player);
            if(!state.terminal() && state.points()>=TERMINAL_THRESHOLD) {
                state=new ErosionState(state.points(),state.expires(),true,state.workload(),state.updated(),state.multiplier(),state.levelBase());
                player.setData(SrpsPathData.EROSION,state);
            }
            if(!event.isEndConquered() && state.terminal()) {
                player.addEffect(new MobEffectInstance(SrpsMobEffects.LAST_REPRIEVE,1200,0,false,false,true));
                ErosionDarknessSync.send(player,0);DARKNESS_SENT.remove(player);
            }
            refresh(player,state);
        }
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if(event.getEntity() instanceof ServerPlayer player)refresh(player,syncLevel(player));
    }
}
