package net.luoshu.srps.neoforge.initial;

import java.util.function.Supplier;
import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.luoshu.srps.neoforge.path.general.data.PathHistory;
import net.luoshu.srps.neoforge.path.general.data.PathState;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentDurations;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentLoadout;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentRuntime;
import net.luoshu.srps.neoforge.path.general.talent.PathAbilityRuntime;
import net.luoshu.srps.neoforge.path.general.talent.PathAbilityDesign;
import net.luoshu.srps.neoforge.path.general.talent.PathAbilityCircuitState;
import net.luoshu.srps.neoforge.path.hunt.HuntMarkView;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

// 集中注册命途状态、历史、词条与巡猎标记数据。
public final class SrpsPathData {
    private static final DeferredRegister<AttachmentType<?>> TYPES =
        DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, SrpsNeoForge.MOD_ID);

    public static final Supplier<AttachmentType<net.luoshu.srps.neoforge.path.general.talent.PathInterfaceProgress>> INTERFACE_PROGRESS = TYPES.register("path_interface_progress",
        () -> AttachmentType.builder(() -> net.luoshu.srps.neoforge.path.general.talent.PathInterfaceProgress.EMPTY)
            .serialize(net.luoshu.srps.neoforge.path.general.talent.PathInterfaceProgress.CODEC).copyOnDeath()
            .sync(net.luoshu.srps.neoforge.path.general.talent.PathInterfaceProgress.STREAM_CODEC).build());

    public static final Supplier<AttachmentType<PathState>> PROGRESS = TYPES.register("path_progress",
        () -> AttachmentType.builder(() -> PathState.EMPTY)
            .serialize(PathState.CODEC)
            .copyOnDeath()
            .sync(PathState.STREAM_CODEC)
            .build());

    public static final Supplier<AttachmentType<PathHistory>> HISTORY = TYPES.register("path_history",
        () -> AttachmentType.builder(() -> PathHistory.EMPTY).serialize(PathHistory.CODEC).copyOnDeath().build());

    public static final Supplier<AttachmentType<PathTalentLoadout>> TALENTS = TYPES.register("path_talents",
        () -> AttachmentType.builder(() -> PathTalentLoadout.EMPTY).serialize(PathTalentLoadout.CODEC)
            .copyOnDeath().sync(PathTalentLoadout.STREAM_CODEC).build());

    public static final Supplier<AttachmentType<PathTalentRuntime>> TALENT_RUNTIME = TYPES.register("path_talent_runtime",
        () -> AttachmentType.builder(() -> PathTalentRuntime.EMPTY).build());

    public static final Supplier<AttachmentType<PathAbilityRuntime>> ABILITY_RUNTIME = TYPES.register("path_ability_runtime",
        () -> AttachmentType.builder(() -> PathAbilityRuntime.EMPTY).build());

    public static final Supplier<AttachmentType<PathAbilityDesign>> ABILITY_DESIGNS = TYPES.register("path_ability_designs",
        () -> AttachmentType.builder(() -> PathAbilityDesign.EMPTY).serialize(PathAbilityDesign.CODEC).copyOnDeath().sync(PathAbilityDesign.STREAM_CODEC).build());

    public static final Supplier<AttachmentType<PathAbilityCircuitState>> CIRCUIT_STATE = TYPES.register("path_ability_circuit_state",
        () -> AttachmentType.builder(PathAbilityCircuitState::new).serialize(PathAbilityCircuitState.CODEC).copyOnDeath().build());

    public static final Supplier<AttachmentType<net.luoshu.srps.neoforge.path.general.talent.PathAbilityPresets>> ABILITY_PRESETS = TYPES.register("path_ability_presets",
        () -> AttachmentType.builder(() -> net.luoshu.srps.neoforge.path.general.talent.PathAbilityPresets.EMPTY)
            .serialize(net.luoshu.srps.neoforge.path.general.talent.PathAbilityPresets.CODEC).copyOnDeath().build());

    public static final Supplier<AttachmentType<HuntMarkView>> HUNT_MARKS = TYPES.register("hunt_marks",
        () -> AttachmentType.builder(() -> HuntMarkView.EMPTY)
            .sync(HuntMarkView.STREAM_CODEC).build());

    public static final Supplier<AttachmentType<PathTalentDurations>> TALENT_DURATIONS = TYPES.register("path_talent_durations",
        () -> AttachmentType.builder(() -> PathTalentDurations.EMPTY).serialize(PathTalentDurations.CODEC)
            .copyOnDeath().sync(PathTalentDurations.STREAM_CODEC).build());

    private SrpsPathData() {}

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }
}
