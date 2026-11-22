package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.lowdragmc.lowdraglib2.client.shader.LDLibShaders;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.*;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;

@OnlyIn(Dist.CLIENT)
public final class PathGalaxy {
    private static final double TURN_SPEED = Math.PI / 120;
    private static final long ENTRY_NANOS = 792_000_000L;
    private static final float[] GLOW_FALLOFF = new float[5];
    private static final int SEGMENTS = 12;
    private static final float[] COS = new float[SEGMENTS + 1], SIN = new float[SEGMENTS + 1];
    private static final Particle[] STARS = particles(4800, false), CLOUDS = particles(340, true);
    private static double elapsed;
    private final UIElement canvas;
    private final List<UIElement> cards;
    private final Vector3f[] cardPositions;
    private final Vector3f projected = new Vector3f();
    private long firstDraw;
    private float entry;
    private long lastFrame = System.nanoTime();

    static {
        for (int i = 0; i < GLOW_FALLOFF.length; i++)
            GLOW_FALLOFF[i] = (float)Math.pow(1 - i / 4f, 2.7);
        for (int i = 0; i <= SEGMENTS; i++) {
            COS[i] = (float)Math.cos(i * Math.PI * 2 / SEGMENTS);
            SIN[i] = (float)Math.sin(i * Math.PI * 2 / SEGMENTS);
        }
    }

    public static UIElement cardLayer() {
        return new UIElement() {
            @Override public void drawContents(GUIContext context) {
                super.drawContents(context);
                if (!isCulled() && getStyle().opacity() < 1 && !context.visualLayers.isEmpty())
                    LDLibShaders.getVisualLayerShader().setSampler("DiffuseSampler", context.visualLayers.top().textureId());
            }
        };
    }

    PathGalaxy(UIElement canvas, UIElement cardLayer, Button rotation) {
        this.canvas = canvas;
        cards = cardLayer.getChildren();
        cardPositions = new Vector3f[cards.size()];
        Arrays.setAll(cardPositions, i -> new Vector3f());
        entry = PathUiSkin.reducedMotion() || PathPageTransition.active() ? 1 : 0;
        cardLayer.getStyle().opacity(entry);
        cardLayer.setVisible(entry > 0);
        canvas.getChildren().stream().filter(child -> child.hasClass("constellation-center")).forEach(center -> {
            center.setAllowHitTest(false);
            center.getChildren().forEach(child -> child.setAllowHitTest(false));
        });
        PathVisuals.actionIcon(rotation,"rotation",() -> rotating() ? 1 : 0);
        rotation.style(style -> style.tooltips(Texts.component(rotating() ? "srps.path_galaxy.text_2" : "srps.path_galaxy.text_1")));
        rotation.setActive(!PathUiSkin.reducedMotion());
        rotation.setOnClick(event -> {
            if (event.button != 0) return;
            PathUiConfig.GALAXY_ROTATION.set(!PathUiConfig.GALAXY_ROTATION.get());
            PathUiConfig.SPEC.save();
            rotation.style(style -> style.tooltips(Texts.component(rotating() ? "srps.path_galaxy.text_2" : "srps.path_galaxy.text_1")));
            lastFrame = System.nanoTime();
        });
        canvas.addEventListener(UIEvents.LAYOUT_CHANGED, event -> positionCards());
        canvas.getStyle().backgroundTexture((g, mx, my, x, y, w, h, partialTick) -> {
            if (w <= 0 || h <= 0) return;
            boolean reducedMotion = PathUiSkin.reducedMotion();
            if (rotation.isActive() == reducedMotion) rotation.setActive(!reducedMotion);
            long now = System.nanoTime();
            if (firstDraw == 0) firstDraw = now;
            boolean transitioning = PathConstellationTransition.active();
            if (entry < 1 && (!transitioning || reducedMotion)) {
                entry = reducedMotion ? 1 : entryProgress(now - firstDraw);
                cardLayer.getStyle().opacity(entry);
                cardLayer.setVisible(entry > 0);
            }
            boolean moving = !reducedMotion && PathUiConfig.GALAXY_ROTATION.get()
                && !transitioning && !cardLayer.isSelfOrChildHover();
            elapsed += advance((now - lastFrame) / 1e9, moving);
            lastFrame = now;
            positionCards();
            draw(g, (float)x, (float)y, w, h);
        });
    }

