package net.luoshu.srps.neoforge.client.bug;

import net.luoshu.srps.neoforge.path.propagation.bug.YzcEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

// 使用已有繁育虫几何、贴图和动画资源。
public final class YzcModel extends GeoModel<YzcEntity> {
    @Override
    public ResourceLocation getModelResource(YzcEntity entity) { return ResourceLocation.fromNamespaceAndPath("srps", "geo/yzc.geo.json"); }
    @Override
    public ResourceLocation getTextureResource(YzcEntity entity) { return ResourceLocation.fromNamespaceAndPath("srps", "textures/entities/yzc.png"); }
    @Override
    public ResourceLocation getAnimationResource(YzcEntity entity) { return ResourceLocation.fromNamespaceAndPath("srps", "animations/yzc.animation.json"); }
}
