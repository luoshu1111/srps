package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.luoshu.srps.neoforge.entity.monster.CondensedZombie;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;

// 丰饶生物使用玩家皮肤与宽窄手臂模型，凝结召唤物保留破土起身。
public final class CondensedZombieRenderer extends HumanoidMobRenderer<CondensedZombie,PlayerModel<CondensedZombie>> {
    private final PlayerModel<CondensedZombie> wide;
    private final PlayerModel<CondensedZombie> slim;
    public CondensedZombieRenderer(EntityRendererProvider.Context context) {
        super(context,new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER),false),.5F);
        wide=model;slim=new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER_SLIM),true);
        addLayer(new HumanoidArmorLayer<>(this,new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_INNER_ARMOR)),
            new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER_OUTER_ARMOR)),context.getModelManager()));
    }
    private PlayerSkin skin(CondensedZombie entity) {return Minecraft.getInstance().getSkinManager().getInsecureSkin(entity.skinProfile());}
    @Override public ResourceLocation getTextureLocation(CondensedZombie entity) {return GradedSkinTextures.get(skin(entity).texture(),0x297281);}
    @Override public void render(CondensedZombie entity,float yaw,float partialTick,PoseStack pose,MultiBufferSource buffers,int light) {
        model=skin(entity).model()==PlayerSkin.Model.SLIM?slim:wide;
        super.render(entity,yaw,partialTick,pose,buffers,light);
    }
    @Override protected void setupRotations(CondensedZombie entity,PoseStack pose,float age,float yaw,float partialTick,float scale) {
        super.setupRotations(entity,pose,age,yaw,partialTick,scale);
        if(entity.isRemnant())return;
        float remaining=1-entity.emergence(partialTick);
        pose.translate(0,-entity.getBbHeight()*remaining,0);
        pose.mulPose(Axis.XP.rotationDegrees(-65*remaining));
    }
}
