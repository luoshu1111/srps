package net.luoshu.srps.neoforge.initial;

import java.util.Map;
import java.util.function.Supplier;
import com.mojang.serialization.Codec;
import net.luoshu.srps.neoforge.path.general.talent.AffixType;
import net.luoshu.srps.neoforge.path.propagation.InheritedGenes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.*;

// 集中注册子代遗传与待产卵遗传状态。
public final class SrpsInheritanceData {
    private static final DeferredRegister<AttachmentType<?>> TYPES=DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES,"srps");
    public static final Supplier<AttachmentType<InheritedGenes>> GENES=TYPES.register("inherited_genes",() -> AttachmentType.builder(() -> InheritedGenes.EMPTY).serialize(InheritedGenes.CODEC).build());
    public static final Supplier<AttachmentType<InheritedGenes>> BROOD=TYPES.register("brood_genes",() -> AttachmentType.builder(() -> InheritedGenes.EMPTY).serialize(InheritedGenes.CODEC).build());
    public static final Supplier<AttachmentType<Boolean>> EXTRA_EGG=TYPES.register("extra_egg",() -> AttachmentType.builder(() -> false).serialize(Codec.BOOL).build());
    private SrpsInheritanceData() {}
    public static void register(IEventBus bus) {TYPES.register(bus);}
}
