package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.path.general.talent.PathTalentRules;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.GraphView;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.AffixType;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentLoadout;
import net.luoshu.srps.neoforge.ui.PathAbilityMenu;
import net.luoshu.srps.neoforge.ui.PathMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.function.Consumer;

// 真实鼠标操作回归能力画布、连接持久化、购买同步及多槽配置。
@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID, value = Dist.CLIENT)
public final class AbilityUISmokeTest {
    private static int stage, ticks, pathIndex, visibilityAttempts;
    private static float oldOffset, oldScale, oldNodeX, oldRenderX;
    private static int originalGuiScale;
    private AbilityUISmokeTest() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (Boolean.getBoolean("srps.holdPurchaseSmoke")) return;
        if (Boolean.getBoolean("srps.exclusiveSmoke")) return;
        if (Boolean.getBoolean("srps.earlyPathsSmoke")) return;
        if (!Boolean.getBoolean("srps.abilitySmoke")) return;
        var mc = Minecraft.getInstance();
        if (++ticks > 1800) throw new IllegalStateException("Ability UI timeout: stage " + stage);
        if (mc.player == null || mc.getSingleplayerServer() == null || ticks < (stage == 0 ? 100 : stage == 4 || stage == 5 || stage == 18 || stage == 21 ? 80 : 25)) return;
        if (stage == 0) {
            originalGuiScale = mc.options.guiScale().get();
            setup(); next(); return;
        }
        if (!(mc.screen instanceof ModularUIContainerScreen screen)) return;
        if (!ensureVisible(screen)) { ticks = 0; return; }
        System.out.println("Ability UI stage " + stage + " path " + path());
        switch (stage) {
            case 1 -> {
                element(screen, "#path-convert-nihility");
                click(screen, "#open-ability-editor-" + path().getSerializedName());
            }
            case 2 -> {
                element(screen, "#ability-shell");
                for (int i = 0; i < 5; i++) element(screen, "#ability-port-" + i);
                for (var affix : PathTalentRules.availableAffixes(path())) element(screen, "#affix-card-" + affix.getSerializedName());
                shot("overview"); click(screen, "#affix-toggle-" + primary());
            }
            case 3 -> {
                require(!element(screen, "#affix-tier-" + primary() + "-1").isActive(), "Locked tier selectable");
                click(screen, "#affix-buy-" + primary() + "-1");
            }
            case 4 -> {
                require(points() == 490, "First purchase must cost 10");
                click(screen, "#affix-buy-" + primary() + "-2");
            }
            case 5 -> {
                require(points() == 470, "Second purchase must cost 20");
                click(screen, "#affix-tier-" + primary() + "-2");
                drag(screen, center(screen, element(screen, "#ability-port-0")), center(screen, element(screen, "#affix-input-" + primary())), 0);
            }
            case 6 -> {
                assertSlot(0, primaryType(), 2); shot("connected");
                var canvas = canvas(screen); oldScale = canvas.getScale();
                var point = canvasPoint(screen, .94f, .85f);
                hover(screen, point); screen.mouseScrolled(point.x, point.y, 0, -1);
            }
            case 7 -> {
                require(canvas(screen).getScale() < oldScale, "Wheel failed to zoom");
                var header = element(screen, "#detector-header");
                oldNodeX = element(screen, "#detector-card").getLayoutX();
                var from = center(screen, header); oldRenderX = from.x;
                drag(screen, from, new Vector2f(from).add(18, 12), 0);
            }
            case 8 -> {
                require(Math.abs(element(screen, "#detector-card").getLayoutX() - oldNodeX) > 1, "Zoomed node drag failed");
                require(Math.abs(center(screen, element(screen, "#detector-header")).x - oldRenderX - 18) < 3, "Zoomed node did not follow actual rendered cursor distance");
                assertSlot(0, primaryType(), 2); shot("zoomed-node-moved");
                oldOffset = canvas(screen).getOffsetX();
                var from = canvasPoint(screen, .94f, .85f); drag(screen, from, new Vector2f(from).add(-25, 0), 2);
            }
            case 9 -> {
                require(Math.abs(canvas(screen).getOffsetX() - oldOffset) > 1, "Middle drag failed to pan");
                assertSlot(0, primaryType(), 2); shot("panned");
                rightClick(screen);
            }
            case 10 -> {
                element(screen, "#ability-shell");
                rightClick(screen);
            }
            case 11 -> {
                element(screen, "#path-page-" + path().getSerializedName());
                server(player -> PathAbilityMenu.open(player, path()));
            }
            case 12 -> {
                assertSlot(0, primaryType(), 2);
                click(screen, "#affix-toggle-" + primary());
            }
            case 13 -> {
                click(screen, "#affix-tier-" + primary() + "-1");
                click(screen, "#ability-port-0"); click(screen, "#affix-input-" + primary());
            }
            case 14 -> {
                assertSlot(0, primaryType(), 1);
                click(screen, "#ability-port-0"); rightClick(screen);
            }
            case 15 -> {
                element(screen, "#ability-shell"); assertSlot(0, primaryType(), 1);
                server(player -> { PathData.setLevel(player, path(), 60); PathAbilityMenu.open(player, path()); });
            }
            case 16 -> click(screen, "#affix-toggle-damage");
            case 17 -> {
                require(!element(screen, "#affix-tier-damage-0").isActive(), "Unowned general tier selectable");
                click(screen, "#affix-buy-damage-0");
            }
            case 18 -> {
                require(points() == 460, "General first tier must cost 10");
                click(screen, "#affix-tier-damage-0");
                drag(screen, center(screen, element(screen, "#ability-port-1")), center(screen, element(screen, "#affix-input-damage")), 0);
            }
            case 19 -> { assertSlot(1, AffixType.DAMAGE, 0); click(screen, "#affix-toggle-food"); }
            case 20 -> click(screen, "#affix-buy-food-0");
            case 21 -> {
                require(points() == 450, "Second general first tier must cost 10");
                click(screen, "#affix-tier-food-0"); click(screen, "#ability-port-2"); click(screen, "#affix-input-food");
            }
            case 22 -> {
                assertSlot(0, primaryType(), 1); assertSlot(1, AffixType.DAMAGE, 0); assertSlot(2, AffixType.FOOD, 0);
                shot("three-slots"); server(player -> PathAbilityMenu.open(player, path()));
            }
            case 23 -> {
                assertSlot(0, primaryType(), 1); assertSlot(1, AffixType.DAMAGE, 0); assertSlot(2, AffixType.FOOD, 0);
                click(screen, "#ability-unlink-1");
            }
            case 24 -> {
                require(entry().connections().get(1).isEmpty(), "Unlink failed");
                assertSlot(0, primaryType(), 1); assertSlot(2, AffixType.FOOD, 0);
                mc.options.guiScale().set(2); mc.resizeDisplay();
            }
            case 25 -> {
                shot("gui-scale-2");
                click(screen, "#affix-toggle-damage");
            }
            case 26 -> {
                click(screen, "#affix-tier-damage-0");
                drag(screen, center(screen, element(screen, "#ability-port-1")), center(screen, element(screen, "#affix-input-damage")), 0);
            }
            case 27 -> {
                assertSlot(1, AffixType.DAMAGE, 0); shot("gui-scale-2-connected");
                mc.options.guiScale().set(originalGuiScale); mc.resizeDisplay();
                if (++pathIndex < 2) { setup(); stage = 1; ticks = 0; return; }
                System.out.println("Ability UI smoke completed: actual clicks, drag wiring, scaled node drag, pan, zoom, purchase, locked tiers, three slots, persistence, unlink and right-click verified.");
                mc.stop(); return;
            }
            default -> throw new IllegalStateException("Unknown ability test stage " + stage);
        }
        next();
    }

    private static void next() { stage++; ticks = 0; visibilityAttempts = 0; }
    private static PathType path() { return pathIndex == 0 ? PathType.TRAILBLAZE : PathType.PRESERVATION; }
    private static AffixType primaryType() { return pathIndex == 0 ? AffixType.SPEED : AffixType.DEFENSE; }
    private static String primary() { return primaryType().getSerializedName(); }
    private static double points() { return PathData.getPathExp(Minecraft.getInstance().player, path()); }
    private static PathTalentLoadout.Entry entry() { return Minecraft.getInstance().player.getData(SrpsPathData.TALENTS).entry(path()); }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException("Ability UI stage " + stage + ": " + message); }
    private static void assertSlot(int index, AffixType type, int tier) {
        var slot = entry().connections().get(index);
        require(slot.affix() == type && slot.tier() == tier, "Slot " + index + " expected " + type + "/" + tier + ", got " + slot);
    }
    private static void setup() {
        server(player -> {
            player.removeAllEffects(); player.setHealth(player.getMaxHealth());
            player.setData(SrpsPathData.TALENTS, PathTalentLoadout.EMPTY); PathRewards.unlock(player, path());
            PathData.setLevel(player, path(), 20); PathData.setPathExp(player, path(), 500);
            MainPathManager.select(player, path()); PathMenu.open(player, path());
        });
    }
    private static void server(Consumer<ServerPlayer> action) {
        var mc = Minecraft.getInstance(); var id = mc.player.getUUID();
        mc.getSingleplayerServer().execute(() -> action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(id)));
    }
    private static UIElement element(ModularUIContainerScreen screen, String selector) {
        return screen.getMenu().getModularUI().select(selector).findFirst().orElseThrow(() -> new IllegalStateException("Missing " + selector));
    }
    private static GraphView canvas(ModularUIContainerScreen screen) { return (GraphView) element(screen, "#ability-canvas"); }
    private static boolean ensureVisible(ModularUIContainerScreen screen) {
        String[] targets = switch (stage) {
            case 2, 12 -> new String[]{"affix-toggle-" + primary()};
            case 3 -> new String[]{"affix-buy-" + primary() + "-1"};
            case 4 -> new String[]{"affix-buy-" + primary() + "-2"};
            case 5 -> new String[]{"affix-tier-" + primary() + "-2", "ability-port-0", "affix-input-" + primary()};
            case 7 -> new String[]{"detector-header"};
            case 13 -> new String[]{"affix-tier-" + primary() + "-1", "ability-port-0", "affix-input-" + primary()};
            case 14 -> new String[]{"ability-port-0"};
            case 16, 25 -> new String[]{"affix-toggle-damage"};
            case 17 -> new String[]{"affix-buy-damage-0"};
            case 18, 26 -> new String[]{"affix-tier-damage-0", "ability-port-1", "affix-input-damage"};
            case 19 -> new String[]{"affix-toggle-food"};
            case 20 -> new String[]{"affix-buy-food-0"};
            case 21 -> new String[]{"affix-tier-food-0", "ability-port-2", "affix-input-food"};
            case 23 -> new String[]{"ability-unlink-1"};
            default -> new String[0];
        };
        if (targets.length == 0) return true;
        var topLeft = canvasPoint(screen, 0, 0);
        var bottomRight = canvasPoint(screen, 1, 1);
        float left = topLeft.x + 12, top = topLeft.y + 12, right = bottomRight.x - 12, bottom = bottomRight.y - 12;
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (String target : targets) {
            var point = center(screen, element(screen, "#" + target));
            minX = Math.min(minX, point.x); maxX = Math.max(maxX, point.x);
            minY = Math.min(minY, point.y); maxY = Math.max(maxY, point.y);
        }
        if (minX >= left && maxX <= right && minY >= top && maxY <= bottom) return true;
        require(++visibilityAttempts < 20, "Cannot bring target controls into canvas: " + java.util.Arrays.toString(targets));
        var canvas = canvas(screen);
        if ((maxX - minX > right - left || maxY - minY > bottom - top) && canvas.getScale() > .351f) {
            canvas.setScale(Math.max(.35f, canvas.getScale() * .8f));
            return false;
        }
        float dx = minX < left ? left - minX : maxX > right ? right - maxX : 0;
        float dy = minY < top ? top - minY : maxY > bottom ? bottom - maxY : 0;
        dx = Math.clamp(dx, -(right - left) * .3f, (right - left) * .3f);
        dy = Math.clamp(dy, -(bottom - top) * .3f, (bottom - top) * .3f);
        var start = canvasPoint(screen, .5f, .5f);
        drag(screen, start, new Vector2f(start).add(dx, dy), 2);
        return false;
    }
    private static Vector2f rendered(ModularUIContainerScreen screen, Vector2f local) {
        var point = screen.getMenu().getModularUI().getLastDrawPose().transformPosition(new Vector3f(local.x, local.y, 0));
        return new Vector2f(point.x, point.y);
    }
    private static Vector2f center(ModularUIContainerScreen screen, UIElement element) {
        return rendered(screen, element.localToWorld(new Vector2f(element.getPositionX() + element.getSizeWidth() / 2, element.getPositionY() + element.getSizeHeight() / 2)));
    }
    private static Vector2f canvasPoint(ModularUIContainerScreen screen, float x, float y) {
        var canvas = canvas(screen);
        return rendered(screen, canvas.localToWorld(new Vector2f(canvas.getContentX() + canvas.getContentWidth() * x, canvas.getContentY() + canvas.getContentHeight() * y)));
    }
    private static void hover(ModularUIContainerScreen screen, Vector2f point) {
        var ui = screen.getMenu().getModularUI();
        var local = new Matrix4f(ui.getLastDrawPose()).invert().transformPosition(new Vector3f(point.x, point.y, 0));
        screen.mouseMoved(point.x, point.y); ui.refreshHoveredElement(local.x, local.y);
    }
    private static void click(ModularUIContainerScreen screen, String selector) {
        var point = center(screen, element(screen, selector)); hover(screen, point);
        screen.mouseClicked(point.x, point.y, 0); screen.mouseReleased(point.x, point.y, 0);
    }
    private static void drag(ModularUIContainerScreen screen, Vector2f from, Vector2f to, int button) {
        hover(screen, from); screen.mouseClicked(from.x, from.y, button);
        var previous = new Vector2f(from);
        for (int i = 1; i <= 8; i++) {
            var point = new Vector2f(from).lerp(to, i / 8f); hover(screen, point);
            screen.mouseDragged(point.x, point.y, button, point.x - previous.x, point.y - previous.y); previous = point;
        }
        hover(screen, to); screen.mouseReleased(to.x, to.y, button);
    }
    private static void rightClick(ModularUIContainerScreen screen) {
        var point = canvasPoint(screen, .95f, .9f);
        var event = new net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Pre(screen, point.x, point.y, 1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        require(event.isCanceled(), "Right-click navigation was not consumed");
    }
    private static void shot(String name) {
        var mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, "ability-" + path().getSerializedName() + "-" + name + ".png", mc.getMainRenderTarget(), message -> {});
    }
}
