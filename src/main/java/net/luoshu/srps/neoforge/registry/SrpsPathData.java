package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.system.skill.EnergyParticleColors;
import net.luoshu.srps.neoforge.system.skill.EnergyReleasePresets;

import net.luoshu.srps.neoforge.system.path.preservation.SettledAmber;
import net.luoshu.srps.neoforge.system.path.preservation.AmberCoating;
import java.util.function.Supplier;
import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.luoshu.srps.neoforge.system.path.general.data.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.*;
import com.mojang.serialization.*;
import net.luoshu.srps.neoforge.system.path.hunt.HuntMark;
import net.luoshu.srps.neoforge.system.path.hunt.HuntConversion;
import net.luoshu.srps.neoforge.system.path.elation.EntityResize;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.luoshu.srps.neoforge.system.path.abundance.ErosionState;
import net.minecraft.network.codec.ByteBufCodecs;

public final class SrpsPathData {
    private static final DeferredRegister<AttachmentType<?>> TYPES =
        DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, SrpsNeoForge.MOD_ID);
    public static final Supplier<AttachmentType<EntityResize.Change>> RESIZE = TYPES.register("resize",
        () -> AttachmentType.builder(() -> EntityResize.Change.NONE).serialize(EntityResize.Change.CODEC)
            .sync((holder, player) -> !(holder instanceof net.minecraft.world.entity.LivingEntity)
                && !(holder instanceof net.luoshu.srps.neoforge.entity.misc.TransfiguredBlockEntity),
                ByteBufCodecs.fromCodec(EntityResize.Change.CODEC)).build());
    public static final Supplier<AttachmentType<Double>> APPLIED_RESIZE = TYPES.register("applied_resize",
        () -> AttachmentType.builder(() -> 1.0).build());
    public static final Supplier<AttachmentType<HuntConversion>> HUNT_HEAL_REDUCTION=TYPES.register("hunt_heal_reduction",
        () -> AttachmentType.builder(() -> HuntConversion.EMPTY).serialize(HuntConversion.CODEC).sync(ByteBufCodecs.fromCodec(HuntConversion.CODEC)).build());
    public static final Supplier<AttachmentType<HuntConversion>> HUNT_VULNERABILITY=TYPES.register("hunt_vulnerability",
        () -> AttachmentType.builder(() -> HuntConversion.EMPTY).serialize(HuntConversion.CODEC).sync(ByteBufCodecs.fromCodec(HuntConversion.CODEC)).build());
    public static final Supplier<AttachmentType<Long>> HUNT_APPLY_READY=TYPES.register("hunt_apply_ready",
        () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).build());
    public static final Supplier<AttachmentType<HuntMark>> HUNT_MARK = TYPES.register("hunt_mark",
        () -> AttachmentType.builder(() -> HuntMark.EMPTY).serialize(HuntMark.CODEC).build());
    private static final Codec<Map<ResourceLocation, PathAccessory.Progress>> ACCESSORY_CODEC =
        Codec.unboundedMap(ResourceLocation.CODEC, PathAccessory.Progress.CODEC);
    public static final Supplier<AttachmentType<Map<ResourceLocation, PathAccessory.Progress>>> ACCESSORIES =
        TYPES.register("path_accessories", () -> AttachmentType.builder(() -> Map.<ResourceLocation, PathAccessory.Progress>of())
            .serialize(ACCESSORY_CODEC).copyOnDeath().sync((holder, player) -> holder == player, ByteBufCodecs.fromCodec(ACCESSORY_CODEC)).build());
    private static final Codec<Map<ResourceLocation, java.util.List<ResourceLocation>>> LOADOUT_CODEC =
        Codec.unboundedMap(ResourceLocation.CODEC, PathAccessory.SLOT_LIST_CODEC);
    public static final Supplier<AttachmentType<Map<ResourceLocation, java.util.List<ResourceLocation>>>> ACCESSORY_LOADOUTS =
        TYPES.register("path_accessory_loadouts", () -> AttachmentType.builder(() -> Map.<ResourceLocation, java.util.List<ResourceLocation>>of())
            .serialize(LOADOUT_CODEC).copyOnDeath().sync((holder,player) -> holder == player, ByteBufCodecs.fromCodec(LOADOUT_CODEC)).build());
    public static final Supplier<AttachmentType<java.util.Set<UUID>>> BOUND_ANCHORS = TYPES.register("bound_anchors",
        () -> AttachmentType.builder(() -> java.util.Set.<UUID>of())
            .serialize(net.minecraft.core.UUIDUtil.CODEC.listOf().xmap(java.util.Set::copyOf,java.util.List::copyOf)).copyOnDeath().build());
    public static final Supplier<AttachmentType<net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings>> ENERGY_RELEASE_SETTINGS =
        TYPES.register("energy_release_settings", () -> AttachmentType.builder(() -> net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings.DEFAULT)
            .serialize(net.luoshu.srps.neoforge.system.skill.EnergyReleaseSettings.STORAGE_CODEC).copyOnDeath().build());
    public static final Supplier<AttachmentType<EnergyReleasePresets>> ENERGY_RELEASE_PRESETS =
        TYPES.register("energy_release_presets", () -> AttachmentType.builder(() -> EnergyReleasePresets.EMPTY)
            .serialize(EnergyReleasePresets.CODEC).copyOnDeath()
            .sync((holder, player) -> holder == player, ByteBufCodecs.fromCodec(EnergyReleasePresets.CODEC)).build());
    public static final Supplier<AttachmentType<EnergyParticleColors>> ENERGY_PARTICLE_COLORS =
        TYPES.register("energy_particle_colors", () -> AttachmentType.builder(() -> EnergyParticleColors.DEFAULT)
            .serialize(EnergyParticleColors.CODEC).copyOnDeath().build());

    public static final Supplier<AttachmentType<java.util.Set<String>>> NODE_UNLOCKS = TYPES.register("path_node_unlocks",
        () -> AttachmentType.builder(() -> java.util.Set.<String>of())
            .serialize(Codec.STRING.listOf().xmap(java.util.Set::copyOf,java.util.List::copyOf)).copyOnDeath()
            .sync(ByteBufCodecs.fromCodec(Codec.STRING.listOf().xmap(java.util.Set::copyOf,java.util.List::copyOf))).build());

    public static final Supplier<AttachmentType<SettledAmber>> SETTLED_AMBER=
        TYPES.register("settled_amber",() -> AttachmentType.serializable(SettledAmber::new).build());
    public static final Supplier<AttachmentType<AmberCoating>> AMBER_COATING =
        TYPES.register("amber_coating", () -> AttachmentType.builder(AmberCoating::new).build());

    public static final Supplier<AttachmentType<PathInterfaceProgress>> INTERFACE_PROGRESS = TYPES.register("path_interface_progress",
        () -> AttachmentType.builder(() -> PathInterfaceProgress.EMPTY)
            .serialize(PathInterfaceProgress.CODEC).copyOnDeath()
            .sync(PathInterfaceProgress.STREAM_CODEC).build());

    public static final Supplier<AttachmentType<PathState>> PROGRESS = TYPES.register("path_progress",
        () -> AttachmentType.builder(() -> PathState.EMPTY)
            .serialize(PathState.CODEC)
            .copyOnDeath()
            .sync(PathState.STREAM_CODEC)
            .build());

    public static final Supplier<AttachmentType<PathHistory>> HISTORY = TYPES.register("path_history",
        () -> AttachmentType.builder(() -> PathHistory.EMPTY).serialize(PathHistory.CODEC).copyOnDeath().build());

    public static final Supplier<AttachmentType<ErosionState>> EROSION = TYPES.register("erosion",
        () -> AttachmentType.builder(() -> ErosionState.EMPTY)
            .serialize(ErosionState.CODEC).copyOnDeath()
            .sync((holder,player) -> holder==player,ByteBufCodecs.fromCodec(ErosionState.CODEC)).build());

    public static final Supplier<AttachmentType<Boolean>> VOIDRANGER=TYPES.register("voidranger",
        () -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).sync(ByteBufCodecs.BOOL).build());
    public static final Supplier<AttachmentType<Integer>> EROSION_STAGE = TYPES.register("erosion_stage",
        () -> AttachmentType.builder(() -> 0).sync(ByteBufCodecs.VAR_INT).build());

    public static final Supplier<AttachmentType<Map<String,Double>>> SUMMON_EROSION_RETURNS = TYPES.register("summon_erosion_returns",
        () -> AttachmentType.builder(() -> Map.<String,Double>of()).serialize(Codec.unboundedMap(
            Codec.STRING,Codec.doubleRange(0,1000).validate(value -> Double.isFinite(value)
                ?DataResult.success(value):DataResult.error(() -> "srps.srps_path_data.text_1")))).build());

    public static final Supplier<AttachmentType<PathAbilitySourceConfig>> ABILITY_SOURCES = TYPES.register("path_ability_sources",
        () -> AttachmentType.builder(() -> PathAbilitySourceConfig.EMPTY).serialize(PathAbilitySourceConfig.CODEC)
            .copyOnDeath().sync(PathAbilitySourceConfig.STREAM_CODEC).build());

    public static final Supplier<AttachmentType<PathAbilityDesign>> ABILITY_DESIGNS = TYPES.register("path_ability_designs",
        () -> AttachmentType.builder(() -> PathAbilityDesign.EMPTY).serialize(PathAbilityDesign.CODEC).copyOnDeath().sync(PathAbilityDesign.STREAM_CODEC).build());

    public static final Supplier<AttachmentType<PathAbilityCircuitState>> CIRCUIT_STATE = TYPES.register("path_ability_circuit_state",
        () -> AttachmentType.builder(PathAbilityCircuitState::new).serialize(PathAbilityCircuitState.CODEC).copyOnDeath().build());

    public static final Supplier<AttachmentType<PathAbilityPresets>> ABILITY_PRESETS = TYPES.register("path_ability_presets",
        () -> AttachmentType.builder(() -> PathAbilityPresets.EMPTY)
            .serialize(PathAbilityPresets.CODEC).copyOnDeath().build());

    public static final Supplier<AttachmentType<Map<String,PathReferencePreset.Reference>>> REFERENCE_LIBRARY=TYPES.register("reference_library",
        () -> AttachmentType.builder(() -> Map.<String,PathReferencePreset.Reference>of())
            .serialize(Codec.unboundedMap(Codec.STRING,PathReferencePreset.Reference.CODEC)).copyOnDeath().build());

    public static final Supplier<AttachmentType<Map<UUID,PathAbilityCircuitState>>> REFERENCE_STATES=TYPES.register("reference_states",
        () -> AttachmentType.<Map<UUID,PathAbilityCircuitState>>builder(() -> new HashMap<>()).build());

    private SrpsPathData() {}

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }
}
