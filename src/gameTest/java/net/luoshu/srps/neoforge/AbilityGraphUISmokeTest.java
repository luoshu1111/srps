package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import java.util.*;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.luoshu.srps.neoforge.ui.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector2f;
import org.joml.Vector3f;
import static net.luoshu.srps.neoforge.ExclusiveUISmokeTest.*;

// 在真实菜单验证搜索分类、滚动拖动、图标回显、跟随放置和自动接线。
@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class AbilityGraphUISmokeTest {
    private static final PathType PATH=PathType.TRAILBLAZE;
    private static int stage,ticks,originalScale;
    private static String countId;
    private static float windowBefore,offsetBefore,pickerWidth,pickerHeight,pickerX,pickerY;
    private static volatile Throwable failure;
    private AbilityGraphUISmokeTest() {}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.abilityGraphSmoke"))return;
        if(failure!=null)throw new IllegalStateException("Graph server assertion",failure);
        var mc=Minecraft.getInstance();
        if(++ticks>1200)throw new IllegalStateException("Picker UI timeout "+stage);
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<(stage==0?100:30))return;
        if(stage==0) {
            originalScale=mc.options.guiScale().get();
            server(p -> {
                PathRewards.unlock(p,PATH);PathData.setLevel(p,PATH,40);MainPathManager.select(p,PATH);
                p.setData(SrpsPathData.TALENTS,PathTalentLoadout.EMPTY);p.setData(SrpsPathData.ABILITY_DESIGNS,PathAbilityDesign.EMPTY);
                PathData.setPathExp(p,PATH,1000);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
                PathDetectorTalents.configureRule(p,PATH,0,new PathAbilityRule(PathAbilityRule.Trigger.HIT,List.of()));PathAbilityMenu.open(p,PATH);
            });next();return;
        }
        if(!(mc.screen instanceof ModularUIContainerScreen screen))return;
        System.out.println("Node picker UI stage "+stage);
        switch(stage) {
            case 1 -> {
                require(!element(screen,"affix-card-speed").isDisplayed(),"Unused skills not collected");socket(screen,PathAbilityRule.Trigger.HIT);
                click(screen,"ability-interface-0");
            }
            case 2 -> {
                require(element(screen,"ability-link-editor").isDisplayed(),"Trigger popup not open");
                windowBefore=element(screen,"ability-link-editor").getLayoutX();offsetBefore=canvas(screen).getOffsetX();
                dragBy(screen,element(screen,"ability-editor-title"),12,0);
            }
            case 3 -> {
                require(element(screen,"ability-link-editor").getLayoutX()>windowBefore+4,"Trigger popup cannot drag");
                near(offsetBefore,canvas(screen).getOffsetX(),"Dragging popup panned graph");
                click(screen,"ability-trigger-hurt");stage=31;ticks=0;return;
            }
            case 31 -> {socket(screen,PathAbilityRule.Trigger.HURT);click(screen,"ability-link-confirm");stage=4;ticks=0;return;}
            case 4 -> {
                require(!element(screen,"ability-link-editor").isDisplayed(),"Rule apply did not close popup");socket(screen,PathAbilityRule.Trigger.HURT);
                click(screen,"ability-interface-0");
            }
            case 5 -> {click(screen,"ability-trigger-hit");click(screen,"ability-link-confirm");}
            case 6 -> {socket(screen,PathAbilityRule.Trigger.HIT);click(screen,"ability-port-0");}
            case 7 -> {
                require(element(screen,"ability-node-palette").isDisplayed(),"Output did not open picker");
                require(!element(screen,"graph-add-ratio").isDisplayed() && !element(screen,"graph-add-heal").isDisplayed(),"Incompatible nodes visible");
                require(element(screen,"graph-add-event_value").isDisplayed(),"Valid value reader hidden");
                require(element(screen,"graph-palette-search").isDisplayed() && element(screen,"graph-categories").isDisplayed(),"Search/categories not always visible");
                pickerWidth=element(screen,"ability-node-palette").getSizeWidth();pickerHeight=element(screen,"ability-node-palette").getSizeHeight();
                shot("picker-grid");windowBefore=element(screen,"ability-node-palette").getLayoutX();offsetBefore=canvas(screen).getOffsetX();
                dragBy(screen,element(screen,"graph-palette-title"),14,0);
            }
            case 8 -> {
                require(element(screen,"ability-node-palette").getLayoutX()>windowBefore+4,"Picker cannot drag");near(offsetBefore,canvas(screen).getOffsetX(),"Picker drag panned graph");
                pickerX=element(screen,"ability-node-palette").getLayoutX();pickerY=element(screen,"ability-node-palette").getLayoutY();
                click(screen,"graph-category-process");search(screen,"三次");
            }
            case 9 -> {
                require(element(screen,"graph-add-count").isDisplayed() && !element(screen,"graph-add-event_value").isDisplayed(),"Search did not filter");
                stablePicker(screen);search(screen,"没有这个节点");stage=91;ticks=0;return;
            }
            case 91 -> {
                stablePicker(screen);require(element(screen,"graph-palette-empty").isDisplayed(),"Empty search hint missing");
                click(screen,"graph-search-clear");click(screen,"graph-category-all");stage=10;ticks=0;return;
            }
            case 10 -> {
                element(screen,"ability-node-palette").layout(l -> l.height(100));stage=101;ticks=0;return;
            }
            case 101 -> {
                var scroll=(ScrollerView)element(screen,"graph-palette-scroll");require(scroll.verticalScroller.isDisplayed(),"Scrollbar missing");
                var point=center(screen,scroll.viewPort);hover(screen,point);screen.mouseScrolled(point.x,point.y,0,-5);stage=11;ticks=0;return;
            }
            case 11 -> {
                require(((ScrollerView)element(screen,"graph-palette-scroll")).verticalScroller.getValue()>0,"Picker wheel did not scroll");
                shot("picker-scroll");element(screen,"ability-node-palette").layout(l -> l.height(pickerHeight));search(screen,"三次");
            }
            case 12 -> {stablePicker(screen);click(screen,"graph-add-count");}
            case 13 -> {
                require(element(screen,"graph-placement-preview").isDisplayed(),"Node did not follow mouse");require(graph().nodes().isEmpty(),"Preview saved before placement");
                hover(screen,point(screen,289,203));
            }
            case 14 -> {
                near(250,element(screen,"graph-placement-preview").getLayoutX(),"Preview did not follow pointer");shot("preview");
                var eventRight=new net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Pre(screen,100,100,1);
                net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(eventRight);require(eventRight.isCanceled(),"Right click not consumed");
                stage=141;ticks=0;return;
            }
            case 141 -> {
                require(!element(screen,"graph-placement-preview").isDisplayed() && graph().nodes().isEmpty(),"Cancel left a node");
                click(screen,"ability-port-0");stage=15;ticks=0;return;
            }
            case 15 -> {stablePicker(screen);search(screen,"三次");}
            case 16 -> {click(screen,"graph-add-count");}
            case 17 -> {place(screen,289,203);}
            case 18 -> {
                var node=graph().nodes().stream().filter(n -> n.kind()==PathAbilityDesign.Kind.COUNT).findFirst().orElseThrow();countId=node.id();
                require(hasEdge("root.0",countId),"Placement did not auto-connect");near(250,node.x(),"Placed node position changed");
                click(screen,"graph-out-"+countId);
            }
            case 19 -> {stablePicker(screen);click(screen,"graph-category-skill");search(screen,"移动速度");}
            case 20 -> {
                require(element(screen,"graph-add-effect-speed").isDisplayed() && !element(screen,"graph-add-count").isDisplayed(),"Skill category failed");
                stablePicker(screen);shot("picker-skills");click(screen,"graph-add-effect-speed");
            }
            case 21 -> {
                require(element(screen,"graph-placement-preview").isDisplayed(),"Skill not attached to pointer");
                require(!element(screen,"affix-card-speed").isDisplayed(),"Skill appeared before placement");place(screen,440,57);
            }
            case 22 -> {
                require(hasEdge(countId,"effect.speed"),"Owned skill did not auto-connect");require(PathAbilityCircuits.installedTier(mc.player,PATH,AffixType.SPEED)==2,"Did not use owned tier");
                require(!element(screen,"ability-link-editor").isDisplayed(),"Owned skill unnecessarily opened purchase popup");
                near(330,graph().nodes().stream().filter(n -> n.id().equals("effect.speed")).findFirst().orElseThrow().x(),"Skill position not saved");
                shot("auto-connected");server(p -> {
                    PathAbilityRuntime.trigger(p,PathAbilityRule.Trigger.HIT);PathAbilityRuntime.trigger(p,PathAbilityRule.Trigger.HIT);
                    require(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)<0,"Count fired early");PathAbilityRuntime.trigger(p,PathAbilityRule.Trigger.HIT);
                    require(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)==2,"Placed graph did not execute");PathAbilityMenu.open(p,PATH);
                });
            }
            case 23 -> {socket(screen,PathAbilityRule.Trigger.HIT);mc.options.guiScale().set(2);mc.resizeDisplay();}
            case 24 -> {
                require(element(screen,"affix-card-speed").isDisplayed(),"Reopen hid connected skill");shot("scale-2");mc.options.guiScale().set(3);mc.resizeDisplay();
            }
            case 25 -> {shot("scale-3");click(screen,"graph-disconnect-speed");}
            case 26 -> {
                require(!hasEdge(countId,"effect.speed"),"Disconnect did not persist");mc.options.guiScale().set(originalScale);mc.resizeDisplay();
                System.out.println("Node picker UI passed: icons, draggable windows, category/search/scroll, follow-pointer preview, cancellation, atomic auto-link, owned tier, execution, saved positions and GUI 2/3.");mc.stop();return;
            }
            default -> throw new IllegalStateException("Unknown picker stage "+stage);
        }
        next();
    }
    private static void stablePicker(ModularUIContainerScreen screen) {
        var picker=element(screen,"ability-node-palette");
        near(pickerWidth,picker.getSizeWidth(),"Filtering changed picker width");near(pickerHeight,picker.getSizeHeight(),"Filtering changed picker height");
        near(pickerX,picker.getLayoutX(),"Filtering moved picker horizontally");near(pickerY,picker.getLayoutY(),"Filtering moved picker vertically");
        require(element(screen,"graph-palette-search").isDisplayed() && element(screen,"graph-categories").isDisplayed(),"Filtering hid search or categories");
    }
    private static PathAbilityCanvas canvas(ModularUIContainerScreen screen) {return (PathAbilityCanvas)element(screen,"ability-canvas");}
    private static PathAbilityDesign.Graph graph() {return PathAbilityCircuits.graph(Minecraft.getInstance().player,PATH);}
    private static boolean hasEdge(String from,String to) {return graph().edges().contains(new PathAbilityDesign.Edge(from,to));}
    private static void socket(ModularUIContainerScreen screen,PathAbilityRule.Trigger trigger) {
        var socket=element(screen,"ability-interface-0").getChildren().stream().filter(c -> c.hasClass("ability-rule-socket")).findFirst().orElseThrow();
        require(socket.getChildren().get(trigger.ordinal()).isDisplayed(),"Trigger icon missing or incorrect: "+trigger);
        require(socket.getChildren().stream().filter(UIElement::isDisplayed).count()==1,"Multiple trigger textures overlap");
    }
    private static Vector2f point(ModularUIContainerScreen screen,float x,float y) {
        var local=canvas(screen).contentRoot.localToWorld(new Vector2f(canvas(screen).contentRoot.getPositionX()+x,canvas(screen).contentRoot.getPositionY()+y));var rendered=screen.getMenu().getModularUI().getLastDrawPose().transformPosition(new Vector3f(local.x,local.y,0));return new Vector2f(rendered.x,rendered.y);
    }
    private static void place(ModularUIContainerScreen screen,float x,float y) {var at=point(screen,x,y);hover(screen,at);screen.mouseClicked(at.x,at.y,0);screen.mouseReleased(at.x,at.y,0);}
    private static void search(ModularUIContainerScreen screen,String query) {((TextField)element(screen,"graph-palette-search")).setText(query);}
    private static void dragBy(ModularUIContainerScreen screen,UIElement handle,float dx,float dy) {
        var from=center(screen,handle);var to=new Vector2f(from).add(dx,dy);hover(screen,from);screen.mouseClicked(from.x,from.y,0);var previous=new Vector2f(from);
        for(int i=1;i<=8;i++) {var at=new Vector2f(from).lerp(to,i/8f);hover(screen,at);screen.mouseDragged(at.x,at.y,0,at.x-previous.x,at.y-previous.y);previous=at;}
        hover(screen,to);screen.mouseReleased(to.x,to.y,0);
    }
    private static void near(double expected,double actual,String message) {require(Math.abs(expected-actual)<1.5,message+": "+actual+" vs "+expected);}
    private static void server(Consumer<ServerPlayer> action) {var mc=Minecraft.getInstance();var id=mc.player.getUUID();mc.getSingleplayerServer().execute(() -> {try {action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(id));}catch(Throwable error) {failure=error;}});}
    private static void next() {stage++;ticks=0;}
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException(message);}
    private static void shot(String name) {var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"ability-graph-"+name+".png",mc.getMainRenderTarget(),message -> {});}
}
