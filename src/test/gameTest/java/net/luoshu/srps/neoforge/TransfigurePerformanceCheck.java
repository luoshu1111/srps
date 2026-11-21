package net.luoshu.srps.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.*;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.render.entity.TransfiguredBlockRenderer;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.client.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import com.mojang.authlib.GameProfile;
import java.io.IOException;
import java.nio.file.*;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.system.path.content.BlockRangeNode;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.common.util.*;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class TransfigurePerformanceCheck {
    private static final boolean MEASURE_SETTLED=Boolean.getBoolean("srps.measureSettled");
    private static final int SCALE=Integer.getInteger("srps.transfigureScale",0);
    private static final boolean COMPARE=Boolean.getBoolean("srps.stationaryComparison");
    private static final boolean SNAPSHOTS=Boolean.getBoolean("srps.stationarySnapshots");
    private static boolean stationary() {return COMPARE && (wave==0 || wave>=3);}
    public static boolean referenceGeometry() {return COMPARE && wave==4;}
    private static final boolean SPREAD=COMPARE || Boolean.getBoolean("srps.spreadPerformance");
    private static volatile boolean fullPopulation;
    private static final List<Double> fullFrames=new ArrayList<>(),fullTicks=new ArrayList<>();
    private static int fullMinRendered,visualFrame;
    private static boolean denseSlow;
    private static volatile boolean captureStationary;
    private static final String WORLD=SPREAD?"srps-spread-five":SCALE>0?(SCALE==1000000?"srps-transfigure-million":"srps-transfigure-scale-"+SCALE):Boolean.getBoolean("srps.amberPerformanceCheck")?"srps-amber-stress":"srps-transfigure-normal";
    private static int casts,minRendered,clientPacked;
    private static long rampFrame,worstRampFrame,worstSample,worstFrameEndMillis;
    private static boolean sceneInView;
    private static final List<AABB> scaleCorners=new ArrayList<>(8);
    private static volatile boolean ramp;
    private static int ticks,stage=-2,wave,rendered,peakRendered;
    private static long previous,renderNanos,tickStart;
    private static volatile long startTime=-1;
    private static volatile Throwable failure;
    private static volatile boolean ready,finished;
    private static volatile double triggerMillis;
    private static volatile int expectedCount;
    private static final List<Double> frames=new ArrayList<>(),renderTimes=new ArrayList<>(),serverTimes=new ArrayList<>();
    private static final List<ServerPlayer> casters=new ArrayList<>();
    private static BlockPos origin;
    private static jdk.jfr.Recording recording;
    private static boolean amber() {return Boolean.getBoolean("srps.amberPerformanceCheck");}
    private static volatile int peakEntities,maxLayer;
    private static volatile boolean completedGrowth;
    private static volatile long growthCompleteTick,triggerStartNanos;
    private static volatile double growthCompleteMillis;
    private static boolean enabled() {return Boolean.getBoolean("srps.transfigurePerformanceCheck");}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!enabled())return;
        var mc=Minecraft.getInstance();
        if(failure!=null)throw new IllegalStateException("transfigure_benchmark_failed",failure);
        if(++ticks>(SCALE>0 && stage==3?24000:3600))throw new IllegalStateException("Transfigure benchmark timeout at "+stage);
        if(stage==-2 && mc.screen instanceof TitleScreen) {
            stage=-1;ticks=0;
            if(Boolean.getBoolean("srps.transfigureProfile"))try {
                recording=new jdk.jfr.Recording(jdk.jfr.Configuration.getConfiguration("profile"));recording.start();
            } catch(Exception error) {throw new IllegalStateException(error);}
            mc.options.framerateLimit().set(260);mc.options.enableVsync().set(false);mc.options.pauseOnLostFocus=false;
            mc.options.renderDistance().set(12);mc.options.simulationDistance().set(8);mc.options.entityShadows().set(true);
            if(COMPARE)mc.options.entityDistanceScaling().set(2.0);
            if(SCALE>0) {
                mc.options.entityDistanceScaling().set(5.0);mc.options.fov().set(86);
                mc.options.renderDistance().set(16);mc.options.simulationDistance().set(16);
            }
            if(Files.exists(mc.gameDirectory.toPath().resolve("saves/"+WORLD+"/level.dat")))
                mc.createWorldOpenFlows().openWorld(WORLD,() -> {throw new IllegalStateException("cannot_open_normal_benchmark_world");});
            else mc.createWorldOpenFlows().createFreshLevel(WORLD,new LevelSettings("Transfigure normal world",GameType.CREATIVE,false,
                Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT),
                new WorldOptions(123456789L,true,false),WorldPresets::createNormalWorldDimensions,mc.screen);
            return;
        }
        if(stage==-1) {
            if(mc.player==null || mc.getSingleplayerServer()==null || ticks<200)return;
            var id=mc.player.getUUID();
            mc.getSingleplayerServer().execute(() -> {
                try {
                    var player=mc.getSingleplayerServer().getPlayerList().getPlayer(id);var level=player.serverLevel();
                    if(!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator))throw new IllegalStateException("benchmark_requires_normal_terrain");
                    var spawn=level.getSharedSpawnPos();
                    player.setGameMode(GameType.CREATIVE);player.getAbilities().flying=true;player.onUpdateAbilities();
                    if(SPREAD) {prepareSpread(player,spawn);ready=true;return;}
                    if(SCALE>0) {prepareScale(player,spawn);ready=true;return;}
                    int x=spawn.getX(),z=spawn.getZ()-24,y=0;
                    var fixture=mc.gameDirectory.toPath().resolve(amber()?"amber-stress-origin.txt":"transfigure-normal-origin.txt");
                    if(Files.exists(fixture)) {
                        var xyz=Files.readString(fixture).trim().split(" ");
                        origin=new BlockPos(Integer.parseInt(xyz[0]),Integer.parseInt(xyz[1]),Integer.parseInt(xyz[2]));
                    } else {
                        for(int dx=-16;dx<=16;dx++)for(int dz=-4;dz<=12;dz++)y=Math.max(y,level.getHeight(Heightmap.Types.MOTION_BLOCKING,x+dx,z+dz));
                        origin=new BlockPos(x-12,y+4,z);
                        Files.writeString(fixture,origin.getX()+" "+origin.getY()+" "+origin.getZ());
                    }
                    player.teleportTo(origin.getX()+12,origin.getY()+5,origin.getZ()+32);player.setYRot(180);player.setXRot(7);
                    if(amber()) {
                        for(int i=0;i<5;i++) {
                            var caster=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"AmberStress"+i));
                            caster.setPos(origin.getX()+12,origin.getY()+8,origin.getZ()+i*3+20);caster.setNoGravity(true);level.addNewPlayer(caster);casters.add(caster);
                        }
                    } else casters.add(player);
                    var other=FakePlayerFactory.get(level,new GameProfile(UUID.fromString("9ad61e21-4b65-4384-b11d-a621182f373f"),"TransfigureStress"));
                    other.setPos(player.position());if(!amber())casters.add(other);
                    for(var caster:casters)configure(caster);
                    prepare();ready=true;
                } catch(Throwable error) {failure=error;}
            });
            stage=0;ticks=0;return;
        }
        if(!ready || mc.player==null)return;
        mc.player.setYRot(180);mc.player.setXRot(7);
        if(SPREAD) {
            mc.player.setXRot(COMPARE?20:12);
            if(stage==0 && ticks>=160) {
                fullFrames.clear();fullTicks.clear();fullMinRendered=Integer.MAX_VALUE;fullPopulation=false;
                frames.clear();serverTimes.clear();previous=0;peakRendered=0;visibleGroups=0;finished=false;stage=1;spreadRequested=true;
            }
            if(stage==1 && finished) {
                reportSpread(mc);
                startTime=-1;stage=0;ticks=0;wave++;
                if(wave==(COMPARE?(SNAPSHOTS?7:6):3)) {
                    if(denseSlow)throw new IllegalStateException("stationary_frame_or_tick_budget");
                    if(spreadSlow)throw new IllegalStateException("spread_frame_or_tick_budget");
                    stage=2;mc.stop();
                } else mc.getSingleplayerServer().execute(() -> prepareSpreadTerrain());
            }
            return;
        }
        if(SCALE>0) {
            mc.player.setXRot(0);
            if(stage==0 && ticks>=160) {stage=MEASURE_SETTLED?5:3;ticks=0;ramp=!MEASURE_SETTLED;rampFrame=0;worstRampFrame=0;}
            if(stage==3 && !ramp) {stage=5;ticks=0;}
            if(stage==5 && ticks>=120 && ticks%20==0) {
                int packed=packedCount(mc.level);
                if(packed!=clientPacked && ticks<1200) {clientPacked=packed;return;}
                clientPacked=packed;sceneInView=true;worstSample=0;
                frames.clear();previous=0;minRendered=Integer.MAX_VALUE;stage=4;ticks=0;
            }
            if(stage==4 && ticks>=(expectedCount>=SCALE?400:80)) {
                var sorted=frames.stream().mapToDouble(Double::doubleValue).sorted().toArray();
                if(sorted.length==0)throw new IllegalStateException("scale_missing_frames");
                double worst=sorted[sorted.length-1],p95=sorted[(int)((sorted.length-1)*.95)];
                System.out.printf(Locale.ROOT,"TRANSFIGURE_SCALE requested=%d resident=%d packed=%d minRenderedEntities=%d inView=%s rampMax=%.3fms frames=%d fps=%.1f p95=%.3fms p99=%.3fms max=%.3fms over10ms=%d maxFrameEndMillis=%d%n",
                    SCALE,expectedCount,clientPacked,minRendered,sceneInView,worstRampFrame/1e6,sorted.length,1000/Arrays.stream(sorted).average().orElseThrow(),p95,
                    sorted[(int)((sorted.length-1)*.99)],worst,Arrays.stream(sorted).filter(ms -> ms>10).count(),worstFrameEndMillis);
                if(recording!=null)try {recording.dump(mc.gameDirectory.toPath().resolve("transfigure-scale.jfr"));}
                catch(IOException error) {throw new IllegalStateException(error);}
                if(!sceneInView || expectedCount!=casts*98 || minRendered+clientPacked<expectedCount || packedCount(mc.level)!=clientPacked)throw new IllegalStateException("scale_population_or_visibility");
                if(expectedCount>=SCALE) {
                    Screenshot.grab(mc.gameDirectory,"transfigure-scale-"+expectedCount+".png",mc.getMainRenderTarget(),message -> {});
                    if(worst>10 || !MEASURE_SETTLED && worstRampFrame>10000000)throw new IllegalStateException("scale_frame_budget_exceeded");
                    stage=2;mc.stop();
                } else if(expectedCount-clientPacked>20000 && worst>50)throw new IllegalStateException("scale_active_entities_saturated");
                else {stage=3;ticks=0;ramp=true;}
            }
            return;
        }
        if(stage==0 && ticks>=160) {
            frames.clear();renderTimes.clear();serverTimes.clear();previous=0;peakRendered=0;finished=false;
            stage=1;ticks=0;
            mc.getSingleplayerServer().execute(() -> {
                try {
                    var level=casters.getFirst().serverLevel();long begin=System.nanoTime();triggerStartNanos=begin;startTime=level.getGameTime();
                    for(int i=0;i<casters.size();i++) {
                        var target=new ArmorStand(level,amber()?origin.getX()+12:origin.getX()+4+i*16,origin.getY()+4,amber()?origin.getZ()+i*3:origin.getZ()+4);
                        PathAbilityExecution.trigger(casters.get(i),SrpsTriggers.HIT,target,1);
                    }
                    triggerMillis=(System.nanoTime()-begin)/1e6;
                    var entities=level.getEntitiesOfClass(TransfiguredBlockEntity.class,area());
                    expectedCount=entities.size();peakEntities=expectedCount;maxLayer=0;completedGrowth=false;growthCompleteTick=-1;growthCompleteMillis=-1;
                    if(!amber())for(int group=0;group<2;group++)for(var pos:BlockPos.betweenClosed(origin.offset(group*16,0,0),origin.offset(group*16+7,7,7)))
                        if(!level.getBlockState(pos).isAir())throw new IllegalStateException("Target block did not transfigure: "+pos);
                    if(entities.size()<(amber()?490:1024) || entities.stream().anyMatch(e -> e.getDeltaMovement().lengthSqr()==0))
                        throw new IllegalStateException("insufficient_moving_blocks:"+entities.size()+" moving="+entities.stream().filter(e -> e.getDeltaMovement().lengthSqr()>0).count());
                } catch(Throwable error) {failure=error;}
            });
        }
        if(stage==1 && ticks==40)Screenshot.grab(mc.gameDirectory,"transfigure-1024-wave-"+wave+".png",mc.getMainRenderTarget(),message -> {});
        if(stage==1 && finished) {
            report();stage=0;ticks=0;startTime=-1;
            if(++wave==3) {
                try {if(recording!=null) {recording.stop();recording.dump(mc.gameDirectory.toPath().resolve("transfigure-1024.jfr"));recording.close();}}
                catch(Exception error) {throw new IllegalStateException(error);}
                stage=2;mc.stop();return;
            }
            mc.getSingleplayerServer().execute(() -> {try {prepare();}catch(Throwable error){failure=error;}});
        }
    }
    @SubscribeEvent public static void visibleScale(RenderLevelStageEvent event) {
        if(SCALE<=0 || stage!=4 || event.getStage()!=RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS)return;
        for(var corner:scaleCorners)sceneInView&=event.getFrustum().isVisible(corner);
    }
    private static AABB scaleArea() {
        return AABB.encapsulatingFullBlocks(origin.offset(-6,-2,-1),origin.offset(95,115,100));
    }
    private static int packedCount(net.minecraft.world.level.Level level) {
        int[] total={0};int records=0;
        for(int x=(origin.getX()-5)>>4;x<=(origin.getX()+94)>>4;x++)for(int z=origin.getZ()>>4;z<=(origin.getZ()+99)>>4;z++) {
            var chunk=level.getChunkSource().getChunkNow(x,z);
            if(chunk==null)continue;
            if(!level.isClientSide && chunk.hasData(SrpsPathData.SETTLED_AMBER))records+=chunk.getData(SrpsPathData.SETTLED_AMBER).size();
            for(var section:chunk.getSections())if(!section.hasOnlyAir() && section.maybeHas(state -> state.is(SrpsBlocks.SETTLED_AMBER.get())))
                section.getStates().count((state,n) -> {if(state.is(SrpsBlocks.SETTLED_AMBER.get()))total[0]+=n;});
        }
        if(!level.isClientSide && records!=total[0])throw new IllegalStateException("scale_chunk_records:"+records+"/"+total[0]);
        return total[0];
    }
    private static void prepareScale(ServerPlayer player,BlockPos spawn) {
        var level=player.serverLevel();
        origin=new BlockPos(spawn.getX(),level.getMaxBuildHeight()-120,spawn.getZ());
        scaleCorners.clear();
        for(int x:new int[]{-5,95})for(int y:new int[]{0,110})for(int z:new int[]{0,100})
            scaleCorners.add(new AABB(origin.offset(x,y,z)).deflate(.499));
        player.teleportTo(origin.getX()+45,origin.getY()+52,origin.getZ()+192);
        for(int x=(origin.getX()-5)>>4;x<=(origin.getX()+94)>>4;x++)
            for(int column=origin.getZ()>>4;column<=(origin.getZ()+99)>>4;column++)level.getChunk(x,column);
        if(MEASURE_SETTLED) {
            expectedCount=packedCount(level);
            if(expectedCount!=((SCALE+97)/98)*98)throw new IllegalStateException("saved_scale_count:"+expectedCount);
            casts=expectedCount/98;return;
        }
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,level.getServer());
        for(var mob:level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,scaleArea().inflate(16)))mob.discard();
        resetScale(level);
        var caster=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"ScaleCaster"));
        caster.setNoGravity(true);level.addNewPlayer(caster);casters.add(caster);
        for(var pos:BlockPos.betweenClosed(origin.offset(-5,-1,0),origin.offset(94,-1,99)))
            level.setBlock(pos,Blocks.STONE.defaultBlockState(),18);
        configureScale(caster);
    }
    private static void resetScale(net.minecraft.server.level.ServerLevel level) {
        for(var entity:level.getEntitiesOfClass(TransfiguredBlockEntity.class,scaleArea()))entity.discard();
        if(packedCount(level)==0)return;
        for(var pos:BlockPos.betweenClosed(origin.offset(-5,0,0),origin.offset(94,114,99)))
            if(level.getBlockState(pos).is(SrpsBlocks.SETTLED_AMBER.get()))level.setBlock(pos,Blocks.AIR.defaultBlockState(),18);
    }
    private static void configureScale(ServerPlayer player) {
        PathAbilityConfig.INTERFACE_CAPACITY_LIMIT.set(1000);
        var path=SrpsPaths.PRESERVATION;
        PathRewards.unlock(player,path);PathData.setLevel(player,path,100);MainPathManager.select(player,path);
        var nodes=List.of(new PathAbilityDesign.Node("duration",SrpsAbilityNodes.EVENT_VALUE,0,0),
            new PathAbilityDesign.Node("crystals",SrpsAbilityNodes.AMBER_CREATE,0,0).withActionTier(10),
            new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0));
        var edges=List.of(new PathAbilityDesign.Edge("root.0","duration"),new PathAbilityDesign.Edge("duration","crystals"),
            new PathAbilityDesign.Edge("crystals","transfigure"));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
        rules.set(0,new PathAbilityRule(SrpsTriggers.IMAGINARY_ENERGY_HIT,List.of()));
        grantNodes(player,nodes);
        PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(nodes,edges),rules);
        if(PathAbilityCircuits.activeRoutes(player,path).isEmpty())throw new IllegalStateException("scale_graph_inactive");
    }
    private static void addScaleWave() {
        var player=casters.getFirst();var level=player.serverLevel();
        int checkpoint=Math.min((SCALE+97)/98,expectedCount==0?100:castsAtLastCheckpoint*4);
        for(int i=0;i<4 && casts<checkpoint;i++,casts++) {
            var pos=origin.offset(casts%10*10,casts/1000*10,casts/10%100);
            player.setPos(pos.getCenter().add(0,0,-2));player.setYRot(0);
            PathAbilityExecution.triggerAt(player,SrpsTriggers.IMAGINARY_ENERGY_HIT,null,3600,new PathPositionParameter(pos.getCenter(),Optional.empty()));
        }
        if(casts>=checkpoint) {
            player.setPos(origin.getCenter().add(-40,0,-20));
            int packed=packedCount(level);
            expectedCount=level.getEntitiesOfClass(TransfiguredBlockEntity.class,scaleArea()).size()+packed;
            System.out.println("TRANSFIGURE_CHECKPOINT casts="+casts+" packed="+packed+" total="+expectedCount);
            if(expectedCount!=casts*98)throw new IllegalStateException("scale_incomplete:"+expectedCount+"/"+(casts*98));
            castsAtLastCheckpoint=casts;ramp=false;
        }
    }
    private static int castsAtLastCheckpoint;
    private static AABB area() {return AABB.encapsulatingFullBlocks(origin.offset(-20,-40,-30),origin.offset(50,60,50));}
    private static void prepare() {
        var level=casters.getFirst().serverLevel();
        for(var entity:level.getEntitiesOfClass(TransfiguredBlockEntity.class,area()))entity.discard();
        if(amber())return;
        var blocks=List.of(Blocks.STONE,Blocks.GLASS,Blocks.OAK_LEAVES,Blocks.OAK_STAIRS,Blocks.CHEST,Blocks.FURNACE,Blocks.COPPER_BLOCK,
            Blocks.GRASS_BLOCK,Blocks.DEEPSLATE,Blocks.WHITE_CONCRETE,Blocks.OAK_SLAB,Blocks.TINTED_GLASS,Blocks.REDSTONE_BLOCK,Blocks.BRICKS,Blocks.COBBLESTONE,Blocks.OAK_PLANKS);
        for(int group=0;group<2;group++)for(int y=0;y<8;y++)for(int z=0;z<8;z++)for(int x=0;x<8;x++)
            {
            var state=blocks.get((x+z*3+y*5)%blocks.size()).defaultBlockState();
            if(state.hasProperty(BlockStateProperties.PERSISTENT))state=state.setValue(BlockStateProperties.PERSISTENT,true);
            level.setBlock(origin.offset(group*16+x,y,z),state,18);
        }
    }
    private static void grantNodes(ServerPlayer player,List<PathAbilityDesign.Node> nodes) {
        player.setData(SrpsPathData.NODE_UNLOCKS,nodes.stream()
            .flatMap(node -> PathNodeUnlocks.plan(node.kind()).branches().stream())
            .map(PathNodeUnlocks.Branch::id).collect(java.util.stream.Collectors.toUnmodifiableSet()));
    }
    private static void configure(ServerPlayer player) {
        if(amber()) {configureAmber(player);return;}
        var path=SrpsPaths.TRAILBLAZE;PathRewards.unlock(player,path);PathData.setLevel(player,path,100);MainPathManager.select(player,path);
        var range=new PathAbilityDesign.Node("range",SrpsAbilityNodes.BLOCK_RANGE,0,0);
        range=((BlockRangeNode)range.kind().definition()).configure(range,7.0);
        var nodes=List.of(new PathAbilityDesign.Node("other",SrpsAbilityNodes.OTHER,0,0),new PathAbilityDesign.Node("position",SrpsAbilityNodes.ENTITY_POSITION,0,0),range,
            new PathAbilityDesign.Node("seconds",SrpsAbilityNodes.CONSTANT,0,0,4),new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0),
            new PathAbilityDesign.Node("direction",SrpsAbilityNodes.DIRECTION,0,0,6),new PathAbilityDesign.Node("speed",SrpsAbilityNodes.CONSTANT,0,0,0),
            new PathAbilityDesign.Node("motion",SrpsAbilityNodes.MOTION,0,0).withMotion(1,5));
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        grantNodes(player,nodes);
        PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(nodes,edges),rules);
    }
    private static void configureAmber(ServerPlayer player) {
        PathAbilityConfig.INTERFACE_CAPACITY_LIMIT.set(1000);
        PathData.setMaxImaginaryEnergy(player,100000);PathData.setImaginaryEnergy(player,100000);
        var path=SrpsPaths.PRESERVATION;PathRewards.unlock(player,path);PathData.setLevel(player,path,100);MainPathManager.select(player,path);
        var nodes=List.of(new PathAbilityDesign.Node("other",SrpsAbilityNodes.OTHER,0,0),
            new PathAbilityDesign.Node("position",SrpsAbilityNodes.ENTITY_POSITION,0,0),
            new PathAbilityDesign.Node("seconds",SrpsAbilityNodes.CONSTANT,0,0,19),
            new PathAbilityDesign.Node("create",SrpsAbilityNodes.AMBER_CREATE,0,0).withActionTier(10),
            new PathAbilityDesign.Node("growth1",SrpsAbilityNodes.AMBER_GROWTH,0,0).withActionTier(5),
            new PathAbilityDesign.Node("growth2",SrpsAbilityNodes.AMBER_GROWTH,0,0).withActionTier(5),
            new PathAbilityDesign.Node("growth3",SrpsAbilityNodes.AMBER_GROWTH,0,0).withActionTier(5),
            new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0),
            new PathAbilityDesign.Node("direction",SrpsAbilityNodes.DIRECTION,0,0,3),
            new PathAbilityDesign.Node("speed",SrpsAbilityNodes.CONSTANT,0,0,0),
            new PathAbilityDesign.Node("motion",SrpsAbilityNodes.MOTION,0,0).withMotion(1,5));
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        grantNodes(player,nodes);
        PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(nodes,edges),rules);
        if(PathAbilityCircuits.activeRoutes(player,path).isEmpty())throw new IllegalStateException("amber_stress_graph_inactive");
    }
    private static volatile boolean spreadRequested;
    private static boolean spreadSlow;
    private static int spreadBlocks;
    private static long spreadStartNanos,spreadEndNanos;
    private static long lastLaunch;
    private static final Map<Integer,Integer> spreadRenderGroups=new java.util.concurrent.ConcurrentHashMap<>();
    private static int visibleGroups;
    private static final Set<UUID> firstCasters=new HashSet<>();
    private static final List<TransfiguredBlockEntity> spawned=new ArrayList<>();
    @SubscribeEvent public static void spreadSpawn(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if(SPREAD && !event.getLevel().isClientSide() && startTime>=0 && event.getEntity() instanceof TransfiguredBlockEntity block)spawned.add(block);
    }
    private static double captureMillis;
    private static BlockPos spreadCenter(int i) {return origin.offset((i%3-1)*18,0,(i/3)*18);}
    private static void prepareSpread(ServerPlayer viewer,BlockPos spawn) {
        var level=viewer.serverLevel();
        int y=level.getChunkSource().getGenerator().getBaseHeight(spawn.getX(),spawn.getZ(),Heightmap.Types.MOTION_BLOCKING,level,level.getChunkSource().randomState());
        PathAbilityConfig.INTERFACE_CAPACITY_LIMIT.set(300);
        origin=new BlockPos(spawn.getX(),y+36,spawn.getZ());
        viewer.teleportTo(origin.getX(),origin.getY()+(COMPARE?36:26),origin.getZ()+(COMPARE?75:57));
        var range=new PathAbilityDesign.Node("range",SrpsAbilityNodes.BLOCK_RANGE,0,0);
        range=((BlockRangeNode)range.kind().definition()).configure(range,8.0);
        var nodes=List.of(range,new PathAbilityDesign.Node("box",SrpsAbilityNodes.BOX_SELECT,0,0),
            new PathAbilityDesign.Node("crouch",SrpsAbilityNodes.SNEAKING,0,0),
            new PathAbilityDesign.Node("five",SrpsAbilityNodes.CONSTANT,0,0,4),
            new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0),
            new PathAbilityDesign.Node("phase",SrpsAbilityNodes.IGNORE_COLLISION,0,0),
            new PathAbilityDesign.Node("toward",SrpsAbilityNodes.DIRECTION,0,0,6),
            new PathAbilityDesign.Node("reverse",SrpsAbilityNodes.DIRECTION,0,0,5),
            new PathAbilityDesign.Node("motion",SrpsAbilityNodes.MOTION,0,0).withMotion(1,5));
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
        rules.set(0,new PathAbilityRule(SrpsTriggers.IMAGINARY_ENERGY_HIT,List.of()));
        for(int i=0;i<5;i++) {
            var caster=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"Spread"+i)) {
                @Override public boolean hasDisconnected() {return false;}
            };
            caster.setPos(viewer.position());
            var path=SrpsPaths.PRESERVATION;
            PathRewards.unlock(caster,path);PathData.setLevel(caster,path,100);MainPathManager.select(caster,path);
            grantNodes(caster,nodes);
            PathAbilityCircuits.applyPreset(caster,path,new PathAbilityDesign.Graph(nodes,edges),rules);
            if(PathAbilityCircuits.activeRoutes(caster,path).isEmpty())throw new IllegalStateException("spread_graph_inactive");
            casters.add(caster);
        }
        prepareSpreadTerrain();
    }
    private static void prepareSpreadTerrain() {
        spreadBlocks=0;
        for(int i=0;i<5;i++) {
            var c=spreadCenter(i);var level=casters.get(i).serverLevel();
            PathAbilitySources.clearRuntime(casters.get(i),SrpsPaths.PRESERVATION);
            for(var pos:BlockPos.betweenClosed(c.offset(-8,-8,-8),c.offset(8,20,8))) {
                if(pos.getY()>c.getY() || pos.getCenter().distanceToSqr(c.getCenter().add(0,.5,0))>64) {
                    if(!level.isEmptyBlock(pos))level.setBlock(pos,Blocks.AIR.defaultBlockState(),3);
                    continue;
                }
                level.setBlock(pos,pos.getY()==c.getY()?Blocks.GRASS_BLOCK.defaultBlockState():Blocks.STONE.defaultBlockState(),3);
                spreadBlocks++;
            }
        }
    }
    private static void castSpread(boolean release) {
        for(int i=0;i<5;i++) {
            var player=casters.get(i);player.setShiftKeyDown(release);
            var center=spreadCenter(i).above(release?12:0);
            var position=new PathPositionParameter(center.getCenter().add(0,.5,0),Optional.empty(),Optional.of(player.level().dimension()),Optional.of(center));
            PathAbilityExecution.triggerAt(player,SrpsTriggers.IMAGINARY_ENERGY_HIT,null,1,position);
        }
    }
    @SubscribeEvent public static void beforeTick(ServerTickEvent.Pre event) {
        if(!enabled())return;
        tickStart=System.nanoTime();
        if(SPREAD && !finished && !casters.isEmpty())try {
            var level=casters.getFirst().serverLevel();
            if(spreadRequested) {
                spreadRequested=false;spawned.clear();spreadRenderGroups.clear();firstCasters.clear();expectedCount=0;lastLaunch=-1;startTime=level.getGameTime();spreadStartNanos=tickStart;
                castSpread(false);captureMillis=(System.nanoTime()-tickStart)/1e6;
            } else if(startTime>=0 && level.getGameTime()==startTime+10) {
                castSpread(true);triggerMillis=(System.nanoTime()-tickStart)/1e6;
            }
            if(startTime>=0)for(var caster:casters)
                caster.getData(SrpsPathData.CIRCUIT_STATE).resume(PathRewards.time(caster));
        } catch(Throwable error) {failure=error;}
    }
    private static void reportSpread(Minecraft mc) {
        var f=frames.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        var t=serverTimes.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        double fps=1000/Arrays.stream(f).average().orElseThrow(),p95=f[(int)(f.length*.95)],mspt=t[(int)(t.length*.95)];
        System.out.printf(Locale.ROOT,"SPREAD wave=%d blocks=%d rendered=%d fps=%.1f p95=%.2f p99=%.2f max=%.2f tps=%.2f mspt95=%.2f msptMax=%.2f capture=%.2f release=%.2f%n",
            wave,expectedCount,peakRendered,fps,p95,f[(int)(f.length*.99)],f[f.length-1],Math.min(20,t.length*1e9/(spreadEndNanos-spreadStartNanos)),mspt,t[t.length-1],captureMillis,triggerMillis);
        if(COMPARE) {
            var dense=fullFrames.stream().mapToDouble(Double::doubleValue).sorted().toArray();
            var ticks=fullTicks.stream().mapToDouble(Double::doubleValue).sorted().toArray();
            if(dense.length==0 || ticks.length!=22 || stationary() && fullMinRendered!=spreadBlocks)
                throw new IllegalStateException("spread_full_population:"+fullMinRendered+"/"+spreadBlocks+" frames="+dense.length+" ticks="+ticks.length);
            if(stationary() && !referenceGeometry())denseSlow|=dense[(int)(dense.length*.95)]>1000.0/60 || ticks[(int)(ticks.length*.95)]>50;
            System.out.printf(Locale.ROOT,"FULL wave=%d stationary=%s reference=%s minRendered=%d frames=%d fps=%.1f p95=%.2f p99=%.2f mspt95=%.2f%n",
                wave,stationary(),referenceGeometry(),fullMinRendered,dense.length,1000/Arrays.stream(dense).average().orElseThrow(),dense[(int)(dense.length*.95)],dense[(int)(dense.length*.99)],ticks[(int)(ticks.length*.95)]);
        }
        if(visibleGroups!=31)throw new IllegalStateException("spread_groups_not_rendered:"+visibleGroups);
        if(!referenceGeometry() && wave!=6)spreadSlow|=p95>1000.0/60 || t[t.length-1]>50;
        if(recording!=null)try {recording.dump(mc.gameDirectory.toPath().resolve("spread-five.jfr"));}catch(IOException e) {throw new IllegalStateException(e);}
    }
    @SubscribeEvent public static void afterTick(ServerTickEvent.Post event) {
        if(!enabled())return;
        if(SCALE>0) {
            if(ramp)try {addScaleWave();}catch(Throwable error) {ramp=false;failure=error;}
            return;
        }
        if(startTime<0 || finished)return;
        serverTimes.add((System.nanoTime()-tickStart)/1e6);
        if(SPREAD) {
            long elapsed=casters.getFirst().level().getGameTime()-startTime;
            for(var block:spawned) {
                if(!net.luoshu.srps.neoforge.system.path.content.PhasingEntities.active(block) || block.getDeltaMovement().lengthSqr()<1)
                    failure=new IllegalStateException("spread_block_missing_phase_or_motion");
                if(stationary()) {
                    block.setNoGravity(true);block.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);block.hurtMarked=true;
                }
                var owner=block.getPersistentData().getCompound("srps:transfigure").getUUID("owner");
                for(int i=0;i<casters.size();i++)if(casters.get(i).getUUID().equals(owner))spreadRenderGroups.put(block.getId(),1<<i);
                if(elapsed==11)firstCasters.add(owner);
                lastLaunch=elapsed;expectedCount++;
            }
            if(SNAPSHOTS && wave==6 && elapsed==106)captureStationary=true;
            fullPopulation=COMPARE && elapsed>=84 && elapsed<=105;
            if(fullPopulation)fullTicks.add((System.nanoTime()-tickStart)/1e6);
            spawned.clear();
            if(elapsed==11 && firstCasters.size()!=5)failure=new IllegalStateException("spread_not_simultaneous:"+firstCasters.size());
            if(elapsed>=350 || expectedCount>=spreadBlocks && elapsed>=lastLaunch+101) {
                if(expectedCount!=spreadBlocks)failure=new IllegalStateException("spread_incomplete:"+expectedCount+"/"+spreadBlocks);
                int remaining=0;
                for(var entity:casters.getFirst().serverLevel().getAllEntities())
                    if(entity instanceof TransfiguredBlockEntity block && block.isAlive()
                        && block.getPersistentData().getCompound("srps:transfigure").hasUUID("owner")
                        && firstCasters.contains(block.getPersistentData().getCompound("srps:transfigure").getUUID("owner")))remaining++;
                if(remaining>0 && elapsed<lastLaunch+140)return;
                if(remaining>0)failure=new IllegalStateException("spread_still_resident:"+remaining);
                spreadEndNanos=System.nanoTime();finished=true;
            }
            return;
        }
        if(amber()) {
            var entities=casters.getFirst().serverLevel().getEntitiesOfClass(TransfiguredBlockEntity.class,area());
            peakEntities=Math.max(peakEntities,entities.size());int pending=0;
            for(var entity:entities)if(entity.blockData!=null) {
                maxLayer=Math.max(maxLayer,entity.blockData.getCompound("algorithm").getInt("layer"));
                var growth=entity.blockData.getCompound("growth");
                if(growth.getBoolean("pending") || growth.getInt("waves")>0)pending++;
            }
            if(!completedGrowth && !entities.isEmpty() && pending==0 && maxLayer==5) {
                completedGrowth=true;growthCompleteTick=casters.getFirst().serverLevel().getGameTime()-startTime;
                growthCompleteMillis=(System.nanoTime()-triggerStartNanos)/1e6;
            }
            if((casters.getFirst().serverLevel().getGameTime()-startTime)%20==0)
                System.out.println("AMBER_PROGRESS tick="+(casters.getFirst().serverLevel().getGameTime()-startTime)+" entities="+entities.size()+" layer="+maxLayer+" pending="+pending);
        }
        if(casters.getFirst().serverLevel().getGameTime()-startTime>=(amber()?410:110)) {
            if(!casters.getFirst().serverLevel().getEntitiesOfClass(TransfiguredBlockEntity.class,area()).isEmpty())failure=new IllegalStateException("blocks_did_not_expire");
            finished=true;
        }
    }
    @SubscribeEvent public static void beforeFrame(RenderFrameEvent.Pre event) {
        if(!enabled())return;
        if(SCALE>0 && !MEASURE_SETTLED && (stage==3 || stage==5)) {
            long now=System.nanoTime();
            if(rampFrame!=0)worstRampFrame=Math.max(worstRampFrame,now-rampFrame);
            rampFrame=now;
        } else rampFrame=0;
        renderNanos=0;rendered=0;
        if(stage!=1 && stage!=4)return;
        long now=System.nanoTime();
        if(previous!=0) {
            long elapsed=now-previous;frames.add(elapsed/1e6);
            if(stage==4 && elapsed>worstSample) {worstSample=elapsed;worstFrameEndMillis=System.currentTimeMillis();}
        }
        if(fullPopulation && previous!=0)fullFrames.add((now-previous)/1e6);
        previous=now;
    }
    @SubscribeEvent public static void afterFrame(RenderFrameEvent.Post event) {
        if(!enabled())return;
        if(captureStationary && visualFrame<2) {
            String name=visualFrame==0?"stationary-cached.png":"stationary-reference.png";
            try(var image=Screenshot.takeScreenshot(Minecraft.getInstance().getMainRenderTarget())) {
                image.writeToFile(Minecraft.getInstance().gameDirectory.toPath().resolve(name));
            } catch(IOException error) {throw new IllegalStateException(error);}
            if(visualFrame++==0)TransfiguredBlockRenderer.resetLighting();
        }
        if(stage==4) {minRendered=Math.min(minRendered,rendered);return;}
        if(stage!=1)return;
        if(fullPopulation)fullMinRendered=Math.min(fullMinRendered,rendered);
        peakRendered=Math.max(peakRendered,rendered);renderTimes.add(renderNanos/1e6);
    }
    private static void report() {
        var sorted=frames.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        var server=serverTimes.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        double mean=frames.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
        String result=String.format(Locale.ROOT,"TRANSFIGURE_STRESS wave=%d blocks=%d peakRendered=%d frames=%d fps=%.1f p95=%.3fms p99=%.3fms max=%.3fms render=%.3fms trigger=%.3fms serverP95=%.3fms serverMax=%.3fms",
            wave,expectedCount,peakRendered,sorted.length,1000/mean,sorted[(int)((sorted.length-1)*.95)],sorted[(int)((sorted.length-1)*.99)],sorted[sorted.length-1],
            renderTimes.stream().mapToDouble(Double::doubleValue).average().orElseThrow(),triggerMillis,server[(int)((server.length-1)*.95)],server[server.length-1]);
        if(amber())result="AMBER_5x98_3x5GROWTH completed="+completedGrowth+" completeTick="+growthCompleteTick+" completeMillis="+growthCompleteMillis+" layer="+maxLayer+" peakEntities="+peakEntities+" "+result;
        System.out.println(result);
        try {Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("transfigure-1024-results.txt"),result+System.lineSeparator(),
            StandardOpenOption.CREATE,StandardOpenOption.APPEND);}
        catch(IOException error) {throw new IllegalStateException(error);}
        if(amber() && recording!=null)try {recording.dump(Minecraft.getInstance().gameDirectory.toPath().resolve("amber-stress.jfr"));}
        catch(IOException error) {throw new IllegalStateException(error);}
        if(amber() && (!completedGrowth || growthCompleteTick>40 || growthCompleteMillis>2000))throw new IllegalStateException("amber_final_growth_not_observed:"+result);
        if(peakRendered<expectedCount)throw new IllegalStateException("Not all blocks were rendered: "+peakRendered);
        if(sorted[(int)((sorted.length-1)*.95)]>1000.0/60 || (amber()?server[server.length-1]>50 || triggerMillis>50:server[(int)((server.length-1)*.95)]>50))
            throw new IllegalStateException("Dense transfigure misses 60 FPS / 20 TPS p95 target: "+result);
    }

    @EventBusSubscriber(modid="srps",value=Dist.CLIENT)
    public static final class Renderers {
        @SubscribeEvent(priority=EventPriority.LOWEST)
        public static void register(EntityRenderersEvent.RegisterRenderers event) {
            if(enabled())event.registerEntityRenderer(SrpsEntities.TRANSFIGURED_BLOCK.get(),MeasuredRenderer::new);
        }
    }
    private static final class MeasuredRenderer extends TransfiguredBlockRenderer {
        MeasuredRenderer(EntityRendererProvider.Context context) {super(context);}
        @Override public void render(TransfiguredBlockEntity entity,float yaw,float partialTick,PoseStack pose,MultiBufferSource buffers,int light) {
            if(SCALE>0) {super.render(entity,yaw,partialTick,pose,buffers,light);rendered++;return;}
            if(SPREAD)visibleGroups|=spreadRenderGroups.getOrDefault(entity.getId(),0);
            long start=System.nanoTime();super.render(entity,yaw,partialTick,pose,buffers,light);renderNanos+=System.nanoTime()-start;rendered++;
        }
        @Override public ResourceLocation getTextureLocation(TransfiguredBlockEntity entity) {return TextureAtlas.LOCATION_BLOCKS;}
    }
}
