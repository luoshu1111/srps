package net.luoshu.srps.neoforge.item;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.*;
import net.neoforged.neoforge.registries.*;

public final class ReferenceChestLoot extends LootModifier {
    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> TYPES=DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS,"srps");
    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>,MapCodec<ReferenceChestLoot>> TYPE=TYPES.register("reference_chest",
        () -> RecordCodecBuilder.mapCodec(i -> codecStart(i).and(Codec.floatRange(0,1).fieldOf("chance").forGetter(m -> m.chance))
            .apply(i,ReferenceChestLoot::new)));
    private final float chance;
    public ReferenceChestLoot(LootItemCondition[] conditions,float chance) {super(conditions);this.chance=chance;}
    @Override public MapCodec<? extends IGlobalLootModifier> codec() {return TYPE.get();}
    @Override protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot,LootContext context) {
        var id=context.getQueriedLootTableId();
        var level=context.getLevel();
        var table=level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE,id));
        if((table.getParamSet()==LootContextParamSets.CHEST || id.getPath().startsWith("chests/")) && context.getRandom().nextFloat()<chance) {
            var page=PathReferencePage.roll(level.registryAccess(),context.getRandom());
            if(!page.isEmpty())loot.add(page);
        }
        return loot;
    }
}
