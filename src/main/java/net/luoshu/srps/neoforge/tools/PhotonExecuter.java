package net.luoshu.srps.neoforge.tools;

import com.lowdragmc.photon.client.fx.EntityEffectExecutor;
import com.lowdragmc.photon.command.BlockEffectCommand;
import com.lowdragmc.photon.command.EffectCommand;
import com.lowdragmc.photon.command.EntityEffectCommand;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.List;

// 从服务端向追踪玩家发送实体或定点 Photon 特效。
public final class PhotonExecuter {
    private static final Vec3 UNIT_SCALE = new Vec3(1, 1, 1);

    private PhotonExecuter() {
    }

    private static boolean finite(Vec3 vector) {
        return vector != null && Double.isFinite(vector.x)
                && Double.isFinite(vector.y) && Double.isFinite(vector.z);
    }

    private static void configure(EffectCommand effect, ResourceLocation fxId, Vec3 rotation,
                                  Vec3 scale, int delayTicks, boolean forcedDeath, boolean allowMulti) {
        effect.setLocation(fxId);
        effect.setRotation(rotation);
        effect.setScale(scale);
        effect.setDelay(delayTicks);
        effect.setForcedDeath(forcedDeath);
        effect.setAllowMulti(allowMulti);
    }

    public static final class EntityFx {
        private EntityFx() {
        }

        public static void execute(Entity entity, ResourceLocation fxId) {
            execute(entity, fxId, Vec3.ZERO, Vec3.ZERO, UNIT_SCALE, 0, false, true,
                    EntityEffectExecutor.AutoRotate.NONE);
        }

        public static void execute(Entity entity, ResourceLocation fxId, Vec3 offset, Vec3 rotation,
                                   Vec3 scale, int delayTicks, boolean forcedDeath, boolean allowMulti,
                                   EntityEffectExecutor.AutoRotate autoRotate) {
            if (entity == null || !(entity.level() instanceof ServerLevel) || entity.isRemoved()
                    || fxId == null || autoRotate == null || delayTicks < 0
                    || !finite(offset) || !finite(rotation) || !finite(scale)) return;
            var effect = new EntityEffectCommand();
            configure(effect, fxId, rotation, scale, delayTicks, forcedDeath, allowMulti);
            effect.setEntities(List.of(entity));
            effect.setOffset(offset);
            effect.setAutoRotate(autoRotate);
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, effect);
        }
    }

    public static final class WorldFx {
        private WorldFx() {
        }

        public static void execute(ServerLevel level, ResourceLocation fxId, Vec3 position) {
            execute(level, fxId, position, Vec3.ZERO, UNIT_SCALE, 0, false, true, false);
        }

        public static void execute(ServerLevel level, ResourceLocation fxId, Vec3 position, Vec3 rotation,
                                   Vec3 scale, int delayTicks, boolean forcedDeath, boolean allowMulti,
                                   boolean checkState) {
            if (level == null || fxId == null || delayTicks < 0
                    || !finite(position) || !finite(rotation) || !finite(scale)) return;
            BlockPos anchor = BlockPos.containing(position);
            if (!level.isLoaded(anchor)) return;
            var effect = new BlockEffectCommand();
            configure(effect, fxId, rotation, scale, delayTicks, forcedDeath, allowMulti);
            effect.setPos(anchor);
            effect.setOffset(position.subtract(Vec3.atCenterOf(anchor)));
            effect.setCheckState(checkState);
            PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(anchor), effect);
        }
    }
}