    private static boolean rotating() {
        return PathUiConfig.GALAXY_ROTATION.get() && !PathUiSkin.reducedMotion();
    }

    static double advance(double seconds, boolean moving) {
        return moving ? Math.clamp(seconds, 0, .1) : 0;
    }

    static float entryProgress(long nanos) {
        float remaining = 1 - Math.clamp(nanos / (float)ENTRY_NANOS, 0, 1);
        return 1 - remaining * remaining;
    }

    static void project(float width, float height, double radius, double angle, double elevation, Vector3f result) {
        projectPoint(width, height, Math.cos(angle) * radius, Math.sin(angle) * radius, elevation, result);
    }

    private static void projectPoint(float width, float height, double horizontal, double depth, double elevation, Vector3f result) {
        float perspective = (float)(1 / (1 - depth * .14));
        float rx = Math.max(0, width - 76) * .42f, ry = Math.max(0, height - 64) * .40f;
        result.set(width * .5f + (float)horizontal * rx * perspective,
            height * .50f + (float)(depth - horizontal * .24 - elevation) * ry * perspective,
            perspective);
    }

    static void nodePosition(float width, float height, int index, int count, double phase, float entry, Vector3f result) {
        int rings = Math.max(1, (count + 7) / 8), ring = index / 8;
        int slots = Math.min(8, count - ring * 8);
        double radius = rings == 1 ? 1 : 1 - ring * .48 / Math.max(1, rings - 1);
        double angle = -.55 + (index % 8) * Math.PI * 2 / Math.max(1, slots) + ring * .4 + phase;
        project(width, height, radius * entry, angle - (1 - entry) * Math.PI / 2, 0, result);
    }

    private void positionCards() {
        float w = canvas.getContentWidth(), h = canvas.getContentHeight();
        if (w <= 0 || h <= 0) return;
        for (int i = 0; i < cards.size(); i++) {
            var card = cards.get(i);
            var point = cardPositions[i];
            nodePosition(w, h, i, cards.size(), elapsed * TURN_SPEED, entry, point);
            float scale = point.z;
            float left = point.x - card.getSizeWidth() * scale / 2;
            float top = point.y - card.getSizeHeight() * scale / 2;
            var transform = card.getStyle().transform2D();
            if (transform.translate().resolveX(card.getSizeWidth()) != left
                || transform.translate().resolveY(card.getSizeHeight()) != top || transform.scale().x != scale)
                card.transform(t -> t.pivot(0, 0).translate(left, top).scale(scale));
            int depth = scale > 1 ? 2 : 1;
            if (card.getStyle().zIndex() != depth) card.getStyle().zIndex(depth);
        }
    }

