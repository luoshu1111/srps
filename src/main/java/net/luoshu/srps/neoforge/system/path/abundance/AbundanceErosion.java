package net.luoshu.srps.neoforge.system.path.abundance;

import net.luoshu.srps.neoforge.network.ErosionDarknessSync;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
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

// 侵蚀统一管理曲线、权威状态和属性，修改入口可供后续转移与篡改使用。
@EventBusSubscriber(modid="srps")
public final class AbundanceErosion {
    public static final ResourceLocation MODIFIER=ResourceLocation.parse("srps:erosion");
    public static final double DARKNESS_THRESHOLD=80;
    public record Curve(double attackBonus,double speedLoss,double healingLoss,int durationTicks) {}
    private AbundanceErosion() {}
    public static double contribution(PathAbilityDesign.Node node) {
        var tier=node.kind().definition().tier(node);
        if(tier==null)return 1;
        if(tier.current()>=tier.baseline())return 1+tier.current()-tier.baseline();
        return 1-(double)(tier.baseline()-tier.current())/(tier.baseline()-tier.minimum());
    }
    public static Curve curve(double points) {
        if(!Double.isFinite(points) || points<0)throw new IllegalArgumentException("侵蚀点数无效");
        double p=Math.min(points,ErosionState.MAX_POINTS),square=p*p;
        return new Curve(.8*-Math.expm1(-p/35),.55*square/(square+6400),.8*square/(square+4900),
            p==0?0:(int)Math.round(20*Math.min(40,8+.4*p)));
    }
    public static ErosionState snapshot(ServerPlayer player) {
        return player.hasData(SrpsPathData.EROSION)?player.getData(SrpsPathData.EROSION).at(PathRewards.time(player)):ErosionState.EMPTY;
    }
    public static void replace(ServerPlayer player,double points,int durationTicks) {
        if(player.getServer()==null || !player.getServer().isSameThread())throw new IllegalArgumentException("请在服务端修改侵蚀");
        if(!Double.isFinite(points) || points<0 || points>ErosionState.MAX_POINTS || durationTicks<0 || durationTicks>800)
            throw new IllegalArgumentException("侵蚀点数或持续时间无效");
        var previous=snapshot(player);
        var state=points==0 || durationTicks==0?ErosionState.EMPTY:new ErosionState(points,PathRewards.time(player)+durationTicks);
        player.setData(SrpsPathData.EROSION,state);refresh(player,state);
        if(previous.points()>=DARKNESS_THRESHOLD && state.points()<DARKNESS_THRESHOLD)ErosionDarknessSync.send(player,0);
    }
    public static void add(ServerPlayer player,double points) {
        if(!Double.isFinite(points) || points<0)throw new IllegalArgumentException("侵蚀增量无效");
        if(points==0 || !player.isAlive())return;
        var current=snapshot(player);
        double total=Math.min(ErosionState.MAX_POINTS,current.points()+points);
        replace(player,total,Math.max(curve(total).durationTicks(),(int)Math.min(800,current.remaining(PathRewards.time(player)))));
        if(total>=DARKNESS_THRESHOLD)ErosionDarknessSync.send(player,60);
    }
    public static float healthAfter(float before,float requested,float maximum,double points) {
        if(points==0 || before<=0 || !Float.isFinite(requested) || requested<=before)return requested;
        float increase=Math.max(0,Math.min(maximum,requested)-before);
        return before+(float)(increase*(1-curve(points).healingLoss()));
    }
    public static float adjustHealth(ServerPlayer player,float requested) {
        if(player.tickCount==0 || !player.isAlive())return requested;
        return healthAfter(player.getHealth(),requested,player.getMaxHealth(),snapshot(player).points());
    }
    private static void refresh(ServerPlayer player,ErosionState state) {
        var curve=curve(state.points());
        modifier(player,Attributes.ATTACK_DAMAGE,curve.attackBonus());
        modifier(player,Attributes.MOVEMENT_SPEED,-curve.speedLoss());
    }
    private static void modifier(ServerPlayer player,Holder<Attribute> type,double amount) {
        var attribute=player.getAttribute(type);if(attribute==null)return;
        var previous=attribute.getModifier(MODIFIER);
        if(previous!=null && previous.amount()==amount)return;
        attribute.removeModifier(MODIFIER);
        if(amount!=0)attribute.addTransientModifier(new AttributeModifier(MODIFIER,amount,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if(event.getEntity() instanceof ServerPlayer player && player.hasData(SrpsPathData.EROSION)) {
            var state=snapshot(player);
            if(!player.isAlive() || state.points()==0) {
                player.removeData(SrpsPathData.EROSION);refresh(player,ErosionState.EMPTY);
            }
        }
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if(event.getEntity() instanceof ServerPlayer player)refresh(player,snapshot(player));
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if(event.getEntity() instanceof ServerPlayer player)refresh(player,snapshot(player));
    }
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if(event.getEntity() instanceof ServerPlayer player)refresh(player,snapshot(player));
    }
}
