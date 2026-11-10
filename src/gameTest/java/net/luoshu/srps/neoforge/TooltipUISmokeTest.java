package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIScreen;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Label;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.List;
import net.luoshu.srps.neoforge.client.ui.AbilityNodeTooltip;
import net.luoshu.srps.neoforge.ui.common.PathUiConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// 独立验证悬浮窗跟随不触发布局，以及详情切换和内容变化复用文字组件。
@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class TooltipUISmokeTest {
    private interface Keyboard extends com.sun.jna.win32.StdCallLibrary {
        boolean SetForegroundWindow(com.sun.jna.Pointer window);
        boolean PostMessageW(com.sun.jna.Pointer window,int message,com.sun.jna.platform.win32.WinDef.WPARAM keys,com.sun.jna.platform.win32.WinDef.LPARAM position);
        void keybd_event(byte key,byte scan,int flags,com.sun.jna.Pointer extra);
    }
    private static final AbilityNodeTooltip.Content CONTENT=new AbilityNodeTooltip.Content("节点参数","悬浮窗性能回归检查",
        net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.parameters(true,"触发","数字"),net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.parameters(true,"触发"),List.of("第一行详情","第二行详情"));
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
            node=new Button().setText("悬浮测试节点");node.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(20).top(20).width(100).height(30));
            root.addChild(node);
            var fallback=new Button().setText("普通提示");fallback.setId("tooltip-fallback");
            fallback.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(20).top(80).width(100).height(30));
            fallback.style(s -> s.tooltips(Component.literal("普通提示"),Component.literal("动态文本")));root.addChild(fallback);
            var neighbor=new Button().setText("相邻节点");neighbor.setId("tooltip-neighbor");
            neighbor.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(124).top(20).width(24).height(30));
            neighbor.style(s -> s.tooltips(Component.literal("相邻节点")));root.addChild(neighbor);
            var below=new Button().setText("下方节点");below.setId("tooltip-below");
            below.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(20).top(56).width(100).height(18));
            below.style(s -> s.tooltips(Component.literal("下方节点")));root.addChild(below);
            var card=new UIElement();card.setId("tooltip-skill-card");
            card.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(170).top(20).width(160).height(100));
            card.style(s -> s.tooltips(Component.literal("技能卡片")));
            var list=new UIElement().addClass("tooltip-icon-list");list.setId("tooltip-tier-list");
            list.layout(l -> l.width(150).height(90));card.addChild(list);root.addChild(card);
            for(int i=0;i<3;i++) {
                int tier=i;
                var icon=new Button().setText("");icon.setId("tooltip-tier-"+tier);
                icon.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(tier==1?42:0).top(tier==2?42:0).width(22).height(22));
                icon.style(s -> s.tooltips(Component.literal("档位 "+tier)));list.addChild(icon);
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
                    require(panel().isDisplayed(),"Tooltip did not open");bounds();
                    double configuredScale=PathUiConfig.SUB_UI_SCALE.get();
                    try {
                        for(double value:List.of(.5,1.0,2.0)) {
                            PathUiConfig.SUB_UI_SCALE.set(value);
                            hover(node);root.screenTick();render();bounds();
                            float expected=Math.min((float)value*.8f,Math.min((root.getSizeWidth()-12)/panel().getSizeWidth(),
                                (root.getSizeHeight()-12)/panel().getSizeHeight()));
                            require(Math.abs(panel().getStyle().transform2D().scale().x-expected)<.001f,"Tooltip scale configuration ignored");
                        }
                    } finally {PathUiConfig.SUB_UI_SCALE.set(configuredScale);}
                    hover(node);root.screenTick();render();
                    gapMovement();
                    listMovement();hover(node);root.screenTick();render();
                    parameterRows=List.copyOf(element("ability-tooltip-provided").getChildren());
                    detailRows=List.copyOf(element("ability-tooltip-details").getChildren());
                    require(detailRows.size()==2,"Detail labels not prepared");
                    long start=System.nanoTime();
                    for(int i=0;i<300;i++) {
                        float x=node.getPositionX()+10+i%60*.1f,y=node.getPositionY()+10;
                        ui.refreshHoveredElement(x,y);
                        var screen=ui.getLastDrawPose().transformPosition(new org.joml.Vector3f(x+.25f,y+.25f,0));
                        ui.getWidget().mouseMoved(screen.x,screen.y);
                        styles();
                        var before=panel().getStyle().transform2D().translate();
                        float beforeX=before.resolveX(panel().getSizeWidth()),beforeY=before.resolveY(panel().getSizeHeight());
                        root.screenTick();
                        styles();
                        var after=panel().getStyle().transform2D().translate();
                        require(Math.abs(beforeX-after.resolveX(panel().getSizeWidth()))<.01f
                            && Math.abs(beforeY-after.resolveY(panel().getSizeHeight()))<.01f,"Pointer event and tick disagree on tooltip position");
                        while(ui.getStyleEngine().requireCalculate())ui.getStyleEngine().calculateStyle();
                        require(!ui.getTaffyTree().isDirty(root.getNodeId()),"Pointer movement dirtied layout");
                    }
                    System.out.println("Tooltip regression: 300 pointer moves, zero dirty layouts, "+(System.nanoTime()-start)/1_000_000.0+" ms");
                    edgeMovement();
                    shift(true);
                }
                case 2 -> {
                    if(!Screen.hasShiftDown() && ticks<60) {shift(true);return;}
                    require(Screen.hasShiftDown(),"Native Shift input missing");hover(node);root.screenTick();render();
                    require(element("ability-tooltip-details").isDisplayed(),"Shift details missing");reused();bounds();shift(false);
                }
                case 3 -> {
                    require(!Screen.hasShiftDown(),"Shift release missing");hover(node);root.screenTick();render();
                    require(!element("ability-tooltip-details").isDisplayed(),"Details did not collapse");reused();
                    content=new AbilityNodeTooltip.Content("内容更新","动态状态",net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.parameters(true,"生物"),List.of(),List.of("更新后的详情"));
                    root.screenTick();render();
                    require(element("ability-tooltip-provided").getChildren().getFirst()==parameterRows.getFirst(),"Content update replaced labels");
                    require(((Label)parameterRows.get(1).getChildren().get(1)).getText().getString().equals("1、生物"),"Parameters did not update");
                    require(!parameterRows.get(2).isDisplayed() && !element("ability-tooltip-required").isDisplayed(),"Obsolete parameters remain visible");
                    require(element("ability-tooltip-details").getChildren().getFirst()==detailRows.getFirst(),"Content update replaced detail label");
                    hover(element("tooltip-fallback"));root.screenTick();render();
                    require(((Label)element("ability-tooltip-title")).getText().getString().equals("普通提示"),"Fallback tooltip missing");
                    ui.refreshHoveredElement(root.getPositionX()+350,root.getPositionY()+250);root.screenTick();render();
                    require(!panel().isDisplayed(),"Tooltip did not hide");
                    mc.options.guiScale().set(3);mc.resizeDisplay();
                }
                case 4 -> {
                    listMovement();
                    content=CONTENT;hover(node);root.screenTick();render();root.screenTick();render();bounds();
                    root.layout(l -> l.height(232));
                    content=new AbilityNodeTooltip.Content("长详情节点","带可调参数的完整效果说明",net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.parameters(true,"无"),net.luoshu.srps.neoforge.ui.ability.AbilityParameterFeedback.parameters(true,"触发","数字","生物"),
                        java.util.stream.IntStream.range(0,12).mapToObj(i -> "详情 "+(i+1)+"：保留效果、当前参数、使用条件以及末尾需求参数，检查长文本边界。").toList());
                    shift(true);
                }
                case 5 -> {
                    if(!Screen.hasShiftDown() && ticks<60) {shift(true);return;}
                    require(Screen.hasShiftDown(),"Long tooltip Shift input missing");
                    hover(node);root.screenTick();render();root.screenTick();render();bounds();
                    require(element("ability-tooltip-details").isDisplayed(),"Long details missing");
                    var required=element("ability-tooltip-required");
                    require(required.getChildren().stream().filter(UIElement::isDisplayed).count()==4,"Long tooltip lost required parameters");
                    shift(false);
                    System.out.println("Tooltip UI passed: seamless horizontal/vertical gaps, immediate switching, hidden source cleanup, no layout on pointer movement, pooled labels, native Shift, dynamic parameters, fallback, hide, GUI scales 2/3.");
                    mc.options.guiScale().set(originalScale);mc.stop();return;
                }
                default -> throw new IllegalStateException("Unknown tooltip stage "+stage);
            }
            next();
        } catch(Throwable error) {shift(false);mc.options.guiScale().set(originalScale);throw error;}
    }
    private static void reused() {
        require(element("ability-tooltip-provided").getChildren().equals(parameterRows),"Shift rebuilt parameter labels");
        require(element("ability-tooltip-details").getChildren().equals(detailRows),"Shift rebuilt detail labels");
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
                String expected=forward?horizontal?"相邻节点":"下方节点":content.title();
                require(((Label)element("ability-tooltip-title")).getText().getString().equals(expected),"Neighbor tooltip did not switch immediately");
            }
        }
        hover(node);root.screenTick();render();
        move(node.getPositionX()-7,node.getPositionY()+10);root.screenTick();render();
        require(!panel().isDisplayed(),"Tooltip remained outside retention margin");
        hover(node);root.screenTick();render();
        node.setDisplay(false);render();
        move(node.getPositionX()+102,node.getPositionY()+10);root.screenTick();render();
        require(!panel().isDisplayed(),"Hidden node retained tooltip");
        node.setDisplay(true);render();hover(node);root.screenTick();render();
    }
    private static void styles() {while(ui.getStyleEngine().requireCalculate())ui.getStyleEngine().calculateStyle();}
    private static void listMovement() {
        var first=element("tooltip-tier-0");
        for(boolean vertical:List.of(false,true)) {
            var second=element(vertical?"tooltip-tier-2":"tooltip-tier-1");
            for(boolean forward:List.of(true,false)) {
                hover(forward?first:second);root.screenTick();render();
                String expected="档位 "+(forward?0:vertical?2:1);
                for(int i=0;i<3;i++) {
                    move(first.getPositionX()+(vertical?10:32),first.getPositionY()+(vertical?32:10));root.screenTick();render();
                    require(panel().isDisplayed(),"Expanded skill list flickered in wide gap");
                    require(((Label)element("ability-tooltip-title")).getText().getString().equals(expected),"List gap fell back to parent card");
                }
                hover(forward?second:first);root.screenTick();render();
                require(((Label)element("ability-tooltip-title")).getText().getString().equals("档位 "+(forward?vertical?2:1:0)),"Tier switch was delayed");
            }
        }
        hover(first);root.screenTick();render();
        move(first.getPositionX()+32,first.getPositionY()+10);
        for(int i=0;i<4;i++) {root.screenTick();render();}
        require(!panel().isDisplayed(),"List gap retention never expired");
        hover(first);root.screenTick();render();element("tooltip-tier-list").setDisplay(false);render();root.screenTick();render();
        require(!panel().isDisplayed() || !((Label)element("ability-tooltip-title")).getText().getString().startsWith("档位"),"Collapsed list retained tier description");
        element("tooltip-tier-list").setDisplay(true);render();hover(first);root.screenTick();render();
        var popup=new UIElement();popup.setId("graph-parameter-popup");root.addChild(popup);root.screenTick();render();
        require(!panel().isDisplayed(),"Parameter popup did not clear retained tooltip");popup.setDisplay(false);
        move(root.getPositionX()+350,root.getPositionY()+250);root.screenTick();render();
        require(!panel().isDisplayed(),"Tooltip remained after leaving list");
    }
    private static void edgeMovement() {
        float edgeX=root.getSizeWidth()-panel().getSizeWidth()-18,edgeY=root.getSizeHeight()-panel().getSizeHeight()-18;
        for(boolean horizontal:List.of(true,false)) {
            float last=Float.NaN;
            for(int i=0;i<40;i++) {
                float offset=i==0?1:i%2==0?.25f:-.25f;
                float x=horizontal?edgeX+offset:30,y=horizontal?30:edgeY+offset;
                var screen=ui.getLastDrawPose().transformPosition(new org.joml.Vector3f(x,y,0));
                ui.getWidget().mouseMoved(screen.x,screen.y);styles();
                var translation=panel().getStyle().transform2D().translate();
                float current=horizontal?translation.resolveX(panel().getSizeWidth()):translation.resolveY(panel().getSizeHeight());
                if(i>0)require(Math.abs(current-last)<2,"Tooltip flipped repeatedly at menu edge");
                last=current;bounds();
            }
        }
        hover(node);styles();
    }
    private static void bounds() {
        var p=panel();var t=p.getStyle().transform2D().translate();
        float x=p.getLayoutX()+t.resolveX(p.getSizeWidth()),y=p.getLayoutY()+t.resolveY(p.getSizeHeight());
        var scale=p.getStyle().transform2D().scale();
        require(x>=0 && y>=0 && x+p.getSizeWidth()*scale.x<=root.getSizeWidth()+1 && y+p.getSizeHeight()*scale.y<=root.getSizeHeight()+1,"Tooltip escaped menu bounds");
    }
    private static void hover(UIElement target) {move(target.getPositionX()+10,target.getPositionY()+10);}
    private static void move(float x,float y) {
        ui.refreshHoveredElement(x,y);
        var screen=ui.getLastDrawPose().transformPosition(new org.joml.Vector3f(x,y,0));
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
        if(keyboard==null)keyboard=com.sun.jna.Native.load("user32",Keyboard.class);
        var window=Minecraft.getInstance().getWindow();
        keyboard.SetForegroundWindow(new com.sun.jna.Pointer(org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(window.getWindow())));
        keyboard.keybd_event((byte)0xA0,(byte)0x2A,down?0:2,null);
        keyboard.PostMessageW(new com.sun.jna.Pointer(org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(window.getWindow())),down?0x0100:0x0101,
            new com.sun.jna.platform.win32.WinDef.WPARAM(0x10),new com.sun.jna.platform.win32.WinDef.LPARAM(down?0x002a0001L:0xc02a0001L));
    }
    private static void next() {stage++;ticks=0;}
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException(message);}
}
