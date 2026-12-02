package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.List;
import net.luoshu.srps.neoforge.client.ui.AbilityNodeTooltip;
import net.luoshu.srps.neoforge.client.ui.PathKeyHints;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import com.sun.jna.*;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.win32.StdCallLibrary;
import java.util.stream.IntStream;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFWNativeWin32;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class TooltipUISmokeTest {
    private interface Keyboard extends StdCallLibrary {
        boolean SetForegroundWindow(Pointer window);
        boolean PostMessageW(Pointer window,int message,WinDef.WPARAM keys,WinDef.LPARAM position);
        void keybd_event(byte key,byte scan,int flags,Pointer extra);
    }
    private static final AbilityNodeTooltip.Content CONTENT=new AbilityNodeTooltip.Content("srps.tooltip_u_i_smoke_test.text_57","srps.tooltip_u_i_smoke_test.text_56",
        AbilityParameterFeedback.parameters(true,"srps.parameter.flow","srps.parameter.number"),AbilityParameterFeedback.parameters(true,"srps.parameter.flow"),Texts.lines("srps.tooltip_u_i_smoke_test.text_55","srps.tooltip_u_i_smoke_test.text_54"));
    private static AbilityNodeTooltip.Content content=CONTENT;
    private static UIElement root,node;
    private static ModularUI ui;
    private static List<UIElement> parameterRows,detailRows;
    private static int ticks,stage,originalScale;
    private static Keyboard keyboard;
    private static boolean afterPresets;
    private TooltipUISmokeTest() {}
    public static void startAfterPresets() {afterPresets=true;}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.tooltipSmoke") && !afterPresets)return;
        var mc=Minecraft.getInstance();
        if(++ticks>1200)throw new IllegalStateException("Tooltip smoke timeout at "+stage);
        if(stage==0) {
            if(mc.screen==null || mc.getOverlay()!=null || ticks<60)return;
            originalScale=mc.options.guiScale().get();mc.options.guiScale().set(2);
            root=new UIElement();root.layout(l -> l.width(400).height(280));
            node=new Button().setText("srps.tooltip_u_i_smoke_test.text_52");node.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(20).top(20).width(100).height(30));
            root.addChild(node);
            var fallback=new Button().setText("srps.tooltip_u_i_smoke_test.text_30");fallback.setId("tooltip-fallback");
            fallback.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(20).top(80).width(100).height(30));
            fallback.style(s -> s.tooltips(Texts.component("srps.tooltip_u_i_smoke_test.text_30"), Texts.component("srps.tooltip_u_i_smoke_test.text_51"),
                Texts.component("srps.ability_node_tooltip.text_2",PathKeyHints.shift())));root.addChild(fallback);
            var neighbor=new Button().setText("srps.tooltip_u_i_smoke_test.text_16");neighbor.setId("tooltip-neighbor");
            neighbor.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(124).top(20).width(24).height(30));
            neighbor.style(s -> s.tooltips(Texts.component("srps.tooltip_u_i_smoke_test.text_16")));root.addChild(neighbor);
            var below=new Button().setText("srps.tooltip_u_i_smoke_test.text_15");below.setId("tooltip-below");
            below.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(20).top(56).width(100).height(18));
            below.style(s -> s.tooltips(Texts.component("srps.tooltip_u_i_smoke_test.text_15")));root.addChild(below);
            var card=new UIElement();card.setId("tooltip-skill-card");
            card.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(170).top(20).width(160).height(100));
            card.style(s -> s.tooltips(Texts.component("srps.tooltip_u_i_smoke_test.text_50")));
            var list=new UIElement().addClass("tooltip-icon-list");list.setId("tooltip-tier-list");
            list.layout(l -> l.width(150).height(90));card.addChild(list);root.addChild(card);
            for(int i=0;i<3;i++) {
                int tier=i;
                var icon=new Button().setText("");icon.setId("tooltip-tier-"+tier);
                icon.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(tier==1?42:0).top(tier==2?42:0).width(22).height(22));
                icon.style(s -> s.tooltips(Texts.component("srps.test.tier",tier)));list.addChild(icon);
            }
            AbilityNodeTooltip.install(root,e -> e==node?content:null);
            ui=ModularUI.of(UI.of(root,StylesheetManager.INSTANCE.getStylesheetSafe(StylesheetManager.MC),
                StylesheetManager.INSTANCE.getStylesheetSafe(ResourceLocation.fromNamespaceAndPath("srps","lss/ability_graph.lss")),
                StylesheetManager.INSTANCE.getStylesheetSafe(ResourceLocation.fromNamespaceAndPath("srps","lss/path_theme.lss"))));
            mc.setScreen(new ModularUIScreen(ui,Component.literal("Tooltip performance check")));next();return;
        }
        if(ticks<10)return;
        try {
            switch(stage) {
                case 1 -> {
                    hover(node);render();root.screenTick();render();
                    require(panel().isDisplayed(),"tooltip_did_not_open");bounds();
                    double configuredScale=PathUiConfig.SUB_UI_SCALE.get();
                    try {
                        for(double value:List.of(.5,1.0,2.0)) {
                            PathUiConfig.SUB_UI_SCALE.set(value);
                            hover(node);root.screenTick();render();bounds();
                            float desired=Math.min((float)value*.8f,Math.min((root.getSizeWidth()-12)/panel().getSizeWidth(),
                                (root.getSizeHeight()-12)/panel().getSizeHeight()));
                            var body=(Label)element("ability-tooltip-summary");
                            float glyphPixels=(float)mc.getWindow().getGuiScale()*.85f*body.getTextStyle().fontSize()/body.getFont().lineHeight;
                            float pitch=panel().getStyle().transform2D().scale().x*glyphPixels;
                            float requested=desired*glyphPixels;
                            if(requested<1)require(Math.abs(pitch-requested)<.001f,"tooltip_scale_configuration_ignored");
                            else require(pitch>=.999f && Math.abs(pitch-Math.round(pitch))<.001f && Math.abs(pitch-requested)<=1.001f,"tooltip_glyph_pitch");
                        }
                    } finally {PathUiConfig.SUB_UI_SCALE.set(configuredScale);}
                    hover(node);root.screenTick();render();
                    gapMovement();
                    listMovement();hover(node);root.screenTick();render();
                    parameterRows=List.copyOf(element("ability-tooltip-provided").getChildren());
                    detailRows=List.copyOf(element("ability-tooltip-details").getChildren());
                    require(detailRows.size()==2,"detail_labels_not_prepared");
                    long start=System.nanoTime();
                    for(int i=0;i<300;i++) {
                        float x=node.getPositionX()+10+i%60*.1f,y=node.getPositionY()+10;
                        ui.refreshHoveredElement(x,y);
                        var screen=ui.getLastDrawPose().transformPosition(new Vector3f(x+.25f,y+.25f,0));
                        ui.getWidget().mouseMoved(screen.x,screen.y);
                        styles();
                        var before=panel().getStyle().transform2D().translate();
                        float beforeX=before.resolveX(panel().getSizeWidth()),beforeY=before.resolveY(panel().getSizeHeight());
                        root.screenTick();
                        styles();
                        var after=panel().getStyle().transform2D().translate();
                        require(Math.abs(beforeX-after.resolveX(panel().getSizeWidth()))<.01f
                            && Math.abs(beforeY-after.resolveY(panel().getSizeHeight()))<.01f,"pointer_event_and_tick_disagree_on_tooltip_position");
                        while(ui.getStyleEngine().requireCalculate())ui.getStyleEngine().calculateStyle();
                        require(!ui.getTaffyTree().isDirty(root.getNodeId()),"pointer_movement_dirtied_layout");
                    }
                    System.out.println("Tooltip regression: 300 pointer moves, zero dirty layouts, "+(System.nanoTime()-start)/1_000_000.0+" ms");
                    edgeMovement();
                    shift(true);
                }
                case 2 -> {
                    if(!Screen.hasShiftDown() && ticks<60) {shift(true);return;}
                    require(Screen.hasShiftDown(),"native_shift_input_missing");hover(node);root.screenTick();render();
                    require(element("ability-tooltip-details").isDisplayed(),"shift_details_missing");reused();bounds();
                    hover(element("tooltip-neighbor"));root.screenTick();render();
                    require(panel().getSizeWidth()==210 && !element("ability-tooltip-details").isDisplayed(),"shift_widened_plain_tooltip");
                    content=new AbilityNodeTooltip.Content(CONTENT.title(),CONTENT.summary(),List.of(),List.of(),Texts.lines(" "));
                    hover(node);root.screenTick();render();
                    require(panel().getSizeWidth()==210 && !element("ability-tooltip-hint").isDisplayed()
                        && !element("ability-tooltip-details").isDisplayed(),"blank_details_expanded");
                    content=new AbilityNodeTooltip.Content(CONTENT.title(),CONTENT.summary(),List.of(),List.of(),Texts.lines("srps.parameter.flow"));
                    root.screenTick();render();
                    require(panel().getSizeWidth()==210 && element("ability-tooltip-details").isDisplayed(),"short_details_widened_tooltip");
                    content=CONTENT;shift(false);
                }
                case 3 -> {
                    require(!Screen.hasShiftDown(),"shift_release_missing");hover(node);root.screenTick();render();
                    require(!element("ability-tooltip-details").isDisplayed(),"details_did_not_collapse");reused();
                    content=new AbilityNodeTooltip.Content("srps.tooltip_u_i_smoke_test.text_38","srps.tooltip_u_i_smoke_test.text_37",AbilityParameterFeedback.parameters(true,"srps.entity_type_filter_node.text_8"),List.of(),Texts.lines("srps.tooltip_u_i_smoke_test.text_36"));
                    root.screenTick();render();
                    require(element("ability-tooltip-provided").getChildren().getFirst()==parameterRows.getFirst(),"content_update_replaced_labels");
                    require(((Label)parameterRows.get(1).getChildren().get(1)).getText().getString().equals(Texts.resolve("srps.tooltip_u_i_smoke_test.text_34")),"parameters_did_not_update");
                    require(!parameterRows.get(2).isDisplayed() && !element("ability-tooltip-required").isDisplayed(),"obsolete_parameters_remain_visible");
                    require(element("ability-tooltip-details").getChildren().getFirst()==detailRows.getFirst(),"content_update_replaced_detail_label");
                    hover(element("tooltip-fallback"));root.screenTick();render();
                    require(((Label)element("ability-tooltip-title")).getText().getString().equals(Texts.resolve("srps.tooltip_u_i_smoke_test.text_30")),"fallback_tooltip_missing");
                    var key = PathKeyHints.shift();
                    var fallbackText = ((Label)element("ability-tooltip-summary")).getText();
                    require(fallbackText.visit((style, text) -> key.getString().equals(text)
                        && key.getStyle().getColor().equals(style.getColor()) && style.isBold()
                        ? java.util.Optional.of(true) : java.util.Optional.empty(), net.minecraft.network.chat.Style.EMPTY).orElse(false),
                        "fallback_tooltip_lost_key_style");
                    ui.refreshHoveredElement(root.getPositionX()+350,root.getPositionY()+250);root.screenTick();render();
                    require(!panel().isDisplayed(),"tooltip_did_not_hide");
                    mc.options.guiScale().set(3);mc.resizeDisplay();
                }
                case 4 -> {
                    listMovement();
                    content=CONTENT;hover(node);root.screenTick();render();root.screenTick();render();bounds();
                    root.layout(l -> l.height(232));
                    content=new AbilityNodeTooltip.Content("srps.tooltip_u_i_smoke_test.text_27","srps.tooltip_u_i_smoke_test.text_26",AbilityParameterFeedback.parameters(true,"srps.path_menu.text_23"),AbilityParameterFeedback.parameters(true,"srps.parameter.flow","srps.parameter.number","srps.entity_type_filter_node.text_8"),
                        IntStream.range(0,12).<Component>mapToObj(i -> Texts.component("srps.test.long_description",i+1)).toList());
                    shift(true);
                }
                case 5 -> {
                    if(!Screen.hasShiftDown() && ticks<60) {shift(true);return;}
                    require(Screen.hasShiftDown(),"long_tooltip_shift_input_missing");
                    hover(node);root.screenTick();render();root.screenTick();render();bounds();
                    require(element("ability-tooltip-details").isDisplayed(),"long_details_missing");
                    var required=element("ability-tooltip-required");
                    require(required.getChildren().stream().filter(UIElement::isDisplayed).count()==4,"long_tooltip_lost_required_parameters");
                    shift(false);
                    System.out.println("tooltip_ui_passed_seamless_horizontal_vertical_gaps_immediate_switching_hidden_source_cleanup_no_layout_on_pointer_movement_pooled_labels_native_shift_dynamic_parameters_fallback_hide_gui_scales_2_3");
                    mc.options.guiScale().set(originalScale);mc.stop();return;
                }
                default -> throw new IllegalStateException("Unknown tooltip stage "+stage);
            }
            next();
        } catch(Throwable error) {shift(false);mc.options.guiScale().set(originalScale);throw error;}
    }
    private static void reused() {
        require(element("ability-tooltip-provided").getChildren().equals(parameterRows),"shift_rebuilt_parameter_labels");
        require(element("ability-tooltip-details").getChildren().equals(detailRows),"shift_rebuilt_detail_labels");
    }
    private static void gapMovement() {
        for(var target:List.of(element("tooltip-neighbor"),element("tooltip-below"))) {
            boolean horizontal=target==element("tooltip-neighbor");
            for(boolean forward:List.of(true,false)) {
                hover(forward?node:target);root.screenTick();render();
                for(int i=0;i<=8;i++) {
                    float offset=forward?i:8-i;
                    move(node.getPositionX()+(horizontal?98+offset:10),node.getPositionY()+(horizontal?10:28+offset));
                    root.screenTick();render();
                    require(panel().isDisplayed(),"Tooltip flickered in node gap: horizontal="+horizontal+", forward="+forward+", step="+i+", hovered="+(ui.getLastHoveredElement()==null?null:ui.getLastHoveredElement().getStructurePath())+", mouse="+ui.getLastMouseX()+","+ui.getLastMouseY()+", node="+node.getPositionX()+","+node.getPositionY()+", target="+target.getPositionX()+","+target.getPositionY()+", title="+((Label)element("ability-tooltip-title")).getText().getString());
                }
                hover(forward?target:node);root.screenTick();render();
                String expected=forward?horizontal?"srps.tooltip_u_i_smoke_test.text_16":"srps.tooltip_u_i_smoke_test.text_15":content.title();
                require(((Label)element("ability-tooltip-title")).getText().getString().equals(Texts.resolve(expected)),"neighbor_tooltip_did_not_switch_immediately");
            }
        }
        hover(node);root.screenTick();render();
        move(node.getPositionX()-7,node.getPositionY()+10);root.screenTick();render();
        require(!panel().isDisplayed(),"tooltip_remained_outside_retention_margin");
        hover(node);root.screenTick();render();
        node.setDisplay(false);render();
        move(node.getPositionX()+102,node.getPositionY()+10);root.screenTick();render();
        require(!panel().isDisplayed(),"hidden_node_retained_tooltip");
        node.setDisplay(true);render();hover(node);root.screenTick();render();
    }
    private static void styles() {while(ui.getStyleEngine().requireCalculate())ui.getStyleEngine().calculateStyle();}
    private static void listMovement() {
        var first=element("tooltip-tier-0");
        for(boolean vertical:List.of(false,true)) {
            var second=element(vertical?"tooltip-tier-2":"tooltip-tier-1");
            for(boolean forward:List.of(true,false)) {
                hover(forward?first:second);root.screenTick();render();
                String expected=Texts.format("srps.test.tier",(forward?0:vertical?2:1));
                for(int i=0;i<3;i++) {
                    move(first.getPositionX()+(vertical?10:32),first.getPositionY()+(vertical?32:10));root.screenTick();render();
                    require(panel().isDisplayed(),"expanded_skill_list_flickered_in_wide_gap");
                    require(((Label)element("ability-tooltip-title")).getText().getString().equals(Texts.resolve(expected)),"list_gap_fell_back_to_parent_card");
                }
                hover(forward?second:first);root.screenTick();render();
                require(((Label)element("ability-tooltip-title")).getText().getString().equals(Texts.format("srps.test.tier",(forward?vertical?2:1:0))),"tier_switch_was_delayed");
            }
        }
        hover(first);root.screenTick();render();
        move(first.getPositionX()+32,first.getPositionY()+10);
        for(int i=0;i<4;i++) {root.screenTick();render();}
        require(!panel().isDisplayed(),"list_gap_retention_never_expired");
        hover(first);root.screenTick();render();element("tooltip-tier-list").setDisplay(false);render();root.screenTick();render();
        require(!panel().isDisplayed() || !((Label)element("ability-tooltip-title")).getText().getString().startsWith(Texts.resolve("srps.tooltip_u_i_smoke_test.text_6")),"collapsed_list_retained_tier_description");
        element("tooltip-tier-list").setDisplay(true);render();hover(first);root.screenTick();render();
        var popup=new UIElement();popup.setId("graph-parameter-popup");root.addChild(popup);root.screenTick();render();
        require(!panel().isDisplayed(),"parameter_popup_did_not_clear_retained_tooltip");popup.setDisplay(false);
        move(root.getPositionX()+350,root.getPositionY()+250);root.screenTick();render();
        require(!panel().isDisplayed(),"tooltip_remained_after_leaving_list");
    }
    private static void edgeMovement() {
        float edgeX=root.getSizeWidth()-panel().getSizeWidth()-18,edgeY=root.getSizeHeight()-panel().getSizeHeight()-18;
        for(boolean horizontal:List.of(true,false)) {
            float last=Float.NaN;
            for(int i=0;i<40;i++) {
                float offset=i==0?1:i%2==0?.25f:-.25f;
                float x=horizontal?edgeX+offset:30,y=horizontal?30:edgeY+offset;
                var screen=ui.getLastDrawPose().transformPosition(new Vector3f(x,y,0));
                ui.getWidget().mouseMoved(screen.x,screen.y);styles();
                var translation=panel().getStyle().transform2D().translate();
                float current=horizontal?translation.resolveX(panel().getSizeWidth()):translation.resolveY(panel().getSizeHeight());
                if(i>0)require(Math.abs(current-last)<2,"tooltip_flipped_repeatedly_at_menu_edge");
                last=current;bounds();
            }
        }
        hover(node);styles();
    }
    private static void bounds() {
        var p=panel();var t=p.getStyle().transform2D().translate();
        float x=p.getLayoutX()+t.resolveX(p.getSizeWidth()),y=p.getLayoutY()+t.resolveY(p.getSizeHeight());
        var scale=p.getStyle().transform2D().scale();
        require(x>=0 && y>=0 && x+p.getSizeWidth()*scale.x<=root.getSizeWidth()+1 && y+p.getSizeHeight()*scale.y<=root.getSizeHeight()+1,"tooltip_escaped_menu_bounds");
    }
    private static void hover(UIElement target) {move(target.getPositionX()+10,target.getPositionY()+10);}
    private static void move(float x,float y) {
        ui.refreshHoveredElement(x,y);
        var screen=ui.getLastDrawPose().transformPosition(new Vector3f(x,y,0));
        ui.getWidget().mouseMoved(screen.x,screen.y);
    }
    private static void render() {
        var mc=Minecraft.getInstance();var graphics=new GuiGraphics(mc,mc.renderBuffers().bufferSource());
        graphics.pose().pushPose();graphics.pose().translate(35,24,0);graphics.pose().scale(.85f,.85f,1);
        ui.getWidget().render(graphics,Math.round(35+ui.getLastMouseX()*.85f),Math.round(24+ui.getLastMouseY()*.85f),0);
        graphics.pose().popPose();
    }
    private static UIElement element(String id) {return ui.select("#"+id).findFirst().orElseThrow();}
    private static UIElement panel() {return element("ability-node-tooltip");}
    private static void shift(boolean down) {
        if(keyboard==null)keyboard=Native.load("user32",Keyboard.class);
        var window=Minecraft.getInstance().getWindow();
        keyboard.SetForegroundWindow(new Pointer(GLFWNativeWin32.glfwGetWin32Window(window.getWindow())));
        keyboard.keybd_event((byte)0xA0,(byte)0x2A,down?0:2,null);
        keyboard.PostMessageW(new Pointer(GLFWNativeWin32.glfwGetWin32Window(window.getWindow())),down?0x0100:0x0101,
            new WinDef.WPARAM(0x10),new WinDef.LPARAM(down?0x002a0001L:0xc02a0001L));
    }
    private static void next() {stage++;ticks=0;}
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException(message);}
}
