package net.luoshu.srps.neoforge.path.trailblaze;

import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 开拓移动技能只调整合法运动，付费与共享冷却由服务端结算。
@EventBusSubscriber(modid="srps")
public final class TrailblazeMobilityTalents {
    private TrailblazeMobilityTalents() {}
    private static boolean eligible(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.isPassenger() && !p.getAbilities().flying && !p.isFallFlying() && !p.isInWater() && !p.isInLava();
    }
    private static void velocity(ServerPlayer p,Vec3 next) {
        p.setDeltaMovement(next);p.hasImpulse=true;p.connection.send(new ClientboundSetEntityMotionPacket(p));
    }
    public static boolean leap(ServerPlayer p) {
        int rank=ExclusiveTalents.activeLevel(p,AffixType.LONG_JUMP);
        var state=p.getData(SrpsPathData.CIRCUIT_STATE);long now=PathRewards.time(p);
        if(rank<=0 || !eligible(p) || !p.isSprinting() || p.isShiftKeyDown() || p.onClimbable() || !state.canLeap(now))return false;
        var motion=p.getDeltaMovement();
        var look=p.getLookAngle();var forward=new Vec3(look.x,0,look.z);
        if(motion.y<=0 || forward.lengthSqr()<1e-8 || !ExclusiveTalents.spend(p,4))return false;
        var horizontal=forward.normalize().scale(.6+.3*rank);
        state.leaped(now);state.traversed(now,8);velocity(p,new Vec3(horizontal.x,Math.max(motion.y,.5+.05*rank),horizontal.z));return true;
    }
    public static void input(ServerPlayer p,boolean climb,boolean dash) {
        p.getData(SrpsPathData.CIRCUIT_STATE).climbInput(climb,PathRewards.time(p));
        if(dash)dash(p);
    }
    public static boolean dash(ServerPlayer p) {
        int rank=ExclusiveTalents.activeLevel(p,AffixType.AIR_STEER);
        var state=p.getData(SrpsPathData.CIRCUIT_STATE);
        if(rank<=0 || !eligible(p) || p.isShiftKeyDown() || p.onGround() || !state.canAirDash())return false;
        var look=p.getLookAngle();var forward=new Vec3(look.x,0,look.z);
        if(forward.lengthSqr()<1e-8 || !ExclusiveTalents.spend(p,4))return false;
        var horizontal=forward.normalize().scale(.7+.3*rank);
        state.airDashed();state.traversed(PathRewards.time(p),8);p.resetFallDistance();
        velocity(p,new Vec3(horizontal.x,.2,horizontal.z));return true;
    }
    public static boolean travel(ServerPlayer p) {
        if(!eligible(p) || p.isShiftKeyDown())return false;
        var state=p.getData(SrpsPathData.CIRCUIT_STATE);long now=PathRewards.time(p);
        if(!state.climbHeld(now) || !state.canTraverse(now))return false;
        int rank=ExclusiveTalents.activeLevel(p,AffixType.CLIMBING);
        if(rank<=0 || !ExclusiveTalents.spend(p,.1))return false;
        var motion=state.travelMotion();
        double x=Math.clamp(motion.x,-.15,.15),z=Math.clamp(motion.z,-.15,.15);
        state.traversed(now,1);p.resetFallDistance();p.connection.aboveGroundTickCount=0;
        velocity(p,new Vec3(x,.15+.1*rank,z));return true;
    }
    public static void landed(ServerPlayer p) {
        if(p.onGround() && !p.level().noCollision(p,p.getBoundingBox().move(0,-.08,0)))p.getData(SrpsPathData.CIRCUIT_STATE).landed();
    }
    @SubscribeEvent public static void jump(LivingEvent.LivingJumpEvent event) {
        if(event.getEntity() instanceof ServerPlayer p)leap(p);
    }
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST) public static void tick(PlayerTickEvent.Post event) {
        if(event.getEntity() instanceof ServerPlayer p) {landed(p);travel(p);}
    }
}
