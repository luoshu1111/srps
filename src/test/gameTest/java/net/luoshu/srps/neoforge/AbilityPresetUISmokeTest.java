package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu;
import net.minecraft.client.*;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import static net.luoshu.srps.neoforge.UiTestInteractions.*;
import com.lowdragmc.lowdraglib2.gui.texture.RectTexture;
import com.lowdragmc.lowdraglib2.gui.ui.data.Vertical;
import java.util.List;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.i18n.Texts;
import org.joml.Vector2f;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class AbilityPresetUISmokeTest {
    private static final PathType PATH=SrpsPaths.TRAILBLAZE;
    private static final String NAME="smoke_"+Long.toUnsignedString(System.nanoTime());
    private static int stage,ticks;
    private static boolean finished;
    private static volatile Throwable failure;
    private AbilityPresetUISmokeTest() {}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!(Boolean.getBoolean("srps.presetSmoke") || Boolean.getBoolean("srps.presetPasteSmoke")) || finished)return;
        if(failure!=null)throw new IllegalStateException("preset_server_check",failure);
        var mc=Minecraft.getInstance();if(++ticks>1200)throw new IllegalStateException("Preset timeout "+stage);
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<(stage==0?100:30))return;
        if(stage==0) {
            server(p -> {
                PathRewards.unlock(p,PATH);PathData.setLevel(p,PATH,40);
                p.setData(SrpsPathData.ABILITY_PRESETS,PathAbilityPresets.EMPTY);
                PathAbilityCircuits.save(p,PATH,PathAbilityDesign.Graph.EMPTY);PathAbilityMenu.open(p,PATH);
            });if(Boolean.getBoolean("srps.presetPasteSmoke")) {stage=900;ticks=0;}else next();return;
        }
        if(!(mc.screen instanceof ModularUIContainerScreen screen))return;
        System.out.println("Preset UI stage "+stage);
        switch(stage) {
            case 900 -> {click(screen,"ability-preset-more");stage=901;ticks=0;return;}
            case 901 -> {
                var code=PathAbilityPresets.share(PATH,PathAbilityPresets.capture(mc.player,PATH));
                mc.keyboardHandler.setClipboard("unrelated clipboard text");
                ((TextField)element(screen,"ability-preset-name")).setText(code);
                stage=902;ticks=0;return;
            }
            case 902 -> {click(screen,"ability-preset-import");stage=903;ticks=0;return;}
            case 903 -> {
                require(((Label)element(screen,"ability-preset-feedback")).getText().getString().contains(Texts.resolve("srps.ability_preset_u_i_smoke_test.text_45")),"pasted_share_code_was_treated_as_a_preset_name");
                require(((TextField)element(screen,"ability-preset-name")).getText().isEmpty(),"successful_import_did_not_clear_pasted_code");
                server(p -> require(PathAbilityPresets.get(p,PATH,Texts.format("srps.path_ability_preset_u_i.text_10",1)).graph().equals(PathAbilityDesign.Graph.EMPTY),"pasted_code_did_not_save_on_server"));
                click(screen,"ability-preset-apply");stage=905;ticks=0;return;
            }
            case 905 -> {click(screen,"ability-preset-replace");stage=904;ticks=0;return;}
            case 904 -> {
                require(((Label)element(screen,"ability-preset-feedback")).getText().getString().contains(Texts.resolve("srps.ability_preset_u_i_smoke_test.text_40")),"imported_preset_could_not_be_applied");
                Screenshot.grab(mc.gameDirectory,"ability-presets-pasted-code.png",mc.getMainRenderTarget(),message -> {});
                System.out.println("ability_preset_pasted_code_ui_passed_unrelated_clipboard_automatic_name_server_import_and_application");
                finished=true;mc.stop();return;
            }
            case 1 -> {
                require(!element(screen,"ability-preset-dialog").isDisplayed(),"preset_menu_should_start_collapsed");
                require(element(screen,"ability-presets").getSizeHeight()<=20,"collapsed_presets_still_occupy_multiple_rows");
                var more=element(screen,"ability-presets");var collapse=element(screen,"ability-collapse");
                require(more.getParent()==collapse.getParent(),"more_must_share_the_editor_toolbar");
                require(more.getLayoutX()>=collapse.getLayoutX()+collapse.getSizeWidth(),"more_must_follow_collapse_on_the_right");
                require(collapse.getLayoutX()>=element(screen,"ability-reset-view").getLayoutX(),"reset_must_precede_collapse");
                require(element(screen,"ability-preset-dialog").getParent()==element(screen,"ability-shell"),"preset_overlay_must_belong_to_the_root_layer");
                click(screen,"ability-preset-more");stage=11;ticks=0;return;
            }
            case 11 -> {
                require(element(screen,"ability-preset-dialog").isDisplayed(),"more_did_not_open_preset_controls");
                var field=element(screen,"ability-preset-name");
                var point=field.localToWorld(new Vector2f(field.getPositionX()+field.getSizeWidth()/2,field.getPositionY()+field.getSizeHeight()/2));
                var hit=element(screen,"ability-shell").hitTest(point.x,point.y);
                require(hit!=null && (hit.getA()==field || field.isAncestorOf(hit.getA())),"canvas_intercepts_the_preset_overlay");
                Screenshot.grab(mc.gameDirectory,"ability-presets-open.png",mc.getMainRenderTarget(),message -> {});
                @SuppressWarnings("unchecked") var selector=(Selector<String>)element(screen,"ability-preset-selector");
                selector.setCandidates(List.of("srps.ability_preset_u_i_smoke_test.text_29","srps.ability_preset_u_i_smoke_test.text_28","srps.ability_preset_u_i_smoke_test.text_27","srps.ability_preset_u_i_smoke_test.text_26","srps.ability_preset_u_i_smoke_test.text_25","srps.ability_preset_u_i_smoke_test.text_24"));
                selector.show();stage=111;ticks=0;return;
            }
            case 111 -> {
                var selector=(Selector<?>)element(screen,"ability-preset-selector");
                Screenshot.grab(mc.gameDirectory,"ability-presets-dropdown.png",mc.getMainRenderTarget(),message -> {});
                checkDropdown(selector,true);
                selector.hide();selector.setCandidates(List.of());
                ((TextField)element(screen,"ability-preset-name")).setText(NAME);
                click(screen,"ability-preset-save");stage=2;ticks=0;return;
            }
            case 2 -> {
                server(p -> require(PathAbilityPresets.get(p,PATH,NAME).graph().equals(PathAbilityDesign.Graph.EMPTY),"save_failed"));
                click(screen,"ability-preset-export");
            }
            case 3 -> {
                require(PathAbilityPresets.unshare(PATH,mc.keyboardHandler.getClipboard()).graph().equals(PathAbilityDesign.Graph.EMPTY),"share_code_round_trip_failed");
                click(screen,"ability-preset-delete");click(screen,"ability-preset-delete");
            }
            case 4 -> {
                server(p -> require(!p.getData(SrpsPathData.ABILITY_PRESETS).entries(PATH).containsKey(NAME),"delete_failed"));
                ((TextField)element(screen,"ability-preset-name")).setText(NAME);click(screen,"ability-preset-import");
            }
            case 5 -> {
                server(p -> {PathAbilityPresets.get(p,PATH,NAME);PathAbilityCircuits.add(p,PATH,PathAbilityDesign.Node.module("temporary",SrpsAbilityNodes.COUNT,300,100));});
            }
            case 6 -> {click(screen,"ability-preset-close");stage=61;ticks=0;return;}
            case 61 -> {
                click(screen,"graph-toggle-temporary");stage=611;ticks=0;return;
            }
            case 611 -> {
                var slider=(Slider)element(screen,"graph-slider-temporary");
                require(slider.isDisplayed(),"parameter_slider_did_not_expand");slider.setValue(2f);
                Screenshot.grab(mc.gameDirectory,"ability-parameter-slider.png",mc.getMainRenderTarget(),message -> {});
                click(screen,"graph-setting-confirm-temporary");stage=62;ticks=0;return;
            }
            case 62 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).nodes().stream().anyMatch(n -> n.id().equals("temporary") && n.preset()==1067 && n.setting()==2),"node_parameter_did_not_synchronize");
                server(p -> PathAbilityMenu.open(p,PATH));stage=63;ticks=0;return;
            }
            case 63 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).nodes().stream().anyMatch(n -> n.id().equals("temporary") && n.preset()==1067 && n.setting()==2),"reopening_lost_node_parameter");
                click(screen,"ability-preset-more");stage=64;ticks=0;return;
            }
            case 64 -> {
                ((TextField)element(screen,"ability-preset-name")).setText(NAME);
                click(screen,"ability-preset-apply");stage=65;ticks=0;return;
            }
            case 65 -> {
                require(element(screen,"ability-preset-confirm").isDisplayed(),"apply_requires_confirmation");
                require(!PathAbilityCircuits.graph(mc.player,PATH).nodes().isEmpty(),"preview_changed_live_graph");
                click(screen,"ability-preset-cancel");stage=66;ticks=0;return;
            }
            case 66 -> {
                require(!element(screen,"ability-preset-confirm").isDisplayed(),"cancel_kept_confirmation_open");
                require(!PathAbilityCircuits.graph(mc.player,PATH).nodes().isEmpty(),"cancel_changed_live_graph");
                click(screen,"ability-preset-apply");stage=67;ticks=0;return;
            }
            case 67 -> {click(screen,"ability-preset-backup");stage=7;ticks=0;return;}
            case 7 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).equals(PathAbilityDesign.Graph.EMPTY),"apply_did_not_synchronize_graph");
                var field=element(screen,"ability-preset-name");var last=element(screen,"ability-preset-import");
                require(field.getSizeWidth()>0 && last.getSizeWidth()>0 && last.getLayoutX()+last.getSizeWidth()<=element(screen,"ability-preset-dialog").getSizeWidth()+2,"preset_controls_overflow");
                Screenshot.grab(mc.gameDirectory,"ability-presets-ready.png",mc.getMainRenderTarget(),message -> {});
                click(screen,"ability-preset-close");
            }
            case 8 -> {
                require(!element(screen,"ability-preset-dialog").isDisplayed(),"close_did_not_hide_preset_controls");
                click(screen,"ability-preset-more");stage=81;ticks=0;return;
            }
            case 81 -> {
                require(element(screen,"ability-preset-dialog").isDisplayed(),"more_did_not_reopen_preset_controls");
                screen.keyPressed(256,0,0);
                require(mc.screen!=screen,"escape_did_not_close_the_ability_menu");
                server(p -> PathAbilityMenu.open(p,PATH));stage=82;ticks=0;return;
            }
            case 82 -> {
                require(!element(screen,"ability-preset-dialog").isDisplayed(),"reopening_did_not_collapse_preset_controls");
                Screenshot.grab(mc.gameDirectory,"ability-presets.png",mc.getMainRenderTarget(),message -> {});
                System.out.println("ability_preset_ui_passed_collapsed_more_menu_save_export_delete_import_apply_and_synchronized_graph");
                finished=true;
                if(Boolean.getBoolean("srps.tooltipAfterPresets"))TooltipUISmokeTest.startAfterPresets();else mc.stop();
                return;
            }
            default -> throw new IllegalStateException("unknown_preset_stage");
        }
        next();
    }
    private static void next() {stage++;ticks=0;}
    private static void checkDropdown(Selector<?> selector,boolean scroll) {
        require(selector.isOpen(),"dropdown_did_not_open");
        require(selector.scrollerView.isDisplayed()==scroll,"wrong_dropdown_list_mode");
        if(scroll)require(selector.scrollerView.verticalScroller.scrollBar.getButtonStyle().baseTexture().getRawTexture() instanceof RectTexture,"dropdown_scrollbar_escaped_shared_theme");
        var preview=(Label)selector.preview.getChildren().getFirst();
        var rows=scroll?selector.scrollerView.viewContainer.getChildren():selector.listView.getChildren();
        require(!rows.isEmpty(),"dropdown_has_no_rows");
        for(var row:rows) {
            var label=(Label)row.getChildren().getFirst();
            require(label.getTextStyle().fontSize()==8 && label.getTextStyle().fontSize()==preview.getTextStyle().fontSize(),"dropdown_font_differs_from_selected_value");
            require(label.getTextStyle().textAlignVertical()==Vertical.CENTER,"dropdown_text_is_not_vertically_centered");
            var start=label.localToWorld(new Vector2f(label.getContentX(),label.getContentY()));
            var selected=preview.localToWorld(new Vector2f(preview.getContentX(),preview.getContentY()));
            require(Math.abs(start.x-selected.x)<1,"Dropdown text has a different left inset: "+start.x+" vs "+selected.x);
            var end=label.localToWorld(new Vector2f(label.getContentX()+8,label.getContentY()));
            var selectedEnd=preview.localToWorld(new Vector2f(preview.getContentX()+8,preview.getContentY()));
            require(Math.abs(end.distance(start)-selectedEnd.distance(selected))<.1,"canvas_zoom_changed_dropdown_font_scale");
            require(label.getSizeHeight()>=label.getTextStyle().fontSize(),"dropdown_row_clips_text");
        }
    }
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException(message);}
    private static void server(Consumer<ServerPlayer> action) {
        var mc=Minecraft.getInstance();var id=mc.player.getUUID();
        mc.getSingleplayerServer().execute(() -> {try {action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(id));}catch(Throwable error) {failure=error;}});
    }
}
