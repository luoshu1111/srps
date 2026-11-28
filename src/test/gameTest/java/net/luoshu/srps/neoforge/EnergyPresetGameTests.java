package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.skill.EnergyFlightPath;
import net.luoshu.srps.neoforge.system.skill.EnergyReleasePresets;
import net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("srps_ui")
@PrefixGameTestTemplate(false)
public final class EnergyPresetGameTests {
    @GameTest(template="empty")
    public static void savesSharesAndSwitchesFullConfigurations(GameTestHelper h) {
        var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "EnergyPresets"));
        var original = player.getData(SrpsPathData.ENERGY_RELEASE_SETTINGS);
        var draft = new EnergyReleaseSettings(12, 3, 4, 1.25, 1.75,
            new EnergyFlightPath(List.of(new Vec3(0, 1, 2), new Vec3(3, 2, 1))),
            EnergyReleaseSettings.Frame.RELATIVE, true, 0x8BAD45FE);
        var name = EnergyReleasePresets.store(player, "options", draft);
        var saved = player.getData(SrpsPathData.ENERGY_RELEASE_PRESETS);
        var target = saved.get(name);
        var disk = EnergyReleasePresets.CODEC.encodeStart(NbtOps.INSTANCE, saved).getOrThrow();
        h.assertTrue(saved.equals(EnergyReleasePresets.CODEC.parse(NbtOps.INSTANCE, disk).getOrThrow()), "energy_presets_disk_roundtrip");
        h.assertTrue(EnergyReleasePresets.Entry.readShare(target.share()).equals(target), "energy_share_keeps_name_path_color_and_axes");
        h.assertTrue(player.getData(SrpsPathData.ENERGY_RELEASE_SETTINGS).equals(original), "saving_draft_preserves_live_settings");
        h.assertTrue(rejected(() -> EnergyReleasePresets.store(player, name, original)), "energy_duplicate_keeps_preset");
        var backup = EnergyReleasePresets.apply(player, target, Optional.of(original)).orElseThrow();
        var restore = player.getData(SrpsPathData.ENERGY_RELEASE_PRESETS).get(backup);
        h.assertTrue(restore.settings().equals(original) && player.getData(SrpsPathData.ENERGY_RELEASE_SETTINGS).equals(draft), "energy_backup_and_apply");
        for (int i = 2; i < EnergyReleasePresets.LIMIT; i++) EnergyReleasePresets.store(player, "", draft);
        var full = player.getData(SrpsPathData.ENERGY_RELEASE_PRESETS);
        h.assertTrue(rejected(() -> EnergyReleasePresets.store(player, "", original))
            && rejected(() -> EnergyReleasePresets.apply(player, restore, Optional.of(draft)))
            && player.getData(SrpsPathData.ENERGY_RELEASE_PRESETS).equals(full)
            && player.getData(SrpsPathData.ENERGY_RELEASE_SETTINGS).equals(draft), "full_energy_library_is_atomic");
        EnergyReleasePresets.apply(player, restore, Optional.empty());
        h.assertTrue(player.getData(SrpsPathData.ENERGY_RELEASE_SETTINGS).equals(original), "quick_switch_with_all_eight_slots_full");
        EnergyReleasePresets.delete(player, name);
        EnergyReleasePresets.store(player, name, original);
        h.assertTrue(rejected(() -> EnergyReleasePresets.apply(player, target, Optional.empty())), "stale_energy_selection_rejected");
        h.succeed();
    }

    private static boolean rejected(Runnable action) {
        try { action.run(); return false; }
        catch (IllegalArgumentException expected) { return true; }
    }
}
