package net.luoshu.srps.neoforge.render;

import com.mojang.blaze3d.vertex.*;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCoating;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

@EventBusSubscriber(modid="srps", value=Dist.CLIENT)
public final class AmberCoatingRenderer {
    private static final RenderType SHELL = RenderType.entityTranslucentEmissive(
        ResourceLocation.parse("srps:textures/block/amber_crystal.png"), false);
    private static final Direction[] SIDES = Direction.values();
    private static final int ALL_FACES = (1 << SIDES.length) - 1;
    private record Shell(AABB box, int faces) {}
    private record Group(AABB bounds, List<Shell> shells) {}
    private static final List<Group> groups = new ArrayList<>();
    private static AmberCoating cached;
    private static long version;

    private static void rebuild(Level level, AmberCoating store) {
        groups.clear();
        cached = store;
        version = store.geometryVersion();
        for (var cells : store.chunks().values()) {
            var shells = new ArrayList<Shell>();
            AABB bounds = null;
            for (var pos : cells.keySet()) {
                var shape = level.getBlockState(pos).getShape(level, pos);
                if (shape.isEmpty()) shape = Shapes.block();
                int faces = ALL_FACES;
                if (shape == Shapes.block()) {
                    for (var side : SIDES) {
                        var neighbor = pos.relative(side);
                        if (store.covers(neighbor) && level.getBlockState(neighbor).getShape(level, neighbor) == Shapes.block())
                            faces &= ~(1 << side.ordinal());
                    }
                }
                if (faces == 0) continue;
                var box = shape.bounds().move(pos).inflate(.003);
                shells.add(new Shell(box, faces));
                bounds = bounds == null ? box : bounds.minmax(box);
            }
            if (bounds != null) groups.add(new Group(bounds, shells));
        }
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        var level = mc.level;
        var store = level == null ? null : AmberCoating.existing(level);
        if (store == null) {
            cached = null;
            groups.clear();
            return;
        }
        if (cached != store || version != store.geometryVersion()) rebuild(level, store);
        var camera = event.getCamera();
        var eye = camera.getPosition();
        var pose = event.getPoseStack().last();
        var source = mc.renderBuffers().bufferSource();
        var out = source.getBuffer(SHELL);
        for (var group : groups) {
            if (event.getFrustum().isVisible(group.bounds()))
                for (var shell : group.shells()) draw(pose, out, eye, shell.box(), shell.faces());
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(!level.tickRateManager().isFrozen());
        for (var id : store.entityIds()) {
            var entity = level.getEntity(id);
            if (entity == null || entity.isInvisible() || entity == camera.getEntity() && !camera.isDetached()) continue;
            var box = entity.getBoundingBox().move(entity.getPosition(partial).subtract(entity.position())).inflate(.035);
            if (event.getFrustum().isVisible(box)) draw(pose, out, eye, box, ALL_FACES);
        }
        source.endBatch(SHELL);
    }

    private static void draw(PoseStack.Pose pose, VertexConsumer out, Vec3 eye, AABB box, int faces) {
        for (var side : SIDES) {
            if ((faces & (1 << side.ordinal())) == 0) continue;
            var axis = side.getAxis();
            boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            double plane = positive ? box.max(axis) : box.min(axis);
            if ((eye.get(axis) > plane) != positive) continue;
            var face = FaceInfo.fromFacing(side);
            for (int i = 0; i < 4; i++) {
                var corner = face.getVertexInfo(i);
                double x = corner.xFace == FaceInfo.Constants.MIN_X ? box.minX : box.maxX;
                double y = corner.yFace == FaceInfo.Constants.MIN_Y ? box.minY : box.maxY;
                double z = corner.zFace == FaceInfo.Constants.MIN_Z ? box.minZ : box.maxZ;
                out.addVertex(pose, (float)(x-eye.x), (float)(y-eye.y), (float)(z-eye.z))
                    .setColor(255,255,255,112).setUv(i >= 2 ? 1 : 0, i == 1 || i == 2 ? 1 : 0)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                    .setNormal(pose, side.getStepX(), side.getStepY(), side.getStepZ());
            }
        }
    }
}
