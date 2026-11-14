package net.luoshu.srps.neoforge.mixin;

import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityMovement;
import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// 在原版碰撞求解中加入承托面，并收集非网络移动的实际结果。
@Mixin(Entity.class)
public abstract class EntityMovementMixin {
    @Unique private Vec3 srps$resolved=Vec3.ZERO;
    @Unique private AABB srps$origin;
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method="collide",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/Level;getEntityCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private java.util.List<net.minecraft.world.phys.shapes.VoxelShape> srps$transfiguredCollisions(net.minecraft.world.level.Level level,Entity entity,AABB bounds,
        com.llamalad7.mixinextras.injector.wrapoperation.Operation<java.util.List<net.minecraft.world.phys.shapes.VoxelShape>> original) {
        return entity instanceof net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity && level instanceof net.minecraft.server.level.ServerLevel server
            ?net.luoshu.srps.neoforge.entity.misc.TransfiguredCollisionIndex.collisions(server,entity,bounds):original.call(level,entity,bounds);
    }
    @Inject(method="setBoundingBox",at=@At("RETURN"))
    private void srps$collisionBounds(AABB bounds,CallbackInfo ci) {
        net.luoshu.srps.neoforge.entity.misc.TransfiguredCollisionIndex.boundsChanged((Entity)(Object)this);
    }
    @Inject(method="turn",at=@At("HEAD"),cancellable=true)
    private void srps$possessionTurn(double x,double y,CallbackInfo ci) {
        if((Object)this instanceof net.minecraft.world.entity.player.Player player && player.level().isClientSide()
            && net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion.terminal(player))ci.cancel();
    }
    @Inject(method="move",at=@At("HEAD"))
    private void srps$begin(MoverType type,Vec3 movement,CallbackInfo ci) {
        srps$resolved=Vec3.ZERO;srps$origin=((Entity)(Object)this).getBoundingBox();
    }
    @Inject(method="collide",at=@At("RETURN"),cancellable=true)
    private void srps$collide(Vec3 movement,CallbackInfoReturnable<Vec3> cir) {
        var entity=(Entity)(Object)this;
        srps$resolved=PathAbilityMovement.clipSupport(entity,PhasingEntities.active(entity)
            ?PhasingEntities.clipProtectedBlocks(entity,entity.getBoundingBox(),movement):cir.getReturnValue());
        cir.setReturnValue(srps$resolved);
    }
    @Inject(method="push(Lnet/minecraft/world/entity/Entity;)V",at=@At("HEAD"),cancellable=true)
    private void srps$push(Entity other,CallbackInfo ci) {
        if(PhasingEntities.active((Entity)(Object)this) || PhasingEntities.active(other))ci.cancel();
    }
    @Inject(method="moveTowardsClosestSpace",at=@At("HEAD"),cancellable=true)
    private void srps$escape(double x,double y,double z,CallbackInfo ci) {
        if(PhasingEntities.active((Entity)(Object)this))ci.cancel();
    }
    @Inject(method="move",at=@At("RETURN"))
    private void srps$moved(MoverType type,Vec3 movement,CallbackInfo ci) {
        var entity=(Entity)(Object)this;
        if(type==MoverType.PLAYER || entity.level().isClientSide() || srps$resolved.lengthSqr()<1e-10)return;
        if(entity instanceof ServerPlayer player)PathAbilityMovement.record(player,srps$origin,srps$resolved);
        if(entity.isVehicle())for(var passenger:entity.getIndirectPassengers())if(passenger instanceof ServerPlayer player)
            PathAbilityMovement.record(player,player.getBoundingBox(),srps$resolved);
    }
}
