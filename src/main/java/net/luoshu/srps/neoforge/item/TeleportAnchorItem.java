package net.luoshu.srps.neoforge.item;

import java.util.List;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.luoshu.srps.neoforge.system.path.trailblaze.TeleportAnchors;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.*;
import software.bernie.geckolib.util.GeckoLibUtil;

public final class TeleportAnchorItem extends BlockItem implements GeoItem {
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    @Override public AnimatableInstanceCache getAnimatableInstanceCache() { return cache; }

    @Override public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, state -> state.setAndContinue(IDLE)));
    }

    public TeleportAnchorItem(Block block, Properties properties) { super(block, properties); }

    @Override public boolean canBeHurtBy(ItemStack stack, DamageSource source) { return false; }

    public static Component bindingStatus(ItemStack stack) {
        var id = stack.get(TeleportAnchors.ID);
        return id == null ? Texts.component("srps.anchor.unbound").withStyle(ChatFormatting.GRAY)
            : Texts.component("srps.anchor.bound",id.toString().substring(0,8)).withStyle(ChatFormatting.GOLD);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack,context,lines,flag);
        lines.add(bindingStatus(stack));
        lines.add(Texts.component(stack.has(TeleportAnchors.ID) ? "srps.anchor.position_hint" : "srps.anchor.binding_hint")
            .withStyle(ChatFormatting.GRAY));
    }

    @Override public boolean onEntityItemUpdate(ItemStack stack, ItemEntity item) {
        TeleportAnchors.track(item);
        return false;
    }

    @Override public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private GeoItemRenderer<TeleportAnchorItem> renderer;

            @Override public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                if (renderer == null) {
                    renderer = new GeoItemRenderer<>(new DefaultedBlockGeoModel<>(ResourceLocation.parse("srps:teleport_anchor")));
                    renderer.addRenderLayer(new AutoGlowingGeoLayer<>(renderer));
                }
                return renderer;
            }
        });
    }
}
