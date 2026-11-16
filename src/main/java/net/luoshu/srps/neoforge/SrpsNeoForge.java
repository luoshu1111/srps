package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import net.luoshu.srps.neoforge.registry.SrpsRegistries;
import net.luoshu.srps.neoforge.network.PathMovementSync;
import net.luoshu.srps.neoforge.system.path.general.command.PathCommands;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathCombat;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathGameplay;
import net.luoshu.srps.neoforge.system.path.general.progression.ImaginaryEnergyRecovery;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;

@Mod(SrpsNeoForge.MOD_ID)
public final class SrpsNeoForge {
    public static final String MOD_ID = "srps";

    public SrpsNeoForge(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, PathUiConfig.SPEC);
        container.registerConfig(ModConfig.Type.SERVER, PathAbilityConfig.SPEC, "srps-abilities-server.toml");
        SrpsRegistries.register(modBus);
        modBus.addListener(PathMovementSync::register);
        modBus.addListener(net.luoshu.srps.neoforge.network.SkillActivationPayload::register);
        modBus.addListener(net.luoshu.srps.neoforge.network.ErosionDarknessSync::register);
        modBus.addListener(net.luoshu.srps.neoforge.network.ErosionPossessionSync::register);
        PathMenu.register();
        NeoForge.EVENT_BUS.addListener(PathCombat::attack);
        NeoForge.EVENT_BUS.addListener(PathCombat::defend);
        PathGameplay.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(PathCommands::register);
        ImaginaryEnergyRecovery.register(NeoForge.EVENT_BUS);
        net.luoshu.srps.neoforge.system.skill.ImaginaryEnergyRelease.register(NeoForge.EVENT_BUS);
    }
}
