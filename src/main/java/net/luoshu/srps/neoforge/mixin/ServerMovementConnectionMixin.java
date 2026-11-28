package net.luoshu.srps.neoforge.mixin;

import java.util.Set;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityMovement;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.luoshu.srps.neoforge.system.path.abundance.*;
import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCoating;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.*;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerMovementConnectionMixin {
    @Shadow public ServerPlayer player;
    @Shadow private boolean clientIsFloating;
    @Inject(method="handleMovePlayer", at=@At(value="INVOKE", target="Lnet/minecraft/network/protocol/game/ServerboundMovePlayerPacket;getX(D)D", ordinal=1), cancellable=true)
    private void srps$amberPlayerMovement(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (AmberCoating.blocksDestination(player, packet.getX(player.getX()), packet.getY(player.getY()), packet.getZ(player.getZ()))) {
            player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
            ci.cancel();
        }
    }
    @Inject(method="handleMoveVehicle", at=@At(value="INVOKE", target="Lnet/minecraft/network/protocol/game/ServerboundMoveVehiclePacket;getX()D", ordinal=1), cancellable=true)
    private void srps$amberVehicleMovement(ServerboundMoveVehiclePacket packet, CallbackInfo ci) {
        var vehicle = player.getRootVehicle();
        if (AmberCoating.blocksDestination(vehicle, packet.getX(), packet.getY(), packet.getZ())) {
            player.connection.send(new ClientboundMoveVehiclePacket(vehicle));
            ci.cancel();
        }
    }
    @Inject(method="isPlayerCollidingWithAnythingNew",at=@At("HEAD"),cancellable=true)
    private void srps$phase(LevelReader level,AABB box,double x,double y,double z,
        CallbackInfoReturnable<Boolean> cir) {
        if(PhasingEntities.active(player)) {
            var movement=new Vec3(x-(box.minX+box.maxX)/2,y-box.minY,z-(box.minZ+box.maxZ)/2);
            var allowed=PhasingEntities.clipProtectedBlocks(player,box,movement);
            cir.setReturnValue(allowed.distanceToSqr(movement)>1e-10);
        }
    }
    @Inject(method="tick",at=@At("HEAD"))
    private void srps$flight(CallbackInfo ci) {
        if(PathAbilityMovement.authorizedFlight(player) || AbundanceErosion.terminal(player))clientIsFloating=false;
    }
    @Inject(method="tick",at=@At("TAIL"))
    private void srps$possessionTick(CallbackInfo ci) {
        ErosionPossession.tick(player);
    }
    @Inject(method={"handleMovePlayer","handlePlayerInput","handleMoveVehicle","handlePlayerCommand","handleInteract",
        "handlePlayerAction","handleUseItem","handleUseItemOn","handleSetCarriedItem","handleContainerClick",
        "handleContainerButtonClick","handlePlaceRecipe","handlePickItem","handleSetCreativeModeSlot","handlePlayerAbilities","handleAnimate"},
        at=@At(value="INVOKE",target="Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V",shift=At.Shift.AFTER),cancellable=true,require=16)
    private void srps$possessionInput(@Coerce Packet<?> packet,CallbackInfo ci) {
        if(!AbundanceErosion.terminal(player))return;
        int sequence=switch(packet) {
            case ServerboundUseItemPacket use -> use.getSequence();
            case ServerboundUseItemOnPacket use -> use.getSequence();
            case ServerboundPlayerActionPacket action -> action.getSequence();
            default -> -1;
        };
        if(sequence>=0)player.connection.ackBlockChangesUpTo(sequence);
        if(packet instanceof ServerboundSetCarriedItemPacket
            || packet instanceof ServerboundPickItemPacket
            || packet instanceof ServerboundContainerClickPacket
            || packet instanceof ServerboundContainerButtonClickPacket
            || packet instanceof ServerboundPlaceRecipePacket
            || packet instanceof ServerboundSetCreativeModeSlotPacket
            || packet instanceof ServerboundPlayerActionPacket action && switch(action.getAction()) {
                case DROP_ITEM,DROP_ALL_ITEMS,SWAP_ITEM_WITH_OFFHAND -> true;
                default -> false;
            }) {
            player.connection.send(new ClientboundSetCarriedItemPacket(player.getInventory().selected));
            player.inventoryMenu.sendAllDataToRemote();
            if(player.containerMenu!=player.inventoryMenu)player.containerMenu.sendAllDataToRemote();
        }
        ci.cancel();
    }
    @Inject(method="teleport(DDDFFLjava/util/Set;)V",at=@At("HEAD"))
    private void srps$teleport(double x,double y,double z,float yaw,float pitch,Set<RelativeMovement> relative,CallbackInfo ci) {
        PathAbilityMovement.clear(player);
    }
}
