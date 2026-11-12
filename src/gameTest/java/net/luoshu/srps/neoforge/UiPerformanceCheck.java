package net.luoshu.srps.neoforge;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import java.util.ArrayList;
import java.util.List;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.registry.SrpsAbilityNodes;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityCircuits;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityCanvas;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

// 在独立测试存档测量六十四节点的静止与平移缩放帧耗时。
@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class UiPerformanceCheck {
    private static int ticks,stage;
    private static long previous;
    private static volatile Throwable failure;
    private static final List<Double> frames=new ArrayList<>();
    private static PathAbilityCanvas canvas;
    private static int originalLimit,originalScale;
    private static boolean originalVsync;
    private static double originalUiScale;

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("srps.uiPerformanceCheck"))return;
        var mc=Minecraft.getInstance();
        if(failure!=null)throw new IllegalStateException(failure);
        if(++ticks>1800)throw new IllegalStateException("UI performance timeout at "+stage);
        if(stage==0) {
            if(mc.player==null || mc.getSingleplayerServer()==null || ticks<100)return;
            originalLimit=mc.options.framerateLimit().get();originalVsync=mc.options.enableVsync().get();
            originalScale=mc.options.guiScale().get();originalUiScale=PathUiConfig.SCALE.get();
            mc.options.framerateLimit().set(260);mc.options.enableVsync().set(false);
            mc.options.guiScale().set(2);PathUiConfig.SCALE.set(1.0);mc.resizeDisplay();
            mc.getSingleplayerServer().execute(() -> {
                try {
                    var player=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                    PathRewards.unlock(player,SrpsPaths.TRAILBLAZE);PathData.setLevel(player,SrpsPaths.TRAILBLAZE,100);
                    var nodes=new ArrayList<PathAbilityDesign.Node>();
                    var edges=new ArrayList<PathAbilityDesign.Edge>();
                    for(int i=0;i<64;i++) {
                        int column=i%11;
                        nodes.add(PathAbilityDesign.Node.module("perf"+i,column==0 || column==6?SrpsAbilityNodes.SUPPORT:SrpsAbilityNodes.COUNT,
                            -400+column*88+(column>0?142:0)+(column>6?142:0),300+i/11*76));
                        if(column!=0)edges.add(new PathAbilityDesign.Edge("perf"+(i-1),"perf"+i));
                    }
                    var limit=net.luoshu.srps.neoforge.config.PathAbilityConfig.NODE_LIMIT;
                    int original=limit.get();
                    try {
                        limit.set(Math.max(64,original));
                        PathAbilityCircuits.save(player,SrpsPaths.TRAILBLAZE,new PathAbilityDesign.Graph(nodes,edges));
                    } finally {limit.set(original);}
                    PathAbilityMenu.open(player,SrpsPaths.TRAILBLAZE);
                } catch(Throwable error) {failure=error;}
            });
            stage=1;ticks=0;return;
        }
        if(!(mc.screen instanceof ModularUIContainerScreen screen))return;
        if(stage==1) {
            if(ticks<100)return;
            canvas=(PathAbilityCanvas)UiTestInteractions.element(screen,"ability-canvas");
            if(canvas.select(".graph-node").count()!=64)throw new IllegalStateException("Expected 64 nodes");
            canvas.setScale(.35f);canvas.setOffsetX(-440);canvas.setOffsetY(280);
            transform();
            if(canvas.getContentWidth()<1280*.35f || canvas.getContentHeight()<480*.35f)
                throw new IllegalStateException("Viewport must show all 64 nodes");
            stage=2;ticks=0;return;
        }
        if(stage==2 && ticks==20) {
            var command=com.lowdragmc.lowdraglib2.gui.ui.event.UIEvent.create(com.lowdragmc.lowdraglib2.gui.ui.event.UIEvents.EXECUTE_COMMAND);
            command.target=canvas;command.command=com.lowdragmc.lowdraglib2.gui.ui.event.CommandEvents.SELECT_ALL;
            command.hasBubblePhase=true;
            com.lowdragmc.lowdraglib2.gui.ui.event.UIEventDispatcher.dispatchEvent(command,true,true,true);
        }
        if(stage==2 && ticks==40) {
            if(canvas.select(".graph-selected").count()!=64)throw new IllegalStateException("Select all lost nodes");
            canvas.collapseAll();
        }
        if(stage==2 && ticks>=100) {
            if(canvas.select(".graph-selected").findAny().isPresent())throw new IllegalStateException("Selection did not clear");
            stage=3;ticks=0;previous=0;frames.clear();
        }
        if(stage==3 && ticks>=200) {
            Screenshot.grab(mc.gameDirectory,"ui-performance-64.png",mc.getMainRenderTarget(),message -> {});
            report("stationary");
            stage=4;ticks=0;previous=0;frames.clear();
        }
        if(stage==4 && ticks>=200) {
            report("pan-zoom");stage=5;
            mc.options.framerateLimit().set(originalLimit);mc.options.enableVsync().set(originalVsync);
            mc.options.guiScale().set(originalScale);PathUiConfig.SCALE.set(originalUiScale);
            mc.stop();
        }
    }
    @SubscribeEvent public static void frame(RenderFrameEvent.Pre event) {
        if(!Boolean.getBoolean("srps.uiPerformanceCheck") || stage<3 || stage>4)return;
        long now=System.nanoTime();
        if(previous!=0)frames.add((now-previous)/1e6);
        previous=now;
        if(stage==4) {
            double phase=ticks/20.0;
            canvas.setOffsetX(-440+(float)Math.sin(phase)*30);
            canvas.setOffsetY(280+(float)Math.cos(phase)*10);
            canvas.setScale(.35f+(float)(1+Math.sin(phase))*.025f);
            transform();
        }
    }
    private static void transform() {
        canvas.contentRoot.transform(t -> t.pivot(0,0).translate(-canvas.getOffsetX()*canvas.getScale(),-canvas.getOffsetY()*canvas.getScale()).scale(canvas.getScale()));
    }
    private static void report(String mode) {
        var sorted=frames.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        double mean=frames.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
        double p95=sorted[(int)((sorted.length-1)*.95)],p99=sorted[(int)((sorted.length-1)*.99)];
        String result=String.format(java.util.Locale.ROOT,"UI_PERF %s nodes=64 frames=%d mean=%.3fms fps=%.1f p95=%.3fms p99=%.3fms max=%.3fms",
            mode,sorted.length,mean,1000/mean,p95,p99,sorted[sorted.length-1]);
        System.out.println(result);
        try {java.nio.file.Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("ui-performance-results.txt"),result+System.lineSeparator(),
            java.nio.file.StandardOpenOption.CREATE,java.nio.file.StandardOpenOption.APPEND);}
        catch(java.io.IOException error) {throw new IllegalStateException(error);}
        if(p95>1000.0/60)throw new IllegalStateException("64-node UI misses 60 FPS p95 target: "+result);
    }
}
