package net.luoshu.srps.neoforge.system.path.trailblaze;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.luoshu.srps.neoforge.tools.PhotonExecuter;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

public final class TrailblazeEnergyTrail {
    private static final ResourceLocation EFFECT = ResourceLocation.fromNamespaceAndPath("energy_trailblaze", "energy_trailblaze");
    private static final Map<ServerLevel, LinkedHashMap<BlockPos, Long>> RECENT = new WeakHashMap<>();
    private static final int LIFETIME_TICKS = 40;
    private final ServerLevel level;
    private final Vec3 scale;
    private final double spacing;
    private Vec3 previous;
    private double untilNext;

    public TrailblazeEnergyTrail(ServerLevel level, Vec3 origin, double radius) {
        this.level = level;
        double size = Math.clamp(radius, 0.2, 1.0);
        scale = new Vec3(size, size, size);
        spacing = 2 * size;
        previous = origin;
        untilNext = spacing;
        emit(origin);
    }

    public void advance(Vec3 end) {
        double length = previous.distanceTo(end);
        for (; untilNext <= length; untilNext += spacing) {
            emit(previous.lerp(end, untilNext / length));
        }
        untilNext -= length;
        previous = end;
    }

    private void emit(Vec3 position) {
        var recent = RECENT.computeIfAbsent(level, unused -> new LinkedHashMap<>());
        long tick = level.getGameTime();
        BlockPos anchor = BlockPos.containing(position);
        Long lastEmission = recent.get(anchor);
        if (lastEmission != null && tick - lastEmission < LIFETIME_TICKS) return;
        while (!recent.isEmpty() && tick - recent.firstEntry().getValue() >= LIFETIME_TICKS) {
            recent.pollFirstEntry();
        }
        if (level.isLoaded(anchor)) {
            recent.put(anchor, tick);
            PhotonExecuter.WorldFx.execute(level, EFFECT, position, Vec3.ZERO, scale, 0, false, true, false);
        }
    }
}
