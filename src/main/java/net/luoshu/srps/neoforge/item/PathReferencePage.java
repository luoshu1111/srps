package net.luoshu.srps.neoforge.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.ability.PathReferencePreset.Reference;
import net.minecraft.core.*;
import net.minecraft.core.component.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.Util;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.*;

public final class PathReferencePage extends Item {
    public record Inscription(Reference preset,UUID copy,int wear) {
        static final Codec<Inscription> CODEC=RecordCodecBuilder.create(i -> i.group(
            Reference.CODEC.fieldOf("preset").forGetter(Inscription::preset),
            UUIDUtil.CODEC.fieldOf("copy").forGetter(Inscription::copy),
            Codec.intRange(1,21).fieldOf("wear").forGetter(Inscription::wear)
        ).apply(i,Inscription::new));
    }
    public static final DeferredRegister.Items ITEMS=DeferredRegister.createItems("srps");
    public static final DeferredItem<PathReferencePage> ITEM=ITEMS.registerItem("path_reference_page",PathReferencePage::new,new Properties().durability(64));
    public static final DeferredRegister.DataComponents COMPONENTS=DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE,"srps");
    public static final DeferredHolder<DataComponentType<?>,DataComponentType<Inscription>> CONTENT=COMPONENTS.registerComponentType(
        "reference_page",builder -> builder.persistent(Inscription.CODEC).cacheEncoding());
    private static final DeferredHolder<DataComponentType<?>,DataComponentType<Long>> LAST_ACTIVATION=COMPONENTS.registerComponentType(
        "reference_last_activation",builder -> builder.persistent(Codec.LONG));
    private static final int COOLDOWN_TICKS=10;
    public PathReferencePage(Properties properties) {super(properties);}

    public static Inscription chargedContent(ItemStack stack) {
        return stack.is(ITEM) && stack.getDamageValue()<stack.getMaxDamage()?stack.get(CONTENT):null;
    }

    public static boolean spendUse(ItemStack stack,Inscription page,long now) {
        var last=stack.get(LAST_ACTIVATION);
        if(last!=null && now>=last && now-last<COOLDOWN_TICKS)return false;
        stack.set(LAST_ACTIVATION,now);
        stack.setDamageValue(Math.clamp((long)stack.getDamageValue()+page.wear(),0,stack.getMaxDamage()));
        return true;
    }

    public static ItemStack creativeStack(Holder.Reference<PathReferencePreset> entry) {
        var preset=entry.value();
        var id=entry.key().location();
        var stack=new ItemStack(ITEM.get());
        stack.set(CONTENT,new Inscription(new Reference(id,preset),Util.NIL_UUID,preset.wear));
        stack.set(DataComponents.ITEM_NAME,Texts.component(preset.titleKey(id)));
        preset.uses.ifPresent(uses -> stack.set(DataComponents.MAX_DAMAGE,uses*preset.wear));
        return stack;
    }

    public static Inscription assignCopyId(ItemStack stack) {
        var page=stack.get(CONTENT);
        if(page!=null && page.copy().equals(Util.NIL_UUID)) {
            page=new Inscription(page.preset(),UUID.randomUUID(),page.wear());
            stack.set(CONTENT,page);
        }
        return page;
    }

    public static ItemStack roll(RegistryAccess access,RandomSource random) {
        var registry=access.registryOrThrow(PathReferencePreset.REGISTRY);
        long total=0;
        for(var entry:registry)total+=entry.weight;
        if(total==0)return ItemStack.EMPTY;
        double pick=random.nextDouble()*total;
        for(var entry:registry.entrySet()) {
            var preset=entry.getValue();
            pick-=preset.weight;
            if(pick>=0)continue;
            var stack=new ItemStack(ITEM.get());
            stack.set(CONTENT,new Inscription(new Reference(entry.getKey().location(),preset),UUID.randomUUID(),preset.wear));
            int durability=preset.uses.map(uses -> uses*preset.wear)
                .orElseGet(() -> random.nextIntBetweenInclusive(Math.max(5,3*preset.wear),64));
            stack.set(DataComponents.MAX_DAMAGE,durability);
            return stack;
        }
        return ItemStack.EMPTY;
    }

    private static void initialize(ItemStack stack,Level level) {
        if(level.isClientSide || assignCopyId(stack)!=null)return;
        var rolled=roll(level.registryAccess(),level.random);
        if(!rolled.isEmpty())stack.applyComponents(rolled.getComponentsPatch());
    }
    @Override public void inventoryTick(ItemStack stack,Level level,Entity owner,int slot,boolean selected) {
        initialize(stack,level);
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if(player instanceof ServerPlayer server) {
            initialize(stack,level);
            var inscription=stack.get(CONTENT);
            if(inscription==null)return InteractionResultHolder.fail(stack);
            boolean learned=PathAbilityPresets.learn(server,inscription.preset());
            Component title=Texts.component(inscription.preset().titleKey(server.registryAccess()));
            server.displayClientMessage(Texts.component(learned?"srps.reference.learned":"srps.reference.known",title),true);
        }
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }

    public static boolean listens(Player player,PathAbilityRule.Trigger<?> trigger) {
        var inventory=player.getInventory();
        for(int i=0;i<inventory.getContainerSize();i++) {
            var content=chargedContent(inventory.getItem(i));
            if(content==null)continue;
            var preset=content.preset().resolve(player.registryAccess());
            if(preset!=null && preset.routes.stream().anyMatch(r -> preset.snapshot.rules().get(r.root()).trigger()==trigger))return true;
        }
        return false;
    }
}