    private void draw(GuiGraphics graphics, float x, float y, float width, float height) {
        if (width < 1 || height < 1) return;
        var buffer = graphics.bufferSource().getBuffer(RenderType.guiOverlay());
        var pose = graphics.pose().last().pose();
        double phase = elapsed * TURN_SPEED;
        double cos = Math.cos(phase), sin = Math.sin(phase);
        double shimmerCos = Math.cos(elapsed * .38), shimmerSin = Math.sin(elapsed * .38);
        float cx = x + width / 2, cy = y + height / 2;
        glow(buffer, pose, cx, cy, width * .42f, height * .38f, 0x496580, 20);
        for (var cloud : CLOUDS) {
            cloud.project(width, height, cos, sin, projected);
            float size = cloud.size * Math.min(width, height * 2) * projected.z;
            glow(buffer, pose, x + projected.x, y + projected.y, size, size * .46f, cloud.color, cloud.alpha);
        }
        glow(buffer, pose, cx, cy, width * .23f, height * .27f, 0xD5B77B, 52);
        glow(buffer, pose, cx, cy, width * .12f, height * .16f, 0xF4DFB6, 105);
        for (var star : STARS) {
            star.project(width, height, cos, sin, projected);
            float px = x + projected.x, py = y + projected.y;
            if (px < x + 4 || px > x + width - 4 || py < y + 4 || py > y + height - 4) continue;
            float brightness = (.80f + .20f * (float)(shimmerSin * star.shimmerCos + shimmerCos * star.shimmerSin)) * projected.z;
            float size = star.size * projected.z;
            if (star.size > .8f) glow(buffer, pose, px, py, size * 5, size * 5, star.color, star.alpha * .35f);
            dot(buffer, pose, px, py, size, alpha(star.color, star.alpha * brightness));
        }
        glow(buffer, pose, cx, cy, width * .035f, height * .055f, 0xFFF3D5, 165);
        glow(buffer, pose, cx, cy, width * .075f, .65f, 0xE4EFF5, 65);
        for (int i = 0; i < cards.size(); i++) {
            var point = cardPositions[i];
            glow(buffer, pose, x + point.x, y + point.y - 4 * point.z,
                26 * point.z, 23 * point.z, 0x9DB4C5, entry * (cards.get(i).isSelfOrChildHover() ? 80 : 36));
        }
    }

    private static Particle[] particles(int count, boolean clouds) {
        var random = new Random(clouds ? 58134 : 91207);
        var result = new Particle[count];
        for (int i = 0; i < count; i++) {
            boolean core = !clouds && i % 4 == 0;
            double radius = core ? Math.pow(random.nextDouble(), 1.6) * .42
                : .06 + Math.pow(random.nextDouble(), .85) * 1.10;
            double angle = i % 3 * Math.PI * 2 / 3 + Math.log(radius + .12) * 2.5;
            angle += random.nextGaussian() * (clouds ? .15 : .19);
            if (core || !clouds && i % 7 == 0) angle = random.nextDouble() * Math.PI * 2;
            double elevation = random.nextGaussian() * (core ? .09 : clouds ? .045 : .065);
            boolean warm = radius < .35 || random.nextInt(5) == 0;
            int color = warm ? 0xE8CEA1 : i % 3 == 0 ? 0x8AAAC8 : 0xD3E6EF;
            float size = clouds ? .035f + random.nextFloat() * .04f : .19f + (float)Math.pow(random.nextDouble(), 5) * .6f;
            if (!clouds && i % 55 == 0) size = .9f + random.nextFloat() * .3f;
            float opacity = clouds ? 12 + random.nextFloat() * 14 : 50 + random.nextFloat() * 155;
            if (clouds && i % 5 == 0) {color = 0x080D13; opacity = 60;}
            result[i] = new Particle(radius * Math.cos(angle), radius * Math.sin(angle), elevation,
                Math.cos(angle * 7), Math.sin(angle * 7), size, opacity, color);
        }
        return result;
    }

    static void addSpace(UIElement root) {
        var space=new UIElement().addClass("galaxy-space");space.setAllowHitTest(false);
        root.addChildAt(space,0);
        space.getStyle().backgroundTexture((g,mx,my,x,y,w,h,pt) -> {
            var pose=g.pose().last().pose();
            var first=pose.transformPosition(new Vector3f((float)x,(float)y,0));
            var last=pose.transformPosition(new Vector3f((float)x+w,(float)y+h,0));
            g.enableScissor((int)Math.ceil(first.x),(int)Math.ceil(first.y),(int)Math.floor(last.x),(int)Math.floor(last.y));
            try {drawSpace(g,(float)x,(float)y,(float)x+w,(float)y+h,1);}
            finally {g.disableScissor();}
        });
    }

