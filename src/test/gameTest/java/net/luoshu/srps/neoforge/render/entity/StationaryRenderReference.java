package net.luoshu.srps.neoforge.render.entity;

import net.luoshu.srps.neoforge.TransfigurePerformanceCheck;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class StationaryRenderReference {
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void usePreviousRenderer(RenderLevelStageEvent event) {
        if(TransfigurePerformanceCheck.referenceGeometry() && event.getStage()==RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS)
            StationaryBlockBatch.flush();
    }
}
