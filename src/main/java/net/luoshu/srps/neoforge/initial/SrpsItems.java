package net.luoshu.srps.neoforge.initial;

import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.luoshu.srps.neoforge.path.nihility.ChaosPanaceaItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

// 注册混沌灵药和星穹列车票物品。
public final class SrpsItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(SrpsNeoForge.MOD_ID);
    public static final DeferredItem<ChaosPanaceaItem> CHAOS_PANACEA = ITEMS.register("chaos_panacea",
        () -> new ChaosPanaceaItem(new Item.Properties().stacksTo(1)));
    public static final DeferredItem<Item> STAR_RAIL_TICKET = ITEMS.registerSimpleItem("star_rail_ticket");
    private SrpsItems() {}
}
