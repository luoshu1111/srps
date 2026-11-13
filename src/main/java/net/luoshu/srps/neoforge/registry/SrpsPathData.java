package net.luoshu.srps.neoforge.registry;

import java.util.function.Supplier;
import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.luoshu.srps.neoforge.system.path.general.data.PathHistory;
import net.luoshu.srps.neoforge.system.path.general.data.PathState;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilitySourceConfig;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityCircuitState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// 注册命途进度、来源配置、节点图与执行预算。
public final class SrpsPathData {
    private static final DeferredRegister<AttachmentType<?>> TYPES =
        DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, SrpsNeoForge.MOD_ID);

    public static final Supplier<AttachmentType<net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceProgress>> INTERFACE_PROGRESS = TYPES.register("path_interface_progress",
        () -> AttachmentType.builder(() -> net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceProgress.EMPTY)
            .serialize(net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceProgress.CODEC).copyOnDeath()
            .sync(net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceProgress.STREAM_CODEC).build());

    public static final Supplier<AttachmentType<PathState>> PROGRESS = TYPES.register("path_progress",
        () -> AttachmentType.builder(() -> PathState.EMPTY)
            .serialize(PathState.CODEC)
            .copyOnDeath()
            .sync(PathState.STREAM_CODEC)
            .build());

    public static final Supplier<AttachmentType<PathHistory>> HISTORY = TYPES.register("path_history",
        () -> AttachmentType.builder(() -> PathHistory.EMPTY).serialize(PathHistory.CODEC).copyOnDeath().build());

    public static final Supplier<AttachmentType<net.luoshu.srps.neoforge.system.path.abundance.ErosionState>> EROSION = TYPES.register("erosion",
        () -> AttachmentType.builder(() -> net.luoshu.srps.neoforge.system.path.abundance.ErosionState.EMPTY)
            .serialize(net.luoshu.srps.neoforge.system.path.abundance.ErosionState.CODEC).copyOnDeath()
            .sync((holder,player) -> holder==player,net.minecraft.network.codec.ByteBufCodecs.fromCodec(net.luoshu.srps.neoforge.system.path.abundance.ErosionState.CODEC)).build());

    public static final Supplier<AttachmentType<Integer>> EROSION_STAGE = TYPES.register("erosion_stage",
        () -> AttachmentType.builder(() -> 0).sync(net.minecraft.network.codec.ByteBufCodecs.VAR_INT).build());

    public static final Supplier<AttachmentType<java.util.Map<String,Double>>> SUMMON_EROSION_RETURNS = TYPES.register("summon_erosion_returns",
        () -> AttachmentType.builder(() -> java.util.Map.<String,Double>of()).serialize(com.mojang.serialization.Codec.unboundedMap(
            com.mojang.serialization.Codec.STRING,com.mojang.serialization.Codec.doubleRange(0,1000).validate(value -> Double.isFinite(value)
                ?com.mojang.serialization.DataResult.success(value):com.mojang.serialization.DataResult.error(() -> "返还侵蚀无效")))).build());

    public static final Supplier<AttachmentType<PathAbilitySourceConfig>> ABILITY_SOURCES = TYPES.register("path_ability_sources",
        () -> AttachmentType.builder(() -> PathAbilitySourceConfig.EMPTY).serialize(PathAbilitySourceConfig.CODEC)
            .copyOnDeath().sync(PathAbilitySourceConfig.STREAM_CODEC).build());

    public static final Supplier<AttachmentType<PathAbilityDesign>> ABILITY_DESIGNS = TYPES.register("path_ability_designs",
        () -> AttachmentType.builder(() -> PathAbilityDesign.EMPTY).serialize(PathAbilityDesign.CODEC).copyOnDeath().sync(PathAbilityDesign.STREAM_CODEC).build());

    public static final Supplier<AttachmentType<PathAbilityCircuitState>> CIRCUIT_STATE = TYPES.register("path_ability_circuit_state",
        () -> AttachmentType.builder(PathAbilityCircuitState::new).serialize(PathAbilityCircuitState.CODEC).copyOnDeath().build());

    public static final Supplier<AttachmentType<net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityPresets>> ABILITY_PRESETS = TYPES.register("path_ability_presets",
        () -> AttachmentType.builder(() -> net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityPresets.EMPTY)
            .serialize(net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityPresets.CODEC).copyOnDeath().build());

    private SrpsPathData() {}

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }
}
