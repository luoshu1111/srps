package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.GraphView;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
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
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

// 真实点击验收七命途四十级专有库、共享接口和两种缩放下的长分支与卡片。
@EventBusSubscriber(modid=SrpsNeoForge.MOD_ID,value=Dist.CLIENT)
public final class ExclusiveUISmokeTest {
    private static final List<PathType> PATHS=List.of(PathType.TRAILBLAZE,PathType.PRESERVATION,PathType.HUNT,
        PathType.ABUNDANCE,PathType.DESTRUCTION,PathType.PROPAGATION,PathType.VORACITY);
    private enum Phase {
        SETUP,TREE_FOCUS,TREE_OPEN,TREE_AFFIX,TREE_PURCHASE,TREE_PROGRESS,TREE_BOUGHT,TREE_COLLAPSED,
        COMMON_OPEN,COMMON_VISIBLE,EXCLUSIVE_COLLAPSED,COMMON_COLLAPSED,
        ABILITY_CARDS,ABILITY_OPEN,ABILITY_SELECT,ABILITY_CONNECT,ABILITY_CONNECTED,ABILITY_LOCKED_PORT,
        ABILITY_COLLAPSED,TREE_RETURN,TREE_SCALE_FOCUS,TREE_SCALE_OPEN,TREE_SCALE_AFFIX,TREE_SCALE_RANKS,
        TREE_SCALE_COLLAPSE,TREE_SCALE_CLOSED,ABILITY_SCALE_OPEN,ABILITY_SCALE_SELECT,ABILITY_MOVE,
        ABILITY_MOVED,ABILITY_SCALE_COLLAPSED,TREE_FINAL,TREE_BACK,DONE
    }
    private static Phase phase=Phase.SETUP;
    private static int ticks,totalTicks,pathIndex,affixIndex,cardIndex,panAttempts,originalGuiScale;
    private static double expectedPoints;
    private static float cardX;
    private ExclusiveUISmokeTest() {}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(Boolean.getBoolean("srps.holdPurchaseSmoke"))return;
        if(!Boolean.getBoolean("srps.exclusiveSmoke"))return;
        HoldPurchaseUISmokeTest.advanceInput();
        var mc=Minecraft.getInstance();
        if(++totalTicks>24000 || ++ticks>1600)throw new IllegalStateException("Exclusive UI timeout at "+path()+" / "+phase);
        int minimum=phase==Phase.SETUP?100:phase==Phase.TREE_PROGRESS?12:phase==Phase.TREE_BOUGHT?30:12;
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<minimum)return;
        if(phase==Phase.SETUP) {
            originalGuiScale=mc.options.guiScale().get();mc.options.guiScale().set(2);mc.resizeDisplay();setup();next();return;
        }
        if(!(mc.screen instanceof ModularUIContainerScreen screen))return;
        var targets=targets();
        if(targets.length>0 && !ensureVisible(screen,targets)) {ticks=0;return;}
        System.out.println("Exclusive UI "+path()+" / "+phase+" / affix "+current());
        switch(phase) {
            case TREE_FOCUS -> {
                require(PathData.getLevel(mc.player,path())==40,"Level must be exactly forty");
                require(PathTalentRules.slotCount(40)==2,"Forty did not expose exactly two shared slots");
                require(PathTalentRules.availableAffixes(path()).equals(AffixType.COMMON),"Common library must remain the original eight affixes");
                require(!exclusives().isEmpty(),"Exclusive library empty");tree(screen).focusLevel(40);
            }
            case TREE_OPEN -> click(screen,"tree-exclusive-library");
            case TREE_AFFIX -> {
                for(var affix:exclusives()) {
                    require(affix.owner()==path() && PathTalentRules.requiredLevel(path(),affix)==40,"Exclusive owner or level gate changed");
                    require(element(screen,"tree-affix-"+affix.getSerializedName()).getParent().isDisplayed(),"Exclusive entry missing from expanded library");
                }
                shot("tree-library-scale2");click(screen,"tree-affix-"+current().getSerializedName());
            }
            case TREE_PURCHASE -> {
                require(element(screen,treeBuy(current(),0)).isActive(),"First exclusive tier unavailable at forty");
                require(element(screen,treeBuy(current(),current().maxLevel()-1)).getParent().isDisplayed(),"Highest exclusive tier unreachable");
                shot("tree-"+current().getSerializedName()+"-ranks-scale2");
                double cost=0;for(int tier=0;tier<=purchaseTier();tier++)cost+=PathTalentRules.price(path(),current(),tier);
                expectedPoints-=cost;HoldPurchaseUISmokeTest.press(screen,treeBuy(current(),purchaseTier()));
            }
            case TREE_PROGRESS -> {
                require(PathDetectorTalents.unlockedTier(mc.player,path(),current())<0,"Purchase completed before three-second channel");
                double cost=0;for(int tier=0;tier<=purchaseTier();tier++)cost+=PathTalentRules.price(path(),current(),tier);
                require(points()==expectedPoints+cost,"Pending channel deducted points early");
                var value=element(screen,treeBuy(current(),purchaseTier())).getChildren().stream()
                    .filter(child -> child instanceof BindableValue<?>).map(child -> (BindableValue<?>)child).findFirst().orElseThrow();
                require(value.getValue() instanceof Integer progress && progress>0 && progress<1000,"Intermediate channel progress was not synchronized: "+value.getValue());
                shot("tree-"+current().getSerializedName()+"-purchase-progress");
            }
            case TREE_BOUGHT -> {
                HoldPurchaseUISmokeTest.release();
                require(points()==expectedPoints && PathDetectorTalents.unlockedTier(mc.player,path(),current())==purchaseTier(),"Real cumulative tree purchase failed or charged wrong price");
                for(int tier=0;tier<=purchaseTier();tier++)require(!element(screen,treeBuy(current(),tier)).isActive(),"Bulk purchase did not unlock lower tier "+tier);
                require(!element(screen,treeBuy(current(),0)).isActive(),"Owned tier can be purchased twice");rightClick(screen);
            }
            case TREE_COLLAPSED -> {
                require(!element(screen,treeBuy(current(),0)).getParent().isDisplayed(),"Right-click did not collapse exclusive ranks");
                if(++affixIndex<exclusives().size()) {go(Phase.TREE_AFFIX);return;}
            }
            case COMMON_OPEN -> click(screen,"tree-common-library");
            case COMMON_VISIBLE -> {
                require(PathTalentRules.availableAffixes(path()).size()==8,"Exclusive entries leaked into common library");
                for(var affix:AffixType.COMMON)require(element(screen,"tree-affix-"+affix.getSerializedName()).getParent().isDisplayed(),"Common entry missing");
                shot("tree-both-libraries-scale2");rightClick(screen);
            }
            case EXCLUSIVE_COLLAPSED -> {
                require(!element(screen,"tree-affix-"+primary().getSerializedName()).getParent().isDisplayed(),"Exclusive library did not collapse before common library");
                require(element(screen,"tree-affix-speed").getParent().isDisplayed(),"Collapsing exclusive library also hid common library");rightClick(screen);
            }
            case COMMON_COLLAPSED -> {
                require(!element(screen,"tree-affix-speed").getParent().isDisplayed(),"Common library did not collapse");click(screen,"skill-tree-ability-editor");
            }
            case ABILITY_CARDS -> {
                for(var affix:PathTalentRules.configurableAffixes(path()))element(screen,"affix-card-"+affix.getSerializedName());
                for(int i=0;i<5;i++)element(screen,"ability-port-"+i);
                require(element(screen,"affix-card-"+exclusives().get(cardIndex).getSerializedName()).isDisplayed(),"Exclusive ability card missing");
                if(++cardIndex<exclusives().size()) {ticks=0;panAttempts=0;return;}
                shot("ability-cards-scale2");
            }
            case ABILITY_OPEN -> click(screen,"affix-toggle-"+primary().getSerializedName());
            case ABILITY_SELECT -> {
                require(element(screen,"affix-tier-"+primary().getSerializedName()+"-0").isActive(),"Tree unlock did not reach ability editor");
                if(primary().maxLevel()>1)require(element(screen,"affix-tier-"+primary().getSerializedName()+"-"+(primary().maxLevel()-1)).isActive()
                    ==(PathDetectorTalents.unlockedTier(mc.player,path(),primary())>=primary().maxLevel()-1),"Top tier selection disagrees with cumulative unlock");
                shot("ability-long-card-scale2");click(screen,"affix-tier-"+primary().getSerializedName()+"-0");
            }
            case ABILITY_CONNECT -> drag(screen,center(screen,element(screen,"ability-port-1")),center(screen,element(screen,"affix-input-"+primary().getSerializedName())),0);
            case ABILITY_CONNECTED -> {
                assertSlots();shot("ability-connected-scale2");
                click(screen,"ability-port-2");click(screen,"affix-input-"+primary().getSerializedName());
            }
            case ABILITY_LOCKED_PORT -> {
                assertSlots();require(PathDetectorTalents.slot(mc.player,path(),2).isEmpty(),"Exclusive connection bypassed level sixty slot gate");rightClick(screen);
            }
            case ABILITY_COLLAPSED -> {
                require(!element(screen,"affix-options-"+primary().getSerializedName()).isDisplayed(),"Right-click did not collapse ability options");click(screen,"ability-skill-tree");
            }
            case TREE_RETURN -> {
                assertSlots();tree(screen).focusLevel(40);mc.options.guiScale().set(3);mc.resizeDisplay();
            }
            case TREE_SCALE_FOCUS -> tree(screen).focusLevel(40);
            case TREE_SCALE_OPEN -> click(screen,"tree-exclusive-library");
            case TREE_SCALE_AFFIX -> click(screen,"tree-affix-"+primary().getSerializedName());
            case TREE_SCALE_RANKS -> {
                require(!element(screen,treeBuy(primary(),0)).isActive(),"Returning to tree lost purchased tier");
                shot("tree-ranks-scale3");rightClick(screen);
            }
            case TREE_SCALE_COLLAPSE -> {
                require(!element(screen,treeBuy(primary(),0)).getParent().isDisplayed(),"Scale-three right-click failed to collapse ranks");rightClick(screen);
            }
            case TREE_SCALE_CLOSED -> {
                require(!element(screen,"tree-affix-"+primary().getSerializedName()).getParent().isDisplayed(),"Scale-three exclusive library did not collapse");click(screen,"skill-tree-ability-editor");
            }
            case ABILITY_SCALE_OPEN -> {assertSlots();click(screen,"affix-toggle-"+primary().getSerializedName());}
            case ABILITY_SCALE_SELECT -> {
                shot("ability-long-card-scale3");click(screen,"affix-tier-"+primary().getSerializedName()+"-0");
            }
            case ABILITY_MOVE -> {
                cardX=element(screen,"affix-card-"+primary().getSerializedName()).getLayoutX();
                var from=center(screen,element(screen,"affix-header-"+primary().getSerializedName()));drag(screen,from,new Vector2f(from).add(18,12),0);
            }
            case ABILITY_MOVED -> {
                require(Math.abs(element(screen,"affix-card-"+primary().getSerializedName()).getLayoutX()-cardX)>1,"Exclusive card title could not be dragged");
                assertSlots();shot("ability-connected-scale3");rightClick(screen);
            }
            case ABILITY_SCALE_COLLAPSED -> {
                require(!element(screen,"affix-options-"+primary().getSerializedName()).isDisplayed(),"Scale-three ability collapse failed");click(screen,"ability-skill-tree");
            }
            case TREE_FINAL -> {assertSlots();tree(screen).focusLevel(40);}
            case TREE_BACK -> {shot("tree-returned-scale3");rightClick(screen);}
            case DONE -> {
                element(screen,"path-page-"+path().getSerializedName());require(points()==expectedPoints,"Navigation changed point balance");
                if(++pathIndex<PATHS.size()) {
                    affixIndex=0;cardIndex=0;mc.options.guiScale().set(2);mc.resizeDisplay();setup();go(Phase.TREE_FOCUS);return;
                }
                mc.options.guiScale().set(originalGuiScale);mc.resizeDisplay();
                System.out.println("Exclusive UI smoke completed: seven paths at forty; every exclusive entry purchased; eight common affixes; shared two-slot validation; real wire dragging; right-click collapse; long tiers and cards at GUI scales two and three.");
                mc.stop();return;
            }
            default -> throw new IllegalStateException("Unexpected exclusive UI phase "+phase);
        }
        next();
    }
    private static void next() {go(Phase.values()[phase.ordinal()+1]);}
    static void resetPan() {panAttempts=0;}
    private static void go(Phase target) {phase=target;ticks=0;panAttempts=0;}
    private static PathType path() {return PATHS.get(Math.min(pathIndex,PATHS.size()-1));}
    private static List<AffixType> exclusives() {return PathTalentRules.exclusiveAffixes(path());}
    private static AffixType current() {return exclusives().get(Math.min(affixIndex,exclusives().size()-1));}
    private static int purchaseTier() {return current()==AffixType.ARMOR_BURST?9:0;}
    private static AffixType primary() {return exclusives().stream().max(Comparator.comparingInt(AffixType::maxLevel)).orElseThrow();}
    private static double points() {return PathData.getPathExp(Minecraft.getInstance().player,path());}
    private static String treeBuy(AffixType affix,int tier) {return "tree-buy-"+affix.getSerializedName()+"-"+tier;}
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException("Exclusive UI "+path()+" / "+phase+": "+message);}
    private static void assertSlots() {
        var player=Minecraft.getInstance().player;var base=PathDetectorTalents.slot(player,path(),0);var exclusive=PathDetectorTalents.slot(player,path(),1);
        require(base.affix()==PathTalentRules.baseAffix(path()) && base.tier()==0,"Exclusive installation replaced existing shared slot zero");
        require(exclusive.affix()==primary() && exclusive.tier()==0,"Exclusive wire did not install purchased tier into shared slot one");
        require(PathData.getLevel(player,path())==40 && PathTalentRules.slotCount(40)==2,"Exclusive library created additional slots");
    }
    private static void setup() {
        expectedPoints=10000;var selectedPath=path();
        server(player -> {
            player.setData(SrpsPathData.TALENTS,PathTalentLoadout.EMPTY);player.setData(SrpsPathData.TALENT_DURATIONS,PathTalentDurations.EMPTY);
            PathRewards.unlock(player,selectedPath);PathData.setLevel(player,selectedPath,40);PathData.setPathExp(player,selectedPath,10000);
            MainPathManager.select(player,selectedPath);player.removeAllEffects();player.setHealth(player.getMaxHealth());player.getFoodData().setFoodLevel(20);
            PathDetectorTalents.install(player,selectedPath,0,PathTalentRules.baseAffix(selectedPath),0);PathSkillTreeMenu.open(player,selectedPath);
        });
    }
    private static void server(Consumer<ServerPlayer> action) {
        var mc=Minecraft.getInstance();var id=mc.player.getUUID();
        mc.getSingleplayerServer().execute(() -> action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(id)));
    }
    static UIElement element(ModularUIContainerScreen screen,String id) {
        return screen.getMenu().getModularUI().select("#"+id).findFirst().orElseThrow(() -> new IllegalStateException("Missing exclusive UI element "+id));
    }
    private static PathTreeCanvas tree(ModularUIContainerScreen screen) {return (PathTreeCanvas)element(screen,"path-tree-canvas");}
    private static GraphView canvas(ModularUIContainerScreen screen) {
        return screen.getMenu().getModularUI().select("#ability-canvas").findFirst().map(e -> (GraphView)e).orElseGet(() -> tree(screen));
    }
    private static String[] targets() {
        return switch(phase) {
            case TREE_OPEN,TREE_SCALE_OPEN -> new String[]{"tree-exclusive-library"};
            case TREE_AFFIX -> new String[]{"tree-affix-"+current().getSerializedName()};
            case TREE_PURCHASE -> new String[]{treeBuy(current(),0),treeBuy(current(),current().maxLevel()-1)};
            case COMMON_OPEN -> new String[]{"tree-common-library"};
            case COMMON_VISIBLE -> AffixType.COMMON.stream().map(affix -> "tree-affix-"+affix.getSerializedName()).toArray(String[]::new);
            case ABILITY_CARDS -> new String[]{"affix-header-"+exclusives().get(cardIndex).getSerializedName()};
            case ABILITY_OPEN,ABILITY_SCALE_OPEN -> new String[]{"affix-toggle-"+primary().getSerializedName()};
            case ABILITY_SELECT,ABILITY_SCALE_SELECT -> new String[]{"affix-tier-"+primary().getSerializedName()+"-0","affix-tier-"+primary().getSerializedName()+"-"+(primary().maxLevel()-1)};
            case ABILITY_CONNECT -> new String[]{"ability-port-1","affix-input-"+primary().getSerializedName()};
            case ABILITY_CONNECTED -> new String[]{"ability-port-2","affix-input-"+primary().getSerializedName()};
            case TREE_SCALE_AFFIX -> new String[]{"tree-affix-"+primary().getSerializedName()};
            case TREE_SCALE_RANKS -> new String[]{treeBuy(primary(),0),treeBuy(primary(),primary().maxLevel()-1)};
            case ABILITY_MOVE -> new String[]{"affix-header-"+primary().getSerializedName()};
            default -> new String[0];
        };
    }
    static boolean ensureVisible(ModularUIContainerScreen screen,String[] ids) {
        var topLeft=canvasPoint(screen,0,0);var bottomRight=canvasPoint(screen,1,1);
        float left=topLeft.x+14,top=topLeft.y+14,right=bottomRight.x-14,bottom=bottomRight.y-14;
        float minX=Float.MAX_VALUE,minY=Float.MAX_VALUE,maxX=-Float.MAX_VALUE,maxY=-Float.MAX_VALUE;
        for(var id:ids) {
            var point=center(screen,element(screen,id));minX=Math.min(minX,point.x);maxX=Math.max(maxX,point.x);minY=Math.min(minY,point.y);maxY=Math.max(maxY,point.y);
        }
        if(minX>=left && maxX<=right && minY>=top && maxY<=bottom)return true;
        require(++panAttempts<=60,"Cannot bring "+java.util.Arrays.toString(ids)+" into canvas");
        var canvas=canvas(screen);float minimum=canvas instanceof PathTreeCanvas?.4f:.35f;
        if((maxX-minX>right-left || maxY-minY>bottom-top) && canvas.getScale()>minimum+.001f) {
            var point=canvasPoint(screen,.9f,.85f);hover(screen,point);screen.mouseScrolled(point.x,point.y,0,-1);return false;
        }
        float dx=minX<left?left-minX:maxX>right?right-maxX:0,dy=minY<top?top-minY:maxY>bottom?bottom-maxY:0;
        dx=Math.clamp(dx,-50,50);dy=Math.clamp(dy,-50,50);
        var from=canvasPoint(screen,.5f,.5f);drag(screen,from,new Vector2f(from).add(dx,dy),2);return false;
    }
    private static Vector2f rendered(ModularUIContainerScreen screen,Vector2f local) {
        var point=screen.getMenu().getModularUI().getLastDrawPose().transformPosition(new Vector3f(local.x,local.y,0));return new Vector2f(point.x,point.y);
    }
    static Vector2f center(ModularUIContainerScreen screen,UIElement element) {
        return rendered(screen,element.localToWorld(new Vector2f(element.getPositionX()+element.getSizeWidth()/2,element.getPositionY()+element.getSizeHeight()/2)));
    }
    private static Vector2f canvasPoint(ModularUIContainerScreen screen,float x,float y) {
        var canvas=canvas(screen);return rendered(screen,canvas.localToWorld(new Vector2f(canvas.getContentX()+canvas.getContentWidth()*x,canvas.getContentY()+canvas.getContentHeight()*y)));
    }
    static void hover(ModularUIContainerScreen screen,Vector2f point) {
        var ui=screen.getMenu().getModularUI();var local=new Matrix4f(ui.getLastDrawPose()).invert().transformPosition(new Vector3f(point.x,point.y,0));
        screen.mouseMoved(point.x,point.y);ui.refreshHoveredElement(local.x,local.y);
    }
    static void click(ModularUIContainerScreen screen,String id) {
        var point=center(screen,element(screen,id));hover(screen,point);screen.mouseClicked(point.x,point.y,0);screen.mouseReleased(point.x,point.y,0);
    }
    private static void drag(ModularUIContainerScreen screen,Vector2f from,Vector2f to,int button) {
        hover(screen,from);screen.mouseClicked(from.x,from.y,button);var previous=new Vector2f(from);
        for(int i=1;i<=8;i++) {
            var point=new Vector2f(from).lerp(to,i/8f);hover(screen,point);screen.mouseDragged(point.x,point.y,button,point.x-previous.x,point.y-previous.y);previous=point;
        }
        hover(screen,to);screen.mouseReleased(to.x,to.y,button);
    }
    private static void rightClick(ModularUIContainerScreen screen) {
        var point=canvasPoint(screen,.95f,.9f);
        var event=new net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Pre(screen,point.x,point.y,1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);require(event.isCanceled(),"Right-click was not handled");
    }
    private static void shot(String name) {
        var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"exclusive-"+path().getSerializedName()+"-"+name+".png",mc.getMainRenderTarget(),message -> {});
    }
}

