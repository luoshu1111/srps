package net.luoshu.srps.neoforge;

import java.nio.file.Files;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.skill.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class BoxLandingClientCheck {
    private static final String WORLD="box-landing";
    private static int stage,ticks;
    private static BlockPos source,target;
    private static CompletableFuture<Void> work;

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.boxLandingClient"))return;
        var mc=Minecraft.getInstance();
        if(++ticks>1800)throw new IllegalStateException("box_landing_timeout_"+stage);
        if(stage==0 && (mc.screen instanceof TitleScreen || mc.screen instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen)) {
            mc.options.pauseOnLostFocus=false;
            mc.options.hideGui=true;
            mc.options.renderDistance().set(5);
            stage++;
            if(Files.exists(mc.gameDirectory.toPath().resolve("saves/"+WORLD+"/level.dat")))
                mc.createWorldOpenFlows().openWorld(WORLD,mc::stop);
            else mc.createWorldOpenFlows().createFreshLevel(WORLD,new LevelSettings(WORLD,GameType.CREATIVE,false,
                Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT),
                new WorldOptions(603L,false,false),registry -> registry.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                    .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),mc.screen);
            return;
        }
        if(mc.player==null || mc.getSingleplayerServer()==null || work!=null && !work.isDone())return;
        if(work!=null)work.join();
        var server=mc.getSingleplayerServer();
        var player=server.getPlayerList().getPlayer(mc.player.getUUID());
        if(player==null)return;
        if(stage==1 && ticks>100) {
            work=server.submit(() -> setup(player));
            stage++;ticks=0;
        } else if(stage==2 && ticks>70) {
            screenshot(mc,"idle-before");
            work=server.submit(() -> fire(player,source));
            stage++;ticks=0;
        } else if(stage==3) {
            if(ticks<=82 && ticks%2==0)screenshot(mc,"slow-capture-"+ticks);
            if(ticks==30 && net.luoshu.srps.neoforge.client.BoxLandingGrid.firstPersonScanCamera(mc.player)==null)
                throw new AssertionError("slow_preview_must_survive_in_flight");
            if(ticks==30)work=server.submit(() -> {
                var selection=player.getData(SrpsPathData.CIRCUIT_STATE).selected(SrpsPaths.TRAILBLAZE,0,"box",player.level().dimension());
                if(selection!=null && selection.hasSelection())throw new AssertionError("slow_capture_already_hit");
            });
            if(ticks==90) {
                if(net.luoshu.srps.neoforge.client.BoxLandingGrid.firstPersonScanCamera(mc.player)!=null)
                    throw new AssertionError("confirmed_grid_must_fade");
                screenshot(mc,"idle-captured");
                work=server.submit(() -> aimAt(player,target,true));
                stage++;ticks=0;
            }
        } else if(stage==4 && ticks>=40) {
            screenshot(mc,"idle-aim");
            work=server.submit(() -> fire(player,target));
            stage++;ticks=0;
        } else if(stage==5) {
            if(net.luoshu.srps.neoforge.client.BoxLandingGrid.firstPersonScanCamera(mc.player)!=null)
                throw new AssertionError("move_must_remain_free_of_selection_grid");
            if(ticks<=24 && ticks%2==0)screenshot(mc,"move-"+ticks);
            if(ticks==105) {
                screenshot(mc,"idle-landed");
                work=server.submit(() -> {
                    for(var off:BlockPos.betweenClosed(new BlockPos(-2,0,0),new BlockPos(2,1,1))) {
                        var expected=fixture(off);
                        if(!player.level().isEmptyBlock(source.offset(off)) ||
                            !player.level().getBlockState(target.above().offset(off)).is(expected))
                            throw new AssertionError("irregular_landing_"+off);
                    }
                });
                stage++;ticks=0;
            }
        } else if(stage==6 && ticks>=8)mc.stop();
    }

    private static void fire(ServerPlayer player,BlockPos expected) {
        var hit=ImaginaryEnergyRelease.predictFlight(player).orElseThrow().impact();
        if(!(hit instanceof BlockHitResult block) || !block.getBlockPos().equals(expected))
            throw new AssertionError("test_camera_"+hit);
        ImaginaryEnergyRelease.setHeld(player,true);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
        ImaginaryEnergyRelease.setHeld(player,false);
    }

    private static net.minecraft.world.level.block.Block fixture(BlockPos off) {
        if(off.getY()==1 && (off.getX()>=0 || off.getZ()==0))return Blocks.AIR;
        if(off.getZ()==1 && off.getX()>0)return Blocks.AIR;
        if(off.getX()==2)return Blocks.SMOOTH_STONE_SLAB;
        return Blocks.WAXED_COPPER_BLOCK;
    }

    private static void screenshot(Minecraft mc,String label) {
        Screenshot.grab(mc.gameDirectory,"box-"+label+".png",mc.getMainRenderTarget(),ignored -> {});
    }

    private static void setup(ServerPlayer player) {
        var level=player.serverLevel();
        level.setDayTime(1000);
        target=new BlockPos(8,100,8);source=target.west(10).above(5);
        for(var pos:BlockPos.betweenClosed(target.offset(-13,-4,-13),target.offset(10,8,10)))
            level.setBlockAndUpdate(pos,pos.getY()==target.getY()?Blocks.SMOOTH_STONE.defaultBlockState():Blocks.AIR.defaultBlockState());
        for(var pos:BlockPos.betweenClosed(source.offset(-2,0,0),source.offset(2,1,1)))
            level.setBlockAndUpdate(pos,fixture(pos.subtract(source)).defaultBlockState());
        var range=new PathAbilityDesign.Node("range",SrpsAbilityNodes.BLOCK_RANGE,0,0);
        var box=new PathAbilityDesign.Node("box",SrpsAbilityNodes.BOX_SELECT,0,0);
        ImaginaryEnergyGameTests.configureImpact(player,SrpsPaths.TRAILBLAZE,List.of(range,box),List.of(
            new PathAbilityDesign.Edge("root.0","range"),new PathAbilityDesign.Edge("range","box")));
        player.setData(SrpsPathData.ENERGY_RELEASE_SETTINGS,new EnergyReleaseSettings(12,1,5,0,.16));
        player.getAbilities().flying=true;player.onUpdateAbilities();
        aimAt(player,source,false);
    }

    private static void aimAt(ServerPlayer player,BlockPos pos,boolean ground) {
        var level=player.serverLevel();
        var camera=pos.getCenter().add(3,1.8,-5);
        var point=pos.getCenter().add(0,ground?.5:0,ground?0:-.499);
        var aim=point.subtract(camera.add(0,player.getEyeHeight()-.1,0));
        float yaw=(float)Math.toDegrees(Math.atan2(-aim.x,aim.z));
        float pitch=(float)-Math.toDegrees(Math.atan2(aim.y,aim.horizontalDistance()));
        player.teleportTo(level,camera.x,camera.y,camera.z,yaw,pitch);
    }
}
