package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import java.util.*;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.luoshu.srps.neoforge.ui.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import org.joml.Vector2f;
import static net.luoshu.srps.neoforge.ExclusiveUISmokeTest.*;

// 在真实客户端验证首帧定位、滑块预览、连接确认、取消和不同缩放下的展开布局。
@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class SliderGraphUISmokeTest {
    private static final PathType PATH=PathType.TRAILBLAZE;
    private static int ticks,stage,frames,originalScale,overviewFrames,treeFrames,affinityHoverRetries;
    private static Object renderedMenu;
    private static volatile Throwable failure;
    private static float firstScale,firstX,firstY;
    private static Vector2f popupAnchor;
    private static Vector2f movedPopup;
    private static PathAbilityDesign.Graph before;
    private static AutoCloseable conflictRule;
    private static List<Integer> editorButtonColors,parameterSliderColors;
    private SliderGraphUISmokeTest() {}
    @SubscribeEvent public static void render(RenderFrameEvent.Post event) {
        if(!Boolean.getBoolean("srps.sliderGraphSmoke") || !(Minecraft.getInstance().screen instanceof ModularUIContainerScreen screen))return;
        var mui=screen.getMenu().getModularUI();
        if(mui.select(".constellation").findFirst().isPresent()) {
            var orbit=mui.select(".constellation").findFirst().orElseThrow();
            for(var path:PathType.ENABLED) {
                var card=element(screen,"path-card-"+path.getSerializedName());
                double angle=Math.toRadians(-90+path.ordinal()*40);
                double x=orbit.getContentWidth()/2+Math.cos(angle)*Math.min(orbit.getContentWidth()*.34f,orbit.getContentHeight()*.68f)-27;
                double y=orbit.getContentHeight()/2+Math.sin(angle)*orbit.getContentHeight()*.38f-23;
                require(Math.abs(card.getLayoutX()-x)<1 && Math.abs(card.getLayoutY()-y)<1,"Overview card not positioned before render");
            }
            overviewFrames++;return;
        }
        if(mui.select("#path-tree-canvas").findFirst().isPresent()) {
            var tree=(PathTreeCanvas)element(screen,"path-tree-canvas");
            if(stage<=16)require(Math.abs(tree.getOffsetX()-Math.max(-12,24+24*39-tree.getContentWidth()*.35f))<1,"Skill tree changed initial level focus");
            require(mui.select(".node-inspector",Label.class).findFirst().orElseThrow().getText().getString().contains("本级费用"),"Growth inspector missing interface allowance increment");
            treeFrames++;return;
        }
        if(mui.select("#ability-canvas").findFirst().isEmpty())return;
        if(stage>=17 && stage<=30)return;
        var canvas=(PathAbilityCanvas)element(screen,"ability-canvas");
        if(renderedMenu!=mui) {
            renderedMenu=mui;frames=0;firstScale=canvas.getScale();firstX=canvas.getOffsetX();firstY=canvas.getOffsetY();
            require(Math.abs(firstScale-Math.clamp(canvas.getContentWidth()/870f,.35f,1f))<.001,"First frame used provisional scale");
            require(firstX==-12 && firstY==-8,"First frame used provisional offsets");
            require(element(screen,"graph-node-ratio").isDisplayed(),"Saved node missing on first frame");
            require(element(screen,"ability-interface-row-0").isDisplayed(),"Interface missing on first frame");
        }
        if(frames++<5)require(firstScale==canvas.getScale() && firstX==canvas.getOffsetX() && firstY==canvas.getOffsetY(),"View jumped after first frame");
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.sliderGraphSmoke"))return;
        if(failure!=null)throw new IllegalStateException("Slider server assertion",failure);
        var mc=Minecraft.getInstance();if(++ticks>1200)throw new IllegalStateException("Slider UI timeout "+stage);
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<(stage==0?100:12))return;
        if(stage==0) {
            originalScale=mc.options.guiScale().get();
            mc.getSingleplayerServer().execute(() -> {try {
                var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                PathRewards.unlock(p,PATH);PathData.setLevel(p,PATH,40);p.setData(SrpsPathData.INTERFACE_PROGRESS,PathInterfaceProgress.EMPTY);PathInterfaceGrowth.reconcile(p);p.setData(SrpsPathData.TALENTS,PathTalentLoadout.EMPTY);p.setData(SrpsPathData.ABILITY_DESIGNS,PathAbilityDesign.EMPTY);
                PathData.setPathExp(p,PATH,10000);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
                PathDetectorTalents.configureRule(p,PATH,0,new PathAbilityRule(PathAbilityRule.Trigger.HIT,List.of()));
                var value=PathAbilityDesign.Node.module("value",PathAbilityDesign.Kind.EVENT_VALUE,240,70);
                var ratio=PathAbilityDesign.Node.module("ratio",PathAbilityDesign.Kind.RATIO,330,70);
                PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(List.of(value,ratio,PathAbilityDesign.Node.module("distance",PathAbilityDesign.Kind.DISTANCE,440,70)),List.of(new PathAbilityDesign.Edge("root.0","value"),new PathAbilityDesign.Edge("value","ratio"))));
                PathAbilityMenu.open(p,PATH);
            }catch(Throwable error) {failure=error;}});next();return;
        }
        if(!(mc.screen instanceof ModularUIContainerScreen screen))return;
        System.out.println("Slider graph UI stage "+stage);
        switch(stage) {
            case 1 -> {if(frames<5)return;require(screen.getMenu().getModularUI().select("#graph-toggle-value").findAny().isEmpty() && element(screen,"graph-node-value").select(".graph-node-options").findAny().isEmpty(),"Parameterless node still has expansion controls");org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(),5,mc.getWindow().getScreenHeight()-5);click(screen,"graph-toggle-ratio");}
            case 2 -> {
                editorButtonColors=buttonColors((Button)element(screen,"ability-back"));
                parameterSliderColors=buttonColors(((Slider)element(screen,"graph-slider-ratio")).handle);
                var body=element(screen,"graph-node-ratio");require(body.getSizeWidth()==220,"Expanded node width differs from skill card");
                var slider=(Slider)element(screen,"graph-slider-ratio");before=PathAbilityCircuits.graph(mc.player,PATH);
                var handle=slider.handle;var from=center(screen,handle);var to=new Vector2f(from).add(-slider.getSizeWidth()*((PathAbilityCanvas)element(screen,"ability-canvas")).getScale()*.1f,0);
                hover(screen,from);screen.mouseClicked(from.x,from.y,0);hover(screen,to);screen.mouseDragged(to.x,to.y,0,to.x-from.x,0);screen.mouseReleased(to.x,to.y,0);
                require(slider.getValue()<0,"Native slider drag did not lower multiplier");
                require(element(screen,"graph-setting-ratio").select("label",Label.class).anyMatch(label -> label.getText().getString().contains("返还")),"Reduced parameter did not show refund");
                hover(screen,center(screen,element(screen,"ability-local-hint")));
            }
            case 3 -> {shot("slider-expanded");require(before.equals(PathAbilityCircuits.graph(mc.player,PATH)),"Preview changed server graph");click(screen,"graph-setting-confirm-ratio");}
            case 4 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).nodes().get(1).cost()<2,"Reduced multiplier did not return allowance: "+PathAbilityCircuits.graph(mc.player,PATH)+" status="+((Label)element(screen,"ability-status")).getText().getString());
                click(screen,"graph-toggle-ratio");click(screen,"graph-out-value");click(screen,"graph-palette-close");click(screen,"graph-in-ratio");
                var ui=screen.getMenu().getModularUI();popupAnchor=((PathAbilityCanvas)element(screen,"ability-canvas")).worldToLocalLayoutOffset(new Vector2f(ui.getLastMouseX(),ui.getLastMouseY()));
            }
            case 5 -> {
                require(element(screen,"graph-parameter-popup").isDisplayed(),"Existing parameter connection skipped slider");before=PathAbilityCircuits.graph(mc.player,PATH);
                var popup=element(screen,"graph-parameter-popup");
                require(popup.getLayoutX()<=popupAnchor.x && popup.getLayoutY()<=popupAnchor.y && popup.getLayoutX()+popup.getSizeWidth()>=popupAnchor.x && popup.getLayoutY()+popup.getSizeHeight()>=popupAnchor.y,"Connection slider did not open under pointer");
                require(!element(screen,"ability-node-tooltip").isDisplayed(),"Description remained visible after slider opened");
                hover(screen,center(screen,element(screen,"graph-node-value")));stage=51;ticks=0;return;
            }
            case 51 -> {
                require(!element(screen,"ability-node-tooltip").isDisplayed(),"Hover restored description while choosing parameters");
                var popup=element(screen,"graph-parameter-popup");movedPopup=new Vector2f(popup.getLayoutX(),popup.getLayoutY());dragBody(screen,popup);stage=52;ticks=0;return;
            }
            case 52 -> {
                var popup=element(screen,"graph-parameter-popup");require(popup.getLayoutX()!=movedPopup.x || popup.getLayoutY()!=movedPopup.y,"Connection popup body was not draggable");
                var position=new Vector2f(popup.getLayoutX(),popup.getLayoutY());var slider=(Slider)element(screen,"graph-connection-slider");
                float previous=slider.getValue();drag(screen,center(screen,slider.handle),6,0);require(slider.getValue()!=previous,"Popup drag swallowed native slider movement");require(popup.getLayoutX()==position.x && popup.getLayoutY()==position.y,"Popup body drag stole slider input");
                ((Slider)element(screen,"graph-connection-slider")).setValue(100f);click(screen,"graph-parameter-cancel");stage=6;ticks=0;return;
            }
            case 6 -> {
                require(before.equals(PathAbilityCircuits.graph(mc.player,PATH)),"Cancelled connection changed parameters");
                click(screen,"graph-out-value");click(screen,"graph-palette-close");click(screen,"graph-in-ratio");
            }
            case 7 -> {((Slider)element(screen,"graph-connection-slider")).setValue(100f);require(element(screen,"graph-connection-setting").select("label",Label.class).anyMatch(label -> label.getText().getString().contains("额外消耗")),"Increased parameter did not show additional allowance cost");shot("slider-connection");click(screen,"graph-connection-confirm");}
            case 8 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).nodes().get(1).preset()==1200,"Connection did not save slider parameter");
                require(Math.abs(PathAbilityCircuits.remaining(mc.player,PATH,"ratio")-22.8)<.001,"Increased parameter did not consume extra interface allowance");
                click(screen,"graph-out-ratio");stage=80;ticks=0;return;
            }
            case 80 -> {
                require(element(screen,"graph-category-skill").hasClass("selected-category") && !element(screen,"graph-category-all").hasClass("selected-category"),"Palette did not default to skills");
                require(!element(screen,"graph-add-store").isDisplayed(),"Default skill category includes processing nodes");
                shot("default-skill-palette");var popup=element(screen,"ability-node-palette");movedPopup=new Vector2f(popup.getLayoutX(),popup.getLayoutY());dragBody(screen,popup);stage=81;ticks=0;return;}
            case 81 -> {
                var popup=element(screen,"ability-node-palette");require(popup.getLayoutX()!=movedPopup.x || popup.getLayoutY()!=movedPopup.y,"Node palette body was not draggable");
                var position=new Vector2f(popup.getLayoutX(),popup.getLayoutY());drag(screen,center(screen,element(screen,"graph-palette-search")),3,0);
                require(element(screen,"graph-palette-search").isFocused() || element(screen,"graph-palette-search").isChildFocused(),"Palette drag stole text focus");
                require(popup.getLayoutX()==position.x && popup.getLayoutY()==position.y,"Popup drag stole search input");
                ((TextField)element(screen,"graph-palette-search")).setText("移动");click(screen,"graph-palette-close");stage=811;ticks=0;return;
            }
            case 811 -> {
                require(!element(screen,"ability-node-palette").isDisplayed(),"Palette did not close");
                click(screen,"ability-add-node");stage=813;ticks=0;return;
            }
            case 813 -> {
                require(element(screen,"ability-node-palette").isDisplayed() && element(screen,"graph-palette-search").getSizeWidth()>0,"Palette did not reopen");
                require(((TextField)element(screen,"graph-palette-search")).getText().equals("移动"),"Reopening cleared search");
                click(screen,"graph-show-compatible");stage=812;ticks=0;return;
            }
            case 812 -> {
                require(((TextField)element(screen,"graph-palette-search")).getText().equals("移动"),"Compatibility filter cleared search");
                var point=center(screen,element(screen,"graph-palette-search"));hover(screen,point);
                var searchField=(TextField)element(screen,"graph-palette-search");
                var right=new net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Pre(screen,point.x,point.y,1);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(right);
                require(right.isCanceled() && ((TextField)element(screen,"graph-palette-search")).getText().isEmpty(),"Right click failed to clear search: canceled="+right.isCanceled()+" text="+searchField.getText()+" displayed="+element(screen,"ability-node-palette").isDisplayed());
                require(element(screen,"ability-node-palette").isDisplayed(),"Right click closed palette");stage=82;ticks=0;return;
            }
            case 82 -> {
                var tabs=element(screen,"graph-categories").getChildren();
                require(tabs.getFirst().getId().equals("graph-category-skill") && tabs.getLast().getId().equals("graph-category-all"),"Category order differs");
                require(element(screen,"graph-show-compatible").getLayoutX()>element(screen,"graph-show-unavailable").getLayoutX(),"Compatible button not on right");
                require(element(screen,"graph-add-distance").isDisplayed() && element(screen,"graph-add-effect-speed").isDisplayed(),"Compatible nodes missing");
                require(!element(screen,"graph-add-count").isDisplayed() && !element(screen,"graph-add-harm").isDisplayed(),"Incompatible nodes included");
                shot("compatible-palette");click(screen,"graph-show-compatible");stage=83;ticks=0;return;
            }
            case 83 -> {require(element(screen,"graph-add-store").isDisplayed(),"Disabling compatibility did not restore nodes");click(screen,"graph-add-store");stage=9;ticks=0;return;}
            case 9 -> {
                var canvas=(PathAbilityCanvas)element(screen,"ability-canvas");var at=canvas.contentRoot.localToWorld(new Vector2f(canvas.contentRoot.getPositionX()+450,canvas.contentRoot.getPositionY()+140));
                var rendered=screen.getMenu().getModularUI().getLastDrawPose().transformPosition(new org.joml.Vector3f(at.x,at.y,0));
                var point=new Vector2f(rendered.x,rendered.y);hover(screen,point);screen.mouseClicked(point.x,point.y,0);screen.mouseReleased(point.x,point.y,0);
            }
            case 10 -> {
                require(element(screen,"graph-parameter-popup").isDisplayed(),"Placed parameter node skipped slider");
                var popup=element(screen,"graph-parameter-popup");var slider=popup.select(".ability-slider",Slider.class).findFirst().orElseThrow();slider.setValue(-50f);
                var button=popup.select(".ability-editor-choice",Button.class).findFirst().orElseThrow();var point=center(screen,button);hover(screen,point);screen.mouseClicked(point.x,point.y,0);screen.mouseReleased(point.x,point.y,0);
            }
            case 11 -> {
                require(PathAbilityCircuits.graph(mc.player,PATH).nodes().stream().anyMatch(n -> n.kind()==PathAbilityDesign.Kind.STORE && n.preset()==1050),"Placement lost slider parameter");
                mc.options.guiScale().set(3);mc.resizeDisplay();shot("slider-scale3");
            }
            case 12 -> {click(screen,"graph-toggle-ratio");}
            case 13 -> {var slider=(Slider)element(screen,"graph-slider-ratio");slider.setValue(350f);hover(screen,center(screen,slider.handle));require(slider.isSelfOrChildHover(),"Neighboring node blocked expanded slider");shot("slider-scale3-expanded");mc.options.guiScale().set(2);mc.resizeDisplay();}
            case 14 -> {shot("slider-scale2-expanded");click(screen,"graph-toggle-ratio");stage=147;ticks=0;return;}
            case 147 -> {AbilityGraphUISmokeTest.tooltipHover(screen,"graph-node-distance");stage=145;ticks=0;return;}
            case 145 -> {
                if(!affinityReady(screen,"良好","distance"))return;
                require(element(screen,"ability-tooltip-affinity-icon").isDisplayed(),"Movement affinity icon missing");
                require(((Label)element(screen,"ability-tooltip-cost")).getText().getString().equals("1"),"Affinity skill fee changed");
                require(((Label)element(screen,"ability-tooltip-affinity-status")).getText().getString().equals("相性：良好"),"Good affinity status missing");
                require(element(screen,"ability-node-tooltip").select(".ability-tooltip-affinity").count()==1,"More than one path icon");
                require(element(screen,"ability-tooltip-affinities").getLayoutX()>element(screen,"ability-tooltip-provided").getParent().getLayoutX(),"Affinity not on parameter right");
                require(!element(screen,"ability-tooltip-affinity-fee").isDisplayed(),"Compatible node still shows zero percent");
                require(((Label)element(screen,"ability-tooltip-affinity-status")).getText().getStyle().getColor()==null,"Compatible status has custom color");
                require(((Label)element(screen,"ability-tooltip-cost")).getText().getStyle().getColor()==null,"Compatible fee has custom color");
                var icon=element(screen,"ability-tooltip-affinity-icon");var group=element(screen,"ability-tooltip-affinities");
                require(Math.abs(icon.getLayoutX()+icon.getSizeWidth()/2-group.getSizeWidth()/2)<1,"Affinity icon is not centered with text");
                shot("affinity-tooltip");AbilityGraphUISmokeTest.tooltipHover(screen,"graph-node-value");stage=146;ticks=0;return;
            }
            case 146 -> {
                if(!affinityReady(screen,"不良","value"))return;
                require(element(screen,"ability-tooltip-affinity-icon").isDisplayed(),"Non-affinity path icon missing");
                require(((Label)element(screen,"ability-tooltip-affinity-status")).getText().getString().equals("相性：不良"),"Non-affinity status missing");
                require(!((Label)element(screen,"ability-tooltip-summary")).getText().getString().contains("非相性"),"Penalty description remained");
                require(((Label)element(screen,"ability-tooltip-cost")).getText().getString().equals("2.4"),"Non-affinity fee missing");
                require(((Label)element(screen,"ability-tooltip-affinity-fee")).getText().getString().equals("费用+20%"),"Affinity fee percentage missing");
                var fee=((Label)element(screen,"ability-tooltip-cost")).getText();
                require(fee.getSiblings().isEmpty() && fee.getStyle().getColor().getValue()==0xFFD36B,"Poor affinity fee is not a single yellow number");
                require(((Label)element(screen,"ability-tooltip-affinity-status")).getText().getStyle().getColor().getValue()==0xFFD36B,"Poor affinity label is not yellow");
                shot("non-affinity-tooltip");
                conflictRule=PathNodeAffinities.register(PATH,"测试冲突",PathNodeAffinities.Status.CONFLICT,node -> node.kind()==PathAbilityDesign.Kind.EVENT_VALUE);
                stage=148;ticks=0;return;
            }
            case 148 -> {
                if(!affinityReady(screen,"冲突","value"))return;
                require(((Label)element(screen,"ability-tooltip-affinity-status")).getText().getString().equals("相性：冲突"),"Conflict status missing");
                require(((Label)element(screen,"ability-tooltip-cost")).getText().getString().equals("2.8"),"Conflict total fee incorrect");
                require(((Label)element(screen,"ability-tooltip-affinity-fee")).getText().getString().equals("费用+40%"),"Conflict surcharge incorrect");
                require(((Label)element(screen,"ability-tooltip-cost")).getText().getStyle().getColor().getValue()==0xFF6464,"Conflict fee is not red");
                shot("conflict-tooltip");try {conflictRule.close();}catch(Exception error) {throw new IllegalStateException(error);}
                stage=149;ticks=0;return;
            }
            case 149 -> {AbilityGraphUISmokeTest.tooltipHover(screen,"graph-node-value");stage=150;ticks=0;return;}
            case 150 -> {
                if(!affinityReady(screen,"不良","value"))return;
                require(((Label)element(screen,"ability-tooltip-affinity-status")).getText().getString().equals("相性：不良"),"Conflict removal did not restore poor affinity");
                org.lwjgl.glfw.GLFW.glfwSetCursorPos(mc.getWindow().getWindow(),5,mc.getWindow().getScreenHeight()-5);click(screen,"ability-interface-0");stage=141;ticks=0;return;
            }
            case 141 -> {
                var popup=element(screen,"ability-link-editor");require(popup.isDisplayed(),"Interface popup did not open");movedPopup=new Vector2f(popup.getLayoutX(),popup.getLayoutY());dragBody(screen,popup);stage=142;ticks=0;return;
            }
            case 142 -> {
                var popup=element(screen,"ability-link-editor");require(popup.getLayoutX()!=movedPopup.x || popup.getLayoutY()!=movedPopup.y,"Interface popup body was not draggable");
                click(screen,"ability-link-cancel");click(screen,"ability-preset-more");stage=143;ticks=0;return;
            }
            case 143 -> {
                var dialog=(Dialog)element(screen,"ability-preset-dialog");movedPopup=new Vector2f(dialog.overlay.getLayoutX(),dialog.overlay.getLayoutY());
                var label=dialog.overlay.select(".preset-heading").findFirst().orElseThrow();drag(screen,center(screen,label),-8,-6);stage=144;ticks=0;return;
            }
            case 144 -> {
                var dialog=(Dialog)element(screen,"ability-preset-dialog");require(dialog.overlay.getLayoutX()!=movedPopup.x || dialog.overlay.getLayoutY()!=movedPopup.y,"Preset popup description was not draggable");
                var position=new Vector2f(dialog.overlay.getLayoutX(),dialog.overlay.getLayoutY());
                drag(screen,center(screen,element(screen,"ability-preset-name")),3,0);require(dialog.overlay.getLayoutX()==position.x && dialog.overlay.getLayoutY()==position.y,"Preset drag stole text input");
                require(element(screen,"ability-preset-name").isFocused() || element(screen,"ability-preset-name").isChildFocused(),"Preset drag stole input focus");
                click(screen,"ability-preset-close");mc.options.guiScale().set(originalScale);mc.resizeDisplay();click(screen,"ability-port-1");stage=160;ticks=0;return;
            }
            case 160 -> {click(screen,"graph-add-effect-speed");stage=161;ticks=0;return;}
            case 161 -> {
                var canvas=(PathAbilityCanvas)element(screen,"ability-canvas");var at=canvas.contentRoot.localToWorld(new Vector2f(canvas.contentRoot.getPositionX()+600,canvas.contentRoot.getPositionY()+250));
                var rendered=screen.getMenu().getModularUI().getLastDrawPose().transformPosition(new org.joml.Vector3f(at.x,at.y,0));
                var point=new Vector2f(rendered.x,rendered.y);hover(screen,point);screen.mouseClicked(point.x,point.y,0);screen.mouseReleased(point.x,point.y,0);stage=162;ticks=0;return;
            }
            case 162 -> {
                require(parameterSliderColors.equals(buttonColors(((Slider)element(screen,"ability-slider-speed")).handle)),"Skill and parameter slider styles differ");
                require(element(screen,"ability-link-editor").isDisplayed(),"Skill tier picker missing");
                require(((Label)element(screen,"ability-skill-fee-speed")).getText().getString().equals("5"),"Initial skill tier fee missing");
                ((Slider)element(screen,"ability-slider-speed")).setValue(8f);stage=163;ticks=0;return;
            }
            case 163 -> {
                require(((Label)element(screen,"ability-skill-fee-speed")).getText().getString().equals("8"),"Higher tier did not update fee");
                require(PathAbilityCircuits.installedTier(mc.player,PATH,AffixType.SPEED)<0,"Preview installed skill");
                shot("skill-tier-fee");((Slider)element(screen,"ability-slider-speed")).setValue(1f);stage=164;ticks=0;return;
            }
            case 164 -> {
                require(((Label)element(screen,"ability-skill-fee-speed")).getText().getString().equals("4.5"),"Lower tier did not update fee");
                click(screen,"affix-buy-speed-1");stage=165;ticks=0;return;
            }
            case 165 -> {
                require(PathAbilityCircuits.installedTier(mc.player,PATH,AffixType.SPEED)==1,"Skill tier did not save");
                require(Math.abs(PathAbilityCircuits.remaining(mc.player,PATH,"root.1")-7.5)<.001,"Skill fee did not consume interface budget");
                click(screen,"ability-link-cancel");stage=167;ticks=0;return;
            }
            case 167 -> {AbilityGraphUISmokeTest.tooltipHover(screen,"affix-header-speed");stage=166;ticks=0;return;}
            case 166 -> {
                require(((Label)element(screen,"ability-tooltip-cost")).getText().getString().equals("4.5"),"Skill tooltip ignored selected tier");
                shot("skill-tier-tooltip");click(screen,"affix-toggle-speed");stage=168;ticks=0;return;
            }
            case 168 -> {
                if(element(screen,"ability-node-palette").isDisplayed())click(screen,"graph-palette-close");
                if(!ensureVisible(screen,new String[]{"affix-tier-speed-0","affix-tier-speed-1"})) {ticks=0;return;}
                tierListMovement(screen);shot("skill-tier-list-scale2");mc.options.guiScale().set(3);mc.resizeDisplay();stage=169;ticks=0;return;
            }
            case 169 -> {
                if(!ensureVisible(screen,new String[]{"affix-tier-speed-0","affix-tier-speed-1"})) {ticks=0;return;}
                tierListMovement(screen);shot("skill-tier-list-scale3");mc.options.guiScale().set(originalScale);mc.resizeDisplay();
                var id=mc.player.getUUID();mc.getSingleplayerServer().execute(() -> PathMenu.open(mc.getSingleplayerServer().getPlayerList().getPlayer(id),PATH));stage=170;ticks=0;return;
            }
            case 170 -> {
                require(editorButtonColors.equals(buttonColors((Button)element(screen,"path-back"))),"Editor buttons differ from parent page");
                require(editorButtonColors.equals(buttonColors((Button)element(screen,"open-ability-editor-trailblaze"))),"Parent action differs from editor controls");
                shot("parent-shared-theme");serverOpen(false);stage=15;ticks=0;return;
            }
            case 15 -> {if(overviewFrames<5)return;shot("overview-first-layout");serverOpen(true);}
            case 17 -> {
                require(element(screen,"tree-buy-interface-growth_1").isActive() && !element(screen,"tree-buy-interface-growth_2").isActive(),"Growth branch availability incorrect");
                shot("interface-growth-before");click(screen,"tree-buy-interface-growth_1");
            }
            case 18 -> {
                require(PathInterfaceGrowth.capacity(mc.player,PATH,1)==14,"Growth branch click did not synchronize purchased capacity");
                shot("interface-growth-scale2");mc.options.guiScale().set(3);mc.resizeDisplay();
            }
            case 19 -> {click(screen,"tree-interface-growth");}
            case 20 -> {
                require(element(screen,"tree-buy-interface-growth_2").isActive(),"Scale three lost growth interaction");shot("interface-growth-scale3");
                mc.options.guiScale().set(2);mc.resizeDisplay();
                mc.getSingleplayerServer().execute(() -> {try {
                    var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    PathData.setLevel(p,PATH,30);p.setData(SrpsPathData.INTERFACE_PROGRESS,PathInterfaceProgress.EMPTY.with(PATH,new PathInterfaceProgress.Entry(2,1)));
                    p.setData(SrpsPathData.ABILITY_DESIGNS,PathAbilityDesign.EMPTY);p.setData(SrpsPathData.TALENTS,PathTalentLoadout.EMPTY);
                    PathData.setPathExp(p,PATH,1000);PathSkillTreeMenu.open(p,PATH);
                }catch(Throwable error) {failure=error;}});
            }
            case 21 -> {click(screen,"tree-interface-growth");}
            case 22 -> {require(PathInterfaceGrowth.capacity(mc.player,PATH,0)==29,"Unlock boundary setup failed");click(screen,"tree-buy-interface-growth_2");}
            case 23 -> {
                require(PathInterfaceGrowth.slotCount(mc.player,PATH)==2 && PathData.getPathExp(mc.player,PATH)==980,"Full growth failed to auto-unlock or charged incorrectly");
                shot("interface-growth-unlocked");click(screen,"skill-tree-ability-editor");
            }
            case 24 -> {
                require(element(screen,"ability-interface-row-1").isDisplayed() && !element(screen,"ability-interface-row-2").isDisplayed(),"Purchased interfaces not reflected in ability editor");
                require(((Label)element(screen,"ability-budget-1")).getText().getString().equals("0/1"),"New interface initial budget incorrect");
                shot("interface-growth-editor");
                mc.getSingleplayerServer().execute(() -> {try {
                    var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    PathData.setLevel(p,PATH,100);p.setData(SrpsPathData.INTERFACE_PROGRESS,PathInterfaceProgress.EMPTY.with(PATH,new PathInterfaceProgress.Entry(16,5)));
                    PathData.setPathExp(p,PATH,1000);PathSkillTreeMenu.open(p,PATH);
                }catch(Throwable error) {failure=error;}});
                stage=26;ticks=0;return;
            }
            case 26 -> {click(screen,"tree-interface-growth");}
            case 27 -> {require(PathInterfaceGrowth.capacity(mc.player,PATH,4)==28,"Final interface boundary setup failed");click(screen,"tree-buy-interface-growth_9");}
            case 28 -> {
                require(PathInterfaceGrowth.capacity(mc.player,PATH,4)==30 && !element(screen,"tree-buy-interface-growth_9").isActive(),"Final interface did not finish growth");
                require(PathData.getPathExp(mc.player,PATH)==980,"Final interface growth charge incorrect");shot("interface-growth-final-full");
                serverOpen(true);
            }
            case 29 -> {click(screen,"tree-interface-growth");require(PathInterfaceGrowth.capacity(mc.player,PATH,4)==30,"Reopening lost final capacity");mc.options.guiScale().set(originalScale);mc.resizeDisplay();}
            case 16 -> {if(treeFrames<5)return;shot("growth-allowance");click(screen,"tree-interface-growth");stage=17;ticks=0;return;}
            case 30 -> {shot("interface-growth-reopened");System.out.println("Slider graph UI passed: interface growth purchases, immediate auto-unlock, maximum-level final capacity, reopen persistence, scales 2/3; popup body dragging for palette/connection/interface/presets, slider and text focus isolation, first-frame graph/overview/tree, parameterless expansion removal, pointer popup and tooltip exclusion, allowance growth, signed drag, refund and extra cost, atomic preview/cancel/confirm, new and existing connections, scales 2/3.");mc.stop();return;}
            default -> throw new IllegalStateException("Unknown slider stage "+stage);
        }
        next();
    }
    private static boolean affinityReady(ModularUIContainerScreen screen,String status,String node) {
        if(element(screen,"ability-node-tooltip").isDisplayed() && ((Label)element(screen,"ability-tooltip-affinity-status")).getText().getString().equals("相性："+status)) {
            affinityHoverRetries=0;return true;
        }
        require(affinityHoverRetries++<5,"Affinity tooltip did not settle: "+status);
        AbilityGraphUISmokeTest.tooltipHover(screen,"graph-node-"+node);ticks=0;return false;
    }
    private static void tierListMovement(ModularUIContainerScreen screen) {
        var root=element(screen,"ability-shell");
        var first=element(screen,"affix-tier-speed-0");var second=element(screen,"affix-tier-speed-1");
        require(element(screen,"affix-options-speed").isDisplayed(),"Skill tiers did not expand");
        var gap=center(screen,first).add(center(screen,second)).mul(.5f);
        for(boolean forward:List.of(true,false)) {
            hover(screen,center(screen,forward?first:second));root.screenTick();
            String title=((Label)element(screen,"ability-tooltip-title")).getText().getString();
            require(title.equals(AffixType.SPEED.tierLabel(forward?0:1)),"Skill tier description missing");
            hover(screen,gap);root.screenTick();
            require(element(screen,"ability-node-tooltip").isDisplayed(),"Expanded skill description disappeared in gap: "+screen.getMenu().getModularUI().getLastHoveredElement()+", gap="+gap+", first="+center(screen,first)+", second="+center(screen,second));
            require(((Label)element(screen,"ability-tooltip-title")).getText().getString().equals(title),"Expanded skill gap switched to card description");
            hover(screen,center(screen,forward?second:first));root.screenTick();
            require(((Label)element(screen,"ability-tooltip-title")).getText().getString().equals(AffixType.SPEED.tierLabel(forward?1:0)),"Expanded skill description switch was delayed");
        }
    }
    private static List<Integer> buttonColors(Button button) {
        var style=button.getButtonStyle();
        return List.of(style.baseTexture(),style.hoverTexture(),style.pressedTexture()).stream().map(texture -> {
            var raw=texture.getRawTexture();
            require(raw instanceof com.lowdragmc.lowdraglib2.gui.texture.RectTexture,"Control did not use shared flat theme: "+button.getId()+" "+raw.getClass().getName());
            return ((com.lowdragmc.lowdraglib2.gui.texture.RectTexture)raw).getColor();
        }).toList();
    }
    private static void serverOpen(boolean tree) {
        var mc=Minecraft.getInstance();var id=mc.player.getUUID();
        mc.getSingleplayerServer().execute(() -> {try {var p=mc.getSingleplayerServer().getPlayerList().getPlayer(id);if(tree)PathSkillTreeMenu.open(p,PATH);else PathMenu.open(p);}catch(Throwable error) {failure=error;}});
    }
    private static void next() {stage++;ticks=0;}
    private static void dragBody(ModularUIContainerScreen screen,com.lowdragmc.lowdraglib2.gui.ui.UIElement popup) {
        var local=popup.localToWorld(new Vector2f(popup.getPositionX()+2,popup.getPositionY()+popup.getSizeHeight()/2));
        var at=screen.getMenu().getModularUI().getLastDrawPose().transformPosition(new org.joml.Vector3f(local.x,local.y,0));
        drag(screen,new Vector2f(at.x,at.y),popup.getLayoutX()>8?-6:6,popup.getLayoutY()>8?-4:4);
    }
    private static void drag(ModularUIContainerScreen screen,Vector2f from,float dx,float dy) {
        var end=new Vector2f(from).add(dx,dy);hover(screen,from);screen.mouseClicked(from.x,from.y,0);hover(screen,end);screen.mouseDragged(end.x,end.y,0,dx,dy);screen.mouseReleased(end.x,end.y,0);
    }
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException(message);}
    private static void shot(String name) {var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"ability-graph-"+name+".png",mc.getMainRenderTarget(),message -> {});}
}
