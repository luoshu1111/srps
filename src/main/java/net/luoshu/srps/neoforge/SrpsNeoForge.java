package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.path.general.gameplay.PathGameplay;

import net.neoforged.fml.common.Mod;
import net.luoshu.srps.neoforge.path.general.command.PathCommands;
import net.luoshu.srps.neoforge.player.ImaginaryEnergyRecovery;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

@Mod(SrpsNeoForge.MOD_ID)
public final class SrpsNeoForge {
    public static final String MOD_ID = "srps";

    public SrpsNeoForge(IEventBus modBus) {
        net.luoshu.srps.neoforge.initial.SrpsInitial.register(modBus);
        net.luoshu.srps.neoforge.ui.PathMenu.register();
        NeoForge.EVENT_BUS.addListener(net.luoshu.srps.neoforge.player.PathCombat::attack);
        NeoForge.EVENT_BUS.addListener(net.luoshu.srps.neoforge.player.PathCombat::defend);
        NeoForge.EVENT_BUS.addListener(net.luoshu.srps.neoforge.player.WeatheringCurseEffect::tick);
        net.luoshu.srps.neoforge.path.general.gameplay.PathGameplay.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(PathCommands::register);
        ImaginaryEnergyRecovery.register(NeoForge.EVENT_BUS);
    }
}
