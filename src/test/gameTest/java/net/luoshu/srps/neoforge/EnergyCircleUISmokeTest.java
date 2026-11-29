package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Slider;
import com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay;
import com.mojang.logging.LogUtils;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinDef.LPARAM;
import com.sun.jna.platform.win32.WinDef.WPARAM;
import java.util.concurrent.CompletableFuture;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.client.ui.EnergyPathBoard;
import net.luoshu.srps.neoforge.system.skill.EnergyFlightPath;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings;
import net.luoshu.srps.neoforge.ui.energy.ImaginaryEnergyMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.slf4j.Logger;

@EventBusSubscriber(modid="srps", value=Dist.CLIENT)
public final class EnergyCircleUISmokeTest {
    private static final int SAMPLES = 64, LAPS = 4;
    private static final int MOUSE_MOVE = 0x0200, LEFT_DOWN = 0x0201, LEFT_UP = 0x0202;
    private static final double START_RADIUS = 0.55, GROWTH = 1.4;
    private static final Logger LOG = LogUtils.getLogger();
    private static int ticks, stage, wait, sample, missed;
    private static UIElement canvas;
    private static EnergyPathBoard board;
    private static CompletableFuture<Boolean> saved;
    private static HWND windowHandle;
    private static int clientX, clientY;
    private static boolean held;
    private static boolean resumed;
    private static EnergyFlightPath firstStroke;
    private static EnergyReleaseSettings originalSettings;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) throws Exception {
        boolean frameTest = Boolean.getBoolean("srps.energyFrameSmoke");
        if (!frameTest && !Boolean.getBoolean("srps.energyCircleSmoke")) return;
        var mc = Minecraft.getInstance();
        try {
            if (++ticks > 2400) throw new IllegalStateException("energy_circle_timeout_" + stage);
            if (mc.player == null || mc.getSingleplayerServer() == null || ticks < 100) return;
            if (stage == 0) {
                stage++;
                var server = mc.getSingleplayerServer();
                var id = mc.player.getUUID();
                server.execute(() -> {
                    var player = server.getPlayerList().getPlayer(id);
                    originalSettings = player.getData(SrpsPathData.ENERGY_RELEASE_SETTINGS);
                    ImaginaryEnergyMenu.open(player);
                });
                return;
            }
            if (!(mc.screen instanceof ModularUIContainerScreen screen)) return;
            if (frameTest && stage >= 7) {
                if (++wait < 10) return;
                wait = 0;
                if (stage == 7) {
                    UiTestInteractions.click(screen, "energy-path-open");
                } else {
                    board = (EnergyPathBoard) UiTestInteractions.element(screen, "energy-path-board");
                    var relative = (Button) UiTestInteractions.element(screen, "energy-frame-relative");
                    if (board.frame() != EnergyReleaseSettings.Frame.RELATIVE || relative.select(".path-action-glyph").findAny().isEmpty())
                        throw new AssertionError("frame_selection_after_return");
                    var save = UiTestInteractions.element(screen, "energy-release-save");
                    if (relative.getParent() != save.getParent() || relative.getPositionX() + relative.getSizeWidth() > save.getPositionX()
                        || board.select(".energy-path-height .ability-slider").findFirst().filter(Slider.Horizontal.class::isInstance).isEmpty())
                        throw new AssertionError("board_footer_layout");
                    boolean compact = board.hasClass("compact-board");
                    Screenshot.grab(mc.gameDirectory, compact ? "energy-frame-compact.png" : "energy-frame.png",
                        mc.getMainRenderTarget(), message -> {});
                    if (stage == 8) {
                        board.layout(layout -> layout.maxWidth(250));
                    } else {
                        if (!compact) throw new AssertionError("frame_compact_layout");
                        UiTestInteractions.click(screen, "energy-frame-relative");
                        if (board.frame() != EnergyReleaseSettings.Frame.VIEW) throw new AssertionError("compact_view_choice");
                        UiTestInteractions.click(screen, "energy-frame-relative");
                        firstStroke = board.draftPath();
                        UiTestInteractions.click(screen, "energy-release-save");
                        stage = 6;
                        return;
                    }
                }
                stage++;
                return;
            }
            if (stage == 1) {
                var open = UiTestInteractions.element(screen, "energy-path-open");
                if (!open.isActive() || ++wait < 12) return;
                if (frameTest) {
                    var rows = (ScrollerView) UiTestInteractions.element(screen, "imaginary-energy-content")
                        .select(".path-info-scroll").findFirst().orElseThrow();
                    if (rows.verticalScroller.isDisplayed() || rows.getScrollerViewStyle().verticalScrollDisplay() != ScrollDisplay.NEVER)
                        throw new AssertionError("parameter_list_scrollbar_visible");
                    for (var axis : EnergyReleaseSettings.Axis.values()) {
                        if (!(UiTestInteractions.element(screen, "energy-release-" + axis.id) instanceof Slider.Horizontal slider)
                            || !slider.isActive()) throw new AssertionError("missing_parameter_slider_" + axis.id);
                    }
                    if (wait == 12) Screenshot.grab(mc.gameDirectory, "energy-parameter-list.png", mc.getMainRenderTarget(), message -> {});
                    if (rows.getContainerHeight() > rows.viewPort.getContentHeight()) {
                        if (wait == 12) {
                            var first = UiTestInteractions.element(screen, "energy-release-" + EnergyReleaseSettings.Axis.ENERGY.id);
                            var name = first.getParent().select(".muted").findFirst().orElseThrow();
                            var mouse = UiTestInteractions.center(screen, name);
                            UiTestInteractions.hover(screen, mouse);
                            for (int i = 0; i < 20; i++) screen.mouseScrolled(mouse.x, mouse.y, 0, -1);
                        }
                        if (wait < 16) return;
                        var last = UiTestInteractions.element(screen, "energy-release-" + EnergyReleaseSettings.Axis.SPEED.id);
                        var end = UiTestInteractions.center(screen, last);
                        UiTestInteractions.hover(screen, end);
                        var hit = screen.getMenu().getModularUI().getLastHoveredElement();
                        while (hit != null && hit != last) hit = hit.getParent();
                        if (hit == null) throw new AssertionError("last_parameter_unreachable_by_wheel " + end + " scroll=" + rows.verticalScroller.getValue());
                    }
                }
                UiTestInteractions.click(screen, "energy-path-open");
                stage++;
                wait = 0;
                return;
            }
            if (stage == 2) {
                if (++wait < 15) return;
                board = (EnergyPathBoard) UiTestInteractions.element(screen, "energy-path-board");
                if (frameTest) {
                    UiTestInteractions.click(screen, "energy-frame-relative");
                    if (board.frame() != EnergyReleaseSettings.Frame.RELATIVE) throw new AssertionError("board_frame_choice");
                    var mouse = UiTestInteractions.center(screen, UiTestInteractions.element(screen, "energy-frame-relative"));
                    NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonPressed.Pre(screen, mouse.x, mouse.y, GLFW.GLFW_MOUSE_BUTTON_RIGHT));
                    if (!UiTestInteractions.element(screen, "energy-path-open").isDisplayed())
                        throw new AssertionError("board_right_click_did_not_restore_parameters");
                    wait = 0;
                    stage = 7;
                    return;
                }
                canvas = board.select(".energy-path-canvas").findFirst().orElseThrow();
                if (!points().points().isEmpty()) throw new IllegalStateException("energy_circle_requires_empty_test_draft");
                windowHandle = new HWND(Pointer.createConstant(GLFWNativeWin32.glfwGetWin32Window(mc.getWindow().getWindow())));
                move(mc, screen, 0);
                stage++;
                wait = 0;
                return;
            }
            if (!frameTest && !mc.isWindowActive()) throw new IllegalStateException("energy_circle_focus_lost");
            if (stage == 6) {
                if (saved != null && saved.isDone() && saved.join()) {
                    LOG.info("energy_spiral_saved points={}", firstStroke.points().size());
                    mc.stop();
                } else if (++wait >= 10) {
                    wait = 0;
                    var server = mc.getSingleplayerServer();
                    var id = mc.player.getUUID();
                    saved = server.submit(() -> {
                        var player = server.getPlayerList().getPlayer(id);
                        var value = player.getData(SrpsPathData.ENERGY_RELEASE_SETTINGS);
                        if (!value.path().equals(firstStroke)) return false;
                        if (frameTest && value.frame() != EnergyReleaseSettings.Frame.RELATIVE) return false;
                        player.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS, originalSettings);
                        return true;
                    });
                }
                return;
            }
            if (stage == 3) {
                if (++wait < 5) return;
                var hovered = screen.getMenu().getModularUI().getLastHoveredElement();
                if (hovered != canvas || Math.abs(mc.mouseHandler.xpos() - clientX) > 2 || Math.abs(mc.mouseHandler.ypos() - clientY) > 2)
                    throw new IllegalStateException("energy_circle_cursor_mismatch " + mc.mouseHandler.xpos() + "," + mc.mouseHandler.ypos() + " target=" + clientX + "," + clientY);
                button(true);
                held = true;
                stage++;
                return;
            }
            if (stage == 4) {
                if (GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_LEFT) != GLFW.GLFW_PRESS)
                    throw new IllegalStateException("energy_circle_press_not_received");
                if (sample > 0) {
                    var pts = points().points();
                    var end = pts.isEmpty() ? Vec3.ZERO : pts.getLast();
                    var expected = targetNode(sample);
                    if (!end.equals(expected)) missed++;
                    if (sample % (SAMPLES / 4) == 0)
                        LOG.info("energy_circle sample={} nodes={} end={} expected={} missed={}", sample, pts.size(), end, expected, missed);
                }
                if (sample == SAMPLES * LAPS && !resumed || sample == SAMPLES * LAPS + SAMPLES / 2) {
                    release();
                    stage++;
                    wait = 0;
                    return;
                }
                move(mc, screen, ++sample);
                return;
            }
            if (++wait == 4 && !resumed) Screenshot.grab(mc.gameDirectory, "energy-spiral.png", mc.getMainRenderTarget(), message -> {});
            if (wait < 18) return;
            var expectedPath = new java.util.ArrayList<Vec3>();
            var previous = Vec3.ZERO;
            for (int i = 1; i <= sample; i++) {
                var point = targetNode(i);
                if (!point.equals(previous)) expectedPath.add(point);
                previous = point;
            }
            if (missed != 0 || !points().points().equals(expectedPath) || !points().valid())
                throw new AssertionError("energy_circle_grid_stroke_broken");
            if (!resumed) {
                firstStroke = points();
                resumed = true;
                wait = 0;
                stage = 3;
                return;
            }
            if (!points().points().subList(0, firstStroke.points().size()).equals(firstStroke.points()))
                throw new AssertionError("energy_circle_resume_changed_first_stroke");
            firstStroke = points();
            UiTestInteractions.click(screen, "energy-release-save");
            wait = 0;
            stage = 6;
        } catch (Throwable e) {
            release();
            throw e;
        }
    }

    private static void release() {
        if (held) button(false);
        held = false;
    }

    private static void button(boolean down) {
        postMouse(down ? LEFT_DOWN : LEFT_UP, down);
    }

    private static void postMouse(int message, boolean down) {
        long cursor = ((long) clientY << 16) | (clientX & 0xffff);
        User32.INSTANCE.PostMessage(windowHandle, message, new WPARAM(down ? 1 : 0), new LPARAM(cursor));
    }

    private static Vector2f project(Vec3 point) {
        return new Vector2f((float) ((point.x + point.z) / Math.sqrt(2)),
            (float) ((point.x - point.z) / (2 * Math.sqrt(2))));
    }

    private static Vec3 targetNode(int index) {
        double laps = (double) index / SAMPLES, angle = 2 * Math.PI * laps;
        double radius = START_RADIUS + GROWTH * laps;
        return new Vec3(Math.round(radius * Math.sin(angle)), 0, Math.round(START_RADIUS - radius * Math.cos(angle)));
    }

    private static EnergyFlightPath points() { return board.draftPath(); }

    private static void move(Minecraft mc, ModularUIContainerScreen screen, int index) {
        float w = canvas.getSizeWidth(), h = canvas.getSizeHeight();
        var point = project(targetNode(index).add(0.2, 0, -0.2));
        double diameter = 2 * Math.sqrt(2) * EnergyFlightPath.EXTENT;
        double scale = Math.min((w - 16) / diameter, (h - 18) / (diameter * 0.65));
        var local = canvas.localToWorld(new Vector2f(canvas.getPositionX() + w / 2 + (float) (point.x * scale),
            canvas.getPositionY() + h / 2 + (float) (point.y * scale)));
        var gui = screen.getMenu().getModularUI().getLastDrawPose().transformPosition(new Vector3f(local.x,local.y,0));
        var window = mc.getWindow();
        if (!mc.isWindowActive()) throw new IllegalStateException("energy_circle_focus_lost");
        clientX = Math.round(gui.x * window.getScreenWidth() / window.getGuiScaledWidth());
        clientY = Math.round(gui.y * window.getScreenHeight() / window.getGuiScaledHeight());
        postMouse(MOUSE_MOVE, held);
    }
}
