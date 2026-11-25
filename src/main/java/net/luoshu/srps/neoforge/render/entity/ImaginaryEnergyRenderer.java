package net.luoshu.srps.neoforge.render.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Comparator;
import java.util.WeakHashMap;
import net.luoshu.srps.neoforge.client.input.ModKeyMappings;
import net.luoshu.srps.neoforge.entity.misc.ImaginaryEnergyProjectile;
import net.luoshu.srps.neoforge.network.EnergyBeamEndPayload;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

@EventBusSubscriber(modid = "srps", value = Dist.CLIENT)
public final class ImaginaryEnergyRenderer {
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final RenderType SURFACE = RenderType.beaconBeam(WHITE, true);
    private ImaginaryEnergyRenderer() {}

    private record Burst(int owner, int number, float width, float radius, boolean curved, int argb) {}
    private record Hit(Vec3 position, long tick) {}
    private static final Map<Level, Hit> HITS = new WeakHashMap<>();
    private record BeamEnd(EnergyBeamEndPayload beam, long tick) {}
    private static final Map<Level, Map<Integer, BeamEnd>> ENDS = new WeakHashMap<>();

    public static void showBeamEnd(Level level, EnergyBeamEndPayload beam) {
        ENDS.computeIfAbsent(level, ignored -> new HashMap<>()).put(beam.owner(), new BeamEnd(beam, level.getGameTime()));
    }

    public static void showHit(Level level, Vec3 position) {
        HITS.put(level, new Hit(position, level.getGameTime()));
    }

    private record Ray(Vec3 origin, Vec3 offset, float width, float radius, int argb, int yaw, int pitch) {
        static Ray of(ImaginaryEnergyProjectile shot) {
            Vec3 direction = shot.getDeltaMovement();
            return new Ray(shot.beamTurns().getFirst(), shot.muzzleOffset(), shot.cubeWidth(), shot.beamRadius(), shot.beamArgb(),
                (int) Math.round(Math.atan2(direction.x, direction.z) * 10000),
                (int) Math.round(Math.atan2(direction.y, direction.horizontalDistance()) * 10000));
        }
        double distance(ImaginaryEnergyProjectile shot) { return origin.distanceToSqr(shot.position()); }
    }

    @SubscribeEvent
    public static void renderBeams(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc = Minecraft.getInstance();
        var level = mc.level;
        var camera = event.getCamera();
        var buffers = mc.renderBuffers().bufferSource();
        var pose = event.getPoseStack();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(!level.tickRateManager().isFrozen());
        Map<Ray, ImaginaryEnergyProjectile> straight = new HashMap<>();
        Map<Burst, BurstBeam> bursts = new HashMap<>();
        int latestLocalBurst = 0;
        for (var entity : level.entitiesForRendering()) {
            if (!(entity instanceof ImaginaryEnergyProjectile shot) || shot.cubeWidth() == 0 || shot.beamBounds() == null) continue;
            if ((shot.beamArgb() >>> 24) == 0) continue;
            if (shot.beamBurst() != 0 && shot.beamTurns().size() == 1 && shot.getOwner() instanceof Player owner) {
                var burst = new Burst(owner.getId(), shot.beamBurst(), shot.cubeWidth(), shot.beamRadius(), shot.curvedBeam(), shot.beamArgb());
                bursts.computeIfAbsent(burst, unused -> new BurstBeam()).include(shot, partialTick);
                if (owner == camera.getEntity()) latestLocalBurst = Math.max(latestLocalBurst, burst.number());
                continue;
            }
            var bounds = shot.beamBounds().minmax(new AABB(shot.getPosition(0), shot.position()));
            if (!event.getFrustum().isVisible(bounds.inflate(shot.muzzleOffset().length() + shot.cubeWidth()))) continue;
            if (shot.beamTurns().size() == 1) {
                Ray ray = Ray.of(shot);
                var other = straight.get(ray);
                if (other == null || ray.distance(shot) > ray.distance(other)) straight.put(ray, shot);
            } else {
                render(shot, partialTick, camera, pose, buffers);
            }
        }
        for (var shot : straight.values()) render(shot, partialTick, camera, pose, buffers);
        for (var burst : bursts.values()) burst.render(camera, pose, buffers, latestLocalBurst, partialTick);
        var ends = ENDS.get(level);
        if (ends != null) {
            long now = level.getGameTime();
            ends.values().removeIf(end -> now < end.tick() || now - end.tick() >= 3);
            for (var end : ends.values()) drawBeamEnd(end.beam(), camera, pose, buffers);
        }
        buffers.endBatch(SURFACE);
        Hit hit = HITS.get(level);
        if (hit != null && camera.getEntity() == mc.player && !camera.isDetached()) {
            float age = level.getGameTime() - hit.tick() + partialTick;
            if (age >= 0 && age < 10) {
                drawHit(hit.position(), age / 10, camera, pose, buffers.getBuffer(SURFACE));
                buffers.endBatch(SURFACE);
            }
        }
    }

