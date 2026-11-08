package net.luoshu.srps.neoforge.client.bug;

import net.luoshu.srps.neoforge.path.propagation.bug.YzcEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

// 繁育虫使用原有动作，死亡沿用基础实体表现。
public final class YzcRenderer extends GeoEntityRenderer<YzcEntity> {
    public YzcRenderer(EntityRendererProvider.Context context) {
        super(context, new YzcModel());
        withScale(0.5F);
        shadowRadius = 0.7F;
    }
}
