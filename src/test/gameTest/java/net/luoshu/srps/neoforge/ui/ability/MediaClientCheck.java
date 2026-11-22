package net.luoshu.srps.neoforge.ui.ability;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.*;
import com.mojang.authlib.GameProfile;
import java.nio.file.Files;
import java.util.*;
import net.luoshu.srps.neoforge.client.NodeMediaPlayback;
import net.luoshu.srps.neoforge.client.ui.NodeKeyCapture;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.content.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.ability.PathGraphNode.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.util.FakePlayer;

@EventBusSubscriber(modid="srps",value=Dist.CLIENT)
public final class MediaClientCheck {
    private static final String WORLD = "node-media-test";
    private static final ResourceLocation SONG = ResourceLocation.withDefaultNamespace("music_disc.cat");
    private static final ResourceLocation BUBBLE = ResourceLocation.withDefaultNamespace("bubble_column_up");
    private static int stage, ticks;
    private static volatile int other;
    private static volatile Throwable failure;
    private static ResourceValue selected;
    private static Button pendingRow;

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) throws ReflectiveOperationException {
        if (!Boolean.getBoolean("srps.mediaClientCheck")) return;
        var mc = Minecraft.getInstance();
        if (failure != null) throw new IllegalStateException("media_server",failure);
        if (++ticks > 2400) throw new IllegalStateException("media_timeout_" + stage);
        if (stage == 0 && mc.screen instanceof TitleScreen) {
            mc.options.pauseOnLostFocus = false;
            mc.options.guiScale().set(2);
            mc.options.renderDistance().set(4);
            mc.options.getSoundSourceOptionInstance(SoundSource.MUSIC).set(0d);
            advance();
            if (Files.exists(mc.gameDirectory.toPath().resolve("saves/"+WORLD+"/level.dat")))
                mc.createWorldOpenFlows().openWorld(WORLD,mc::stop);
            else mc.createWorldOpenFlows().createFreshLevel(WORLD,new LevelSettings(WORLD,GameType.CREATIVE,false,
                Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT),new WorldOptions(86L,false,false),
                WorldPresets::createNormalWorldDimensions,mc.screen);
            return;
        }
        if (mc.player == null || mc.getSingleplayerServer() == null) return;
        if (stage == 1 && ticks >= 40) {
            var server = mc.getSingleplayerServer();
            var uuid = mc.player.getUUID();
            server.execute(() -> {
                try {
                    var owner = server.getPlayerList().getPlayer(uuid);
                    configure(owner);
                    PathAbilityMenu.open(owner,SrpsPaths.TRAILBLAZE);
                } catch (Throwable error) { failure = error; }
            });
            advance();
        } else if (stage == 2 && mc.screen instanceof ModularUIContainerScreen screen && ticks >= 6) {
            checkBinding(screen,82);
            checkBinding(screen,1);
            openPicker(screen,ResourceKind.SOUND,SONG);
            advance();
        } else if ((stage == 3 || stage == 4) && mc.screen instanceof ModularUIContainerScreen screen && ticks >= 3) {
            boolean music = stage == 3;
            var id = music ? SONG : BUBBLE;
            var rows = screen.getMenu().getModularUI().select(".media-result",Button.class).toList();
            if (rows.size() != 1 || !rows.getFirst().text.getText().getString().endsWith("\n"+id)) return;
            var row = rows.getFirst();
            if (row != pendingRow) { pendingRow = row; ticks = 0; return; }
            String name = row.text.getText().getString().split("\n")[0];
            require(!name.isBlank() && !name.equals(id.getPath()) && row.text.isDisplayed()
                && row.text.getContentWidth() > 40 && row.text.getContentHeight() >= 16,
                "media_row_" + id + "_" + name + "_" + row.getSizeWidth() + "x" + row.getSizeHeight()
                    + "_" + row.text.getContentWidth() + "x" + row.text.getContentHeight());
            click(row);
            require(selected != null && selected.id().equals(id),"media_selected_" + id);
            if (music) openPicker(screen,ResourceKind.PARTICLE,BUBBLE);
            else {
                mc.player.closeContainer();
                var server = mc.getSingleplayerServer();
                var uuid = mc.player.getUUID();
                server.execute(() -> {
                    try {
                        var owner = server.getPlayerList().getPlayer(uuid);
                        var remote = new FakePlayer(owner.serverLevel(),new GameProfile(UUID.randomUUID(),"MediaSource"));
                        remote.setPos(owner.position().add(2,0,0));
                        configure(remote);
                        other = remote.getId();
                        PathAbilityExecution.trigger(owner,SrpsTriggers.HIT,null,1);
                        PathAbilityExecution.trigger(remote,SrpsTriggers.HIT,null,1);
                    } catch (Throwable error) { failure = error; }
                });
            }
            advance();
        } else if (stage == 5 && ticks >= 8) {
            var tracks = (Map<?,?>) playback("tracks");
            if (tracks.size() < 2 || ((List<?>)playback("active")).size() < 2) return;
            var remote = (SoundInstance)tracks.get(other);
            var local = (SoundInstance)tracks.get(mc.player.getId());
            require(remote != null && !remote.isRelative() && remote.getSource() == SoundSource.RECORDS
                && remote.getLocation().equals(SONG) && local != null && local.isRelative()
                && mc.getSoundManager().isActive(remote) && mc.getSoundManager().isActive(local),"both_sound_instances");
            PathUiConfig.OTHER_PLAYER_PARTICLES.set(false);
            NodeMediaPlayback.tick();
            require(((List<?>)playback("active")).size() == 1 && tracks.size() == 2,"hide_only_remote_particles");
            PathUiConfig.OTHER_PLAYER_PARTICLES.set(true);
            PathUiConfig.OTHER_PLAYER_AUDIO.set(false);
            NodeMediaPlayback.tick();
            require(tracks.size() == 1 && tracks.containsKey(mc.player.getId()),"mute_only_remote_audio");
            PathUiConfig.OTHER_PLAYER_AUDIO.set(true);
            System.out.println("media_client_passed_keyboard_mouse_apply_localized_picker_rows_nearby_broadcast_bubbles_in_air_independent_switches");
            advance();
            mc.stop();
        }
    }

    private static void configure(ServerPlayer player) {
        var path = SrpsPaths.TRAILBLAZE;
        PathRewards.unlock(player,path);
        PathData.setLevel(player,path,100);
        MainPathManager.select(player,path);
        var owned = new HashSet<String>();
        for (var type : List.of(SrpsAbilityNodes.KEY_HELD,SrpsAbilityNodes.PLAY_MUSIC,SrpsAbilityNodes.PLACE_PARTICLE))
            owned.add(PathNodeUnlocks.plan(type).branches().getFirst().id());
        player.setData(SrpsPathData.NODE_UNLOCKS,Set.copyOf(owned));
        var music = new PathAbilityDesign.Node("music",SrpsAbilityNodes.PLAY_MUSIC,0,0);
        var particle = new PathAbilityDesign.Node("particle",SrpsAbilityNodes.PLACE_PARTICLE,0,0);
        var def = (PlaceParticleNode)particle.kind().definition();
        particle = def.configure(particle,new PlaceParticleNode.Settings(new ResourceValue(BUBBLE,""),1,300,100));
        var rules = new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
        rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(List.of(music,particle),
            List.of(new PathAbilityDesign.Edge("root.0","music"),new PathAbilityDesign.Edge("music","particle"))),rules);
    }
    private static void checkBinding(ModularUIContainerScreen screen,int code) {
        var ui = screen.getMenu().getModularUI();
        var node = new PathAbilityDesign.Node("test",SrpsAbilityNodes.KEY_HELD,0,0);
        var saved = new ArrayList<PathAbilityDesign.Node>();
        var panel = PathAbilityNodeSettings.create(node,Minecraft.getInstance().player,n -> 0,saved::add,(a,b) -> {},null,true);
        ui.getElementById("ability-shell").addChild(panel);
        var apply = (Button)ui.getElementById("graph-setting-confirm-test");
        require(!apply.isActive(),"waiting_for_binding");
        if (KeyHeldNode.isMouse(code)) {
            NodeKeyCapture.mouse(new ScreenEvent.MouseButtonPressed.Pre(screen,0,0,code));
            NodeKeyCapture.mouseReleased(new ScreenEvent.MouseButtonReleased.Pre(screen,0,0,code));
        } else NodeKeyCapture.pressed(new ScreenEvent.KeyPressed.Pre(screen,code,0,0));
        require(apply.isActive(),"apply_enabled_" + code);
        click(apply);
        require(saved.size() == 1 && ((KeyHeldNode)node.kind().definition()).parameters(saved.getFirst()) == code,"binding_saved_" + code);
        panel.getParent().removeChild(panel);
    }
    private static void openPicker(ModularUIContainerScreen screen,ResourceKind kind,ResourceLocation id) {
        var ui = screen.getMenu().getModularUI();
        selected = null;
        RegistryMediaPicker.open(ui.getElementById("ability-shell"),kind,new ResourceValue(id,""),r -> selected = r);
        ui.select("#media-picker-dialog text-field",TextField.class).findFirst().orElseThrow().setText(id.toString());
    }
    private static void click(Button button) {
        var event = UIEvent.create(UIEvents.MOUSE_DOWN);
        event.target = button;
        event.button = 0;
        UIEventDispatcher.dispatchEvent(event);
    }
    private static Object playback(String member) throws ReflectiveOperationException {
        var field = NodeMediaPlayback.class.getDeclaredField(member);
        field.setAccessible(true);
        return field.get(null);
    }
    private static void advance() { stage++; ticks = 0; }
    private static void require(boolean condition,String check) { if (!condition) throw new IllegalStateException(check); }
}