    private static void drawHit(Vec3 position, float age, Camera camera, PoseStack pose, VertexConsumer surface) {
        Vec3 local = position.subtract(camera.getPosition());
        double distance = local.length();
        if (distance < 0.08) return;
        Vec3 center = local.scale(1 - Math.min(0.025, distance * 0.02) / distance);
        float radius = (float) Math.clamp(distance * 0.035, 0.025, 3) * (1 + age * 0.20F);
        pose.pushPose();
        pose.translate(center.x, center.y, center.z);
        pose.mulPose(camera.rotation());
        pose.scale(radius, radius, radius);
        int alpha = Math.round(255 * Math.min(1, (1 - age) * 1.8F));
        for (int corner = 0; corner < 4; corner++) {
            pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(90));
            hitQuad(pose, surface, 0.73F, 1.25F, 0.11F, 0, (alpha << 24) | 0x17212B);
            hitQuad(pose, surface, 0.86F, 1.12F, 0.17F, 0.02F, (alpha << 24) | 0xFFF1BE);
        }
        pose.popPose();
    }

    private static void drawBeamEnd(EnergyBeamEndPayload end, Camera camera, PoseStack pose, MultiBufferSource buffers) {
        boolean firstPerson = !camera.isDetached() && camera.getEntity().getId() == end.owner();
        Vec3 origin = end.turns().getFirst();
        Vec3 offset = firstPerson ? end.view() : end.muzzle().scale(0.45).add(0, -0.25, 0);
        Vec3 firstEnd = end.turns().size() > 1 ? end.turns().get(1) : end.end();
        Vec3 muzzle = origin.add(offset.scale(Math.min(1, origin.distanceTo(firstEnd) / Math.max(0.01, 2 * offset.length()))));
        var beam = begin(muzzle, camera, pose, buffers, end.width(), end.radius(), end.argb(), firstPerson);
        for (int i = 1; i < end.turns().size(); i++) beam.extend(end.turns().get(i));
        beam.extend(end.end());
        beam.draw();
        pose.popPose();
    }

    private static void hitQuad(PoseStack pose, VertexConsumer surface, float inner, float outer, float gap, float z, int color) {
        hitVertex(pose, surface, inner * (1 - gap), inner * gap, z, color);
        hitVertex(pose, surface, outer * (1 - gap), outer * gap, z, color);
        hitVertex(pose, surface, outer * gap, outer * (1 - gap), z, color);
        hitVertex(pose, surface, inner * gap, inner * (1 - gap), z, color);
    }

    private static void hitVertex(PoseStack pose, VertexConsumer surface, float x, float y, float z, int color) {
        surface.addVertex(pose.last(), x, y, z).setColor(color).setUv(0, 0)
            .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
    }

    private static final class BurstBeam {
        private ImaginaryEnergyProjectile newest;
        private List<ImaginaryEnergyProjectile> curve;
        private double reachSqr;
        private Vec3 farthestHead;

        void include(ImaginaryEnergyProjectile shot, float partialTick) {
            if (shot.curvedBeam()) {
                if (curve == null) curve = new ArrayList<>();
                curve.add(shot);
            }
            Vec3 head = shot.getPosition(partialTick);
            double distance = shot.beamTurns().getFirst().distanceToSqr(head);
            if (farthestHead == null || distance > reachSqr) {
                reachSqr = distance;
                farthestHead = head;
            }
            if (newest == null || shot.getId() > newest.getId()) newest = shot;
        }

        void render(Camera camera, PoseStack pose, MultiBufferSource buffers, int latestLocalBurst, float partialTick) {
            boolean firstPerson = !camera.isDetached() && camera.getEntity() == newest.getOwner();
            Vec3 origin = newest.beamTurns().getFirst();
            Vec3 muzzle = origin.add(launchOffset(newest, firstPerson));
            Vec3 direction = newest.getDeltaMovement().normalize();
            if (firstPerson && newest.beamBurst() == latestLocalBurst && Minecraft.getInstance().screen == null
                && ModKeyMappings.IMAGINARY_ENERGY_RELEASE.isDown() && newest.tickCount < 30 && origin.distanceToSqr(camera.getPosition()) < 16) {
                origin = camera.getPosition();
                direction = new Vec3(camera.getLookVector());
                muzzle = origin.add(direction.scale(0.45));
            }
            if (curve != null) {
                curve.sort(Comparator.comparingInt(ImaginaryEnergyProjectile::getId).reversed());
                var beam = begin(newest, muzzle, camera, pose, buffers);
                for (var shot : curve) {
                    Vec3 launch = shot.beamTurns().getFirst();
                    Vec3 front = shot.getPosition(partialTick);
                    double blend = Math.max(0, 1 - launch.distanceTo(front) / 4);
                    beam.extend(front.add(muzzle.subtract(launch).scale(blend)));
                }
                beam.draw();
                pose.popPose();
                return;
            }
            Vec3 head = origin.add(direction.scale(Math.sqrt(reachSqr)));
            if (head.distanceToSqr(farthestHead) > 1e-6) {
                var level = newest.level();
                var owner = newest.getOwner();
                head = level.clip(new ClipContext(origin, head, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner)).getLocation();
                var hit = ProjectileUtil.getEntityHitResult(level, owner, origin, head, new AABB(origin, head).inflate(1),
                    target -> target.canBeHitByProjectile() && !(target instanceof ImaginaryEnergyProjectile)
                        && !owner.isPassengerOfSameVehicle(target));
                if (hit != null) head = hit.getLocation();
            }
            double blend = Math.max(0, 1 - origin.distanceTo(head) / 4);
            var beam = begin(newest, muzzle, camera, pose, buffers);
            beam.extend(head.add(muzzle.subtract(origin).scale(blend)));
            beam.draw();
            pose.popPose();
        }
    }

    private static Vec3 launchOffset(ImaginaryEnergyProjectile shot, boolean firstPerson) {
        return firstPerson ? shot.viewOffset() : shot.muzzleOffset().scale(0.45).add(0, -0.25, 0);
    }

    private static Beam begin(ImaginaryEnergyProjectile shot, Vec3 muzzle, Camera camera, PoseStack pose, MultiBufferSource buffers) {
        boolean firstPerson = !camera.isDetached() && camera.getEntity() == shot.getOwner();
        return begin(muzzle, camera, pose, buffers, shot.cubeWidth(), shot.beamRadius(), shot.beamArgb(), firstPerson);
    }

    private static Beam begin(Vec3 muzzle, Camera camera, PoseStack pose, MultiBufferSource buffers,
                              float width, float radius, int argb, boolean firstPerson) {
        pose.pushPose();
        Vec3 local = muzzle.subtract(camera.getPosition());
        pose.translate(local.x, local.y, local.z);
        return new Beam(pose, buffers.getBuffer(SURFACE), muzzle, width, radius, argb, firstPerson);
    }

    private static void render(ImaginaryEnergyProjectile shot, float partialTick, Camera camera, PoseStack pose,
                               MultiBufferSource buffers) {
        var points = shot.beamTurns();
        if (points.isEmpty()) return;
        Vec3 origin = points.getFirst();
        boolean firstPerson = camera.getEntity() == shot.getOwner() && !camera.isDetached();
        Vec3 offset = launchOffset(shot, firstPerson);
        Vec3 muzzle = origin.add(offset);
        Vec3 head = shot.getPosition(partialTick);
        var beam = begin(shot, muzzle, camera, pose, buffers);
        int previous = shot.previousTurnCount();
        for (int i = 1; i < previous; i++) {
            beam.extend(points.get(i));
        }
        if (previous < points.size()) {
            Vec3 tickStart = shot.getPosition(0);
            double distance = 0;
            Vec3 from = tickStart;
            for (int i = previous; i < points.size(); i++) {
                distance += from.distanceTo(points.get(i));
                from = points.get(i);
            }
            double remaining = (distance + from.distanceTo(shot.position())) * partialTick;
            from = tickStart;
            for (int i = previous; i <= points.size(); i++) {
                Vec3 next = i == points.size() ? shot.position() : points.get(i);
                double step = from.distanceTo(next);
                if (remaining <= step) {
                    head = from.lerp(next, step == 0 ? 0 : remaining / step);
                    break;
                }
                beam.extend(next);
                from = next;
                remaining -= step;
            }
        }
        if (points.size() == 1) {
            double muzzleBlend = Math.max(0, 1 - origin.distanceTo(head) / 4);
            head = head.add(offset.scale(muzzleBlend));
        }
        beam.extend(head);
        beam.draw();
        pose.popPose();
    }

    private static final class Beam {
        private static final double FLARE_DISTANCE = 8;
        private static final int[] X = {-1, 1, 1, -1}, Y = {-1, -1, 1, 1};
        private final List<Vec3> path = new ArrayList<>();
        private final PoseStack pose;
        private final VertexConsumer surface;
        private final Vec3 muzzle;
        private final float width;
        private final float opacity;
        private final int rgb;
        private final boolean firstPerson;

        Beam(PoseStack pose, VertexConsumer surface, Vec3 muzzle, float width, float radius, int argb, boolean firstPerson) {
            this.pose = pose;
            this.surface = surface;
            this.muzzle = muzzle;
            this.width = width;
            this.rgb = argb & 0xFFFFFF;
            this.opacity = (argb >>> 24) / 255F * (1F - 0.65F * (float) (radius / EnergyReleaseSettings.Axis.RADIUS.max));
            this.firstPerson = firstPerson;
            path.add(Vec3.ZERO);
        }

        void extend(Vec3 target) {
            Vec3 point = target.subtract(muzzle);
            Vec3 next = point.subtract(path.getLast());
            if (next.lengthSqr() < 1e-10) return;
            if (path.size() > 1) {
                Vec3 previous = path.getLast().subtract(path.get(path.size() - 2));
                if (previous.dot(next) > 0 && previous.cross(next).lengthSqr() < 1e-10 * previous.lengthSqr() * next.lengthSqr()) {
                    path.set(path.size() - 1, point);
                    return;
                }
            }
            path.add(point);
        }

        private record Ring(Vec3 center, Vec3 right, Vec3 up, float radius) {}

        void draw() {
            if (path.size() < 2) return;
            Vec3 direction = path.get(1).normalize();
            Vec3 right = new Vec3(0, 1, 0).cross(direction);
            if (right.lengthSqr() < 1e-8) right = new Vec3(1, 0, 0);
            var ring = ring(Vec3.ZERO, direction, right, 0);
            double distance = 0;
            for (int i = 1; i < path.size(); i++) {
                Vec3 end = path.get(i);
                double step = end.distanceTo(path.get(i - 1));
                if (distance < FLARE_DISTANCE && distance + step > FLARE_DISTANCE) {
                    Vec3 middle = path.get(i - 1).add(direction.scale(FLARE_DISTANCE - distance));
                    var flare = ring(middle, direction, ring.right, FLARE_DISTANCE);
                    connect(ring, flare, i == 1, false);
                    ring = flare;
                }
                Vec3 next = i + 1 < path.size() ? path.get(i + 1).subtract(end).normalize() : direction;
                Vec3 tangent = direction.add(next);
                distance += step;
                var joint = ring(end, tangent.lengthSqr() < 1e-8 ? next : tangent.normalize(), ring.right, distance);
                connect(ring, joint, ring.center.equals(Vec3.ZERO), i == path.size() - 1);
                ring = joint;
                direction = next;
            }
        }

        private Ring ring(Vec3 center, Vec3 tangent, Vec3 previousRight, double distance) {
            Vec3 right = previousRight.subtract(tangent.scale(previousRight.dot(tangent)));
            if (right.lengthSqr() < 1e-8) {
                Vec3 axis = Math.abs(tangent.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
                right = axis.cross(tangent);
            }
            right = right.normalize();
            float nozzle = Math.min(0.08F, width * 0.055F);
            float radius = nozzle + (width * 0.5F - nozzle) * (float) Math.min(1, distance / FLARE_DISTANCE);
            return new Ring(center, right, tangent.cross(right), radius);
        }

        private void connect(Ring start, Ring end, boolean startCap, boolean endCap) {
            shell(start, end, 1, 0x24, startCap, endCap);
            shell(start, end, 0.76F, 0x4C, startCap, endCap);
            shell(start, end, 0.47F, 0xDA, startCap, endCap);
        }

        private void shell(Ring start, Ring end, float scale, int alpha, boolean startCap, boolean endCap) {
            int color = (Math.round(alpha * opacity * (firstPerson ? 0.55F : 1F)) << 24) | rgb;
            for (int i = 0; i < 4; i++) {
                int next = (i + 1) % 4;
                vertex(start, i, scale, color);
                vertex(start, next, scale, color);
                vertex(end, next, scale, color);
                vertex(end, i, scale, color);
                if (firstPerson) {
                    vertex(end, i, scale, color);
                    vertex(end, next, scale, color);
                    vertex(start, next, scale, color);
                    vertex(start, i, scale, color);
                }
            }
            if (endCap && !firstPerson) for (int i = 0; i < 4; i++) vertex(end, i, scale, color);
            if (startCap && !firstPerson) for (int i = 3; i >= 0; i--) vertex(start, i, scale, color);
        }

        private void vertex(Ring ring, int corner, float scale, int color) {
            float x = X[corner] * ring.radius * scale, y = Y[corner] * ring.radius * scale;
            surface.addVertex(pose.last(), (float) (ring.center.x + x * ring.right.x + y * ring.up.x),
                    (float) (ring.center.y + x * ring.right.y + y * ring.up.y),
                    (float) (ring.center.z + x * ring.right.z + y * ring.up.z))
                .setColor(color).setUv(0, 0).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
        }
    }
}
