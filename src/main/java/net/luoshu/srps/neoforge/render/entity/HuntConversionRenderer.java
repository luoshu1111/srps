package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.hunt.HuntConversion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import java.util.function.Supplier;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class HuntConversionRenderer {
    private static final ResourceLocation ANTI_HEAL=ResourceLocation.parse("srps:textures/mob_effect/anti_heal.png");
    private static final ResourceLocation VULNERABLE=ResourceLocation.parse("srps:textures/mob_effect/vulnerable.png");
    private static final int SIZE=16;

    private static int stacks(LivingEntity entity,Supplier<AttachmentType<HuntConversion>> type) {
        return entity.hasData(type)?entity.getData(type).stacksAt(entity.level().getGameTime()):0;
    }

    @SubscribeEvent public static void render(RenderLivingEvent.Post<?,?> event) {
        var entity=event.getEntity();
        var client=Minecraft.getInstance();
        if(client.player==null || !entity.isAlive() || entity.isInvisibleTo(client.player))return;
        int heal=stacks(entity,SrpsPathData.HUNT_HEAL_REDUCTION);
        int vulnerability=stacks(entity,SrpsPathData.HUNT_VULNERABILITY);
        if(heal==0 && vulnerability==0)return;
        var pose=event.getPoseStack();
        pose.pushPose();
        pose.translate(0,entity.getBbHeight()+0.06,0);
        pose.mulPose(client.getEntityRenderDispatcher().cameraOrientation());
        pose.translate(entity.getBbWidth()*0.5+0.035,0,0);
        pose.scale(0.014f,-0.014f,0.014f);
        if(heal>0) {
            draw(pose,event.getMultiBufferSource(),event.getPackedLight(),ANTI_HEAL,heal);
            pose.translate(SIZE+2,0,0);
        }
        if(vulnerability>0)draw(pose,event.getMultiBufferSource(),event.getPackedLight(),VULNERABLE,vulnerability);
        pose.popPose();
    }

    private static void draw(PoseStack pose,MultiBufferSource buffers,int light,ResourceLocation texture,int stacks) {
        var matrix=pose.last().pose();
        var quad=buffers.getBuffer(RenderType.text(texture));
        quad.addVertex(matrix,0,0,0).setColor(-1).setUv(0,0).setLight(light);
        quad.addVertex(matrix,0,SIZE,0).setColor(-1).setUv(0,1).setLight(light);
        quad.addVertex(matrix,SIZE,SIZE,0).setColor(-1).setUv(1,1).setLight(light);
        quad.addVertex(matrix,SIZE,0,0).setColor(-1).setUv(1,0).setLight(light);
        var font=Minecraft.getInstance().font;
        String label=Integer.toString(stacks);
        pose.pushPose();
        pose.translate(SIZE,SIZE,0.1);
        pose.scale(0.6f,0.6f,0.6f);
        font.drawInBatch(label,-font.width(label),-font.lineHeight,-1,true,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,light);
        pose.popPose();
    }
}
