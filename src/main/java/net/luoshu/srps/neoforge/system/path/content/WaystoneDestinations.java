package net.luoshu.srps.neoforge.system.path.content;

import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.ability.PathPositionParameter;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

public final class WaystoneDestinations {
    public record Destination(UUID id,Component name) {}
    private WaystoneDestinations() {}
    public static List<Destination> available(Player player) {
        return player!=null && ModList.get()!=null && ModList.get().isLoaded("waystones")?Integration.available(player):List.of();
    }
    public static PathPositionParameter resolve(ServerPlayer player,UUID id) {
        return ModList.get()!=null && ModList.get().isLoaded("waystones")?Integration.resolve(player,id):null;
    }
    private static final class Integration {
        static List<Destination> available(Player player) {
            return net.blay09.mods.waystones.api.WaystonesAPI.getActivatedWaystones(player).stream().filter(stone -> stone.isValid())
                .map(stone -> new Destination(stone.getWaystoneUid(),stone.getName())).toList();
        }
        static PathPositionParameter resolve(ServerPlayer player,UUID id) {
            var stone=net.blay09.mods.waystones.api.WaystonesAPI.getActivatedWaystones(player).stream()
                .filter(value -> value.getWaystoneUid().equals(id) && value.isValid()).findFirst().orElse(null);
            if(stone==null)return null;
            var level=player.getServer().getLevel(stone.getDimension());
            if(level==null || !stone.isValidInLevel(level))return null;
            return stone.resolveDestination(level).map(destination -> new PathPositionParameter(destination.location(),Optional.empty(),Optional.of(destination.level().dimension()))).orElse(null);
        }
    }
}
