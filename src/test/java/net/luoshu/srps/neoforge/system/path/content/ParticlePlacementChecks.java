package net.luoshu.srps.neoforge.system.path.content;

import java.util.*;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

public final class ParticlePlacementChecks {
    public static void run() {
        var random = RandomSource.create(56);
        var center = new Vec3(10,20,30);
        var frame = PathAbilityExecution.Frame.empty().withPosition(new PathPositionParameter(center,Optional.empty()));
        var selected = BlockRangeNode.select(frame,5,p -> true).iterator().next().withValue(2d);
        var cells = IntStream.range(0,100).mapToObj(i -> new BlockPos(i,20,30)).toList();
        var irregular = frame.withBlock(new PathBlockParameter(cells,Optional.empty()));
        for (int i = 0; i < 10; i++) {
            var point = PlaceParticleNode.sample(selected,Vec3.ZERO,i,10,0,random);
            var direction = point.subtract(center).normalize();
            if (point.distanceToSqr(center) > 25 || direction.y > 1 - .2*i + 1e-10 || direction.y < 1 - .2*(i+1) - 1e-10)
                throw new AssertionError("sphere_stratum");
            var block = BlockPos.containing(PlaceParticleNode.sample(irregular,Vec3.ZERO,i,10,0,random));
            if (!cells.subList(10*i,10*i+10).contains(block)) throw new AssertionError("block_stratum");
        }
    }
}
