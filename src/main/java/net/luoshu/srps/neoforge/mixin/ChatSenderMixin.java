package net.luoshu.srps.neoforge.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChatType.class)
public abstract class ChatSenderMixin {
    @ModifyExpressionValue(method = "bind(Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/network/chat/ChatType$Bound;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getDisplayName()Lnet/minecraft/network/chat/Component;"))
    private static Component srps$chatSender(Component original, ResourceKey<ChatType> type, Entity sender) {
        if (type != ChatType.CHAT || !(sender instanceof ServerPlayer player)) return original;
        var accessory = PathAccessory.GUNMU.get();
        return accessory.equippedStrength(player) > 0 ? accessory.getDescription() : original;
    }
}
