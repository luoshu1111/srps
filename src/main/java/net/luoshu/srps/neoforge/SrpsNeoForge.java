package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.initial.SrpsInitial;
import net.luoshu.srps.neoforge.network.SrpsDevourNetwork;
import net.luoshu.srps.neoforge.path.general.command.PathCommands;
import net.luoshu.srps.neoforge.path.general.gameplay.PathCombat;
import net.luoshu.srps.neoforge.path.general.gameplay.PathGameplay;
import net.luoshu.srps.neoforge.path.general.progression.ImaginaryEnergyRecovery;
import net.luoshu.srps.neoforge.path.general.progression.WeatheringCurseEffect;
import net.luoshu.srps.neoforge.ui.PathMenu;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

@Mod(SrpsNeoForge.MOD_ID)
public final class SrpsNeoForge {
    public static final String MOD_ID = "srps";

    public SrpsNeoForge(IEventBus modBus, net.neoforged.fml.ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT, net.luoshu.srps.neoforge.ui.PathUiConfig.SPEC);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER, net.luoshu.srps.neoforge.path.general.talent.PathAbilityConfig.SPEC,"srps-abilities-server.toml");
        SrpsInitial.register(modBus);
        modBus.addListener(net.luoshu.srps.neoforge.network.SrpsMobilityNetwork::register);
        // modBus.addListener(SrpsDevourNetwork::register);
        PathMenu.register();
        NeoForge.EVENT_BUS.addListener(PathCombat::attack);
        NeoForge.EVENT_BUS.addListener(PathCombat::defend);
        // NeoForge.EVENT_BUS.addListener(WeatheringCurseEffect::tick);
        PathGameplay.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(PathCommands::register);
        ImaginaryEnergyRecovery.register(NeoForge.EVENT_BUS);
    }
}
