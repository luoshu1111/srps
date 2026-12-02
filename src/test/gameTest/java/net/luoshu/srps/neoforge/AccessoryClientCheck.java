package net.luoshu.srps.neoforge;

import java.nio.file.Files;
import java.util.Map;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import net.luoshu.srps.neoforge.client.ui.ReferencePageTooltip;
import net.luoshu.srps.neoforge.item.PathReferencePage;
import net.luoshu.srps.neoforge.system.path.general.ability.PathReferencePreset;
import net.luoshu.srps.neoforge.client.ui.AccessoryTooltip;
import net.luoshu.srps.neoforge.client.ui.AccessorySlotClient;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.ui.tree.PathSkillTreeMenu;
import net.luoshu.srps.neoforge.ui.tree.PathTreeCanvas;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.lwjgl.glfw.GLFW;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.luoshu.srps.neoforge.network.AccessoryPayloads;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import top.theillusivec4.curios.client.gui.CuriosScreen;
import top.theillusivec4.curios.common.inventory.container.CuriosContainerProvider;

@EventBusSubscriber(modid="srps", value=Dist.CLIENT)
public final class AccessoryClientCheck {
    private static final boolean ENABLED = Boolean.getBoolean("srps.accessoryClientCheck");
    private static final String WORLD = "accessory-layout";
    private static int stage, ticks, mouseX, mouseY;
    private static String previousTheme;
    private static PathAccessory secondChoice, abundanceChoice;
    private static double baseSpeed;
    private static int frames;
    private static long frameStart;
    private static final long[] renderTimes = new long[240];
    private static ItemTooltipSweep sweep;
    private static boolean measuredCuriosOpen, measuredCuriosTooltip;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void tooltipReady(RenderTooltipEvent.Pre event) {
        if (sweep != null) sweep.tooltipReady();
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void frameStart(ScreenEvent.Render.Pre event) {
        if (event.getScreen() instanceof ItemTooltipSweep screen) screen.beginFrame();
        if (ENABLED && event.getScreen() instanceof CuriosScreen) frameStart = System.nanoTime();
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void frameEnd(ScreenEvent.Render.Post event) throws ReflectiveOperationException {
        if (event.getScreen() instanceof ItemTooltipSweep screen) screen.endFrame();
        if (ENABLED && event.getScreen() instanceof CuriosScreen && (!measuredCuriosOpen || !measuredCuriosTooltip)) {
            long elapsed = System.nanoTime() - frameStart;
            if (!measuredCuriosOpen) {
                measuredCuriosOpen = true;
                com.mojang.logging.LogUtils.getLogger().info("Curios first screen us {}", elapsed / 1000);
            }
            if (!measuredCuriosTooltip && cardField(AccessoryTooltip.class, "title") != null) {
                measuredCuriosTooltip = true;
                com.mojang.logging.LogUtils.getLogger().info("Curios first accessory screen us {}", elapsed / 1000);
            }
        }
        if (!ENABLED || stage != 6 || frames >= renderTimes.length + 60) return;
        if (frames >= 60) renderTimes[frames - 60] = System.nanoTime() - frameStart;
        frames++;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post e) throws ReflectiveOperationException {
        if (!ENABLED) return;
        var mc = Minecraft.getInstance();
        if (stage >= 3 && mc.screen instanceof CuriosScreen screen) {
            var x = net.minecraft.client.MouseHandler.class.getDeclaredField("xpos");
            var y = net.minecraft.client.MouseHandler.class.getDeclaredField("ypos");
            x.setAccessible(true);
            y.setAccessible(true);
            x.setDouble(mc.mouseHandler, (mouseX + 0.5) * mc.getWindow().getScreenWidth() / screen.width);
            y.setDouble(mc.mouseHandler, (mouseY + 0.5) * mc.getWindow().getScreenHeight() / screen.height);
        }
        if (++ticks > (stage < 2 || stage == 6 ? 2400 : 180)) throw new AssertionError("accessory_client_timeout_" + stage);
        if (stage == 0 && mc.screen instanceof TitleScreen) {
            mc.options.pauseOnLostFocus = false;
            mc.getTutorial().setStep(net.minecraft.client.tutorial.TutorialSteps.NONE);
            mc.options.guiScale().set(3);
            mc.options.renderDistance().set(4);
            previousTheme = PathUiConfig.THEME.get();
            PathUiConfig.THEME.set("srps:astral");
            next();
            if (Files.exists(mc.gameDirectory.toPath().resolve("saves/" + WORLD + "/level.dat")))
                mc.createWorldOpenFlows().openWorld(WORLD, mc::stop);
            else mc.createWorldOpenFlows().createFreshLevel(WORLD, new LevelSettings(WORLD, GameType.SURVIVAL, false,
                Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(86L,false,false),
                WorldPresets::createNormalWorldDimensions, mc.screen);
            return;
        }
        if (mc.player == null || ticks < (stage == 17 ? 1 : 15)) return;
        var server = mc.getSingleplayerServer();
        var uuid = mc.player.getUUID();
        var item = PathAccessory.WIND_PLUME.get();
        if (stage == 1) {
            if (!"curios".equals(System.getProperty("srps.firstTooltip"))) {
                if (sweep == null) {
                    sweep = new ItemTooltipSweep(mc);
                    mc.setScreen(sweep);
                }
                if (!sweep.finished()) return;
                sweep = null;
            }
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(uuid);
                player.setData(SrpsPathData.ACCESSORIES, Map.of());
                player.setData(SrpsPathData.ACCESSORY_LOADOUTS, Map.of());
                var slots = PathAccessory.slot(player, 0).orElseThrow();
                for (int index = 0; index < slots.getSlots(); index++)
                    slots.setStackInSlot(index, net.minecraft.world.item.ItemStack.EMPTY);
                PathData.set(player, PathData.get(player).withSelection(PathData.get(player).selection().unlock(item.path).unlock(net.luoshu.srps.neoforge.registry.SrpsPaths.ABUNDANCE).select(item.path)));
                PathData.setLevel(player, item.path, item.nodeLevel);
                PathData.setPathExp(player, item.path, 12);
                player.openMenu(new CuriosContainerProvider());
            });
            next();
            return;
        }
        if (stage >= 13 && stage <= 18 && mc.screen instanceof ModularUIContainerScreen tree) {
            String id = "tree-accessory-srps-wind_plume";
            var canvas = (PathTreeCanvas) UiTestInteractions.element(tree, "path-tree-canvas");
            var rank = UiTestInteractions.element(tree, id + "-tier-10");
            switch (stage) {
                case 13 -> canvas.focusLevel(item.nodeLevel);
                case 14 -> {
                    if (rank.getParent().isDisplayed()) throw new AssertionError("accessory_opened_by_default");
                    if (!UiTestInteractions.ensureVisible(tree, new String[]{id})) return;
                    UiTestInteractions.click(tree, id);
                }
                case 15 -> {
                    if (!rank.getParent().isDisplayed() || item.progress(mc.player).tier() != 6)
                        throw new AssertionError("short_click_must_expand_only");
                    canvas.setScale(.42f);
                    canvas.panTo(rank.getParent().getLayoutX() - 36, rank.getParent().getLayoutY() - 22);
                }
                case 16 -> {
                    var at = UiTestInteractions.center(tree, rank);
                    UiTestInteractions.hover(tree, at);
                    tree.mouseClicked(at.x, at.y, 0);
                    if (field(net.luoshu.srps.neoforge.client.ui.PurchaseHoldClient.class, "active", null) != rank)
                        throw new AssertionError("rank_did_not_start_hold");
                    tree.mouseReleased(at.x, at.y, 0);
                    if (item.progress(mc.player).tier() != 6) throw new AssertionError("short_click_bought_rank");
                    hold(rank, "purchase.begin");
                }
                case 17 -> {
                    if (ticks == 20) shot("tree");
                    if (ticks < 40) { hold(rank, "purchase.heartbeat"); return; }
                    if (item.progress(mc.player).tier() != 10 || PathData.getPathExp(mc.player,item.path) != 2)
                        throw new AssertionError("held_rank_not_purchased");
                    server.submit(() -> {
                        var player = server.getPlayerList().getPlayer(uuid);
                        PathAccessoryGameTests.expandSlots(player);
                        var all = new java.util.HashMap<>(player.getData(SrpsPathData.ACCESSORIES));
                        for (var fixture : PathAccessory.registered()) if (fixture.id().toString().equals("srps_ui:amber_charm"))
                            all.put(fixture.id(),new PathAccessory.Progress(1,1));
                        player.setData(SrpsPathData.ACCESSORIES,Map.copyOf(all));
                        player.getInventory().add(PathAccessory.STAR_RAIL_PASS.get().getDefaultInstance());
                    }).join();
                }
                case 18 -> server.execute(() -> server.getPlayerList().getPlayer(uuid).openMenu(new CuriosContainerProvider()));
            }
            next();
            return;
        }
        if (!(mc.screen instanceof CuriosScreen screen)) return;
        var slot = screen.getMenu().slots.stream().filter(AccessoryPayloads::pathSlot).findFirst().orElseThrow();
        int cx = screen.getGuiLeft() + slot.x + 8, cy = screen.getGuiTop() + slot.y + 8;
        int trayY = cy - 9 >= 29 ? cy - 9 - 29 : cy + 9 + 3;
        int firstX = (int)field(AccessorySlotClient.class,"left",null) + 13;
        switch (stage) {
            case 2 -> {
                click(screen, cx, cy);
                mouseX = cx; mouseY = cy + 22;
            }
            case 3 -> {
                shot("empty");
                server.execute(() -> item.purchase(server.getPlayerList().getPlayer(uuid), 0));
            }
            case 4 -> {
                if (item.progress(mc.player).tier() == 0) return;
                click(screen, firstX, trayY + 13);
            }
            case 5 -> {
                if (!slot.getItem().is(item)) return;
                if (!choices(item.path).isEmpty()) throw new AssertionError("equipped_item_visible_in_own_tray");
                shot("astral");
                server.submit(() -> {
                    var player = server.getPlayerList().getPlayer(uuid);
                    baseSpeed = player.getAttributeValue(Attributes.MOVEMENT_SPEED) / 1.1;
                    item.purchaseTo(player, 6);
                }).join();
                mouseX = cx; mouseY = cy;
            }
            case 6 -> {
                if (frames < renderTimes.length + 60) return;
                java.util.Arrays.sort(renderTimes);
                com.mojang.logging.LogUtils.getLogger().info("Curios screen CPU (microseconds), median {} p95 {}",
                    renderTimes[120]/1000, renderTimes[228]/1000);
                shot("tooltip");
                NeoForge.EVENT_BUS.post(new ScreenEvent.KeyPressed.Pre(screen, GLFW.GLFW_KEY_LEFT_CONTROL, 0, GLFW.GLFW_MOD_CONTROL));
            }
            case 7 -> {
                if (cardField(AccessoryTooltip.class, "slider") == null) throw new AssertionError("control_did_not_open_slider");
                var scroll = new ScreenEvent.MouseScrolled.Pre(screen, mouseX, mouseY, 0, 1);
                NeoForge.EVENT_BUS.post(scroll);
                if (!scroll.isCanceled()) throw new AssertionError("control_scroll_fell_through");
            }
            case 8 -> {
                if (item.progress(mc.player).strength() != 2) throw new AssertionError("scroll_strength_not_synced");
                var slider = (UIElement) cardField(AccessoryTooltip.class, "slider");
                var bounds = field(AccessoryTooltip.class, "bounds", null);
                double scale = ((Number) field(bounds.getClass(), "scale", bounds)).doubleValue();
                double x = ((Number) field(bounds.getClass(), "x", bounds)).intValue() + scale * slider.getPositionX();
                double w = scale * slider.getSizeWidth();
                double y = ((Number) field(bounds.getClass(), "y", bounds)).intValue() + scale * (slider.getPositionY() + slider.getSizeHeight()/2);
                var down = new ScreenEvent.MouseButtonPressed.Pre(screen, x + w / 9, y, 0);
                NeoForge.EVENT_BUS.post(down);
                if (!(boolean)field(AccessoryTooltip.class, "dragging", null)) throw new AssertionError("slider_press_missed");
                var drag = new ScreenEvent.MouseDragged.Pre(screen, x + 5*w/9, y, 0, 4*w/9, 0);
                NeoForge.EVENT_BUS.post(drag);
                NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonReleased.Pre(screen, x + 5*w/9, y, 0));
                if (!down.isCanceled() || !drag.isCanceled()) throw new AssertionError("slider_drag_fell_through");
                mouseX = (int)(x+5*w/9); mouseY = (int)y;
            }
            case 9 -> {
                if (item.progress(mc.player).strength() != 6 || !Integer.valueOf(6).equals(slot.getItem().get(PathAccessory.INTENSITY)))
                    throw new AssertionError("slider_strength_not_synced " + item.progress(mc.player) + " " + slot.getItem().get(PathAccessory.INTENSITY));
                var speed = server.submit(() -> server.getPlayerList().getPlayer(uuid).getAttributeValue(Attributes.MOVEMENT_SPEED)).join();
                if (Math.abs(speed-baseSpeed*1.6) > .00001) throw new AssertionError("slider_move_speed");
                shot("strength");
                NeoForge.EVENT_BUS.post(new ScreenEvent.KeyReleased.Pre(screen, GLFW.GLFW_KEY_LEFT_CONTROL, 0, 0));
            }
            case 10 -> {
                if (cardField(AccessoryTooltip.class, "slider") != null)
                    throw new AssertionError("control_release_kept_slider");
                PathUiConfig.THEME.set("srps:vanilla");
                mouseX = cx; mouseY = cy + 22;
            }
            case 11 -> {
                shot("vanilla");
                var escape = new ScreenEvent.KeyPressed.Pre(screen, org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, 0);
                NeoForge.EVENT_BUS.post(escape);
                if (!escape.isCanceled() || mc.screen != screen) throw new AssertionError("tray_close_keeps_curios");
                PathUiConfig.THEME.set(previousTheme);
            }
            case 19 -> {
                var indices = screen.getMenu().slots.stream().filter(AccessoryPayloads::pathSlot).toList();
                if (indices.size() != 3) throw new AssertionError("expected_three_curios_slots_"+indices.size());
                var second = indices.get(1);
                click(screen,screen.getGuiLeft()+second.x+8,screen.getGuiTop()+second.y+8);
            }
            case 20 -> {
                var choices = choices(item.path);
                if (choices.size() != 1 || choices.contains(item)) throw new AssertionError("trailblaze_unlock_count");
                secondChoice = choices.getFirst();
                var model = mc.getItemRenderer().getModel(secondChoice.getDefaultInstance(),mc.level,mc.player,0);
                if (secondChoice != PathAccessory.STAR_RAIL_PASS.get()
                    || !model.getParticleIcon().contents().name().equals(secondChoice.id().withPrefix("item/")))
                    throw new AssertionError("missing_silver_pass_sprite");
                clickChoice(screen,choices.indexOf(secondChoice));
                mouseX = 0; mouseY = 0;
            }
            case 21 -> {
                if (!secondChoice.equipped(mc.player,1) || !item.equipped(mc.player,0))
                    throw new AssertionError("trailblaze_slot_mapping");
                if (!choices(item.path).isEmpty()) throw new AssertionError("equipped_items_visible");
                shot("trailblaze");
                selectPath(net.luoshu.srps.neoforge.registry.SrpsPaths.ABUNDANCE);
            }
            case 22 -> {
                var choices = choices(net.luoshu.srps.neoforge.registry.SrpsPaths.ABUNDANCE);
                if (choices.size() != 1 || slot.hasItem() || secondChoice.equipped(mc.player,1)
                    || Math.abs(mc.player.getAttributeValue(Attributes.MOVEMENT_SPEED)-baseSpeed) > .00001)
                    throw new AssertionError("abundance_loadout_not_active");
                shot("abundance");
                abundanceChoice = choices.getFirst();
                clickChoice(screen,0);
                PathUiConfig.THEME.set("srps:vanilla");
            }
            case 23 -> {
                if (!abundanceChoice.equipped(mc.player,1)) throw new AssertionError("abundance_choice_missing");
                if (!choices(abundanceChoice.path).isEmpty()) throw new AssertionError("equipped_abundance_item_visible");
                var empty = screen.getMenu().slots.stream().filter(AccessoryPayloads::pathSlot)
                    .filter(s -> s.getSlotIndex() == 2 && !s.hasItem()).findFirst().orElseThrow();
                int left = (int)field(AccessorySlotClient.class,"left",null);
                int top = (int)field(AccessorySlotClient.class,"top",null);
                double scale = mc.getWindow().getGuiScale();
                try (var pixels = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                    int panel = pixels.getPixelRGBA((int)((left+3)*scale),(int)((top+10)*scale));
                    if ((panel & 255) < 128) throw new AssertionError("vanilla_tray_has_dark_background");
                    int x = screen.getGuiLeft()+empty.x+8, y = screen.getGuiTop()+empty.y+8;
                    int background = pixels.getPixelRGBA((int)((x+3)*scale),(int)((y+3)*scale));
                    if (pixels.getPixelRGBA((int)((x+3)*scale),(int)(y*scale)) == background
                        || pixels.getPixelRGBA((int)(x*scale),(int)((y+3)*scale)) == background)
                        throw new AssertionError("empty_path_slot_missing_plus");
                    int clearX = left+13, clearY = top+13;
                    int face = pixels.getPixelRGBA((int)((clearX+3)*scale),(int)(clearY*scale));
                    if (pixels.getPixelRGBA((int)((clearX+3)*scale),(int)((clearY+3)*scale)) == face
                        || pixels.getPixelRGBA((int)((clearX-3)*scale),(int)((clearY+3)*scale)) == face)
                        throw new AssertionError("empty_accessory_choice_missing_cross");
                }
                shot("vanilla-expanded");
                PathUiConfig.THEME.set(previousTheme);
                selectPath(item.path);
            }
            case 24 -> {
                if (!item.equipped(mc.player,0) || !secondChoice.equipped(mc.player,1)
                    || Math.abs(mc.player.getAttributeValue(Attributes.MOVEMENT_SPEED)-baseSpeed*1.6) > .00001)
                    throw new AssertionError("trailblaze_loadout_not_restored");
                clickChoice(screen,choices(item.path).size());
            }
            case 25 -> {
                if (secondChoice.equipped(mc.player,1) || !choices(item.path).equals(java.util.List.of(secondChoice))) throw new AssertionError("clear_slot_failed");
                selectPath(net.luoshu.srps.neoforge.registry.SrpsPaths.ABUNDANCE);
            }
            case 26 -> {
                if (!abundanceChoice.equipped(mc.player,1)) throw new AssertionError("abundance_loadout_not_restored");
                selectPath(item.path);
            }
            case 27 -> {
                if (!item.equipped(mc.player,0) || !PathAccessory.slot(mc.player,1).orElseThrow().getStackInSlot(1).isEmpty())
                    throw new AssertionError("remember_empty_and_equipped_slots");
                NeoForge.EVENT_BUS.post(new ScreenEvent.KeyPressed.Pre(screen, GLFW.GLFW_KEY_ESCAPE, 0, 0));
                click(screen,cx,cy);
            }
            case 28 -> clickChoice(screen,0);
            case 29 -> {
                if (!secondChoice.equipped(mc.player,0) || !choices(item.path).equals(java.util.List.of(item)))
                    throw new AssertionError("replacement_returns_previous_item_to_tray");
                NeoForge.EVENT_BUS.post(new ScreenEvent.KeyPressed.Pre(screen, GLFW.GLFW_KEY_ESCAPE, 0, 0));
                var pageSlot = screen.getMenu().slots.stream().filter(s -> s.container == mc.player.getInventory()
                    && s.getSlotIndex() < 9 && !s.hasItem()).findFirst().orElseThrow();
                var preset = mc.player.registryAccess().registryOrThrow(PathReferencePreset.REGISTRY).holders().findFirst().orElseThrow();
                pageSlot.set(PathReferencePage.creativeStack(preset));
                mouseX = screen.getGuiLeft() + pageSlot.x + 8;
                mouseY = screen.getGuiTop() + pageSlot.y + 8;
            }
            case 30 -> {
                var pageSlot = screen.getSlotUnderMouse();
                var title = (Label)cardField(ReferencePageTooltip.class, "title");
                if (pageSlot == null || !pageSlot.getItem().is(PathReferencePage.ITEM) || title == null ||
                    !title.getText().getString().equals(pageSlot.getItem().getHoverName().getString())
                    || cardField(AccessoryTooltip.class, "title") != null)
                    throw new AssertionError("curios_reference_tooltip");
                pageSlot.set(net.minecraft.world.item.ItemStack.EMPTY);
                mc.stop();
            }
            case 12 -> server.execute(() -> PathSkillTreeMenu.open(server.getPlayerList().getPlayer(uuid), item.path));
        }
        next();
    }
    private static java.util.List<PathAccessory> choices(net.luoshu.srps.neoforge.system.path.general.PathType path) throws ReflectiveOperationException {
        var displayed = (java.util.List<?>)field(AccessorySlotClient.class,"items",null);
        var choices = displayed.stream().map(s -> (PathAccessory)((net.minecraft.world.item.ItemStack)s).getItem()).toList();
        if (choices.stream().anyMatch(i -> i.path != path)) throw new AssertionError("foreign_accessory_visible");
        return choices;
    }
    private static void selectPath(net.luoshu.srps.neoforge.system.path.general.PathType path) {
        var mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        var uuid = mc.player.getUUID();
        server.submit(() -> {
            var player = server.getPlayerList().getPlayer(uuid);
            PathData.set(player,PathData.get(player).withSelection(PathData.get(player).selection().select(path)));
        }).join();
    }
    private static void clickChoice(CuriosScreen screen, int index) throws ReflectiveOperationException {
        int x = (int)field(AccessorySlotClient.class,"left",null)+13 + index%3*19;
        int y = (int)field(AccessorySlotClient.class,"top",null)+13 + index/3*19;
        click(screen,x,y);
    }
    static Object cardField(Class<?> owner, String name) throws ReflectiveOperationException {
        var card = field(owner, "card", null);
        return card == null ? null : field(card.getClass(), name, card);
    }
    private static Object field(Class<?> owner, String name, Object instance) throws ReflectiveOperationException {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(instance);
    }
    private static void hold(UIElement rank, String message) {
        var tag = new CompoundTag();
        tag.putString("token", "accessory_client_hold");
        rank.sendMessage(message, tag);
    }
    private static void click(CuriosScreen screen, int x, int y) {
        var down = new ScreenEvent.MouseButtonPressed.Pre(screen, x, y, 0);
        NeoForge.EVENT_BUS.post(down);
        if (!down.isCanceled()) throw new AssertionError("tray_click_fell_through");
        NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonReleased.Pre(screen, x, y, 0));
    }
    private static void shot(String name) {
        var mc = Minecraft.getInstance();
        Screenshot.grab(mc.gameDirectory, "accessory-" + name + ".png", mc.getMainRenderTarget(), m -> {});
    }
    private static void next() { stage++; ticks = 0; }
}
