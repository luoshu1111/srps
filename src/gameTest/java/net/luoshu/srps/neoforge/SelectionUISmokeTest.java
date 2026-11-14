package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityCanvas;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilitySourceConfig;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityCircuits;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import java.util.*;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector2f;
import org.joml.Vector3f;
import static net.luoshu.srps.neoforge.UiTestInteractions.*;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class SelectionUISmokeTest {
    private static int stage,ticks,original;
    private static volatile Throwable failure;
    private static Vector2f start;
    private static float offset;
    private static float fittedWidth;
    private static float baselineWidth,baselineHeight;
    private static Vector2f beforeScroll;
    private static float originalLayoutWidth,originalLayoutHeight,titlePixels;
    private static double firstGuiScale;
    private static PathAbilityDesign.Graph groupBefore;
    private static float detectorBefore;
    private static String previousClipboard;
    private static final PathType PATH=SrpsPaths.TRAILBLAZE;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.selectionSmoke"))return;
        var mc=Minecraft.getInstance();if(failure!=null)throw new IllegalStateException(failure);
        if(++ticks>1200)throw new IllegalStateException("Selection timeout "+stage);
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<(stage==0?100:15))return;
        if(stage==0) {
            PathUiConfig.SCALE.set(1.0);
            original=mc.options.guiScale().get();mc.options.guiScale().set(2);mc.resizeDisplay();
            mc.getSingleplayerServer().execute(() -> {try {
                var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());PathRewards.unlock(p,PATH);PathData.setLevel(p,PATH,40);
                p.setData(SrpsPathData.ABILITY_SOURCES,PathAbilitySourceConfig.EMPTY);p.setData(SrpsPathData.ABILITY_DESIGNS,PathAbilityDesign.EMPTY);
                PathData.setPathExp(p,PATH,1000);
                var effect=PathAbilityDesign.Node.module("three",SrpsAbilityNodes.HEAL,540,100);
                PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(List.of(PathAbilityDesign.Node.module("one",SrpsAbilityNodes.COUNT,300,100),PathAbilityDesign.Node.module("two",SrpsAbilityNodes.RATIO,420,100),effect),List.of()));
                PathAbilityMenu.open(p,PATH);
            }catch(Throwable t) {failure=t;}});next();return;
        }
        if(stage==12 && mc.screen instanceof me.shedaniel.clothconfig2.gui.ClothConfigScreen config) {
            shot("cloth-config");
            var entry=(me.shedaniel.clothconfig2.gui.entries.IntegerSliderEntry)config.getCategorizedEntries().values().iterator().next().getFirst();
            entry.setValue(200);config.saveAll(false);
            require(Math.abs(PathUiConfig.SCALE.get()-2)<.001,"cloth_config_did_not_apply_200");
            try {
                require(java.nio.file.Files.readString(mc.gameDirectory.toPath().resolve("config/srps-client.toml")).contains("pathUiScale = 2.0"),"cloth_config_did_not_persist_200");
            } catch(java.io.IOException error) {throw new IllegalStateException(error);}
            mc.setScreen(null);mc.resizeDisplay();
            mc.getSingleplayerServer().execute(() -> PathAbilityMenu.open(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()),PATH));
            next();return;
        }
        if(!(mc.screen instanceof ModularUIContainerScreen screen))return;
        var canvas=(PathAbilityCanvas)element(screen,"ability-canvas");
        System.out.println("Selection UI stage "+stage);
        switch(stage) {
            case 1 -> {
                var shell=element(screen,"ability-shell");originalLayoutWidth=shell.getSizeWidth();originalLayoutHeight=shell.getSizeHeight();
                titlePixels=titlePixels(screen);firstGuiScale=mc.getWindow().getGuiScale();
                offset=canvas.getOffsetX();start=point(screen,canvas,280,230);hover(screen,start);screen.mouseClicked(start.x,start.y,0);
                var end=new Vector2f(start).add(25,0);hover(screen,end);screen.mouseDragged(end.x,end.y,0,25,0);screen.mouseReleased(end.x,end.y,0);
                require(canvas.getOffsetX()!=offset,"fast_drag_did_not_pan_immediately");canvas.resetView();
                if(Boolean.getBoolean("srps.selectionModifiersSmoke")) {stage=20;ticks=0;return;}
            }
            case 20 -> beginBox(screen,canvas,280,85,false);
            case 21 -> dragBox(screen,canvas,400,175,false,true);
            case 22 -> {requireCount(screen,1);beginBox(screen,canvas,400,85,true);}
            case 23 -> dragBox(screen,canvas,515,175,true,true);
            case 24 -> {requireCount(screen,2);beginBox(screen,canvas,280,85,true);}
            case 25 -> dragBox(screen,canvas,400,175,true,true);
            case 26 -> {requireCount(screen,2);beginBox(screen,canvas,520,85,true);}
            case 27 -> dragBox(screen,canvas,790,175,true,false);
            case 28 -> {requireCount(screen,3);dragBox(screen,canvas,530,90,true,false);}
            case 29 -> {
                requireCount(screen,2);withControl(true,() -> screen.mouseReleased(start.x,start.y,0));
                var blank=point(screen,canvas,800,220);withControl(true,() -> {hover(screen,blank);screen.mouseClicked(blank.x,blank.y,0);screen.mouseReleased(blank.x,blank.y,0);});
                beginBox(screen,canvas,800,220,true);
            }
            case 30 -> dragBox(screen,canvas,840,260,true,true);
            case 31 -> {requireCount(screen,2);beginBox(screen,canvas,400,85,false);}
            case 32 -> dragBox(screen,canvas,515,175,false,true);
            case 33 -> {
                requireCount(screen,1);var blank=point(screen,canvas,800,220);
                hover(screen,blank);screen.mouseClicked(blank.x,blank.y,0);screen.mouseReleased(blank.x,blank.y,0);
            }
            case 34 -> {
                requireCount(screen,0);
                var icon=element(screen,"graph-node-one").select(".graph-node-icon").findFirst().orElseThrow();dragCard(screen,center(screen,icon));
            }
            case 35 -> {
                require(node("one").x()>300 && node("two").x()==420,"unselected_icon_did_not_move_just_its_own_card");
                dragCard(screen,center(screen,element(screen,"graph-node-three")));
            }
            case 36 -> {
                require(node("three").x()>540,"unselected_skill_description_was_not_draggable");
                var detector=element(screen,"detector-card");detectorBefore=detector.getLayoutX();dragCard(screen,center(screen,element(screen,"ability-next-interface")));
            }
            case 37 -> {
                require(element(screen,"detector-card").getLayoutX()>detectorBefore,"detector_body_was_not_draggable");
                beginBox(screen,canvas,280,85,false);
            }
            case 38 -> dragBox(screen,canvas,840,220,false,true);
            case 39 -> {
                requireCount(screen,3);groupBefore=PathAbilityCircuits.graph(mc.player,PATH);
                var body=element(screen,"graph-node-one");
                var local=body.localToWorld(new Vector2f(body.getPositionX()+68,body.getPositionY()+55));
                var at=screen.getMenu().getModularUI().getLastDrawPose().transformPosition(new Vector3f(local.x,local.y,0));
                dragCard(screen,new Vector2f(at.x,at.y));
            }
            case 40 -> {
                requireGroupMoved();requireCount(screen,3);groupBefore=PathAbilityCircuits.graph(mc.player,PATH);
                dragCard(screen,center(screen,element(screen,"graph-node-three")));
            }
            case 41 -> {requireGroupMoved();requireCount(screen,3);click(screen,"graph-toggle-two");}
            case 42 -> {
                require(element(screen,"graph-node-two").getSizeWidth()==220,"dragging_capture_swallowed_expand_button");
                var at=center(screen,element(screen,"graph-out-one"));hover(screen,at);screen.mouseClicked(at.x,at.y,0);
                var dragging=screen.getMenu().getModularUI().getDragHandler().draggingObject;
                require(dragging!=null && dragging.getClass().getSimpleName().equals("Connection"),"card_drag_swallowed_output_port");
                screen.mouseReleased(at.x,at.y,0);shot("ctrl-and-body-drag");
                if(Boolean.getBoolean("srps.selectionShortcutsSmoke")) {canvas.collapseAll();stage=70;ticks=0;return;}
                System.out.println("selection_modifiers_ui_passed_ctrl_union_deduplication_empty_box_shrinking_preview_normal_replace_clear_icon_description_detector_drag_selected_body_group_drag_expansion_and_port_isolation");mc.stop();return;
            }
            case 70 -> {previousClipboard=mc.keyboardHandler.getClipboard();beginBox(screen,canvas,280,85,false);}
            case 71 -> dragBox(screen,canvas,850,240,false,true);
            case 72 -> {
                requireCount(screen,3);key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_C,true);requireClipboard(3);
                key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_V,true);
            }
            case 73 -> {require(PathAbilityCircuits.graph(mc.player,PATH).nodes().size()==5,"marquee_copy_paste_failed_without_select_all");key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_Z,true);}
            case 74 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).nodes().size()==3,"marquee_paste_undo_failed");
                click(screen,"graph-selection-clear");
                start=center(screen,element(screen,"graph-node-one").select(".graph-node-icon").findFirst().orElseThrow());
                hover(screen,start);screen.mouseClicked(start.x,start.y,0);
                var end=new Vector2f(start).add(12,6);hover(screen,end);screen.mouseDragged(end.x,end.y,0,12,6);
                key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_C,true);requireClipboard(1);key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_V,true);
                screen.mouseReleased(end.x,end.y,0);
            }
            case 75 -> {require(PathAbilityCircuits.graph(mc.player,PATH).nodes().size()==4,"single_node_drag_copy_paste_failed");key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_Z,true);}
            case 76 -> {require(PathAbilityCircuits.graph(mc.player,PATH).nodes().size()==3,"dragging_paste_undo_failed");beginBox(screen,canvas,280,85,false);}
            case 77 -> dragBox(screen,canvas,850,240,false,false);
            case 78 -> {
                requireCount(screen,3);key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_C,true);requireClipboard(3);
                key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_V,true);screen.mouseReleased(start.x,start.y,0);
            }
            case 79 -> {require(PathAbilityCircuits.graph(mc.player,PATH).nodes().size()==5,"live_marquee_copy_paste_failed");key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_Z,true);}
            case 80 -> beginBox(screen,canvas,280,85,false);
            case 81 -> dragBox(screen,canvas,850,240,false,true);
            case 82 -> {
                requireCount(screen,3);start=center(screen,element(screen,"graph-node-one").select(".graph-node-icon").findFirst().orElseThrow());
                hover(screen,start);screen.mouseClicked(start.x,start.y,0);var end=new Vector2f(start).add(12,6);hover(screen,end);screen.mouseDragged(end.x,end.y,0,12,6);
                key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_C,true);requireClipboard(3);key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_V,true);screen.mouseReleased(end.x,end.y,0);
            }
            case 83 -> {require(PathAbilityCircuits.graph(mc.player,PATH).nodes().size()==5,"group_drag_copy_paste_failed");key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_Z,true);}
            case 84 -> {require(PathAbilityCircuits.graph(mc.player,PATH).nodes().size()==3,"group_paste_undo_failed");stage=50;ticks=0;return;}
            case 50 -> key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_A,true);
            case 51 -> {requireCount(screen,3);groupBefore=PathAbilityCircuits.graph(mc.player,PATH);key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_C,true);require(mc.keyboardHandler.getClipboard().startsWith("srps-ability-selection:"),"copy_did_not_reach_system_clipboard");}
            case 52 -> {hover(screen,point(screen,canvas,650,200));key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_V,true);}
            case 53 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).nodes().size()==5,"paste_did_not_add_modules_or_duplicated_singleton_skill");requireCount(screen,2);
                for(var copy:PathAbilityCircuits.graph(mc.player,PATH).nodes())if(copy.id().startsWith("copy-"))require(groupBefore.nodes().stream().anyMatch(n -> n.kind()==copy.kind() && n.preset()==copy.preset()),"paste_lost_parameters");
                groupBefore=PathAbilityCircuits.graph(mc.player,PATH);click(screen,"ability-add-node");
            }
            case 54 -> {
                var search=(com.lowdragmc.lowdraglib2.gui.ui.elements.TextField)element(screen,"graph-palette-search");search.setText("shortcut-text");search.focus();
                key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_A,true);key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_C,true);
                require(mc.keyboardHandler.getClipboard().equals("shortcut-text"),"graph_copy_stole_text_field_shortcut");
                key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_V,true);key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_DELETE,false);
            }
            case 55 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).equals(groupBefore),"text_input_shortcut_modified_graph");canvas.collapseAll();canvas.focus();
                key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_A,true);key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_C,true);key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_DELETE,false);
            }
            case 56 -> {require(PathAbilityCircuits.graph(mc.player,PATH).nodes().isEmpty(),"del_did_not_delete_selection");key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_V,true);}
            case 57 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).nodes().size()==5,"copy_delete_paste_did_not_restore_whole_selection");requireCount(screen,5);
                groupBefore=PathAbilityCircuits.graph(mc.player,PATH);mc.keyboardHandler.setClipboard("ordinary text");key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_V,true);
            }
            case 58 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).equals(groupBefore),"plain_text_paste_changed_graph");
                if(Boolean.getBoolean("srps.selectionHistorySmoke")) {stage=60;ticks=0;return;}
                mc.keyboardHandler.setClipboard(previousClipboard);previousClipboard=null;
                System.out.println("selection_shortcuts_ui_passed_native_ctrl_a_c_v_system_clipboard_paste_selection_parameters_singleton_skills_del_text_input_isolation_and_invalid_clipboard");mc.stop();return;
            }
            case 60 -> key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_Z,true);
            case 61 -> {require(PathAbilityCircuits.graph(mc.player,PATH).nodes().isEmpty(),"ctrl_z_did_not_undo_paste");key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_Y,true);}
            case 62 -> {require(PathAbilityCircuits.graph(mc.player,PATH).equals(groupBefore),"ctrl_y_did_not_redo_exact_paste");key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_A,true);key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_DELETE,false);}
            case 63 -> {require(PathAbilityCircuits.graph(mc.player,PATH).nodes().isEmpty(),"history_delete_failed");key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_Z,true);}
            case 64 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).equals(groupBefore),"undo_deletion_lost_copied_data");requireCount(screen,5);
                require(element(screen,"affix-card-speed").isDisplayed(),"undo_restored_skill_data_but_left_its_card_hidden");
                var node=groupBefore.nodes().stream().filter(n -> n.kind()==SrpsAbilityNodes.COUNT).findFirst().orElseThrow();
                var body=element(screen,"graph-node-"+node.id());
                var local=body.localToWorld(new Vector2f(body.getPositionX()+68,body.getPositionY()+55));
                var at=screen.getMenu().getModularUI().getLastDrawPose().transformPosition(new Vector3f(local.x,local.y,0));dragCard(screen,new Vector2f(at.x,at.y));
            }
            case 65 -> {
                require(!PathAbilityCircuits.graph(mc.player,PATH).equals(groupBefore),"history_group_move_did_not_save");key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_Y,true);
            }
            case 66 -> {
                require(((com.lowdragmc.lowdraglib2.gui.ui.elements.Label)element(screen,"ability-status")).getText().getString().contains(net.luoshu.srps.neoforge.i18n.Texts.resolve("srps.selection_u_i_smoke_test.text_36")),"new_group_move_retained_redo_branch");
                key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_Z,true);
            }
            case 67 -> {require(PathAbilityCircuits.graph(mc.player,PATH).equals(groupBefore),"undo_group_move_changed_relative_positions");click(screen,"ability-add-node");}
            case 68 -> {
                var field=(com.lowdragmc.lowdraglib2.gui.ui.elements.TextField)element(screen,"graph-palette-search");field.setText("base");field.focus();screen.charTyped('x',0);
                require(field.getText().equals("basex"),"text_input_setup_failed");key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_Z,true);
                require(field.getText().equals("base"),"ctrl_z_stole_text_undo");key(screen,org.lwjgl.glfw.GLFW.GLFW_KEY_Y,true);
                require(field.getText().equals("basex"),"ctrl_y_stole_text_redo");
            }
            case 69 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).equals(groupBefore),"text_undo_modified_graph_history");
                mc.keyboardHandler.setClipboard(previousClipboard);previousClipboard=null;
                System.out.println("selection_history_ui_passed_marquee_and_live_marquee_clipboard_single_group_drag_clipboard_ctrl_z_ctrl_y_paste_delete_group_move_restoration_redo_branching_restored_selection_and_text_undo_redo_isolation");mc.stop();return;
            }
            case 2 -> {start=point(screen,canvas,280,85);hover(screen,start);screen.mouseClicked(start.x,start.y,0);}
            case 3 -> {
                var end=point(screen,canvas,790,175);hover(screen,end);screen.mouseDragged(end.x,end.y,0,end.x-start.x,end.y-start.y);screen.mouseReleased(end.x,end.y,0);
            }
            case 4 -> {
                require(element(screen,"graph-selection-toolbar").isDisplayed(),"hold_drag_failed_to_select");
                require(((com.lowdragmc.lowdraglib2.gui.ui.elements.Button)element(screen,"graph-selection-delete")).text.getText().getString().contains("3"),"mixed_selection_missed_skill");shot("selected");
                start=center(screen,element(screen,"graph-title-one"));var end=new Vector2f(start).add(18,12);
                hover(screen,start);screen.mouseClicked(start.x,start.y,0);hover(screen,end);screen.mouseDragged(end.x,end.y,0,18,12);screen.mouseReleased(end.x,end.y,0);
            }
            case 5 -> {
                var nodes=PathAbilityCircuits.graph(mc.player,PATH).nodes();require(nodes.get(0).x()>300 && nodes.get(1).x()-nodes.get(0).x()==120,"group_move_failed_or_changed_spacing");
                mc.options.guiScale().set(3);mc.resizeDisplay();
            }
            case 6 -> {
                var shell=element(screen,"ability-shell");
                require(shell.getSizeWidth()==originalLayoutWidth && shell.getSizeHeight()==originalLayoutHeight,"vanilla_scale_reflowed_the_layout");
                require(Math.abs(titlePixels(screen)/titlePixels-mc.getWindow().getGuiScale()/firstGuiScale)<.01,"vanilla_scale_did_not_resize_title_pixels");shot("scale3");
                fittedWidth=screen.getMenu().getModularUI().ui.rootElement.getSizeWidth();
                click(screen,"graph-selection-delete");
            }
            case 7 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).nodes().isEmpty(),"batch_deletion_failed");
                PathUiConfig.SCALE.set(0.7);mc.resizeDisplay();
            }
            case 8 -> {
                require(Math.abs(screen.getMenu().getModularUI().ui.rootElement.getSizeWidth()-fittedWidth*.7f)<=1,"config_shrink_was_swallowed_by_window_fit");
                shot("config-small");PathUiConfig.SCALE.set(1.5);mc.options.guiScale().set(1);mc.resizeDisplay();
            }
            case 9 -> {
                require(Math.abs(screen.getMenu().getModularUI().ui.rootElement.getSizeWidth()-originalLayoutWidth*1.5f)<=1,"config_enlargement_did_not_apply_with_available_space");
                shot("config-large");PathUiConfig.SCALE.set(1.0);mc.resizeDisplay();
            }
            case 10 -> {
                require(Math.abs(titlePixels(screen)/titlePixels-1/firstGuiScale)<.01,"native_gui_1_did_not_shrink_the_complete_interface");
                shot("scale1");
                if(Boolean.getBoolean("srps.scale5Smoke"))org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(),2560,1440);
                mc.options.guiScale().set(Boolean.getBoolean("srps.scale5Smoke")?5:0);mc.resizeDisplay();
            }
            case 11 -> {
                shot(Boolean.getBoolean("srps.scale5Smoke")?"scale5":"scale-auto");
                if(Boolean.getBoolean("srps.scale5Smoke"))require(mc.getWindow().getGuiScale()==5,"actual_gui_scale_5_was_unavailable");
                baselineWidth=Math.min(640,mc.getWindow().getGuiScaledWidth()-16);baselineHeight=Math.min(360,mc.getWindow().getGuiScaledHeight()-16);
                var root=element(screen,"ability-shell");
                require(root.getSizeWidth()==baselineWidth && root.getSizeHeight()==baselineHeight,"gui_5_no_longer_uses_original_logical_layout");
                require(Math.abs(titlePixels(screen)/titlePixels-mc.getWindow().getGuiScale()/firstGuiScale)<.01,"native_gui_5_was_cancelled_by_layout_adaptation");
                require(Math.abs(root.localToWorld(new Vector2f(1,0)).distance(root.localToWorld(new Vector2f(0,0)))-1)<.001,"default_gui_5_changed_original_component_scale");
                var viewport=(com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView)screen.getMenu().getModularUI().ui.rootElement;
                require(!viewport.horizontalScroller.isDisplayed() && !viewport.verticalScroller.isDisplayed(),"default_layout_added_outer_scrollbars");
                var container=net.neoforged.fml.ModList.get().getModContainerById("srps").orElseThrow();
                var factory=container.getCustomExtension(net.neoforged.neoforge.client.gui.IConfigScreenFactory.class).orElseThrow();
                mc.setScreen(factory.createScreen(container,null));
            }
            case 13 -> {
                var root=element(screen,"ability-shell");
                require(root.getSizeWidth()==baselineWidth && root.getSizeHeight()==baselineHeight,"200_changed_original_arrangement");
                require(Math.abs(root.localToWorld(new Vector2f(1,0)).distance(root.localToWorld(new Vector2f(0,0)))-2)<.001,"saved_200_was_capped_to_default_size");
                var viewport=(com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView)screen.getMenu().getModularUI().ui.rootElement;
                require(viewport.horizontalScroller.isDisplayed() && viewport.verticalScroller.isDisplayed(),"oversize_controls_cannot_be_reached");shot("config-200-scale5");
                var at=point(screen,canvas,100,80);hover(screen,at);float zoom=canvas.getScale();
                screen.mouseScrolled(at.x,at.y,0,1);
                require(canvas.getScale()>zoom,"outer_viewport_intercepted_canvas_wheel");
                require(viewport.horizontalScroller.getNormalizedValue()==0 && viewport.verticalScroller.getNormalizedValue()==0,"canvas_wheel_scrolled_outer_viewport");
                beforeScroll=root.localToWorld(new Vector2f(root.getPositionX(),root.getPositionY()));
                viewport.horizontalScroller.setNormalizedValue(1);viewport.verticalScroller.setNormalizedValue(1);
            }
            case 14 -> {
                var root=element(screen,"ability-shell");var moved=root.localToWorld(new Vector2f(root.getPositionX(),root.getPositionY()));
                require(moved.x<beforeScroll.x && moved.y<beforeScroll.y,"outer_scrolling_failed_to_reveal_oversized_ui");shot("config-200-scrolled");
                mc.options.guiScale().set(1);mc.resizeDisplay();
            }
            case 15 -> {
                require(PathUiConfig.SCALE.get()==2 && Math.abs(titlePixels(screen)/titlePixels-2/firstGuiScale)<.01,"native_gui_1_and_200_did_not_compose");shot("config-200-scale1");
                mc.options.guiScale().set(3);mc.resizeDisplay();
            }
            case 16 -> {
                require(PathUiConfig.SCALE.get()==2 && Math.abs(titlePixels(screen)/titlePixels-6/firstGuiScale)<.01,"native_gui_3_and_200_did_not_compose");shot("config-200-scale3");
                var viewport=(com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView)screen.getMenu().getModularUI().ui.rootElement;
                var at=center(screen,viewport.viewPort);hover(screen,at);float zoom=canvas.getScale();screen.mouseScrolled(at.x,at.y,0,1);
                require(canvas.getScale()>zoom,"scaled_interface_lost_mouse_wheel_hit_testing");
                PathUiConfig.SCALE.set(1.0);PathUiConfig.SPEC.save();mc.options.guiScale().set(original);mc.resizeDisplay();
                System.out.println("selection_ui_passed_vanilla_scales_1_2_3_5_preserve_layout_and_resize_pixels_100_200_compose_with_native_scaling_gui_5_matches_old_layout_native_scrolling_and_canvas_hit_testing");mc.stop();return;
            }
        }
        next();
    }
    private static Vector2f point(ModularUIContainerScreen screen,PathAbilityCanvas canvas,float x,float y) {
        var local=canvas.contentRoot.localToWorld(new Vector2f(canvas.contentRoot.getPositionX()+x,canvas.contentRoot.getPositionY()+y));
        var at=screen.getMenu().getModularUI().getLastDrawPose().transformPosition(new Vector3f(local.x,local.y,0));return new Vector2f(at.x,at.y);
    }
    private static void next() {stage++;ticks=0;}
    private static void withControl(boolean down,Runnable action) {
        try(var keys=com.lowdragmc.lowdraglib2.gui.ui.utils.KeyState.scoped(key -> down && (key==org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL || key==org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SUPER))) {action.run();}
    }
    private static void beginBox(ModularUIContainerScreen screen,PathAbilityCanvas canvas,float x,float y,boolean ctrl) {
        start=point(screen,canvas,x,y);withControl(ctrl,() -> {hover(screen,start);screen.mouseClicked(start.x,start.y,0);});
    }
    private static void dragBox(ModularUIContainerScreen screen,PathAbilityCanvas canvas,float x,float y,boolean ctrl,boolean release) {
        var end=point(screen,canvas,x,y);withControl(ctrl,() -> {hover(screen,end);screen.mouseDragged(end.x,end.y,0,end.x-start.x,end.y-start.y);if(release)screen.mouseReleased(end.x,end.y,0);});
    }
    private static void requireCount(ModularUIContainerScreen screen,int count) {
        var button=(com.lowdragmc.lowdraglib2.gui.ui.elements.Button)element(screen,"graph-selection-delete");
        require(button.text.getText().getString().equals(net.luoshu.srps.neoforge.i18n.Texts.format("srps.path_ability_selection.text_1",count)),"Expected "+count+" selected, got "+button.text.getText().getString());
    }
    private static void requireClipboard(int count) {
        var text=Minecraft.getInstance().keyboardHandler.getClipboard();
        require(text.startsWith("srps-ability-selection:"),"selection_copy_did_not_reach_clipboard");
        var graph=PathAbilityDesign.Graph.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,com.google.gson.JsonParser.parseString(text.substring("srps-ability-selection:".length()))).getOrThrow();
        require(graph.nodes().size()==count,"Copied wrong nodes during selection/drag: "+graph.nodes().size());
    }
    private static void dragCard(ModularUIContainerScreen screen,Vector2f from) {
        var end=new Vector2f(from).add(16,8);hover(screen,from);screen.mouseClicked(from.x,from.y,0);hover(screen,end);screen.mouseDragged(end.x,end.y,0,16,8);screen.mouseReleased(end.x,end.y,0);
    }
    private static PathAbilityDesign.Node node(String id) {return PathAbilityCircuits.graph(Minecraft.getInstance().player,PATH).nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElseThrow();}
    private static void requireGroupMoved() {
        int dx=node(groupBefore.nodes().getFirst().id()).x()-groupBefore.nodes().getFirst().x();
        int dy=node(groupBefore.nodes().getFirst().id()).y()-groupBefore.nodes().getFirst().y();
        require(dx>0 && dy>0,"selected_card_body_did_not_start_group_move");
        for(var before:groupBefore.nodes()) {var after=node(before.id());require(after.x()-before.x()==dx && after.y()-before.y()==dy,"group_drag_changed_relative_spacing");}
    }
    private static float titlePixels(ModularUIContainerScreen screen) {
        var title=element(screen,"ability-shell").select(".tree-heading").findFirst().orElseThrow();
        return title.localToWorld(new Vector2f(0,title.getSizeHeight())).distance(title.localToWorld(new Vector2f(0,0)))*(float)Minecraft.getInstance().getWindow().getGuiScale();
    }
    private static void require(boolean ok,String message) {if(!ok) {if(previousClipboard!=null)Minecraft.getInstance().keyboardHandler.setClipboard(previousClipboard);throw new IllegalStateException(message);}}
    private static void key(ModularUIContainerScreen screen,int key,boolean ctrl) {withControl(ctrl,() -> {screen.keyPressed(key,0,ctrl?org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL:0);screen.keyReleased(key,0,0);});}
    private static void shot(String name) {var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"selection-"+name+".png",mc.getMainRenderTarget(),m -> {});}
}
