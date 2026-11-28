package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.rendering.GUIContext;
import net.minecraft.util.Mth;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryStack;

final class PathTooltipBackdrop extends UIElement {
    private static int texture, framebuffer, textureWidth, textureHeight;

    @Override public void drawBackgroundTexture(GUIContext context) {
        var theme = PathUiSkin.current();
        if (theme.blurTooltipBackground() && theme.backgroundImage().isPresent()) drawBlur(context);
        super.drawBackgroundTexture(context);
    }

    private void drawBlur(GUIContext context) {
        context.graphics.flush();
        context.enableScissor(getPositionX(), getPositionY(), getSizeWidth(), getSizeHeight());
        try (var stack = MemoryStack.stackPush()) {
            var box = stack.mallocInt(4);
            GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, box);
            int left = Math.max(0, box.get(0)), bottom = Math.max(0, box.get(1));
            int right = Math.min(context.surface.framebufferWidth(), box.get(0) + box.get(2));
            int top = Math.min(context.surface.framebufferHeight(), box.get(1) + box.get(3));
            blur(left, bottom, right - left, top - bottom, context.surface.guiScale());
        } finally {
            context.disableScissor();
        }
    }

    static void blur(int x, int y, int width, int height, double guiScale) {
        if (width < 2 || height < 2) return;
        int level = Mth.log2(Math.min(Math.min(width, height), Math.max(2, (int)Math.round(3 * guiScale))));
        int draw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int read = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int boundTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            if (texture == 0) {
                texture = GL11.glGenTextures();
                framebuffer = GL30.glGenFramebuffers();
            }
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, draw);
            if (width != textureWidth || height != textureHeight) {
                GL11.glCopyTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, x, y, width, height, 0);
                textureWidth = width;
                textureHeight = height;
            } else {
                GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, x, y, width, height);
            }
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, level);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer);
            GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, level);
            GL30.glBlitFramebuffer(0, 0, width >> level, height >> level, x, y, x + width, y + height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, boundTexture);
        }
    }

    static void clear() {
        if (texture == 0) return;
        GL30.glDeleteFramebuffers(framebuffer);
        GL11.glDeleteTextures(texture);
        framebuffer = texture = textureWidth = textureHeight = 0;
    }
}
