package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import java.util.Set;
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.ICurioRenderer;

public final class GunmuRenderer implements ICurioRenderer {
    private static final RenderType MATERIAL = RenderType.entityCutout(ResourceLocation.parse("srps:textures/entity/gunmu_glitch.png"));
    private static final ModelPart[] FRAMES = createFrames();

    private static ModelPart[] createFrames() {
        var frames = new ModelPart[16];
        var front = Set.of(Direction.NORTH);
        for (int frame = 0; frame < frames.length; frame++) {
            var parts = CubeListBuilder.create().texOffs(0, 8 * frame)
                .addBox(-4, -8, -4.55f, 8, 8, 0, front);
            addStreak(parts, frame, 0, -3.75f, -6.5f);
            addStreak(parts, frame, 7, 3.5f, -5.75f);
            addStreak(parts, frame, 11, -3.5f, -2.25f);
            addStreak(parts, frame, 3, 3.75f, -1.5f);
            addStreak(parts, frame, 5, -2, -7.9f);
            addStreak(parts, frame, 13, 2.75f, -7.6f);
            addStreak(parts, frame, 9, -3.1f, -0.6f);
            addStreak(parts, frame, 2, 3.85f, -3.8f);
            frames[frame] = new ModelPart(parts.getCubes().stream()
                .map(cube -> cube.bake(8, 8 * frames.length)).toList(), Map.of());
        }
        return frames;
    }

    private static void addStreak(CubeListBuilder parts, int frame, int phase, float x, float y) {
        int age = (frame + phase) % 16;
        if (age >= 11) return;
        float travel = age / 10f;
        float width = (1.8f - travel) + (phase % 3) * 0.15f;
        float centerX = x + Math.signum(x) * travel * 3.5f;
        float centerY = y + travel * (y + 4) * 0.4f;
        parts.texOffs(phase % 4, 8 * frame + Math.clamp((int) (y + 8), 0, 7))
            .addBox(centerX - width / 2, centerY - 0.125f, -4.85f - travel * 1.8f,
                width, 0.25f, 0.2f);
    }

    @Override
    public <T extends LivingEntity, M extends EntityModel<T>> void render(ItemStack stack, SlotContext slot,
            PoseStack pose, RenderLayerParent<T, M> parent, MultiBufferSource buffers, int light,
            float limbSwing, float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch) {
        var viewer = Minecraft.getInstance().player;
        if (!(slot.entity() instanceof Player player) || !(parent.getModel() instanceof PlayerModel<?> model)
                || !PathAccessory.SLOT.equals(slot.identifier()) || slot.cosmetic() || !model.head.visible
                || viewer == null || player.isInvisibleTo(viewer)
                || stack.getOrDefault(PathAccessory.INTENSITY, 0) == 0
                || !PathAccessory.GUNMU.get().equipped(player, slot.index())) return;

        pose.pushPose();
        model.head.translateAndRotate(pose);
        int frame = Math.floorMod(player.level().getGameTime() / 2 + player.getUUID().hashCode(), FRAMES.length);
        FRAMES[frame].render(pose, buffers.getBuffer(MATERIAL), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
