package net.luoshu.srps.neoforge.mixin;

import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityMovement;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCoating;
import net.luoshu.srps.neoforge.system.path.elation.EntityResize;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;
import net.minecraft.world.entity.projectile.windcharge.AbstractWindCharge;
import net.luoshu.srps.neoforge.system.path.content.CollisionWindow;
import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import java.util.List;
import net.luoshu.srps.neoforge.entity.misc.*;
import net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.shapes.VoxelShape;

@Mixin(Entity.class)
public abstract class EntityMovementMixin {
    @Unique private Vec3 srps$resolved=Vec3.ZERO;
    @Unique private AABB srps$origin;
    @ModifyVariable(method="move", at=@At("HEAD"), argsOnly=true)
    private Vec3 srps$amberMovement(Vec3 movement) {
        return AmberCoating.restrictMovement((Entity)(Object)this, movement);
    }
    @ModifyVariable(method="setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V", at=@At("HEAD"), argsOnly=true)
    private Vec3 srps$amberVelocity(Vec3 movement) {
        return AmberCoating.restrictVelocity((Entity)(Object)this, movement);
    }
    @WrapOperation(method="collide",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/Level;getEntityCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<VoxelShape> srps$transfiguredCollisions(Level level,Entity entity,AABB bounds,
        Operation<List<VoxelShape>> original) {
        return entity instanceof TransfiguredBlockEntity && level instanceof ServerLevel server
            ?TransfiguredCollisionIndex.collisions(server,entity,bounds):original.call(level,entity,bounds);
    }
    @ModifyVariable(method="setBoundingBox",at=@At("HEAD"),argsOnly=true)
    private AABB srps$resizeCustomBounds(AABB bounds) {
        var entity=(Entity)(Object)this;
        if ((entity instanceof BlockAttachedEntity || entity instanceof Interaction || entity instanceof AbstractWindCharge) && entity.isAddedToLevel())
            return EntityResize.scaleBounds(entity,bounds);
        return bounds;
    }
    @Inject(method="setBoundingBox",at=@At("RETURN"))
    private void srps$collisionBounds(AABB bounds,CallbackInfo ci) {
        TransfiguredCollisionIndex.boundsChanged((Entity)(Object)this);
    }
    @Inject(method="turn",at=@At("HEAD"),cancellable=true)
    private void srps$possessionTurn(double x,double y,CallbackInfo ci) {
        if((Object)this instanceof Player player && player.level().isClientSide()
            && AbundanceErosion.terminal(player))ci.cancel();
    }
    @Inject(method="move",at=@At("HEAD"))
    private void srps$begin(MoverType type,Vec3 movement,CallbackInfo ci) {
        srps$resolved=Vec3.ZERO;srps$origin=((Entity)(Object)this).getBoundingBox();
    }
    @WrapMethod(method="collide")
    private Vec3 srps$collide(Vec3 movement,Operation<Vec3> original) {
        var entity=(Entity)(Object)this;
        var clipped=PhasingEntities.active(entity)
            ?PhasingEntities.clipProtectedBlocks(entity,entity.getBoundingBox(),movement):original.call(movement);
        srps$resolved=PathAbilityMovement.clipSupport(entity,clipped);
        return srps$resolved;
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
        if(!(entity instanceof ServerPlayer))CollisionWindow.moved(entity,srps$origin,srps$resolved);
        if(entity instanceof ServerPlayer player)PathAbilityMovement.record(player,srps$origin,srps$resolved);
        if(entity.isVehicle())for(var passenger:entity.getIndirectPassengers())if(passenger instanceof ServerPlayer player)
            PathAbilityMovement.record(player,player.getBoundingBox(),srps$resolved);
    }
}
