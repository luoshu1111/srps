package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.data.Transform2D;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.style.PropertyRegistry;
import com.lowdragmc.lowdraglib2.gui.util.DrawerHelper;
import com.lowdragmc.lowdraglib2.math.interpolate.Eases;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

// 客户端分组进场与沿参考连接线运行的亮点，不驱动任何游戏数值。
@OnlyIn(Dist.CLIENT)
public final class PathUiMotion {
    private static final double[][] ROUTE = {{0.006, 0.077}, {0.292, 0.077}, {0.372, 0.65},
        {0.731, 0.65}, {0.807, 0.921}, {0.879, 0.921}, {0.905, 0.737}, {0.998, 0.737}};
    private PathUiMotion() {}
    public static void reveal(UIElement element) {
        if(Boolean.getBoolean("srps.ui.reducedMotion"))return;
        element.getStyle().color(0x33FFFFFF);
        element.animation().duration(.22f).ease(Eases.QUAD_OUT).style(PropertyRegistry.COLOR,0xFFFFFFFF).start();
    }
    public static void enter(UIElement element, float delay, float offset) {
        if (Boolean.getBoolean("srps.ui.reducedMotion")) return;
        var start = new long[1];
        var played = new boolean[1];
        element.setVisible(false);
        element.addEventListener(UIEvents.TICK, event -> {
            if (played[0] || element.getModularUI() == null) return;
            if (start[0] == 0) start[0] = System.nanoTime();
            if ((System.nanoTime() - start[0]) / 1000000000.0 < delay * 1.2) return;
            played[0] = true;
            element.setVisible(true);
            animate(element, 0);
        });
    }
    public static void stagger(UIElement container, String selector) {
        if (Boolean.getBoolean("srps.ui.reducedMotion")) return;
        for(var element:container.select(selector).toList())element.setVisible(false);
        var start = new long[1];
        var shown = new java.util.HashSet<UIElement>();
        container.addEventListener(UIEvents.TICK, event -> {
            if (container.getModularUI() == null) return;
            var elements = container.select(selector).toList();
            if (start[0] == 0) {
                start[0] = System.nanoTime();
                for (var element : elements) element.setVisible(false);
            }
            int index = 0;
            for (var element : elements) {
                if ((System.nanoTime() - start[0]) / 1000000000.0 >= index++ * 0.054 && shown.add(element)) {
                    element.setVisible(true);
                    animate(element, 0);
                }
            }
        });
    }
    private static void animate(UIElement element, float offset) {
        element.getStyle().color(0x44FFFFFF).transform2D(new Transform2D().translate(offset, 0));
        element.animation().duration(0.36F).ease(Eases.QUAD_OUT)
            .style(PropertyRegistry.COLOR, 0xFFFFFFFF).style(PropertyRegistry.TRANSFORM_2D, new Transform2D()).start();
    }
    public static void trace(UIElement element) {
        if (Boolean.getBoolean("srps.ui.reducedMotion")) return;
        long start = System.nanoTime();
        element.getStyle().overlayTexture((graphics, mouseX, mouseY, x, y, width, height, partialTick) -> {
            double total = 0;
            for (int i = 1; i < ROUTE.length; i++) total += length(i, width, height);
            double head = ((System.nanoTime() - start) / 2400000000.0 % 1) * total;
            for (int tail = 15; tail >= 0; tail--) {
                double distance = (head - tail * total * 0.004 + total) % total;
                int segment = 1;
                while (segment < ROUTE.length - 1 && distance > length(segment, width, height)) {
                    distance -= length(segment++, width, height);
                }
                double t = distance / length(segment, width, height);
                float px = x + (float) ((ROUTE[segment - 1][0] * (1 - t) + ROUTE[segment][0] * t) * width);
                float py = y + (float) ((ROUTE[segment - 1][1] * (1 - t) + ROUTE[segment][1] * t) * height);
                int alpha = 255 - tail * 14;
                DrawerHelper.drawSolidRect(graphics, px - 0.65F, py - 0.65F, 1.3F, 1.3F, alpha << 24 | 0xFFFFFF);
            }
        });
    }
    private static double length(int segment, float width, float height) {
        return Math.hypot((ROUTE[segment][0] - ROUTE[segment - 1][0]) * width,
            (ROUTE[segment][1] - ROUTE[segment - 1][1]) * height);
    }
}
