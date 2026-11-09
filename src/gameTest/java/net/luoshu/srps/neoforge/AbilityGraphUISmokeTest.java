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
    private static int stage,ticks,originalScale,hoverRetries,closeAttempts;
    private static String countId,lastTooltipTarget;
    private static PathAbilityDesign.Graph fullWireGraph;
    private static AutoCloseable costAffinity;
    private static float windowBefore,offsetBefore,pickerWidth,pickerHeight,pickerX,pickerY;
    private static volatile Throwable failure;
    private interface WindowsKeyboard extends com.sun.jna.win32.StdCallLibrary {
        boolean SetForegroundWindow(com.sun.jna.Pointer window);
        boolean ClientToScreen(com.sun.jna.Pointer window,CursorPoint point);
        boolean SetCursorPos(int x,int y);
        boolean PostMessageW(com.sun.jna.Pointer window,int message,com.sun.jna.platform.win32.WinDef.WPARAM keys,com.sun.jna.platform.win32.WinDef.LPARAM position);
        void keybd_event(byte key,byte scan,int flags,com.sun.jna.Pointer extra);
    }
    public static class CursorPoint extends com.sun.jna.Structure {
        public int x,y;
        @Override protected List<String> getFieldOrder() {return List.of("x","y");}
    }
    private static WindowsKeyboard keyboard;
    private AbilityGraphUISmokeTest() {}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.abilityGraphSmoke"))return;
        if(failure!=null)throw new IllegalStateException("Graph server assertion",failure);
        var mc=Minecraft.getInstance();
        if(++ticks>1200)throw new IllegalStateException("Picker UI timeout "+stage);
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<(stage==0?100:stage==286?2:30))return;
        if(stage==0) {
            originalScale=mc.options.guiScale().get();
            server(p -> {
                PathRewards.unlock(p,PATH);PathData.setLevel(p,PATH,Boolean.getBoolean("srps.explorationSmoke") || Boolean.getBoolean("srps.mobilitySmoke")?100:40);MainPathManager.select(p,PATH);
                p.setData(SrpsPathData.TALENTS,PathTalentLoadout.EMPTY);p.setData(SrpsPathData.ABILITY_DESIGNS,PathAbilityDesign.EMPTY);
                PathData.setPathExp(p,PATH,1000);PathDetectorTalents.purchaseBulk(p,PATH,AffixType.SPEED,2);
                if(Boolean.getBoolean("srps.mobilitySmoke"))for(var affix:List.of(AffixType.LONG_JUMP,AffixType.CLIMBING,AffixType.AIR_STEER))PathDetectorTalents.purchaseBulk(p,PATH,affix,2);
                var trigger=Boolean.getBoolean("srps.variableGraphSmoke")?PathAbilityRule.Trigger.SPRINT:PathAbilityRule.Trigger.HIT;
                PathDetectorTalents.configureRule(p,PATH,0,new PathAbilityRule(trigger,List.of()));
                if(Boolean.getBoolean("srps.variableGraphSmoke")) {PathDetectorTalents.configureRule(p,PATH,1,new PathAbilityRule(trigger,List.of()));p.getFoodData().setFoodLevel(10);p.setHealth(p.getMaxHealth()*.5f);}
                if(Boolean.getBoolean("srps.costGraphSmoke"))setupCost(p);else PathAbilityMenu.open(p,PATH);
            });if(Boolean.getBoolean("srps.mobilitySmoke")) {stage=500;ticks=0;}else if(Boolean.getBoolean("srps.explorationSmoke")) {stage=400;ticks=0;}else if(Boolean.getBoolean("srps.costGraphSmoke")) {stage=283;ticks=0;}else if(Boolean.getBoolean("srps.variableGraphSmoke")) {stage=270;ticks=0;}else next();return;
        }
        if(!(mc.screen instanceof ModularUIContainerScreen screen))return;
        System.out.println("Node picker UI stage "+stage);
        switch(stage) {
            case 500 -> {mc.options.guiScale().set(2);mc.resizeDisplay();}
            case 501 -> {click(screen,"ability-port-0");}
            case 502 -> {click(screen,"graph-category-skill");search(screen,"");}
            case 503 -> {
                for(var affix:List.of(AffixType.LONG_JUMP,AffixType.CLIMBING,AffixType.AIR_STEER)) {
                    require(element(screen,"graph-add-effect-"+affix.getSerializedName()).isDisplayed(),"New skill missing from skill category");
                    require(mc.getResourceManager().getResource(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("srps","textures/ui/ability_nodes/affix_"+affix.getSerializedName()+".png")).isPresent(),"Missing mobility texture");
                }
                search(screen,"奋跃");
            }
            case 504 -> {tooltipHover(screen,"graph-add-effect-long_jump");}
            case 505 -> {tooltip(screen,false,"触发");shot("mobility-skill-scale2");click(screen,"graph-add-effect-long_jump");}
            case 506 -> {place(screen,440,160);}
            case 507 -> {((Slider)element(screen,"ability-slider-long_jump")).setValue(2f);}
            case 508 -> {click(screen,"affix-buy-long_jump-2");}
            case 509 -> {
                require(hasEdge("root.0","effect.long_jump") && graph().nodes().getFirst().tier()==2,"Purchased mobility skill did not connect");
                server(p -> {
                    var mode=p.gameMode.getGameModeForPlayer();p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);p.setSprinting(true);p.setYRot(0);p.setXRot(0);p.setDeltaMovement(0,.42,.2);
                    PathData.setImaginaryEnergy(p,100);PathAbilityRuntime.trigger(p,null,PathAbilityRule.Trigger.HIT,null,1);
                    require(net.luoshu.srps.neoforge.path.trailblaze.TrailblazeMobilityTalents.leap(p),"Placed leap did not execute");
                    require(Math.abs(p.getDeltaMovement().z-1.5)<.001 && PathData.getImaginaryEnergy(p)==96,"Placed leap settlement incorrect");
                    p.setDeltaMovement(0,0,0);p.setSprinting(false);p.setGameMode(mode);PathAbilityMenu.open(p,PATH);
                });
            }
            case 510 -> {mc.options.guiScale().set(3);mc.resizeDisplay();}
            case 511 -> {require(graph().nodes().getFirst().tier()==2,"Skill tier lost on reopen");click(screen,"affix-toggle-long_jump");}
            case 512 -> {shot("mobility-expanded-scale3");tooltipHover(screen,"affix-card-long_jump");}
            case 513 -> {shot("mobility-tooltip-scale3");click(screen,"ability-port-1");}
            case 514 -> {click(screen,"graph-category-number");search(screen,"饱食余量");}
            case 515 -> {require(element(screen,"graph-add-tb_food").isDisplayed(),"Common food reader missing");tooltipHover(screen,"graph-add-tb_food");}
            case 516 -> {tooltip(screen,false,"数字");shot("mobility-common-food-scale3");mc.options.guiScale().set(originalScale);System.out.println("Mobility UI passed: three skills, owned tier placement, real leap, expansion, persistence, common food and GUI 2/3.");mc.stop();return;}

            case 400 -> {mc.options.guiScale().set(2);mc.resizeDisplay();}
            case 401 -> {click(screen,"ability-port-0");click(screen,"graph-category-all");}
            case 402 -> {
                if(hoverRetries++==0) {click(screen,"graph-category-all");ticks=0;return;}
                var palette=net.luoshu.srps.neoforge.client.ui.PathThemes.forPath(PATH);
                require(palette.first()==0xFEC860 && palette.middle()==0xAA672D && palette.last()==0x40403E,"Trailblaze theme differs from configured RGB");
                shot("exploration-catalog");
                for(var type:net.luoshu.srps.neoforge.path.trailblaze.TrailblazeNode.values()) {
                    var choice=element(screen,"graph-add-"+type.kind().getSerializedName());
                    require(choice.select(".path-exclusive-glow").count()==1,"Exclusive choice theme missing");
                    require(choice.select(".path-exclusive-watermark").count()==1,"Exclusive choice watermark missing");
                    require(choice.isDisplayed() && choice.isActive(),"Exploration choice unavailable: "+type+" display="+choice.isDisplayed()+" active="+choice.isActive()+" level="+PathData.getLevel(mc.player,PATH)+" source="+"root.0"+" reason="+PathAbilityCircuits.unavailable(mc.player,PATH,"root.0",PathAbilityDesign.Node.module("preview",type.kind(),0,0)));
                    require(mc.getResourceManager().getResource(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("srps","textures/ui/ability_nodes/"+type.kind().getSerializedName()+".png")).isPresent(),"Missing exploration icon");
                }
                search(screen,"拂灭余火");
            }
            case 403 -> {tooltipHover(screen,"graph-add-tb_extinguish");}
            case 404 -> {tooltip(screen,false,"触发");require(element(screen,"ability-node-tooltip").select(".path-exclusive-watermark").count()==1,"Exclusive tooltip watermark missing");shot("exploration-tooltip-scale2");click(screen,"graph-add-tb_extinguish");}
            case 405 -> {require(element(screen,"graph-placement-preview").isDisplayed(),"Exploration preview absent");place(screen,300,180);}
            case 406 -> {
                var popup=element(screen,"graph-parameter-popup");require(popup.isDisplayed() && graph().nodes().isEmpty(),"Parameter preview prematurely saved");
                var slider=popup.select(".ability-slider",Slider.class).findFirst().orElseThrow();slider.setValue(100f);
            }
            case 407 -> {
                shot("exploration-parameter-scale2");click(screen,"graph-connection-confirm");
            }
            case 408 -> {
                var node=graph().nodes().getFirst();require(node.kind()==PathAbilityDesign.Kind.TB_EXTINGUISH && node.setting()==2 && hasEdge("root.0",node.id()),"Exploration placement or parameter failed");
                server(p -> {
                    var mode=p.gameMode.getGameModeForPlayer();p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    PathData.setImaginaryEnergy(p,100);p.setRemainingFireTicks(100);PathAbilityRuntime.trigger(p,null,PathAbilityRule.Trigger.HIT,null,1);
                    require(p.getRemainingFireTicks()==60 && Math.abs(PathData.getImaginaryEnergy(p)-96)<.001,"Placed exploration action settlement incorrect");
                    p.clearFire();p.setGameMode(mode);PathAbilityMenu.open(p,PATH);
                });
            }
            case 409 -> {hoverRetries=0;mc.options.guiScale().set(3);mc.resizeDisplay();}
            case 410 -> {var node=graph().nodes().getFirst();require(element(screen,"graph-node-"+node.id()).select(".path-exclusive-watermark").count()==1,"Exclusive node watermark missing");require(element(screen,"graph-node-"+node.id()).select(".path-exclusive-glow").count()==1,"Exclusive node theme missing or nested");require(element(screen,"graph-node-"+node.id()).select(".path-exclusive-wash").count()==1,"Node theme wash nested");require(node.setting()==2,"Exploration parameter lost on reopen");tooltipHover(screen,"graph-node-"+node.id());}
            case 411 -> {tooltipHover(screen,"graph-node-"+graph().nodes().getFirst().id());tooltip(screen,false,"触发");shot("exploration-node-scale3");click(screen,"ability-port-1");}
            case 412 -> {click(screen,"graph-category-number");search(screen,"剩余氧气");}
            case 413 -> {tooltipHover(screen,"graph-add-tb_air");}
            case 414 -> {tooltip(screen,false,"数字");shot("exploration-number-scale3");click(screen,"graph-category-skill");search(screen,"虚数跃迁");}
            case 415 -> {tooltipHover(screen,"graph-add-effect-phase_step");}
            case 416 -> {
                require(element(screen,"graph-add-effect-phase_step").select(".path-exclusive-watermark").count()==1,"Exclusive skill choice watermark missing");
                require(element(screen,"ability-node-tooltip").select(".path-exclusive-watermark").count()==1,"Exclusive skill tooltip watermark missing");
                shot("exclusive-skill");search(screen,"移动速度");
            }
            case 417 -> {tooltipHover(screen,"graph-add-effect-speed");}
            case 418 -> {
                require(element(screen,"graph-add-effect-speed").select(".path-exclusive-watermark").count()==0,"Common skill acquired exclusive watermark");
                require(element(screen,"graph-add-effect-speed").select(".path-exclusive-glow").count()==0,"Common skill acquired exclusive theme");
                require(element(screen,"ability-node-tooltip").select(".path-exclusive-watermark").count()==0,"Exclusive watermark leaked between tooltips");
                mc.options.guiScale().set(originalScale);System.out.println("Exploration UI passed: exclusive/common watermarks, twenty choices, textures, placement, parameters, actual action, reopen and GUI scales 2/3.");mc.stop();return;
            }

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
            case 6 -> {socket(screen,PathAbilityRule.Trigger.HIT);click(screen,"ability-port-0");click(screen,"graph-category-all");}
            case 7 -> {
                require(element(screen,"ability-node-palette").isDisplayed(),"Output did not open picker");
                require(!element(screen,"graph-add-ratio").isDisplayed() && !element(screen,"graph-add-heal").isDisplayed(),"Incompatible nodes visible");
                require(element(screen,"graph-add-event_value").isDisplayed(),"Valid value reader hidden");
                require(element(screen,"graph-palette-search").isDisplayed() && element(screen,"graph-categories").isDisplayed(),"Search/categories not always visible");
                pickerWidth=element(screen,"ability-node-palette").getSizeWidth();pickerHeight=element(screen,"ability-node-palette").getSizeHeight();
                tooltipHover(screen,"graph-add-count");stage=71;ticks=0;return;
            }
            case 71 -> {
                shot("tooltip-summary");tooltip(screen,false,"触发");
                keyboard=com.sun.jna.Native.load("user32",WindowsKeyboard.class);
                keyboard.SetForegroundWindow(new com.sun.jna.Pointer(org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(mc.getWindow().getWindow())));
                shift(true);
                stage=72;ticks=0;return;
            }
            case 72 -> {
                try {require(net.minecraft.client.gui.screens.Screen.hasShiftDown(),"Native Shift input missing");tooltip(screen,true,"触发");shot("tooltip-shift");}
                finally {shift(false);}
                stage=73;ticks=0;return;
            }
            case 73 -> {
                tooltip(screen,false,"触发");tooltipHover(screen,"graph-palette-title");stage=74;ticks=0;return;
            }
            case 74 -> {
                require(!element(screen,"ability-node-tooltip").isDisplayed(),"Tooltip remained after leaving node");
                shot("picker-grid");windowBefore=element(screen,"ability-node-palette").getLayoutX();offsetBefore=canvas(screen).getOffsetX();
                dragBy(screen,element(screen,"graph-palette-title"),14,0);stage=8;ticks=0;return;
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
            case 15 -> {stablePicker(screen);click(screen,"graph-category-process");search(screen,"三次");}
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
                    require(PathDetectorTalents.activeTier(p,PATH,AffixType.SPEED)==2,"Placed graph did not execute");
                    PathDetectorTalents.configureRule(p,PATH,1,new PathAbilityRule(PathAbilityRule.Trigger.HIT,List.of()));PathAbilityMenu.open(p,PATH);
                });
            }
            case 23 -> {socket(screen,PathAbilityRule.Trigger.HIT);mc.options.guiScale().set(2);mc.resizeDisplay();}
            case 24 -> {
                require(element(screen,"affix-card-speed").isDisplayed(),"Reopen hid connected skill");shot("scale-2");
                click(screen,"ability-port-1");click(screen,"graph-category-number");search(screen,"伤害数值");stage=241;ticks=0;return;
            }
            case 241 -> {tooltipHover(screen,"graph-add-event_value");stage=242;ticks=0;return;}
            case 242 -> {
                tooltip(screen,false,"数字");shot("tooltip-scale-2");mc.options.guiScale().set(3);mc.resizeDisplay();stage=243;ticks=0;return;
            }
            case 243 -> {click(screen,"ability-port-1");click(screen,"graph-category-number");search(screen,"伤害数值");stage=244;ticks=0;return;}
            case 244 -> {tooltipHover(screen,"graph-add-event_value");stage=245;ticks=0;return;}
            case 245 -> {
                if(!element(screen,"ability-node-tooltip").isDisplayed() && hoverRetries++<3) {tooltipHover(screen,"graph-add-event_value");ticks=25;return;}
                shot("tooltip-scale-3");tooltip(screen,false,"数字");
                server(p -> {
                    var before=PathAbilityCircuits.graph(p,PATH);var nodes=new ArrayList<>(before.nodes());var edges=new ArrayList<>(before.edges());
                    nodes.add(PathAbilityDesign.Node.module("tooltip-value",PathAbilityDesign.Kind.EVENT_VALUE,100,90));
                    nodes.add(PathAbilityDesign.Node.module("tooltip-ratio",PathAbilityDesign.Kind.RATIO,190,90));
                    nodes.add(PathAbilityDesign.Node.module("tooltip-self",PathAbilityDesign.Kind.SELF,280,90));
                    edges.add(new PathAbilityDesign.Edge("root.1","tooltip-value"));edges.add(new PathAbilityDesign.Edge("tooltip-value","tooltip-ratio"));edges.add(new PathAbilityDesign.Edge("tooltip-ratio","tooltip-self"));
                    PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(nodes,edges));PathAbilityMenu.open(p,PATH);
                });stage=246;ticks=0;return;
            }
            case 246 -> {click(screen,"graph-out-tooltip-self");stage=247;ticks=0;return;}
            case 247 -> {click(screen,"graph-category-action");search(screen,"治疗");stage=248;ticks=0;return;}
            case 248 -> {tooltipHover(screen,"graph-add-heal");stage=249;ticks=0;return;}
            case 249 -> {tooltip(screen,false,"触发");shift(true);stage=250;ticks=0;return;}
            case 250 -> {
                try {shot("tooltip-action-details");tooltip(screen,true,"触发");}
                finally {shift(false);}
                stage=251;ticks=0;return;
            }
            case 251 -> {tooltip(screen,false,"触发");click(screen,"graph-palette-close");stage=25;ticks=0;return;}
            case 25 -> {shot("scale-3");click(screen,"graph-disconnect-speed");}
            case 26 -> {
                require(!hasEdge(countId,"effect.speed"),"Disconnect did not persist");
                server(p -> {
                    PathAbilityCircuits.save(p,PATH,PathAbilityDesign.Graph.EMPTY);
                    PathDetectorTalents.configureRule(p,PATH,0,new PathAbilityRule(PathAbilityRule.Trigger.SPRINT,List.of()));
                    PathDetectorTalents.configureRule(p,PATH,1,new PathAbilityRule(PathAbilityRule.Trigger.SPRINT,List.of()));
                    p.getFoodData().setFoodLevel(10);p.setHealth(p.getMaxHealth()*.5f);PathAbilityMenu.open(p,PATH);
                });stage=270;ticks=0;return;
            }
            case 270 -> {click(screen,"ability-port-0");stage=271;ticks=0;return;}
            case 271 -> {click(screen,"graph-category-number");search(screen,"自身缺血");stage=272;ticks=0;return;}
            case 272 -> {require(element(screen,"graph-add-missing_health").isDisplayed(),"New state variable missing");click(screen,"graph-add-missing_health");stage=273;ticks=0;return;}
            case 273 -> {place(screen,289,160);stage=274;ticks=0;return;}
            case 274 -> {
                var state=graph().nodes().stream().filter(n -> n.kind()==PathAbilityDesign.Kind.MISSING_HEALTH).findFirst().orElseThrow();
                countId=state.id();click(screen,"graph-out-"+state.id());stage=275;ticks=0;return;
            }
            case 275 -> {click(screen,"graph-finish");stage=276;ticks=0;return;}
            case 276 -> {
                require(element(screen,"graph-finish-preview").isDisplayed() && graph().nodes().size()==1,"Completion preview mutated graph");
                require(((Label)element(screen,"graph-finish-preview")).getText().getString().contains("转为强度"),"State completion omitted strength mapping");
                shot("completion-preview");click(screen,"graph-finish");stage=277;ticks=0;return;
            }
            case 277 -> {
                require(graph().nodes().size()==3 && PathAbilityCircuits.installedTier(mc.player,PATH,AffixType.SPEED)==2,"Completion failed to install owned skill");
                var saved=graph().nodes().stream().filter(n -> n.id().equals("effect.speed")).findFirst().orElseThrow();
                near(saved.x(),element(screen,"affix-card-speed").getLayoutX(),"Completion did not position skill immediately");
                server(p -> {PathAbilityRuntime.trigger(p,PATH,PathAbilityRule.Trigger.SPRINT);require(Math.abs(PathDetectorTalents.activeMultiplier(p,AffixType.SPEED)-1.1)<.01,"Completed state strength incorrect");});
                shot("state-completed");click(screen,"ability-port-1");stage=278;ticks=0;return;
            }
            case 278 -> {click(screen,"graph-category-process");click(screen,"graph-show-unavailable");stage=279;ticks=0;return;}
            case 279 -> {
                require(element(screen,"graph-add-ratio").isDisplayed() && !element(screen,"graph-add-ratio").isActive(),"Unavailable nodes were hidden or executable");
                tooltipHover(screen,"graph-add-ratio");stage=280;ticks=0;return;
            }
            case 280 -> {
                require(((Label)element(screen,"ability-tooltip-summary")).getText().getString().contains("不可接"),"Missing compatibility explanation");
                shot("blocked-explanation");
                require(screen.getMenu().getModularUI().select("#graph-recipe-heal").findAny().isEmpty(),"Removed recipe button still present");
                click(screen,"graph-finish");stage=281;ticks=0;return;
            }
            case 281 -> {
                require(element(screen,"graph-finish-preview").isDisplayed() && graph().nodes().size()==3,"Completion was not a preview");
                click(screen,"graph-finish");stage=282;ticks=0;return;
            }
            case 282 -> {
                require(PathAbilityCircuits.routes(mc.player,PATH).size()==2 && graph().nodes().stream().anyMatch(n -> n.kind()==PathAbilityDesign.Kind.BASE_VALUE),"Completion did not finish second interface");
                shot("support-completion");mc.options.guiScale().set(originalScale);mc.resizeDisplay();
                server(AbilityGraphUISmokeTest::setupCost);stage=283;ticks=0;return;
            }
            case 283 -> {
                require(PathAbilityCircuits.remaining(mc.player,PATH,"cost2")==3,"Client did not receive fee budget");
                require(screen.getMenu().getModularUI().select("#graph-budget-cost2").findAny().isEmpty(),"Node cost badge was not removed");
                require(element(screen,"ability-interface-0").getChildren().stream().filter(c -> c.hasClass("ability-rule-socket")).count()==1
                    && element(screen,"ability-conditions-0").getChildren().stream().filter(c -> c.hasClass("ability-rule-socket")).count()==3,"Four icon sockets missing");
                near(18,element(screen,"ability-interface-0").getSizeWidth(),"Trigger click area not compact");
                click(screen,"ability-interface-0");stage=289;ticks=0;return;
            }
            case 289 -> {
                require(element(screen,"ability-link-editor").isDisplayed(),"Compact trigger area is not clickable");click(screen,"ability-link-confirm");
                stage=291;ticks=0;return;
            }
            case 291 -> {
                require(!element(screen,"ability-link-editor").isDisplayed(),"Trigger editor did not close");click(screen,"ability-conditions-0");stage=290;ticks=0;return;
            }
            case 290 -> {
                require(element(screen,"ability-link-editor").isDisplayed(),"Compact condition area is not clickable");click(screen,"ability-link-confirm");
                stage=292;ticks=0;return;
            }
            case 292 -> {
                if(element(screen,"ability-link-editor").isDisplayed() && closeAttempts++<3) {click(screen,"ability-link-confirm");ticks=0;return;}
                require(!element(screen,"ability-link-editor").isDisplayed(),"Condition editor did not close");tooltipHover(screen,"graph-node-cost2");stage=284;ticks=0;return;
            }
            case 284 -> {
                shot("cost-tooltip");
                require(((Label)element(screen,"ability-tooltip-cost")).getText().getString().equals("1"),"Node fee is not in tooltip header");
                require(((Label)element(screen,"ability-tooltip-budget")).getText().getString().equals("9/12"),"Compact budget missing");
                require(((Label)element(screen,"ability-tooltip-budget")).getText().getStyle().getColor().getValue()==0xFFD36B,"Low budget is not yellow");
                shot("cost-tooltip");click(screen,"graph-out-cost2");click(screen,"graph-palette-close");click(screen,"graph-in-cost4");
                tooltipHover(screen,"ability-local-hint");
                stage=286;ticks=0;return;
            }
            case 286 -> {
                shot("cost-over-budget");stage=285;ticks=0;return;
            }
            case 285 -> {
                require(hasEdge("cost2","cost4") && hasEdge("cost2","cost3"),"Over-budget connection was rejected");
                require(PathAbilityCircuits.activeRoutes(mc.player,PATH).isEmpty(),"Over-budget interface still executable");
                require(element(screen,"graph-node-cost0").hasClass("ability-over-budget") && element(screen,"graph-node-cost4").hasClass("ability-over-budget"),"Whole subtree is not red");
                tooltipHover(screen,"graph-node-cost2");stage=293;ticks=0;return;
            }
            case 293 -> {
                shot("cost-over-tooltip");
                var budget=(Label)element(screen,"ability-tooltip-budget");
                require(budget.getText().getString().equals("13/12") && budget.getText().getStyle().getColor().getValue()==0xFF6464,"Over-budget progress is not red");
                shot("cost-over-tooltip");server(p -> {PathData.setLevel(p,PATH,21);PathAbilityMenu.open(p,PATH);});stage=287;ticks=0;return;
            }
            case 287 -> {tooltipHover(screen,"graph-node-cost2");stage=288;ticks=0;return;}
            case 288 -> {
                var budget=(Label)element(screen,"ability-tooltip-budget");
                require(budget.getText().getString().equals("13/13") && budget.getText().getStyle().getColor().getValue()==0x72D69A,"Full budget is not green");
                require(((Label)element(screen,"ability-budget-0")).getText().getStyle().getColor().getValue()==0x72D69A,"Full interface number is not green");
                require(!element(screen,"graph-node-cost0").hasClass("ability-over-budget") && PathAbilityCircuits.activeRoutes(mc.player,PATH).size()==2,"Capacity upgrade did not recover subtree");
                require(greenWirePixels()>30,"Exactly full interface wires were not green");
                fullWireGraph=PathAbilityCircuits.graph(mc.player,PATH);
                shot("cost-full");server(p -> {PathData.setLevel(p,PATH,20);PathAbilityCircuits.remove(p,PATH,"cost4");PathAbilityMenu.open(p,PATH);});stage=294;ticks=0;return;
            }
            case 294 -> {tooltipHover(screen,"graph-node-cost2");stage=295;ticks=0;return;}
            case 295 -> {
                require(PathAbilityCircuits.activeRoutes(mc.player,PATH).size()==1 && !element(screen,"graph-node-cost0").hasClass("ability-over-budget"),"Deleting excess did not recover subtree");
                shot("cost-recovered");
                server(p -> {
                    PathData.setLevel(p,PATH,21);
                    int[][] positions={{-480,-430},{-300,-430},{-480,-300},{-220,-230},{-300,-160}};
                    var nodes=new ArrayList<PathAbilityDesign.Node>();
                    for(int i=0;i<fullWireGraph.nodes().size();i++) {
                        var n=fullWireGraph.nodes().get(i);nodes.add(new PathAbilityDesign.Node(n.id(),n.kind(),n.affix(),n.tier(),n.condition(),positions[i][0],positions[i][1],n.preset()));
                    }
                    PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(nodes,fullWireGraph.edges()));PathAbilityMenu.open(p,PATH);
                });stage=296;ticks=0;return;
            }
            case 296 -> {mc.options.guiScale().set(2);mc.resizeDisplay();stage=297;ticks=0;return;}
            case 297,299 -> {
                var view=canvas(screen);view.setOffsetX(-530);view.setOffsetY(-480);view.setScale(.9f);view.setScale(1f);stage++;ticks=0;return;
            }
            case 298 -> {
                require(greenWirePixels()>30,"Negative-coordinate wires disappeared at scale 2");shot("wires-negative-scale2");mc.options.guiScale().set(3);mc.resizeDisplay();stage=299;ticks=0;return;
            }
            case 300 -> {
                require(greenWirePixels()>30,"Negative-coordinate wires disappeared at scale 3");shot("wires-negative-scale3");mc.options.guiScale().set(originalScale);
                System.out.println("Wire UI passed: exact-budget green, over-budget red, negative-coordinate clipping, reverse/vertical links and GUI scales 2/3.");mc.stop();return;
            }
            default -> throw new IllegalStateException("Unknown picker stage "+stage);
        }
        next();
    }
    private static void setupCost(ServerPlayer p) {
        if(costAffinity==null)costAffinity=PathNodeAffinities.register(PATH,"连线渲染回归",node -> node.id().startsWith("cost"));
        PathAbilityCircuits.save(p,PATH,PathAbilityDesign.Graph.EMPTY);
        PathData.setLevel(p,PATH,20);PathDetectorTalents.configureRule(p,PATH,0,new PathAbilityRule(PathAbilityRule.Trigger.HIT,List.of()));
        p.setData(SrpsPathData.INTERFACE_PROGRESS,PathInterfaceProgress.EMPTY);PathInterfaceGrowth.reconcile(p);
        var kinds=List.of(PathAbilityDesign.Kind.EVENT_VALUE,PathAbilityDesign.Kind.RATIO,PathAbilityDesign.Kind.SELF,PathAbilityDesign.Kind.HEAL,PathAbilityDesign.Kind.HEAL);
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<kinds.size();i++) {
            nodes.add(PathAbilityDesign.Node.module("cost"+i,kinds.get(i),240+i*90,i==4?280:160));
            if(i<4)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"cost"+(i-1),"cost"+i));
        }
        PathAbilityCircuits.save(p,PATH,new PathAbilityDesign.Graph(nodes,edges));PathAbilityMenu.open(p,PATH);
    }
    private static void stablePicker(ModularUIContainerScreen screen) {
        var picker=element(screen,"ability-node-palette");
        near(pickerWidth,picker.getSizeWidth(),"Filtering changed picker width");near(pickerHeight,picker.getSizeHeight(),"Filtering changed picker height");
        near(pickerX,picker.getLayoutX(),"Filtering moved picker horizontally");near(pickerY,picker.getLayoutY(),"Filtering moved picker vertically");
        require(element(screen,"graph-palette-search").isDisplayed() && element(screen,"graph-categories").isDisplayed(),"Filtering hid search or categories");
    }
    private static void tooltip(ModularUIContainerScreen screen,boolean expanded,String parameter) {
        var panel=element(screen,"ability-node-tooltip");
        if(Boolean.getBoolean("srps.explorationSmoke") && lastTooltipTarget!=null) {hover(screen,center(screen,element(screen,lastTooltipTarget)));element(screen,"ability-shell").screenTick();}
        require(panel.isDisplayed(),"Custom tooltip missing, hovered="+screen.getMenu().getModularUI().getLastHoveredElement());
        require(!screen.getMenu().getModularUI().isDrawTooltips(),"Vanilla tooltip still enabled");
        var provided=element(screen,"ability-tooltip-provided");var required=element(screen,"ability-tooltip-required");
        require(((Label)provided.getChildren().getFirst()).getText().getString().equals("提供参数：")
            && ((Label)provided.getChildren().get(1)).getText().getString().equals("1、"+parameter),"Wrong provided parameters, hovered="+screen.getMenu().getModularUI().getLastHoveredElement());
        require(((Label)required.getChildren().getFirst()).getText().getString().equals("需求参数："),"Required parameters missing");
        require(required.getLayoutY()>provided.getLayoutY(),"Parameters were not on separate lines");
        for(var group:List.of(provided,required)) {
            var visible=group.getChildren().stream().filter(UIElement::isDisplayed).toList();
            for(int i=1;i<visible.size();i++) {
                var line=(Label)visible.get(i);require(line.getText().getString().startsWith(i+"、"),"Parameter numbering missing");
                require(line.getLayoutY()>visible.get(i-1).getLayoutY(),"Parameter items were not on separate lines");
            }
        }
        require(element(screen,"ability-tooltip-details").isDisplayed()==expanded,"Shift details did not update");
        var root=element(screen,"ability-shell");
        var topLeft=root.worldToLocalLayoutOffset(panel.localToWorld(new Vector2f(panel.getPositionX(),panel.getPositionY())));
        var bottomRight=root.worldToLocalLayoutOffset(panel.localToWorld(new Vector2f(panel.getPositionX()+panel.getSizeWidth(),panel.getPositionY()+panel.getSizeHeight())));
        require(topLeft.x>=0 && topLeft.y>=0 && bottomRight.x<=root.getSizeWidth()+1 && bottomRight.y<=root.getSizeHeight()+1,"Tooltip escaped menu bounds");
    }
    static void tooltipHover(ModularUIContainerScreen screen,String id) {
        lastTooltipTarget=id;
        var point=center(screen,element(screen,id));var window=Minecraft.getInstance().getWindow();
        if(keyboard==null)keyboard=com.sun.jna.Native.load("user32",WindowsKeyboard.class);
        var handle=new com.sun.jna.Pointer(org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(window.getWindow()));keyboard.SetForegroundWindow(handle);
        var physical=new CursorPoint();physical.x=(int)Math.round(point.x*window.getGuiScale());physical.y=(int)Math.round(point.y*window.getGuiScale());
        long packed=(physical.x&0xffffL)|((physical.y&0xffffL)<<16);
        require(keyboard.ClientToScreen(handle,physical) && keyboard.SetCursorPos(physical.x,physical.y),"Could not move native pointer to tooltip node");
        require(keyboard.PostMessageW(handle,0x0200,new com.sun.jna.platform.win32.WinDef.WPARAM(0),new com.sun.jna.platform.win32.WinDef.LPARAM(packed)),"Could not post tooltip pointer move");
        hover(screen,point);element(screen,"ability-shell").screenTick();
    }
    private static void shift(boolean down) {
        var window=Minecraft.getInstance().getWindow();var handle=new com.sun.jna.Pointer(org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window(window.getWindow()));
        keyboard.SetForegroundWindow(handle);keyboard.keybd_event((byte)0xA0,(byte)0x2A,down?0:2,null);
        keyboard.PostMessageW(handle,down?0x0100:0x0101,new com.sun.jna.platform.win32.WinDef.WPARAM(0x10),new com.sun.jna.platform.win32.WinDef.LPARAM(down?0x002a0001L:0xc02a0001L));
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
    private static int greenWirePixels() {
        int count=0;
        try(var pixels=Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
            for(int y=0;y<pixels.getHeight();y++)for(int x=0;x<pixels.getWidth();x++) {
                int color=pixels.getPixelRGBA(x,y);
                if(Math.abs((color&255)-114)<12 && Math.abs((color>>8&255)-214)<12 && Math.abs((color>>16&255)-154)<12)count++;
            }
        }
        return count;
    }
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException(message);}
    private static void shot(String name) {var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"ability-graph-"+name+".png",mc.getMainRenderTarget(),message -> {});}
}
