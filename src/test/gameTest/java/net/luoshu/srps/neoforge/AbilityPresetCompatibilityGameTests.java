package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("srps_ui")
@PrefixGameTestTemplate(false)
public final class AbilityPresetCompatibilityGameTests {
    @GameTest(template="empty")
    public static void importPreviewAndBackup(GameTestHelper h) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"PresetLoad"));
        var path=SrpsPaths.TRAILBLAZE;
        PathData.set(player,PathData.get(player).withSelection(PathData.get(player).selection().unlock(path)));
        PathData.setLevel(player,path,100);
        var original=PathAbilityPresets.capture(player,path);
        var legacy=new CompoundTag();var entries=new CompoundTag();
        entries.put("legacy",PathAbilityPresets.Snapshot.CODEC.encodeStart(NbtOps.INSTANCE,original).getOrThrow());
        legacy.put(path.getSerializedName(),entries);
        player.setData(SrpsPathData.ABILITY_PRESETS,PathAbilityPresets.CODEC.parse(NbtOps.INSTANCE,legacy).getOrThrow());
        h.assertTrue(PathAbilityPresets.get(player,path,"legacy").equals(original),"legacy_attachment");
        var anonymous=PathAbilityPresets.importShare(player,path,"",PathAbilityPresets.share(path,original));
        h.assertTrue(PathAbilityPresets.get(player,path,anonymous).equals(original),"legacy_share_auto_name");

        var known=PathAbilityDesign.Node.module("known",SrpsAbilityNodes.CONSTANT,150,50);
        var other=known.relocated("other",250,50);
        var graph=new PathAbilityDesign.Graph(List.of(known,other),List.of(
            new PathAbilityDesign.Edge("root.0","known"),new PathAbilityDesign.Edge("known","other")));
        var snapshot=new PathAbilityPresets.Snapshot(graph,original.rules());
        var raw=PathAbilityPresets.Snapshot.CODEC.encodeStart(JsonOps.INSTANCE,snapshot).getOrThrow().getAsJsonObject();
        raw.getAsJsonObject("graph").getAsJsonArray("nodes").get(1).getAsJsonObject().addProperty("kind","extension:missing");
        raw.getAsJsonArray("rules").get(0).getAsJsonObject().addProperty("trigger","extension:absent");
        var foreign=new PathAbilityPresets.ShareData(2,path,Optional.of("options"),new PathAbilityPresets.Stored(raw.toString())).code();
        var key=PathAbilityPresets.importShare(player,path,"",foreign);
        h.assertTrue(key.equals("options"),"shared_name_is_literal");
        h.assertTrue(PathAbilityPresets.importShare(player,path,"renamed",foreign).equals("renamed"),"explicit_import_name");
        var saved=player.getData(SrpsPathData.ABILITY_PRESETS);
        var disk=PathAbilityPresets.CODEC.encodeStart(NbtOps.INSTANCE,saved).getOrThrow();
        player.setData(SrpsPathData.ABILITY_PRESETS,PathAbilityPresets.CODEC.parse(NbtOps.INSTANCE,disk).getOrThrow());
        h.assertTrue(PathAbilityPresets.share(player,path,key).equals(foreign),"unknown_content_survives_disk_and_export");
        var load=PathAbilityPresets.prepare(player,path,key);
        h.assertTrue(load.skippedNodes()==1 && load.skippedEdges()==2 && load.skippedRules()==1,"preview_counts");
        h.assertTrue(load.snapshot().graph().nodes().equals(List.of(known)) && load.snapshot().graph().edges().isEmpty(),"compatible_graph");
        h.assertTrue(PathAbilityPresets.capture(player,path).equals(original),"preview_preserves_live_nodes_and_rules");
        boolean rejected=false;
        try {PathAbilityPresets.applyConfirmed(player,path,load,true);}catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && player.getData(SrpsPathData.ABILITY_PRESETS).equals(saved)
            && PathAbilityPresets.capture(player,path).equals(original),"locked_node_creates_no_backup_or_live_changes");
        player.setData(SrpsPathData.NODE_UNLOCKS,Set.of(PathNodeUnlocks.plan(known.kind()).branches().getFirst().id()));
        var backup=PathAbilityPresets.applyConfirmed(player,path,load,true).orElseThrow();
        h.assertTrue(PathAbilityPresets.get(player,path,backup).equals(original)
            && PathAbilityPresets.capture(player,path).equals(load.snapshot()),"backup_and_apply");
        h.assertTrue(PathAbilityPresets.share(player,path,key).equals(foreign),"partial_load_keeps_original");
        var restore=PathAbilityPresets.prepare(player,path,backup);
        while(player.getData(SrpsPathData.ABILITY_PRESETS).entries(path).size()<16)PathAbilityPresets.store(player,path,"",original);
        var full=player.getData(SrpsPathData.ABILITY_PRESETS);
        rejected=false;
        try {PathAbilityPresets.applyConfirmed(player,path,restore,true);}catch(IllegalArgumentException expected) {rejected=true;}
        h.assertTrue(rejected && player.getData(SrpsPathData.ABILITY_PRESETS).equals(full)
            && PathAbilityPresets.capture(player,path).equals(load.snapshot()),"full_library_prevents_overwrite");
        PathAbilityPresets.applyConfirmed(player,path,restore,false);
        h.assertTrue(PathAbilityPresets.capture(player,path).equals(original),"direct_overwrite_restores_backup");
        h.succeed();
    }
}
