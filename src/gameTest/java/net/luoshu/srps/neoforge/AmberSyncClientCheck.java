package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import java.util.*;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.content.AmberCrystalNode;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class AmberSyncClientCheck {
    private static final String WORLD="srps-amber-sync-normal";
    private static int stage=-2,ticks;
    private static volatile Throwable failure;
    private static volatile ServerPlayer caster;
    private static volatile PathAbilityDesign.Graph expected;
    private static volatile boolean grown,expired;
    private static long triggered=-1;
    private static long deadlineStart=-1;
    private static volatile boolean deadlineFinished;
    private static net.minecraft.world.entity.decoration.ArmorStand living;
    private static BlockPos center;
    private static List<AmberCrystalBlockEntity> originals=List.of();
    private static void require(boolean value,String message) {if(!value)throw new IllegalStateException(message);}
    private static void server(java.util.function.Consumer<ServerPlayer> action) {
        var mc=Minecraft.getInstance();var id=mc.player.getUUID();
        mc.getSingleplayerServer().execute(() -> {try {action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(id));}catch(Throwable error){failure=error;}});
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.amberSyncClientCheck"))return;
        var mc=Minecraft.getInstance();
        if(failure!=null)throw new IllegalStateException("amber_sync_client_failed",failure);
        if(++ticks>2400)throw new IllegalStateException("amber_sync_client_timeout:"+stage);
        if(stage==-2 && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen) {
            mc.options.pauseOnLostFocus=false;mc.options.guiScale().set(2);mc.options.renderDistance().set(8);
            stage=-1;ticks=0;
            if(java.nio.file.Files.exists(mc.gameDirectory.toPath().resolve("saves/"+WORLD+"/level.dat")))
                mc.createWorldOpenFlows().openWorld(WORLD,() -> {throw new IllegalStateException("amber_normal_world_open_failed");});
            else mc.createWorldOpenFlows().createFreshLevel(WORLD,new net.minecraft.world.level.LevelSettings(WORLD,GameType.CREATIVE,false,
                net.minecraft.world.Difficulty.NORMAL,true,new net.minecraft.world.level.GameRules(),net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
                new net.minecraft.world.level.levelgen.WorldOptions(123456789L,true,false),net.minecraft.world.level.levelgen.presets.WorldPresets::createNormalWorldDimensions,mc.screen);
            return;
        }
        if(mc.player==null || mc.getSingleplayerServer()==null)return;
        if(stage==-1 && ticks>100) {
            stage=0;ticks=0;
            server(player -> {
                var level=player.serverLevel();require(level.getChunkSource().getGenerator() instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator,"requires_normal_world");
                var spawn=level.getSharedSpawnPos();int y=level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,spawn.getX(),spawn.getZ())+12;
                player.teleportTo(spawn.getX()+.5,y,spawn.getZ()+.5);player.setYRot(0);player.setXRot(0);
                player.setGameMode(GameType.CREATIVE);player.getAbilities().flying=true;player.onUpdateAbilities();
                PathRewards.unlock(player,SrpsPaths.PRESERVATION);PathData.setLevel(player,SrpsPaths.PRESERVATION,20);MainPathManager.select(player,SrpsPaths.PRESERVATION);
                var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
                PathAbilityCircuits.applyPreset(player,SrpsPaths.PRESERVATION,PathAbilityDesign.Graph.EMPTY,rules);
                var create=new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,100,40).withActionTier(1);
                create=((AmberCrystalNode)create.kind().definition()).withShape(create,true);
                var growth=new PathAbilityDesign.Node("growth",SrpsAbilityNodes.AMBER_GROWTH,360,40).withActionTier(2);
                PathAbilityCircuits.add(player,SrpsPaths.PRESERVATION,create);
                require(PathAbilityCircuits.canConnect(player,SrpsPaths.PRESERVATION,"root.0",create),"server_can_connect_shell");
                PathAbilityCircuits.connectConfigured(player,SrpsPaths.PRESERVATION,"root.0","create",create);
                PathAbilityCircuits.add(player,SrpsPaths.PRESERVATION,growth);
                PathAbilityCircuits.add(player,SrpsPaths.PRESERVATION,new PathAbilityDesign.Node("third",SrpsAbilityNodes.COUNT,360,150,0));
                PathAbilityCircuits.add(player,SrpsPaths.PRESERVATION,new PathAbilityDesign.Node("after",SrpsAbilityNodes.TRANSFIGURE,470,150));
                PathAbilityCircuits.connect(player,SrpsPaths.PRESERVATION,"growth","third");
                PathAbilityCircuits.connect(player,SrpsPaths.PRESERVATION,"third","after");
                expected=PathAbilityCircuits.graph(player,SrpsPaths.PRESERVATION);caster=player;
                PathMenu.open(player,SrpsPaths.PRESERVATION);
            });return;
        }
        if(stage==0 && expected!=null && ticks>50 && mc.screen instanceof ModularUIContainerScreen screen) {
            require(PathAbilityCircuits.graph(mc.player,SrpsPaths.PRESERVATION).equals(expected),"client_attachment_matches_shell_graph");
            require(screen.getMenu().getModularUI().getElementById("paths-shell")!=null,"overview_initial_sync");
            server(player -> PathAbilityMenu.open(player,SrpsPaths.PRESERVATION));stage=1;ticks=0;return;
        }
        if(stage==1 && ticks>40 && mc.screen instanceof ModularUIContainerScreen screen && screen.getMenu().getModularUI().getElementById("graph-out-create")!=null) {
            var growth=PathAbilityCircuits.graph(mc.player,SrpsPaths.PRESERVATION).nodes().stream().filter(n -> n.id().equals("growth")).findFirst().orElseThrow();
            require(PathAbilityCircuits.canConnect(mc.player,SrpsPaths.PRESERVATION,"create",growth),"client_can_connect_growth");
            if(!UiTestInteractions.ensureVisible(screen,new String[]{"graph-out-create","graph-in-growth"}))return;
            UiTestInteractions.click(screen,"graph-out-create");UiTestInteractions.click(screen,"graph-in-growth");stage=2;ticks=0;return;
        }
        if(stage==2 && ticks>10 && mc.screen instanceof ModularUIContainerScreen screen) {
            UiTestInteractions.click(screen,"graph-connection-confirm");stage=3;ticks=0;return;
        }
        if(stage==3 && ticks>30 && PathAbilityCircuits.graph(mc.player,SrpsPaths.PRESERVATION).edges().contains(new PathAbilityDesign.Edge("create","growth"))) {
            Screenshot.grab(mc.gameDirectory,"amber-connected.png",mc.getMainRenderTarget(),message -> {});
            server(player -> {
                require(PathAbilityCircuits.graph(player,SrpsPaths.PRESERVATION).edges().size()==4,"server_received_ui_connection");
                player.closeContainer();player.setYRot(0);player.setXRot(0);center=player.blockPosition().south(3);
                triggered=player.level().getGameTime();PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
                originals=crystals();require(originals.size()==1,"shell_trigger_created_seed");
                player.teleportTo(player.getX(),player.getY()+1,player.getZ()-6);
            });stage=4;ticks=0;return;
        }
        if(stage==4 && grown) {
            Screenshot.grab(mc.gameDirectory,"amber-grown.png",mc.getMainRenderTarget(),message -> {});stage=5;ticks=0;return;
        }
        if(stage==5 && expired) {
            System.out.println("amber_sync_client_passed_normal_world_sphere_attachment_overview_editor_ui_connection_growth_62_downstream_expiry");stage=6;ticks=0;
            server(player -> {
                triggered=-1;center=new BlockPos(player.blockPosition().getX(),150,player.blockPosition().getZ()+13);
                player.teleportTo(center.getX()+.5,center.getY(),center.getZ()-13+.5);
                var seed=net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals.create(player,center.getCenter(),new PathShapeParameter(PathShapeParameter.Form.SHELL,net.minecraft.core.Direction.NORTH),1,1).getFirst();
                living=new net.minecraft.world.entity.decoration.ArmorStand(player.level(),center.getX()+1.5,center.getY(),center.getZ()+.5);living.setNoGravity(true);living.setInvulnerable(true);player.serverLevel().addFreshEntity(living);
                deadlineStart=player.level().getGameTime();
                require(net.luoshu.srps.neoforge.system.path.preservation.AmberCrystals.startGrowth(player,List.of(seed.id),10).size()==1,"normal_world_five_waves_scheduled");
            });
        }
        if(stage==6 && deadlineFinished) {
            System.out.println("amber_deadline_client_passed_normal_world_five_waves_in_one_second_ignores_living_expiry_unchanged");stage=7;mc.stop();
        }
    }
    private static List<AmberCrystalBlockEntity> crystals() {
        var result=new ArrayList<AmberCrystalBlockEntity>();
        for(var pos:BlockPos.betweenClosed(center.offset(-14,-14,-14),center.offset(14,14,14)))
            if(caster.level().getBlockEntity(pos) instanceof AmberCrystalBlockEntity crystal && caster.getUUID().equals(crystal.owner))result.add(crystal);
        return result;
    }
    private static List<net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity> entities() {
        return caster.serverLevel().getEntitiesOfClass(net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity.class,new net.minecraft.world.phys.AABB(center).inflate(12),
            e -> e.blockData!=null && e.blockData.hasUUID("owner") && e.blockData.getUUID("owner").equals(caster.getUUID()));
    }
    @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST) public static void serverTick(ServerTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.amberSyncClientCheck") || caster==null)return;
        try {
            if(deadlineStart>=0) {
                long elapsed=caster.level().getGameTime()-deadlineStart;
                if(elapsed==1)require(caster.level().getBlockState(center.east()).is(SrpsBlocks.AMBER_CRYSTAL.get()),"normal_world_growth_ignores_living_overlap");
                if(elapsed==19) {
                    var all=crystals();require(all.size()>200 && all.stream().allMatch(c -> c.algorithm.getInt("layer")==5 && c.growth.getInt("waves")==0 && !c.growth.getBoolean("pending") && c.expires>caster.level().getGameTime()),"normal_world_all_five_waves_finish_before_expiry");
                }
                if(elapsed==21) {require(crystals().isEmpty() && living.isAlive(),"normal_world_expiry_and_living_preserved");living.discard();deadlineFinished=true;}
                return;
            }
            if(triggered<0)return;
            long elapsed=caster.level().getGameTime()-triggered;
            if(elapsed==12) {
                var all=entities();require(all.size()==62 && crystals().isEmpty(),"sphere_third_execution_transfigures_new_batch:"+all.size());
                require(all.stream().allMatch(c -> c.blockData.getCompound("algorithm").getInt("layer")==2 && c.blockData.getCompound("growth").getInt("waves")==0),"sphere_wave_algorithm");
                all.forEach(e -> {e.setNoGravity(true);e.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);});
                require(originals.stream().allMatch(AmberCrystalBlockEntity::isRemoved),"old_shape_removed");grown=true;
            }
            if(elapsed==65) {require(crystals().isEmpty() && entities().isEmpty(),"sphere_expiry");expired=true;}
        } catch(Throwable error) {failure=error;}
    }
}
