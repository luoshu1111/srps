package net.luoshu.srps.neoforge;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.render.entity.TransfiguredBlockRenderer;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class TransfigurePerformanceCheck {
    private static final String WORLD=Boolean.getBoolean("srps.amberPerformanceCheck")?"srps-amber-stress":"srps-transfigure-normal";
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
        if(++ticks>3600)throw new IllegalStateException("Transfigure benchmark timeout at "+stage);
        if(stage==-2 && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen) {
            stage=-1;ticks=0;
            if(Boolean.getBoolean("srps.transfigureProfile"))try {
                recording=new jdk.jfr.Recording(jdk.jfr.Configuration.getConfiguration("profile"));recording.start();
            } catch(Exception error) {throw new IllegalStateException(error);}
            mc.options.framerateLimit().set(260);mc.options.enableVsync().set(false);mc.options.pauseOnLostFocus=false;
            mc.options.renderDistance().set(12);mc.options.simulationDistance().set(8);mc.options.entityShadows().set(true);
            if(java.nio.file.Files.exists(mc.gameDirectory.toPath().resolve("saves/"+WORLD+"/level.dat")))
                mc.createWorldOpenFlows().openWorld(WORLD,() -> {throw new IllegalStateException("cannot_open_normal_benchmark_world");});
            else mc.createWorldOpenFlows().createFreshLevel(WORLD,new net.minecraft.world.level.LevelSettings("Transfigure normal world",GameType.CREATIVE,false,
                net.minecraft.world.Difficulty.NORMAL,true,new net.minecraft.world.level.GameRules(),net.minecraft.world.level.WorldDataConfiguration.DEFAULT),
                new net.minecraft.world.level.levelgen.WorldOptions(123456789L,true,false),net.minecraft.world.level.levelgen.presets.WorldPresets::createNormalWorldDimensions,mc.screen);
            return;
        }
        if(stage==-1) {
            if(mc.player==null || mc.getSingleplayerServer()==null || ticks<200)return;
            var id=mc.player.getUUID();
            mc.getSingleplayerServer().execute(() -> {
                try {
                    var player=mc.getSingleplayerServer().getPlayerList().getPlayer(id);var level=player.serverLevel();
                    if(!(level.getChunkSource().getGenerator() instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator))throw new IllegalStateException("benchmark_requires_normal_terrain");
                    var spawn=level.getSharedSpawnPos();
                    int x=spawn.getX(),z=spawn.getZ()-24,y=0;
                    var fixture=mc.gameDirectory.toPath().resolve(amber()?"amber-stress-origin.txt":"transfigure-normal-origin.txt");
                    if(java.nio.file.Files.exists(fixture)) {
                        var xyz=java.nio.file.Files.readString(fixture).trim().split(" ");
                        origin=new BlockPos(Integer.parseInt(xyz[0]),Integer.parseInt(xyz[1]),Integer.parseInt(xyz[2]));
                    } else {
                        for(int dx=-16;dx<=16;dx++)for(int dz=-4;dz<=12;dz++)y=Math.max(y,level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,x+dx,z+dz));
                        origin=new BlockPos(x-12,y+4,z);
                        java.nio.file.Files.writeString(fixture,origin.getX()+" "+origin.getY()+" "+origin.getZ());
                    }
                    player.setGameMode(GameType.CREATIVE);player.getAbilities().flying=true;player.onUpdateAbilities();
                    player.teleportTo(origin.getX()+12,origin.getY()+5,origin.getZ()+32);player.setYRot(180);player.setXRot(7);
                    if(amber()) {
                        for(int i=0;i<5;i++) {
                            var caster=new net.neoforged.neoforge.common.util.FakePlayer(level,new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"AmberStress"+i));
                            caster.setPos(origin.getX()+12,origin.getY()+8,origin.getZ()+i*3+20);caster.setNoGravity(true);level.addNewPlayer(caster);casters.add(caster);
                        }
                    } else casters.add(player);
                    var other=net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,new com.mojang.authlib.GameProfile(java.util.UUID.fromString("9ad61e21-4b65-4384-b11d-a621182f373f"),"TransfigureStress"));
                    other.setPos(player.position());if(!amber())casters.add(other);
                    for(var caster:casters)configure(caster);
                    prepare();ready=true;
                } catch(Throwable error) {failure=error;}
            });
            stage=0;ticks=0;return;
        }
        if(!ready || mc.player==null)return;
        mc.player.setYRot(180);mc.player.setXRot(7);
        if(stage==0 && ticks>=160) {
            frames.clear();renderTimes.clear();serverTimes.clear();previous=0;peakRendered=0;finished=false;
            stage=1;ticks=0;
            mc.getSingleplayerServer().execute(() -> {
                try {
                    var level=casters.getFirst().serverLevel();long begin=System.nanoTime();triggerStartNanos=begin;startTime=level.getGameTime();
                    for(int i=0;i<casters.size();i++) {
                        var target=new net.minecraft.world.entity.decoration.ArmorStand(level,amber()?origin.getX()+12:origin.getX()+4+i*16,origin.getY()+4,amber()?origin.getZ()+i*3:origin.getZ()+4);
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
            if(state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.PERSISTENT))state=state.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.PERSISTENT,true);
            level.setBlock(origin.offset(group*16+x,y,z),state,18);
        }
    }
    private static void configure(ServerPlayer player) {
        if(amber()) {configureAmber(player);return;}
        var path=SrpsPaths.TRAILBLAZE;PathRewards.unlock(player,path);PathData.setLevel(player,path,100);MainPathManager.select(player,path);
        var range=new PathAbilityDesign.Node("range",SrpsAbilityNodes.BLOCK_RANGE,0,0);
        range=((net.luoshu.srps.neoforge.system.path.content.BlockRangeNode)range.kind().definition()).configure(range,7.0);
        var nodes=List.of(new PathAbilityDesign.Node("other",SrpsAbilityNodes.OTHER,0,0),new PathAbilityDesign.Node("position",SrpsAbilityNodes.ENTITY_POSITION,0,0),range,
            new PathAbilityDesign.Node("seconds",SrpsAbilityNodes.CONSTANT,0,0,4),new PathAbilityDesign.Node("transfigure",SrpsAbilityNodes.TRANSFIGURE,0,0),
            new PathAbilityDesign.Node("direction",SrpsAbilityNodes.DIRECTION,0,0,6),new PathAbilityDesign.Node("speed",SrpsAbilityNodes.CONSTANT,0,0,0),
            new PathAbilityDesign.Node("motion",SrpsAbilityNodes.MOTION,0,0).withMotion(1,5));
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<nodes.size();i++)edges.add(new PathAbilityDesign.Edge(i==0?"root.0":nodes.get(i-1).id(),nodes.get(i).id()));
        var rules=new ArrayList<>(java.util.Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(nodes,edges),rules);
    }
    private static void configureAmber(ServerPlayer player) {
        net.luoshu.srps.neoforge.config.PathAbilityConfig.INTERFACE_CAPACITY_LIMIT.set(1000);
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
        var rules=new ArrayList<>(java.util.Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(nodes,edges),rules);
        if(PathAbilityCircuits.activeRoutes(player,path).isEmpty())throw new IllegalStateException("amber_stress_graph_inactive");
    }
    @SubscribeEvent public static void beforeTick(ServerTickEvent.Pre event) {if(enabled())tickStart=System.nanoTime();}
    @SubscribeEvent public static void afterTick(ServerTickEvent.Post event) {
        if(!enabled() || startTime<0 || finished)return;
        serverTimes.add((System.nanoTime()-tickStart)/1e6);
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
        renderNanos=0;rendered=0;
        if(stage!=1)return;
        long now=System.nanoTime();if(previous!=0)frames.add((now-previous)/1e6);previous=now;
    }
    @SubscribeEvent public static void afterFrame(RenderFrameEvent.Post event) {
        if(!enabled() || stage!=1)return;
        peakRendered=Math.max(peakRendered,rendered);renderTimes.add(renderNanos/1e6);
    }
    private static void report() {
        var sorted=frames.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        var server=serverTimes.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        double mean=frames.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
        String result=String.format(java.util.Locale.ROOT,"TRANSFIGURE_STRESS wave=%d blocks=%d peakRendered=%d frames=%d fps=%.1f p95=%.3fms p99=%.3fms max=%.3fms render=%.3fms trigger=%.3fms serverP95=%.3fms serverMax=%.3fms",
            wave,expectedCount,peakRendered,sorted.length,1000/mean,sorted[(int)((sorted.length-1)*.95)],sorted[(int)((sorted.length-1)*.99)],sorted[sorted.length-1],
            renderTimes.stream().mapToDouble(Double::doubleValue).average().orElseThrow(),triggerMillis,server[(int)((server.length-1)*.95)],server[server.length-1]);
        if(amber())result="AMBER_5x98_3x5GROWTH completed="+completedGrowth+" completeTick="+growthCompleteTick+" completeMillis="+growthCompleteMillis+" layer="+maxLayer+" peakEntities="+peakEntities+" "+result;
        System.out.println(result);
        try {java.nio.file.Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("transfigure-1024-results.txt"),result+System.lineSeparator(),
            java.nio.file.StandardOpenOption.CREATE,java.nio.file.StandardOpenOption.APPEND);}
        catch(java.io.IOException error) {throw new IllegalStateException(error);}
        if(amber() && recording!=null)try {recording.dump(Minecraft.getInstance().gameDirectory.toPath().resolve("amber-stress.jfr"));}
        catch(java.io.IOException error) {throw new IllegalStateException(error);}
        if(amber() && (!completedGrowth || growthCompleteTick>40 || growthCompleteMillis>2000))throw new IllegalStateException("amber_final_growth_not_observed:"+result);
        if(peakRendered<expectedCount)throw new IllegalStateException("Not all blocks were rendered: "+peakRendered);
        if(sorted[(int)((sorted.length-1)*.95)]>1000.0/60 || (amber()?server[server.length-1]>50 || triggerMillis>50:server[(int)((server.length-1)*.95)]>50))
            throw new IllegalStateException("Dense transfigure misses 60 FPS / 20 TPS p95 target: "+result);
    }

    @EventBusSubscriber(modid="srps",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Renderers {
        @SubscribeEvent(priority=net.neoforged.bus.api.EventPriority.LOWEST)
        public static void register(EntityRenderersEvent.RegisterRenderers event) {
            if(enabled())event.registerEntityRenderer(SrpsEntities.TRANSFIGURED_BLOCK.get(),MeasuredRenderer::new);
        }
    }
    private static final class MeasuredRenderer extends EntityRenderer<TransfiguredBlockEntity> {
        private final TransfiguredBlockRenderer renderer;
        MeasuredRenderer(EntityRendererProvider.Context context) {super(context);renderer=new TransfiguredBlockRenderer(context);shadowRadius=.5F;}
        @Override public void render(TransfiguredBlockEntity entity,float yaw,float partialTick,PoseStack pose,MultiBufferSource buffers,int light) {
            long start=System.nanoTime();renderer.render(entity,yaw,partialTick,pose,buffers,light);renderNanos+=System.nanoTime()-start;rendered++;
        }
        @Override public ResourceLocation getTextureLocation(TransfiguredBlockEntity entity) {return TextureAtlas.LOCATION_BLOCKS;}
    }
}
