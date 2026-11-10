package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityCircuits;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityPresets;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.elements.TextField;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Selector;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Slider;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import static net.luoshu.srps.neoforge.UiTestInteractions.*;

// 在独立客户端验证预设按钮、跨端消息和剪贴板分享码闭环。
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
        if(failure!=null)throw new IllegalStateException("Preset server check",failure);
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
                require(((Label)element(screen,"ability-preset-feedback")).getText().getString().contains("已导入：预设1"),"Pasted share code was treated as a preset name");
                require(((TextField)element(screen,"ability-preset-name")).getText().isEmpty(),"Successful import did not clear pasted code");
                server(p -> require(PathAbilityPresets.get(p,PATH,"预设1").graph().equals(PathAbilityDesign.Graph.EMPTY),"Pasted code did not save on server"));
                click(screen,"ability-preset-apply");stage=904;ticks=0;return;
            }
            case 904 -> {
                require(((Label)element(screen,"ability-preset-feedback")).getText().getString().contains("已应用：预设1"),"Imported preset could not be applied");
                Screenshot.grab(mc.gameDirectory,"ability-presets-pasted-code.png",mc.getMainRenderTarget(),message -> {});
                System.out.println("Ability preset pasted-code UI passed: unrelated clipboard, automatic name, server import and application.");
                finished=true;mc.stop();return;
            }
            case 1 -> {
                require(!element(screen,"ability-preset-dialog").isDisplayed(),"Preset menu should start collapsed");
                require(element(screen,"ability-presets").getSizeHeight()<=20,"Collapsed presets still occupy multiple rows");
                var more=element(screen,"ability-presets");var collapse=element(screen,"ability-collapse");
                require(more.getParent()==collapse.getParent(),"More must share the editor toolbar");
                require(more.getLayoutX()>=collapse.getLayoutX()+collapse.getSizeWidth(),"More must follow collapse on the right");
                require(collapse.getLayoutX()>=element(screen,"ability-reset-view").getLayoutX(),"Reset must precede collapse");
                require(element(screen,"ability-preset-dialog").getParent()==element(screen,"ability-shell"),"Preset overlay must belong to the root layer");
                click(screen,"ability-preset-more");stage=11;ticks=0;return;
            }
            case 11 -> {
                require(element(screen,"ability-preset-dialog").isDisplayed(),"More did not open preset controls");
                var field=element(screen,"ability-preset-name");
                var point=field.localToWorld(new org.joml.Vector2f(field.getPositionX()+field.getSizeWidth()/2,field.getPositionY()+field.getSizeHeight()/2));
                var hit=element(screen,"ability-shell").hitTest(point.x,point.y);
                require(hit!=null && (hit.getA()==field || field.isAncestorOf(hit.getA())),"Canvas intercepts the preset overlay");
                Screenshot.grab(mc.gameDirectory,"ability-presets-open.png",mc.getMainRenderTarget(),message -> {});
                @SuppressWarnings("unchecked") var selector=(Selector<String>)element(screen,"ability-preset-selector");
                selector.setCandidates(java.util.List.of("预设一","预设二","预设三","预设四","预设五","预设六"));
                selector.show();stage=111;ticks=0;return;
            }
            case 111 -> {
                var selector=(Selector<?>)element(screen,"ability-preset-selector");
                Screenshot.grab(mc.gameDirectory,"ability-presets-dropdown.png",mc.getMainRenderTarget(),message -> {});
                checkDropdown(selector,true);
                selector.hide();selector.setCandidates(java.util.List.of());
                ((TextField)element(screen,"ability-preset-name")).setText(NAME);
                click(screen,"ability-preset-save");stage=2;ticks=0;return;
            }
            case 2 -> {
                server(p -> require(PathAbilityPresets.get(p,PATH,NAME).graph().equals(PathAbilityDesign.Graph.EMPTY),"Save failed"));
                click(screen,"ability-preset-export");
            }
            case 3 -> {
                require(PathAbilityPresets.unshare(PATH,mc.keyboardHandler.getClipboard()).graph().equals(PathAbilityDesign.Graph.EMPTY),"Share code round trip failed");
                click(screen,"ability-preset-delete");click(screen,"ability-preset-delete");
            }
            case 4 -> {
                server(p -> require(!p.getData(SrpsPathData.ABILITY_PRESETS).entries(PATH).containsKey(NAME),"Delete failed"));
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
                require(slider.isDisplayed(),"Parameter slider did not expand");slider.setValue(2f);
                Screenshot.grab(mc.gameDirectory,"ability-parameter-slider.png",mc.getMainRenderTarget(),message -> {});
                click(screen,"graph-setting-confirm-temporary");stage=62;ticks=0;return;
            }
            case 62 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).nodes().stream().anyMatch(n -> n.id().equals("temporary") && n.preset()==1067 && n.setting()==2),"Node parameter did not synchronize");
                server(p -> PathAbilityMenu.open(p,PATH));stage=63;ticks=0;return;
            }
            case 63 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).nodes().stream().anyMatch(n -> n.id().equals("temporary") && n.preset()==1067 && n.setting()==2),"Reopening lost node parameter");
                click(screen,"ability-preset-more");stage=64;ticks=0;return;
            }
            case 64 -> {
                ((TextField)element(screen,"ability-preset-name")).setText(NAME);
                click(screen,"ability-preset-apply");stage=7;ticks=0;return;
            }
            case 7 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).equals(PathAbilityDesign.Graph.EMPTY),"Apply did not synchronize graph");
                var field=element(screen,"ability-preset-name");var last=element(screen,"ability-preset-import");
                require(field.getSizeWidth()>0 && last.getSizeWidth()>0 && last.getLayoutX()+last.getSizeWidth()<=element(screen,"ability-preset-dialog").getSizeWidth()+2,"Preset controls overflow");
                Screenshot.grab(mc.gameDirectory,"ability-presets-ready.png",mc.getMainRenderTarget(),message -> {});
                click(screen,"ability-preset-close");
            }
            case 8 -> {
                require(!element(screen,"ability-preset-dialog").isDisplayed(),"Close did not hide preset controls");
                click(screen,"ability-preset-more");stage=81;ticks=0;return;
            }
            case 81 -> {
                require(element(screen,"ability-preset-dialog").isDisplayed(),"More did not reopen preset controls");
                screen.keyPressed(256,0,0);
                require(mc.screen!=screen,"Escape did not close the ability menu");
                server(p -> PathAbilityMenu.open(p,PATH));stage=82;ticks=0;return;
            }
            case 82 -> {
                require(!element(screen,"ability-preset-dialog").isDisplayed(),"Reopening did not collapse preset controls");
                Screenshot.grab(mc.gameDirectory,"ability-presets.png",mc.getMainRenderTarget(),message -> {});
                System.out.println("Ability preset UI passed: collapsed More menu, save, export, delete, import, apply and synchronized graph.");
                finished=true;
                if(Boolean.getBoolean("srps.tooltipAfterPresets"))TooltipUISmokeTest.startAfterPresets();else mc.stop();
                return;
            }
            default -> throw new IllegalStateException("Unknown preset stage");
        }
        next();
    }
    private static void next() {stage++;ticks=0;}
    private static void checkDropdown(Selector<?> selector,boolean scroll) {
        require(selector.isOpen(),"Dropdown did not open");
        require(selector.scrollerView.isDisplayed()==scroll,"Wrong dropdown list mode");
        if(scroll)require(selector.scrollerView.verticalScroller.scrollBar.getButtonStyle().baseTexture().getRawTexture() instanceof com.lowdragmc.lowdraglib2.gui.texture.RectTexture,"Dropdown scrollbar escaped shared theme");
        var preview=(Label)selector.preview.getChildren().getFirst();
        var rows=scroll?selector.scrollerView.viewContainer.getChildren():selector.listView.getChildren();
        require(!rows.isEmpty(),"Dropdown has no rows");
        for(var row:rows) {
            var label=(Label)row.getChildren().getFirst();
            require(label.getTextStyle().fontSize()==8 && label.getTextStyle().fontSize()==preview.getTextStyle().fontSize(),"Dropdown font differs from selected value");
            require(label.getTextStyle().textAlignVertical()==com.lowdragmc.lowdraglib2.gui.ui.data.Vertical.CENTER,"Dropdown text is not vertically centered");
            var start=label.localToWorld(new org.joml.Vector2f(label.getContentX(),label.getContentY()));
            var selected=preview.localToWorld(new org.joml.Vector2f(preview.getContentX(),preview.getContentY()));
            require(Math.abs(start.x-selected.x)<1,"Dropdown text has a different left inset: "+start.x+" vs "+selected.x);
            var end=label.localToWorld(new org.joml.Vector2f(label.getContentX()+8,label.getContentY()));
            var selectedEnd=preview.localToWorld(new org.joml.Vector2f(preview.getContentX()+8,preview.getContentY()));
            require(Math.abs(end.distance(start)-selectedEnd.distance(selected))<.1,"Canvas zoom changed dropdown font scale");
            require(label.getSizeHeight()>=label.getTextStyle().fontSize(),"Dropdown row clips text");
        }
    }
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException(message);}
    private static void server(java.util.function.Consumer<ServerPlayer> action) {
        var mc=Minecraft.getInstance();var id=mc.player.getUUID();
        mc.getSingleplayerServer().execute(() -> {try {action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(id));}catch(Throwable error) {failure=error;}});
    }
}
