package net.luoshu.srps.neoforge.system.skill;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import net.luoshu.srps.neoforge.network.BoxPreviewSync;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

public final class BoxScan {
    private final ServerPlayer player;
    private final ResourceKey<Level> dimension;
    private final int projectileId;
    private final boolean previewed;
    private final Set<BlockPos> captured = new LinkedHashSet<>();
    private boolean finished;

    public BoxScan(ServerPlayer player, int projectileId, Collection<BlockPos> forecast, int flightTicks) {
        this.player = player;
        this.projectileId = projectileId;
        dimension = player.level().dimension();
        previewed = !forecast.isEmpty();
        if (previewed) BoxPreviewSync.send(player, projectileId, flightTicks, forecast);
    }

    public boolean belongsTo(net.minecraft.world.entity.Entity owner) {
        return owner == player;
    }

    public void capture(Collection<BlockPos> cells) {
        if (finished) {
            if (!cells.isEmpty()) resolve(cells);
        } else captured.addAll(cells);
    }

    public void finish() {
        if (finished) return;
        finished = true;
        if (previewed || !captured.isEmpty()) resolve(captured);
        captured.clear();
    }

    private void resolve(Collection<BlockPos> cells) {
        if (player.level().dimension().equals(dimension)) BoxPreviewSync.send(player, projectileId, 0, cells);
    }
}
