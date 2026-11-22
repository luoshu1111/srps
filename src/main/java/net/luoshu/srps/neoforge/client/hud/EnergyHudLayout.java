package net.luoshu.srps.neoforge.client.hud;

import net.luoshu.srps.neoforge.config.PathUiConfig;

record EnergyHudLayout(double x, double y, double scale) {
    static final int WIDTH = 128, HEIGHT = 16, MARGIN = 4;

    static EnergyHudLayout load() {
        var config = PathUiConfig.ENERGY_HUD;
        return new EnergyHudLayout(config.x(), config.y(), config.scale());
    }

    void save() {
        PathUiConfig.ENERGY_HUD.save(x, y, scale);
    }

    record Bounds(int left, int top, int width, int height, float scale) {
        int right() { return left + width; }
        int bottom() { return top + height; }

        Drag beginDrag(double x, double y) {
            if (x < left - 3 || x > right() + 3 || y < top - 3 || y > bottom() + 3) return null;
            int cornerX = x <= left + 5 ? -1 : x >= right() - 5 ? 1 : 0;
            int cornerY = y <= top + 5 ? -1 : y >= bottom() - 5 ? 1 : 0;
            return new Drag(this, x, y, cornerX, cornerY);
        }
    }

    record Drag(Bounds start, double startX, double startY, int cornerX, int cornerY) {
        EnergyHudLayout update(EnergyHudLayout layout, double x, double y, int width, int height) {
            double dx = x - startX, dy = y - startY;
            if (cornerX == 0 || cornerY == 0) return layout.at(start.left + dx, start.top + dy, width, height);
            return layout.resize(start, cornerX, cornerY, dx, dy, width, height);
        }
    }

    Bounds bounds(int screenWidth, int screenHeight) {
        float fit = (float) Math.min(scale, Math.min(Math.max(1, screenWidth - 2 * MARGIN) / (double) WIDTH,
            Math.max(1, screenHeight - 2 * MARGIN) / (double) HEIGHT));
        int w = Math.round(WIDTH * fit), h = Math.round(HEIGHT * fit);
        return new Bounds(MARGIN + (int) Math.round(x * (screenWidth - w - 2 * MARGIN)),
            MARGIN + (int) Math.round(y * (screenHeight - h - 2 * MARGIN)), w, h, fit);
    }

    private EnergyHudLayout at(double left, double top, int screenWidth, int screenHeight) {
        var bounds = bounds(screenWidth, screenHeight);
        int travelX = screenWidth - bounds.width - 2 * MARGIN, travelY = screenHeight - bounds.height - 2 * MARGIN;
        return new EnergyHudLayout(travelX > 0 ? Math.clamp((left - MARGIN) / travelX, 0, 1) : x,
            travelY > 0 ? Math.clamp((top - MARGIN) / travelY, 0, 1) : y, scale);
    }

    private EnergyHudLayout resize(Bounds start, int cornerX, int cornerY, double dx, double dy, int screenWidth, int screenHeight) {
        double change = (cornerX * dx * WIDTH + cornerY * dy * HEIGHT) / (WIDTH * WIDTH + HEIGHT * HEIGHT);
        double availableWidth = cornerX < 0 ? start.right() - MARGIN : screenWidth - MARGIN - start.left();
        double availableHeight = cornerY < 0 ? start.bottom() - MARGIN : screenHeight - MARGIN - start.top();
        double limit = Math.min(availableWidth / WIDTH, availableHeight / HEIGHT);
        double nextScale = PathUiConfig.EnergyHud.clampScale(Math.min(start.scale + change, limit));
        var resized = new EnergyHudLayout(x, y, nextScale);
        var bounds = resized.bounds(screenWidth, screenHeight);
        return resized.at(cornerX < 0 ? start.right() - bounds.width : start.left,
            cornerY < 0 ? start.bottom() - bounds.height : start.top, screenWidth, screenHeight);
    }
}
