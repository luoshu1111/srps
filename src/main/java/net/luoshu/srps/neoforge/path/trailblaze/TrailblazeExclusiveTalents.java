package net.luoshu.srps.neoforge.path.trailblaze;

import java.util.Optional;
import net.luoshu.srps.neoforge.initial.SrpsTraversalData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 开拓专有词条处理水平跃迁、水面站立资格与已装配疾跑词条的游泳速度。
@EventBusSubscriber(modid="srps")
public final class TrailblazeExclusiveTalents {
    private static final ResourceLocation SWIM=ResourceLocation.fromNamespaceAndPath("srps","trailblaze_swim");
    private TrailblazeExclusiveTalents() {}
    public static int waterLevel(Player player) {
        return player instanceof ServerPlayer server?ExclusiveTalents.activeLevel(server,AffixType.WATER_WALK):player.getData(SrpsTraversalData.WATER_LEVEL);
    }
    public static boolean canWalkOnWater(Player player) {
        return player.isAlive() && !player.isSpectator() && !player.isShiftKeyDown() && !player.isPassenger() && waterLevel(player)>0;
    }
    private static boolean aboveWater(Player player) {
        return player.level().getFluidState(player.blockPosition()).is(net.minecraft.tags.FluidTags.WATER)
            || player.level().getFluidState(player.blockPosition().below()).is(net.minecraft.tags.FluidTags.WATER);
    }
    public static Optional<Vec3> phaseDestination(ServerPlayer player,int range) {
        var level=player.serverLevel();Vec3 look=player.getLookAngle();
        Vec3 direction=new Vec3(look.x,0,look.z);
        if(direction.lengthSqr()<1.0E-8)return Optional.empty();
        direction=direction.normalize();
        for(int step=1;step<=Math.min(3,range);step++) {
            Vec3 delta=direction.scale(step);Vec3 target=player.position().add(delta);
            AABB bounds=player.getBoundingBox().move(delta);
            AABB corridor=player.getBoundingBox().expandTowards(delta);
            if(bounds.minY<level.getMinBuildHeight() || bounds.maxY>level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(bounds)
                || !level.hasChunksAt(BlockPos.containing(corridor.minX,corridor.minY,corridor.minZ),BlockPos.containing(corridor.maxX,corridor.maxY,corridor.maxZ)))continue;
            if(!level.noCollision(player,bounds) || level.containsAnyLiquid(bounds))continue;
            if(level.noCollision(player,bounds.move(0,-0.12,0)))continue;
            return Optional.of(target);
        }
        return Optional.empty();
    }
    public static boolean phase(ServerPlayer player) {
        int rank=ExclusiveTalents.activeLevel(player,AffixType.PHASE_STEP);
        if(rank<=0 || !player.horizontalCollision || player.isPassenger() || !player.onGround())return false;
        var budget=player.getData(net.luoshu.srps.neoforge.initial.SrpsPathData.CIRCUIT_STATE);long now=net.luoshu.srps.neoforge.path.general.gameplay.PathRewards.time(player);
        if(!budget.canPhase(now))return false;
        var target=phaseDestination(player,rank);if(target.isEmpty())return false;
        Vec3 destination=target.get();double cost=5*destination.distanceTo(player.position());
        if(!ExclusiveTalents.spend(player,cost))return false;
        budget.phased(now);
        budget.resetTravelSample();
        player.teleportTo(destination.x,destination.y,destination.z);return true;
    }
    public static void refresh(ServerPlayer player) {
        int water=ExclusiveTalents.activeLevel(player,AffixType.WATER_WALK);
        if(player.getData(SrpsTraversalData.WATER_LEVEL)!=water)player.setData(SrpsTraversalData.WATER_LEVEL,water);
        if(water==1 && player.isSprinting() && canWalkOnWater(player) && !player.isInWater()
            && aboveWater(player))player.setSprinting(false);
        var swim=player.getAttribute(NeoForgeMod.SWIM_SPEED);if(swim==null)return;
        int tier=player.isInWater() && player.isSprinting() && ExclusiveTalents.activeLevel(player,AffixType.UNDERWATER_SPEED)>0
            ?PathDetectorTalents.activeTier(player,PathType.TRAILBLAZE,AffixType.SPEED):-1;
        double amount=tier<0?0:(AffixType.SPEED.value(tier)-1)*PathDetectorTalents.activeStrength(player,PathType.TRAILBLAZE,AffixType.SPEED);
        var old=swim.getModifier(SWIM);if(old!=null && old.amount()==amount)return;
        if(old!=null)swim.removeModifier(SWIM);
        if(amount>0)swim.addTransientModifier(new AttributeModifier(SWIM,amount,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if(event.getEntity() instanceof ServerPlayer player) {phase(player);refresh(player);}
        else if(event.getEntity().level().isClientSide && waterLevel(event.getEntity())==1 && canWalkOnWater(event.getEntity())
            && !event.getEntity().isInWater() && aboveWater(event.getEntity()))
            event.getEntity().setSprinting(false);
    }
}
