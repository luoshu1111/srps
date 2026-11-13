package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.luoshu.srps.neoforge.entity.monster.CondensedZombie;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ZombieRenderer;
import net.minecraft.world.entity.monster.Zombie;

// 沿用原版僵尸模型，以地下上升和俯身抬起表现破土起身。
public final class CondensedZombieRenderer extends ZombieRenderer {
    public CondensedZombieRenderer(EntityRendererProvider.Context context) {super(context);}
    @Override protected void setupRotations(Zombie entity,PoseStack pose,float age,float yaw,float partialTick,float scale) {
        super.setupRotations(entity,pose,age,yaw,partialTick,scale);
        float remaining=1-((CondensedZombie)entity).emergence(partialTick);
        pose.translate(0,-entity.getBbHeight()*remaining,0);
        pose.mulPose(Axis.XP.rotationDegrees(-65*remaining));
    }
}
