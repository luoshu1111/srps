package net.luoshu.srps.neoforge.client.hud;

public final class EnergyHudLayoutChecks {
    public static void run() {
        var layout = new EnergyHudLayout(.5, .5, 1);
        var start = layout.bounds(640, 360);
        for (int x : new int[]{-1, 1}) for (int y : new int[]{-1, 1}) {
            int mouseX = x < 0 ? start.left() : start.right(), mouseY = y < 0 ? start.top() : start.bottom();
            var drag = start.beginDrag(mouseX, mouseY);
            var resized = drag.update(layout, mouseX + x * start.width() * .5, mouseY + y * start.height() * .5,
                640, 360).bounds(640, 360);
            if (resized.width() != Math.round(start.width() * 1.5) || resized.height() != Math.round(start.height() * 1.5)
                || (x < 0 ? start.right() != resized.right() : start.left() != resized.left())
                || (y < 0 ? start.bottom() != resized.bottom() : start.top() != resized.top()))
                throw new AssertionError("energy_hud_resize_anchor");
        }
        if (start.beginDrag(start.left() - 4, start.top()) != null)
            throw new AssertionError("energy_hud_outside_drag");
        var body = start.beginDrag(start.left() + start.width() / 2, start.top() + start.height() / 2);
        var moved = body.update(layout, 10000, -10000, 640, 360);
        if (moved.scale() != layout.scale()) throw new AssertionError("energy_hud_move_preserves_scale");
        for (int width : new int[]{120, 320, 1920}) {
            var edge = moved.bounds(width, 240);
            if (edge.right() != width - EnergyHudLayout.MARGIN || edge.top() != EnergyHudLayout.MARGIN
                || edge.left() < EnergyHudLayout.MARGIN || edge.bottom() > 240 - EnergyHudLayout.MARGIN)
                throw new AssertionError("energy_hud_viewport_bounds");
        }
        var fill = new ImaginaryEnergyHud.FillAnimation();
        if (fill.sample(1, 1, 0, false) != 1 || fill.sample(1, 0, 20, false) != 1
            || fill.sample(1, 1, 80, false) != .5 || fill.sample(1, 1, 140, false) != .75
            || fill.sample(1, 1, 200, false) != 1 || fill.sample(1, 0, 210, true) != 0
            || fill.sample(2, .4, 220, false) != .4 || fill.sample(2, .8, 1000, false) != .8)
            throw new AssertionError("energy_hud_fill_transition");
        if (ImaginaryEnergyHud.shortfallLift(0) != 0 || ImaginaryEnergyHud.shortfallLift(75) != 1
            || ImaginaryEnergyHud.shortfallLift(150) != 0 || ImaginaryEnergyHud.shortfallLift(225) != 1
            || ImaginaryEnergyHud.shortfallLift(300) != 0 || ImaginaryEnergyHud.shortfallLift(375) != 0)
            throw new AssertionError("energy_hud_two_shortfall_bounces");
    }
}
