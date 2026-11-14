package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.progression.PathGrowth;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.progression.PathUnlocks;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents;
import com.lowdragmc.lowdraglib2.gui.ui.event.UIEventDispatcher;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID, value = Dist.CLIENT)
public final class PathUISmokeTest {
    private static int stage;
    private static int ticks;
    private static float dragOffset;
    private static int pathIndex;
    private PathUISmokeTest() {}
    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (Boolean.getBoolean("srps.holdPurchaseSmoke")) return;
        if (Boolean.getBoolean("srps.devourSmoke")) return;
        if (Boolean.getBoolean("srps.exclusiveSmoke")) return;
        if (Boolean.getBoolean("srps.earlyPathsSmoke")) return;
        if (Boolean.getBoolean("srps.abilitySmoke") || Boolean.getBoolean("srps.branchSmoke")) return;
        if (!Boolean.getBoolean("srps.uiSmoke")) return;
        var mc = Minecraft.getInstance();
        if (++ticks > 2400) throw new IllegalStateException("UI smoke timed out at stage " + stage);
        if (mc.screen instanceof ModularUIContainerScreen screen && ticks % 2 == 0) {
            if (stage == 1 && ticks <= 24)
                Screenshot.grab(mc.gameDirectory, String.format("motion-overview-%03d.png", ticks / 2), mc.getMainRenderTarget(), message -> {});
            if (stage == 5 && ticks <= 60 && screen.getMenu().getModularUI().select("#skill-tree-shell").findAny().isPresent())
                Screenshot.grab(mc.gameDirectory, String.format("motion-skills-%03d.png", ticks / 2), mc.getMainRenderTarget(), message -> {});
        }
        if (stage == 0 && mc.player != null && mc.getSingleplayerServer() != null && ticks > 100) {
            var id = mc.player.getUUID();
            mc.getSingleplayerServer().execute(() -> {
                var player = mc.getSingleplayerServer().getPlayerList().getPlayer(id);
                player.removeAllEffects();
                player.setHealth(player.getMaxHealth());
                for (var path : new PathType[] {SrpsPaths.HUNT, SrpsPaths.DESTRUCTION, SrpsPaths.PROPAGATION, SrpsPaths.VORACITY}) {
                    PathRewards.unlock(player, path);
                    PathData.setPathExp(player, path, 500);
                    PathData.setLevel(player, path, path == SrpsPaths.PROPAGATION ? 50 : 10);
                }
                MainPathManager.select(player, SrpsPaths.HUNT);
                PathMenu.open(player);
            });
            stage = 1;
            ticks = 0;
        } else if (stage == 1 && mc.screen instanceof ModularUIContainerScreen && ticks > 80) {
            Screenshot.grab(mc.gameDirectory, "paths-overview.png", mc.getMainRenderTarget(), message -> {});
            org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(), 173, 217);
            stage = 2;
            ticks = 0;
        } else if (stage == 2 && mc.screen instanceof ModularUIContainerScreen screen && ticks > 20) {
            assertCursor(mc,173,217);
            var card = screen.getMenu().getModularUI().select("#path-card-destruction", Button.class).findFirst().orElseThrow();
            var click = UIEvent.create(UIEvents.MOUSE_DOWN);
            click.target = card;
            UIEventDispatcher.dispatchEvent(click);
            stage = 3;
            ticks = 0;
        } else if (stage == 3 && mc.screen instanceof ModularUIContainerScreen && ticks > 60) {
            assertCursor(mc,173,217);
            Screenshot.grab(mc.gameDirectory, "paths-destruction.png", mc.getMainRenderTarget(), message -> {});
            stage = 4;
            ticks = 0;
        } else if (stage == 4 && mc.screen instanceof ModularUIContainerScreen screen && ticks > 20) {
            click(screen, "#open-skill-tree-destruction");
            stage = 5;
            ticks = 0;
        } else if (stage == 5 && mc.screen instanceof ModularUIContainerScreen screen && ticks > 60) {
            assertCursor(mc,173,217);
            if (screen.getMenu().getModularUI().select("#skill-tree-shell").count() != 1)
                throw new IllegalStateException("skill_tree_did_not_open_as_a_separate_menu");
            if (screen.getMenu().getModularUI().select(".level-node").count() != 100
                || screen.getMenu().getModularUI().select(".major-node").count() != 10
                || screen.getMenu().getModularUI().select("#tree-specialty-affix").count() != 1)
                throw new IllegalStateException("skill_tree_node_structure_is_incomplete");
            Screenshot.grab(mc.gameDirectory, "paths-skill-tree.png", mc.getMainRenderTarget(), message -> {});
            var debugCanvas=screen.getMenu().getModularUI().select("#path-tree-canvas",net.luoshu.srps.neoforge.ui.tree.PathTreeCanvas.class).findFirst().orElseThrow();
            var currentNode=screen.getMenu().getModularUI().select("#skill-level-10").findFirst().orElseThrow();
            var nodePosition=currentNode.localToWorld(new org.joml.Vector2f(currentNode.getPositionX()+11,currentNode.getPositionY()+11));
            if(nodePosition.x<debugCanvas.getContentX() || nodePosition.x>debugCanvas.getContentX()+debugCanvas.getContentWidth()
                || nodePosition.y<debugCanvas.getContentY() || nodePosition.y>debugCanvas.getContentY()+debugCanvas.getContentHeight())
                throw new IllegalStateException("Current level node is outside visible canvas: "+nodePosition);
            click(screen, "#skill-tree-upgrade");
            org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(),
                (debugCanvas.getContentX()+debugCanvas.getContentWidth()/2)*mc.getWindow().getScreenWidth()/mc.getWindow().getGuiScaledWidth(),
                (debugCanvas.getContentY()+debugCanvas.getContentHeight()/2)*mc.getWindow().getScreenHeight()/mc.getWindow().getGuiScaledHeight());
            stage = 6;
            ticks = 0;
        } else if (stage == 6 && mc.screen instanceof ModularUIContainerScreen screen && ticks > 40) {
            if (PathData.getLevel(mc.player, SrpsPaths.DESTRUCTION) != 11 || PathData.getPathExp(mc.player, SrpsPaths.DESTRUCTION) != 479)
                throw new IllegalStateException("menu_upgrade_rpc_or_attachment_sync_failed");
            Screenshot.grab(mc.gameDirectory, "paths-upgraded.png", mc.getMainRenderTarget(), message -> {});
            var canvas = screen.getMenu().getModularUI().select("#path-tree-canvas", net.luoshu.srps.neoforge.ui.tree.PathTreeCanvas.class).findFirst().orElseThrow();
            dragOffset = canvas.getOffsetX();
            float x=canvas.getContentX()+canvas.getContentWidth()/2, y=canvas.getContentY()+canvas.getContentHeight()/2;
            screen.mouseMoved(x,y);
            screen.mouseClicked(x,y,2);
            screen.mouseDragged(x-60,y,2,-60,0);
            screen.mouseReleased(x-60,y,2);
            stage = 9;
            ticks = 0;
        } else if (stage == 9 && mc.screen instanceof ModularUIContainerScreen screen && ticks > 20) {
            var canvas = screen.getMenu().getModularUI().select("#path-tree-canvas", net.luoshu.srps.neoforge.ui.tree.PathTreeCanvas.class).findFirst().orElseThrow();
            if (canvas.getOffsetX() <= dragOffset) throw new IllegalStateException("real_mouse_drag_did_not_pan_skill_tree");
            Screenshot.grab(mc.gameDirectory,"paths-dragged.png",mc.getMainRenderTarget(),message -> {});
            click(screen,"#tree-end");stage=10;ticks=0;
        } else if (stage == 10 && mc.screen instanceof ModularUIContainerScreen screen && ticks > 20) {
            var canvas = screen.getMenu().getModularUI().select("#path-tree-canvas", net.luoshu.srps.neoforge.ui.tree.PathTreeCanvas.class).findFirst().orElseThrow();
            if (canvas.getOffsetX() < 1700) throw new IllegalStateException("could_not_navigate_to_level_100");
            Screenshot.grab(mc.gameDirectory,"paths-level-100.png",mc.getMainRenderTarget(),message -> {});
            rightClickBack(screen);stage=7;ticks=0;
        } else if (stage == 7 && mc.screen instanceof ModularUIContainerScreen screen && ticks > 40) {
            if (screen.getMenu().getModularUI().select(".skill-tree").findAny().isPresent())
                throw new IllegalStateException("returning_to_path_management_retained_embedded_skill_tree");
            if(screen.getMenu().getModularUI().select("#path-page-destruction").findAny().isEmpty())
                throw new IllegalStateException("right_click_returned_to_the_wrong_path");
            Screenshot.grab(mc.gameDirectory, "paths-return.png", mc.getMainRenderTarget(), message -> {});
            rightClickBack(screen);stage=22;
            ticks = 0;
        } else if(stage==22 && ticks>25 && mc.screen instanceof ModularUIContainerScreen screen) {
            if(screen.getMenu().getModularUI().select(".constellation").findAny().isEmpty())
                throw new IllegalStateException("right_click_did_not_return_from_detail_to_overview");
            stage=8;ticks=0;
        } else if (stage == 8 && ticks > 20) {
            openTestPath(mc,PathType.values()[pathIndex]);stage=11;ticks=0;
        } else if (stage == 11 && mc.screen instanceof ModularUIContainerScreen screen && ticks > 25) {
            var path=PathType.values()[pathIndex];
            long conditionCount=screen.getMenu().getModularUI().select(".unlock-description").count();
            if(conditionCount!=PathUnlocks.specialConditions(path).size()+(PathUnlocks.hasFallback(path)?1:0))
                throw new IllegalStateException("Unlock condition count incorrect for "+path);
            if(path==SrpsPaths.NIHILITY && screen.getMenu().getModularUI().select(".unlock-description",com.lowdragmc.lowdraglib2.gui.ui.elements.Label.class)
                .anyMatch(label -> label.getText().getString().contains("625")))
                throw new IllegalStateException("nihility_still_displays_point_fallback");
            var actions=screen.getMenu().getModularUI().select(".path-actions").findFirst().orElseThrow();
            var left=screen.getMenu().getModularUI().select("#info-unlock").findFirst().orElseThrow();
            var right=screen.getMenu().getModularUI().select("#info-sources").findFirst().orElseThrow();
            if(left.getPositionX()+left.getSizeWidth()>right.getPositionX()+1 || Math.abs(left.getPositionY()-right.getPositionY())>1
                || right.getPositionY()+right.getSizeHeight()>actions.getPositionY()+actions.getSizeHeight()+1)
                throw new IllegalStateException("Information buttons overlap or exceed border for "+path);
            if(screen.getMenu().getModularUI().select(".point-source").count()!=net.luoshu.srps.neoforge.ui.overview.PathPointSources.entries(path).size())
                throw new IllegalStateException("Point source entries missing for "+path);
            Screenshot.grab(mc.gameDirectory,"dossier-"+path.getSerializedName()+".png",mc.getMainRenderTarget(),message -> {});
            click(screen,"#info-sources");stage=20;ticks=0;
        } else if (stage == 20 && mc.screen instanceof ModularUIContainerScreen screen && ticks > 10) {
            var unlock=screen.getMenu().getModularUI().select("#unlock-scroll").findFirst().orElseThrow();
            var scroll=screen.getMenu().getModularUI().select("#point-sources-scroll",com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView.class).findFirst().orElseThrow();
            if(unlock.isDisplayed() || !scroll.isDisplayed() || scroll.viewPort.getContentHeight()<5)
                throw new IllegalStateException("information_button_did_not_switch_visible_content");
            Screenshot.grab(mc.gameDirectory,"dossier-sources-"+PathType.values()[pathIndex].getSerializedName()+".png",mc.getMainRenderTarget(),message -> {});
            double mouseX=scroll.viewPort.getContentX()+scroll.viewPort.getContentWidth()/2;
            double mouseY=scroll.viewPort.getContentY()+scroll.viewPort.getContentHeight()/2;
            var modularUI=screen.getMenu().getModularUI();
            var localMouse=new org.joml.Matrix4f(modularUI.getLastDrawPose()).invert()
                .transformPosition(new org.joml.Vector3f((float)mouseX,(float)mouseY,0));
            modularUI.refreshHoveredElement(localMouse.x,localMouse.y);
            screen.mouseMoved(mouseX,mouseY);screen.mouseScrolled(mouseX,mouseY,0,-4);
            stage=19;ticks=0;
        } else if (stage == 19 && mc.screen instanceof ModularUIContainerScreen screen && ticks > 5) {
            var scroll=screen.getMenu().getModularUI().select("#point-sources-scroll",com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView.class).findFirst().orElseThrow();
            if(scroll.getContainerHeight()>scroll.viewPort.getContentHeight()+1 && scroll.verticalScroller.getValue()<=0)
                throw new IllegalStateException("point_source_overflow_cannot_scroll");
            Screenshot.grab(mc.gameDirectory,"dossier-sources-scrolled-"+PathType.values()[pathIndex].getSerializedName()+".png",mc.getMainRenderTarget(),message -> {});
            click(screen,"#info-unlock");
            stage=21;ticks=0;
        } else if (stage == 21 && mc.screen instanceof ModularUIContainerScreen screen && ticks > 5) {
            var scroll=screen.getMenu().getModularUI().select("#point-sources-scroll").findFirst().orElseThrow();
            if(!screen.getMenu().getModularUI().select("#unlock-scroll").findFirst().orElseThrow().isDisplayed() || scroll.isDisplayed())
                throw new IllegalStateException("could_not_switch_back_to_unlock_conditions");
            click(screen,"#open-skill-tree-"+PathType.values()[pathIndex].getSerializedName());stage=12;ticks=0;
        } else if (stage == 12 && mc.screen instanceof ModularUIContainerScreen screen && ticks > 25) {
            if(screen.getMenu().getModularUI().select(".level-node").count()!=100) throw new IllegalStateException("missing_path_skill_nodes");
            click(screen,"#skill-level-50");stage=15;ticks=0;
        } else if (stage == 15 && mc.screen instanceof ModularUIContainerScreen screen && ticks > 5) {
            var inspector=screen.getMenu().getModularUI().select(".node-inspector",com.lowdragmc.lowdraglib2.gui.ui.elements.Label.class).findFirst().orElseThrow();
            String description=inspector.getText().getString();
            if(!description.contains(net.luoshu.srps.neoforge.i18n.Texts.resolve("srps.path_skill_tree_u_i.text_6")) || description.contains(net.luoshu.srps.neoforge.i18n.Texts.resolve("srps.path_u_i_smoke_test.text_19")) || description.contains(net.luoshu.srps.neoforge.i18n.Texts.resolve("srps.path_u_i_smoke_test.text_18")))
                throw new IllegalStateException("Retired milestone rewards remain: "+description);
            Screenshot.grab(mc.gameDirectory,"tree-"+PathType.values()[pathIndex].getSerializedName()+".png",mc.getMainRenderTarget(),message -> {});
            click(screen,"#skill-level-10");stage=26;ticks=0;
        } else if(stage==26 && mc.screen instanceof ModularUIContainerScreen screen && ticks>5) {
            var inspector=screen.getMenu().getModularUI().select(".node-inspector",com.lowdragmc.lowdraglib2.gui.ui.elements.Label.class).findFirst().orElseThrow();
            var path=PathType.values()[pathIndex];
            String text=inspector.getText().getString();
            if((path==SrpsPaths.TRAILBLAZE && !text.contains(net.luoshu.srps.neoforge.i18n.Texts.resolve("srps.srps_paths.text_8"))) || (path==SrpsPaths.PRESERVATION && !text.contains(net.luoshu.srps.neoforge.i18n.Texts.resolve("srps.srps_paths.text_54")))
                || text.contains(net.luoshu.srps.neoforge.i18n.Texts.resolve("srps.path_u_i_smoke_test.text_16")) || text.contains(net.luoshu.srps.neoforge.i18n.Texts.resolve("srps.path_u_i_smoke_test.text_15")) || text.contains(net.luoshu.srps.neoforge.i18n.Texts.resolve("srps.path_u_i_smoke_test.text_14")))
                throw new IllegalStateException("Level ten talent description incorrect: "+text);
            Screenshot.grab(mc.gameDirectory,"tree-front-talent-"+path.getSerializedName()+".png",mc.getMainRenderTarget(),message -> {});
            click(screen,"#skill-level-1");stage=16;ticks=0;
        } else if (stage == 16 && mc.screen instanceof ModularUIContainerScreen screen && ticks > 5) {
            var inspector=screen.getMenu().getModularUI().select(".node-inspector",com.lowdragmc.lowdraglib2.gui.ui.elements.Label.class).findFirst().orElseThrow();
            if(!inspector.getText().getString().contains(PathGrowth.smallNode(PathType.values()[pathIndex],1).description()))
                throw new IllegalStateException("small_node_display_differs_from_server_reward");
            Screenshot.grab(mc.gameDirectory,"tree-small-"+PathType.values()[pathIndex].getSerializedName()+".png",mc.getMainRenderTarget(),message -> {});
            if(++pathIndex<PathType.values().length) {stage=8;ticks=0;}
            else {mc.options.guiScale().set(2);mc.resizeDisplay();stage=13;ticks=0;}
        } else if(stage==13 && ticks>30) {
            if(mc.screen instanceof ModularUIContainerScreen resized) {
                var root=resized.getMenu().getModularUI().ui.rootElement;
                if(root.getPositionX()<0 || root.getPositionY()<0 || root.getPositionX()+root.getSizeWidth()>mc.getWindow().getGuiScaledWidth()+1
                    || root.getPositionY()+root.getSizeHeight()>mc.getWindow().getGuiScaledHeight()+1)
                    throw new IllegalStateException("resized_ui_exceeds_screen_bounds");
            }
            Screenshot.grab(mc.gameDirectory,"tree-gui-scale-2.png",mc.getMainRenderTarget(),message -> {});
            mc.options.guiScale().set(3);mc.resizeDisplay();stage=14;ticks=0;
        } else if(stage==14 && ticks>10) {
            var id=mc.player.getUUID();mc.getSingleplayerServer().execute(() -> {
                var player=mc.getSingleplayerServer().getPlayerList().getPlayer(id);
                PathData.setLevel(player,SrpsPaths.HUNT,8);
                PathData.setPathExp(player,SrpsPaths.HUNT,5);
                net.luoshu.srps.neoforge.ui.tree.PathSkillTreeMenu.open(player,SrpsPaths.HUNT);
            });
            stage=17;ticks=0;
        } else if(stage==17 && ticks>25 && mc.screen instanceof ModularUIContainerScreen screen) {
            click(screen,"#skill-tree-upgrade");stage=18;ticks=0;
        } else if(stage==18 && ticks>25 && mc.screen instanceof ModularUIContainerScreen screen) {
            var status=screen.getMenu().getModularUI().select(".menu-status",com.lowdragmc.lowdraglib2.gui.ui.elements.Label.class).findFirst().orElseThrow();
            if(!status.getText().getString().equals(net.luoshu.srps.neoforge.i18n.Texts.resolve("srps.path_u_i_smoke_test.text_10"))
                || PathData.getLevel(mc.player,SrpsPaths.HUNT)!=8 || PathData.getPathExp(mc.player,SrpsPaths.HUNT)!=5)
                throw new IllegalStateException("Insufficient points error or atomic rejection incorrect: "+status.getText().getString());
            Screenshot.grab(mc.gameDirectory,"paths-upgrade-insufficient.png",mc.getMainRenderTarget(),message -> {});
            rightClickBack(screen);stage=23;ticks=0;
        } else if(stage==23 && ticks>25 && mc.screen instanceof ModularUIContainerScreen screen) {
            if(screen.getMenu().getModularUI().select("#path-page-hunt").findAny().isEmpty())
                throw new IllegalStateException("right_click_did_not_restore_hunt_detail");
            rightClickBack(screen);stage=24;ticks=0;
        } else if(stage==24 && ticks>25 && mc.screen instanceof ModularUIContainerScreen screen) {
            if(screen.getMenu().getModularUI().select(".constellation").findAny().isEmpty())
                throw new IllegalStateException("right_click_did_not_restore_overview");
            rightClickBack(screen);stage=25;ticks=0;
        } else if(stage==25 && ticks>25) {
            if(mc.screen!=null || mc.player.containerMenu!=mc.player.inventoryMenu)
                throw new IllegalStateException("right_click_on_overview_did_not_close_the_menu");
            var vanilla=new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player);
            var unrelated=new net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Pre(vanilla,10,10,1);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(unrelated);
            if(unrelated.isCanceled()) throw new IllegalStateException("right_click_intercepted_unrelated_inventory");
            System.out.println("ui_smoke_completed_path_details_skill_trees_scrolling_and_navigation_verified");
            mc.stop();
        }
    }
    private static void assertCursor(Minecraft mc,double x,double y) {
        if(Boolean.getBoolean("srps.uiSmoke.ignoreCursor")) {
            System.out.println("ui_smoke_cursor_assertions_explicitly_disabled_validating_information_tabs_and_scrolling");
            return;
        }
        double[] actualX={0},actualY={0};
        org.lwjgl.glfw.GLFW.glfwGetCursorPos(mc.getWindow().getWindow(),actualX,actualY);
        if(Math.abs(actualX[0]-x)>2 || Math.abs(actualY[0]-y)>2)
            throw new IllegalStateException("Navigation reset cursor: "+actualX[0]+", "+actualY[0]);
    }
    private static void openTestPath(Minecraft mc,PathType path) {
        var id=mc.player.getUUID();mc.getSingleplayerServer().execute(() -> {
            var player=mc.getSingleplayerServer().getPlayerList().getPlayer(id);
            PathRewards.unlock(player,path);PathMenu.open(player,path);
        });
    }
    private static void click(ModularUIContainerScreen screen, String selector) {
        var button = screen.getMenu().getModularUI().select(selector, Button.class).findFirst().orElseThrow();
        var event = UIEvent.create(UIEvents.MOUSE_DOWN);
        event.target = button;
        UIEventDispatcher.dispatchEvent(event);
    }
    private static void rightClickBack(ModularUIContainerScreen screen) {
        var event=new net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Pre(screen,20,20,1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        if(!event.isCanceled()) throw new IllegalStateException("path_right_click_was_not_consumed");
    }
}
