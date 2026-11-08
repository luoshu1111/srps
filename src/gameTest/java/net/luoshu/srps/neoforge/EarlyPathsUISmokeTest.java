package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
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
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector2f;
import org.joml.Vector3f;

// 验收五种新命途的真实购买连线与隔墙多目标追猎画面。
@EventBusSubscriber(modid=SrpsNeoForge.MOD_ID,value=Dist.CLIENT)
public final class EarlyPathsUISmokeTest {
    private static final List<PathType> PATHS=List.of(PathType.HUNT,PathType.ABUNDANCE,PathType.DESTRUCTION,PathType.PROPAGATION,PathType.VORACITY);
    private static int stage,ticks,pathIndex,panAttempts;
    private static volatile boolean hudReady;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(Boolean.getBoolean("srps.holdPurchaseSmoke"))return;
        if(Boolean.getBoolean("srps.exclusiveSmoke"))return;
        if(!Boolean.getBoolean("srps.earlyPathsSmoke"))return;
        var mc=Minecraft.getInstance();
        if(++ticks>1800)throw new IllegalStateException("Early paths UI timeout at "+stage+" / "+path());
        if(mc.player==null || mc.getSingleplayerServer()==null || ticks<(stage==0?100:stage==4 || stage==7 && specialties().size()==2?80:25))return;
        if(stage==0) {setup();next();return;}
        if(stage==20) {
            if(!hudReady || mc.screen!=null || mc.player.getData(SrpsPathData.HUNT_MARKS).targets().size()<2)return;
            require(PathData.getLevel(mc.player,PathType.HUNT)>=10,"Hunt HUD level not synchronized");
            shot("hunt-markers-start");next();return;
        }
        if(stage==21) {
            require(mc.screen==null && mc.player.getData(SrpsPathData.HUNT_MARKS).targets().size()>=2,"Multiple hunt markers vanished before capture");
            shot("hunt-markers-through-wall");
            System.out.println("Early paths UI smoke completed: five paths, dual specialties, real purchases and installation, two-way navigation and multi-target occluded hunt HUD.");
            mc.stop();return;
        }
        if(!(mc.screen instanceof ModularUIContainerScreen screen))return;
        String target=switch(stage) {
            case 2 -> "tree-specialty-affix";
            case 3 -> "tree-buy-"+primary().getSerializedName()+"-1";
            case 5 -> specialties().size()==2?"tree-specialty-affix-"+specialties().get(1).getSerializedName():null;
            case 6 -> "tree-buy-"+specialties().get(1).getSerializedName()+"-1";
            default -> null;
        };
        if(target!=null && !ensureVisible(screen,target)) {ticks=0;return;}
        System.out.println("Early paths UI stage "+stage+" path "+path());
        switch(stage) {
            case 1 -> canvas(screen).focusLevel(20);
            case 2 -> {
                for(int i=0;i<specialties().size();i++) {
                    var affix=specialties().get(i);
                    element(screen,i==0?"tree-specialty-affix":"tree-specialty-affix-"+affix.getSerializedName());
                    require(PathDetectorTalents.unlockedTier(mc.player,path(),affix)==0,"Specialty base tier is not free");
                }
                shot("tree-specialties");click(screen,"tree-specialty-affix");
            }
            case 3 -> click(screen,"tree-buy-"+primary().getSerializedName()+"-1");
            case 4 -> {
                require(points()==990 && PathDetectorTalents.unlockedTier(mc.player,path(),primary())==1,"First specialty purchase failed");
                rightClick(screen);
            }
            case 5 -> {
                if(specialties().size()==1) {stage=7;ticks=0;return;}
                click(screen,"tree-specialty-affix-"+specialties().get(1).getSerializedName());
            }
            case 6 -> click(screen,"tree-buy-"+specialties().get(1).getSerializedName()+"-1");
            case 7 -> {
                require(points()==1000-10*specialties().size(),"Dual specialties did not share expected purchase records");
                shot("tree-purchased");click(screen,"skill-tree-ability-editor");
            }
            case 8 -> {element(screen,"ability-shell");click(screen,"affix-toggle-"+primary().getSerializedName());}
            case 9 -> {
                click(screen,"affix-tier-"+primary().getSerializedName()+"-1");
                click(screen,"ability-port-0");click(screen,"affix-input-"+primary().getSerializedName());
            }
            case 10 -> {
                var slot=PathDetectorTalents.slot(mc.player,path(),0);
                require(slot.affix()==primary() && slot.tier()==1,"Real editor clicks failed to install purchased specialty");
                require(PathTalentRules.slotCount(PathData.getLevel(mc.player,path()))==1,"Dual specialty incorrectly added a slot");
                shot("ability-connected");click(screen,"ability-skill-tree");
            }
            case 11 -> {
                element(screen,"skill-tree-shell");
                require(PathDetectorTalents.slot(mc.player,path(),0).tier()==1,"Navigation lost installed tier");
                shot("tree-returned");
                if(++pathIndex<PATHS.size()) {setup();stage=1;ticks=0;panAttempts=0;return;}
                pathIndex=0;mc.options.hideGui=false;mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                mc.player.closeContainer();setupHuntScene();stage=20;ticks=0;return;
            }
        }
        next();
    }
    private static void next() {stage++;ticks=0;panAttempts=0;}
    private static PathType path() {return PATHS.get(pathIndex);}
    private static List<AffixType> specialties() {return PathTalentRules.specialtyAffixes(path());}
    private static AffixType primary() {return specialties().getFirst();}
    private static double points() {return PathData.getPathExp(Minecraft.getInstance().player,path());}
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException("Early paths stage "+stage+": "+message);}
    private static void setup() {
        var path=path();server(p -> {
            p.setData(SrpsPathData.TALENTS,PathTalentLoadout.EMPTY);p.setData(SrpsPathData.TALENT_DURATIONS,PathTalentDurations.EMPTY);
            PathRewards.unlock(p,path);PathData.setLevel(p,path,30);PathData.setPathExp(p,path,1000);MainPathManager.select(p,path);
            p.removeAllEffects();p.setHealth(p.getMaxHealth());p.getFoodData().setFoodLevel(20);PathSkillTreeMenu.open(p,path);
        });
    }
    private static void setupHuntScene() {
        server(p -> {
            PathRewards.unlock(p,PathType.HUNT);PathData.setLevel(p,PathType.HUNT,20);MainPathManager.select(p,PathType.HUNT);
            p.setData(SrpsPathData.TALENTS,PathTalentLoadout.EMPTY);p.removeAllEffects();p.setHealth(p.getMaxHealth());
            var world=p.serverLevel();world.setDayTime(1000);world.setWeatherParameters(6000,0,false,false);
            int x=p.blockPosition().getX(),y=p.blockPosition().getY(),z=p.blockPosition().getZ();
            for(int dx=-5;dx<=5;dx++)for(int dz=-1;dz<=10;dz++) {
                world.setBlockAndUpdate(new BlockPos(x+dx,y-1,z+dz),Blocks.STONE.defaultBlockState());
                for(int dy=0;dy<5;dy++)world.setBlockAndUpdate(new BlockPos(x+dx,y+dy,z+dz),Blocks.AIR.defaultBlockState());
            }
            p.connection.teleport(x+.5,y,z+.5,0,0);
            for(int side:new int[]{-1,1}) {
                var pig=EntityType.PIG.create(world);require(pig!=null,"Could not spawn marker target");
                pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(10000);pig.setHealth(10000);pig.setNoAi(true);pig.setPersistenceRequired();
                double px=x+.5+side*2.5,pz=z+8.5;pig.setPos(px,y,pz);world.addFreshEntity(pig);
                for(int hit=0;hit<3;hit++) {pig.invulnerableTime=0;pig.hurt(p.damageSources().playerAttack(p),1);}
                pig.setPos(px,y,pz);pig.setDeltaMovement(0,0,0);
            }
            for(int dx=1;dx<=4;dx++)for(int dy=0;dy<4;dy++)world.setBlockAndUpdate(new BlockPos(x+dx,y+dy,z+4),Blocks.STONE_BRICKS.defaultBlockState());
            p.closeContainer();hudReady=true;
        });
    }
    private static void server(Consumer<ServerPlayer> action) {
        var mc=Minecraft.getInstance();var id=mc.player.getUUID();
        mc.getSingleplayerServer().execute(() -> action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(id)));
    }
    private static UIElement element(ModularUIContainerScreen screen,String id) {return screen.getMenu().getModularUI().select("#"+id).findFirst().orElseThrow();}
    private static PathTreeCanvas canvas(ModularUIContainerScreen screen) {return (PathTreeCanvas)element(screen,"path-tree-canvas");}
    private static boolean ensureVisible(ModularUIContainerScreen screen,String id) {
        var target=element(screen,id);var canvas=canvas(screen);var ui=screen.getMenu().getModularUI();
        var center=target.localToWorld(new Vector2f(target.getPositionX()+9,target.getPositionY()+9));
        float left=canvas.getContentX()+12,top=canvas.getContentY()+12,right=left+canvas.getContentWidth()-24,bottom=top+canvas.getContentHeight()-24;
        if(center.x>=left-.5f && center.x<=right+.5f && center.y>=top-.5f && center.y<=bottom+.5f)return true;
        require(++panAttempts<=20,"Cannot pan to specialty node "+id);
        float dx=center.x<left?left-center.x:center.x>right?right-center.x:0,dy=center.y<top?top-center.y:center.y>bottom?bottom-center.y:0;
        dx=Math.clamp(dx,-50,50);dy=Math.clamp(dy,-50,50);float x=(left+right)/2,y=(top+bottom)/2;
        var from=ui.getLastDrawPose().transformPosition(new Vector3f(x,y,0));var to=ui.getLastDrawPose().transformPosition(new Vector3f(x+dx,y+dy,0));
        ui.refreshHoveredElement(x,y);screen.mouseClicked(from.x,from.y,2);
        for(int i=1;i<=8;i++) {
            float t=i/8f,px=from.x+(to.x-from.x)*t,py=from.y+(to.y-from.y)*t;
            ui.refreshHoveredElement(x+dx*t,y+dy*t);screen.mouseMoved(px,py);screen.mouseDragged(px,py,2,(to.x-from.x)/8,(to.y-from.y)/8);
        }
        screen.mouseReleased(to.x,to.y,2);return false;
    }
    private static void click(ModularUIContainerScreen screen,String id) {
        var target=element(screen,id);var ui=screen.getMenu().getModularUI();
        var world=target.localToWorld(new Vector2f(target.getPositionX()+target.getSizeWidth()/2,target.getPositionY()+target.getSizeHeight()/2));
        var point=ui.getLastDrawPose().transformPosition(new Vector3f(world.x,world.y,0));
        screen.mouseMoved(point.x,point.y);ui.refreshHoveredElement(world.x,world.y);screen.mouseClicked(point.x,point.y,0);screen.mouseReleased(point.x,point.y,0);
    }
    private static void rightClick(ModularUIContainerScreen screen) {
        var event=new net.neoforged.neoforge.client.event.ScreenEvent.MouseButtonPressed.Pre(screen,10,10,1);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);require(event.isCanceled(),"Right-click did not collapse specialty");
    }
    private static void shot(String name) {var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"early-"+path().getSerializedName()+"-"+name+".png",mc.getMainRenderTarget(),message -> {});}
}