    static void drawSpace(GuiGraphics graphics,float left,float top,float right,float bottom,float opacity) {
        var buffer=graphics.bufferSource().getBuffer(RenderType.guiOverlay());
        var pose=graphics.pose().last().pose();
        int firstX=(int)Math.floor(left/80)-2,lastX=(int)Math.ceil(right/80)+2;
        int firstY=(int)Math.floor(top/80)-2,lastY=(int)Math.ceil(bottom/80)+2;
        for(int row=firstY;row<=lastY;row++)for(int column=firstX;column<=lastX;column++) {
            long cell=spaceSeed(column,row);
            if((cell&3)==0) {
                float cx=column*80+fraction(cell,8)*80,cy=row*80+fraction(cell,24)*80;
                int color=(cell&4)==0?0x6387AC:0xA28B64;
                glow(buffer,pose,cx,cy,85+fraction(cell,40)*45,65+fraction(cell,16)*35,color,opacity*14);
            }
            for(int star=0;star<6;star++) {
                long seed=spaceSeed(cell,star);
                float px=column*80+fraction(seed,4)*80,py=row*80+fraction(seed,24)*80;
                if(px<left-5 || px>right+5 || py<top-5 || py>bottom+5)continue;
                float shimmer=.82f+.18f*(float)Math.sin(elapsed*.22+fraction(seed,40)*Math.PI*2);
                float size=.3f+fraction(seed,16)*.55f;
                float strength=(45+fraction(seed,32)*100)*shimmer*opacity;
                int color=(seed&7)==0?0xE8CEA1:0xBCD5E5;
                if((seed&15)==0)glow(buffer,pose,px,py,size*7,size*7,color,strength*.42f);
                dot(buffer,pose,px,py,size,alpha(color,strength));
            }
        }
    }

    static long spaceSeed(long x,long y) {
        long seed=x*0x9E3779B97F4A7C15L+y*0x632BE59BD9B4E019L+71933;
        seed=(seed^(seed>>>30))*0xBF58476D1CE4E5B9L;
        seed=(seed^(seed>>>27))*0x94D049BB133111EBL;
        return seed^(seed>>>31);
    }

    private static float fraction(long seed,int shift) {
        return ((seed>>>shift)&65535)/65536f;
    }

    private static int alpha(int rgb, float value) {
        return Math.clamp(Math.round(value), 0, 255) << 24 | rgb;
    }

    private static void dot(VertexConsumer buffer, Matrix4f pose, float x, float y, float size, int color) {
        float half = size / 2;
        buffer.addVertex(pose, x - half, y - half, 0).setColor(color);
        buffer.addVertex(pose, x - half, y + half, 0).setColor(color);
        buffer.addVertex(pose, x + half, y + half, 0).setColor(color);
        buffer.addVertex(pose, x + half, y - half, 0).setColor(color);
    }

    private static void glow(VertexConsumer buffer, Matrix4f pose, float x, float y, float rx, float ry, int rgb, float opacity) {
        for (int ring = 0; ring < 4; ring++) {
            float inner = ring / 4f, outer = (ring + 1) / 4f;
            int a = alpha(rgb, opacity * GLOW_FALLOFF[ring]);
            if ((a >>> 24) == 0) break;
            int b = alpha(rgb, opacity * GLOW_FALLOFF[ring + 1]);
            for (int i = 0; i < SEGMENTS; i++) {
                buffer.addVertex(pose, x + COS[i] * rx * inner, y + SIN[i] * ry * inner, 0).setColor(a);
                buffer.addVertex(pose, x + COS[i + 1] * rx * inner, y + SIN[i + 1] * ry * inner, 0).setColor(a);
                buffer.addVertex(pose, x + COS[i + 1] * rx * outer, y + SIN[i + 1] * ry * outer, 0).setColor(b);
                buffer.addVertex(pose, x + COS[i] * rx * outer, y + SIN[i] * ry * outer, 0).setColor(b);
            }
        }
    }

    private record Particle(double x, double depth, double elevation, double shimmerCos, double shimmerSin,
                            float size, float alpha, int color) {
        void project(float width, float height, double cos, double sin, Vector3f result) {
            projectPoint(width, height, x * cos - depth * sin, depth * cos + x * sin, elevation, result);
        }
    }
}
