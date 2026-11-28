package net.luoshu.srps.neoforge;

import net.luoshu.srps.neoforge.config.*;
import net.luoshu.srps.neoforge.registry.SrpsRegistries;
import net.luoshu.srps.neoforge.network.*;
import net.luoshu.srps.neoforge.system.path.general.command.PathCommands;
import net.luoshu.srps.neoforge.system.path.general.gameplay.*;
import net.luoshu.srps.neoforge.system.path.general.progression.ImaginaryEnergyRecovery;
import net.luoshu.srps.neoforge.ui.overview.PathMenu;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.luoshu.srps.neoforge.system.skill.ImaginaryEnergyRelease;

@Mod(SrpsNeoForge.MOD_ID)
public final class SrpsNeoForge {
    public static final String MOD_ID = "srps";

    public SrpsNeoForge(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, PathUiConfig.SPEC);
        container.registerConfig(ModConfig.Type.SERVER, PathAbilityConfig.SPEC, "srps-abilities-server.toml");
        SrpsRegistries.register(modBus);
        modBus.addListener(PathMovementSync::register);
        modBus.addListener(BoxPreviewSync::register);
        modBus.addListener(AmberCoatingSync::register);
        modBus.addListener(EnergyHitPayload::register);
        modBus.addListener(EnergyBeamEndPayload::register);
        modBus.addListener(SkillActivationPayload::register);
        modBus.addListener(EnergyPresetSelection::register);
        modBus.addListener(EnergyShortfallPayload::register);
        modBus.addListener(HeldKeysPayload::register);
        modBus.addListener(AccessoryPayloads::register);
        modBus.addListener(NodeParticlePayload::register);
        modBus.addListener(NodeMusicPayload::register);
        modBus.addListener(ErosionDarknessSync::register);
        modBus.addListener(InactivePathNoticePayload::register);
        modBus.addListener(ErosionPossessionSync::register);
        PathMenu.register();
        NeoForge.EVENT_BUS.addListener(PathCombat::attack);
        NeoForge.EVENT_BUS.addListener(net.luoshu.srps.neoforge.item.PathAccessory::checkCarried);
        NeoForge.EVENT_BUS.addListener(PathCombat::defend);
        PathGameplay.register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(PathCommands::register);
        NeoForge.EVENT_BUS.addListener(net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu::closed);
        ImaginaryEnergyRecovery.register(NeoForge.EVENT_BUS);
        ImaginaryEnergyRelease.register(NeoForge.EVENT_BUS);
    }
}
