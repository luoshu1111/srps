package net.luoshu.srps.neoforge.ui.common;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import com.lowdragmc.lowdraglib2.gui.ui.elements.BindableValue;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import com.lowdragmc.lowdraglib2.gui.ui.elements.ScrollerView;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.client.ui.PathVisuals;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class PathUiSupport {
    private PathUiSupport() {}
    public static void open(ServerPlayer player,ResourceLocation id) {
        if(player.containerMenu instanceof com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu menu
            && java.util.stream.Stream.of("#paths-shell","#skill-tree-shell","#ability-shell","#imaginary-energy-shell")
                .anyMatch(selector -> menu.getModularUI().select(selector).findAny().isPresent()))player.doCloseContainer();
        com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType.openUI(player,id);
    }
    public static String points(double value) {
        return java.math.BigDecimal.valueOf(value).setScale(2,java.math.RoundingMode.DOWN).stripTrailingZeros().toPlainString();
    }
    public static void decorateButtons(UIElement root) {
        root.select("button").forEach(button -> {
            if (!button.getClasses().contains("path-card") && !button.getClasses().contains("level-node") && !button.getClasses().contains("branch-node")
                && !button.getClasses().contains("path-preview")
                && !button.getClasses().contains("ability-port")
                && !button.getClasses().contains("ability-square")
                && !button.getClasses().contains("graph-setting-choice")
                && !button.getClasses().contains("ability-expand") && !button.getClasses().contains("__slider_handle__"))
                PathVisuals.button(button);
        });
    }
    public static ModularUI finish(UIElement root, Player player) {
        return finish(root, player, null);
    }
    public static ModularUI finish(UIElement root, Player player, UIElement navigation) {
        if (player.level().isClientSide()) {
            PathVisuals.frame(root, true);
            decorateButtons(root);
            if (navigation != null) decorateButtons(navigation);
        }
        var viewport=new ScrollerView();viewport.setId("path-ui-viewport");
        viewport.scrollerStyle(s -> s.mode(com.lowdragmc.lowdraglib2.gui.ui.data.ScrollerMode.BOTH)
            .verticalScrollDisplay(com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay.AUTO)
            .horizontalScrollDisplay(com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay.AUTO).scrollerViewStyle(4));
        viewport.viewPort.layout(l -> l.paddingAll(0));
        viewport.viewContainer.layout(l -> l.paddingAll(0));
        viewport.horizontalScroller.addClass("path-ui-scroller");viewport.verticalScroller.addClass("path-ui-scroller");
        viewport.horizontalScroller.layout(l -> l.height(4));viewport.verticalScroller.layout(l -> l.width(4));
        if(player.level().isClientSide())viewport.viewPort.style(s -> s.backgroundTexture(com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture.EMPTY));
        var scaledBounds=new UIElement();scaledBounds.setAllowHitTest(false);
        scaledBounds.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0));
        root.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0));
        scaledBounds.addChild(root);viewport.addScrollViewChild(scaledBounds);
        if (navigation != null) scaledBounds.addChild(navigation);
        if(player.level().isClientSide())net.luoshu.srps.neoforge.client.ui.UiSounds.attach(viewport);
        var ui=ModularUI.of(UI.of(viewport, player.level().isClientSide()?net.luoshu.srps.neoforge.client.ui.PathUiSkin.stylesheets():java.util.List.of(StylesheetManager.INSTANCE.getStylesheetSafe(StylesheetManager.MC),
            StylesheetManager.INSTANCE.getStylesheetSafe(ResourceLocation.fromNamespaceAndPath("srps", "lss/paths.lss")),
            StylesheetManager.INSTANCE.getStylesheetSafe(ResourceLocation.fromNamespaceAndPath("srps", "lss/ability_graph.lss")),
            StylesheetManager.INSTANCE.getStylesheetSafe(ResourceLocation.fromNamespaceAndPath("srps", "lss/path_theme.lss"))),
            size -> {
                float preferred=player.level().isClientSide()?PathUiConfig.SCALE.get().floatValue():1f;
                float availableWidth=Math.max(1,size.getWidth()-16),availableHeight=Math.max(1,size.getHeight()-16);
                float referenceWidth=size.getWidth(),referenceHeight=size.getHeight();
                if(player.level().isClientSide()) {
                    var window=net.minecraft.client.Minecraft.getInstance().getWindow();
                    int referenceScale=window.calculateScale(5,false);
                    referenceWidth=(float)Math.ceil(window.getWidth()/(double)referenceScale);
                    referenceHeight=(float)Math.ceil(window.getHeight()/(double)referenceScale);
                }
                float baseWidth=Math.min(640,Math.max(1,referenceWidth-16)),baseHeight=Math.min(360,Math.max(1,referenceHeight-16));
                float scale=preferred;
                float navigationWidth = navigation == null ? 0 : MainPageNavigation.WIDTH;
                root.layout(l -> l.left(navigationWidth * scale).width(Math.max(1, baseWidth - navigationWidth)).height(baseHeight));
                root.transform(t -> t.pivot(0,0).scale(scale));
                if (navigation != null) {
                    navigation.layout(l -> l.height(baseHeight));
                    navigation.transform(t -> t.pivot(0,0).scale(scale));
                }
                float width=Math.round(baseWidth*scale),height=Math.round(baseHeight*scale);
                var display=width>availableWidth || height>availableHeight
                    ?com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay.AUTO:com.lowdragmc.lowdraglib2.gui.ui.data.ScrollDisplay.NEVER;
                viewport.scrollerStyle(s -> s.horizontalScrollDisplay(display).verticalScrollDisplay(display));
                scaledBounds.layout(l -> l.width(width).height(height));
                viewport.viewContainer.layout(l -> l.width(width).height(height));
                return com.lowdragmc.lowdraglib2.math.Size.of(Math.round(Math.min(availableWidth,width)),Math.round(Math.min(availableHeight,height)));
            }), player);
        if(player.level().isClientSide())net.luoshu.srps.neoforge.client.ui.PathUiSkin.attach(ui,root);
        return ui;
    }
    public static BindableValue<Integer> state(Player player, PathType path) {
        var state=new BindableValue<Integer>(0);state.setDisplay(false);
        state.bind(DataBindingBuilder.intValS2C(() -> PathData.get(player).selection().primary().filter(path::equals).isPresent()?2:PathData.get(player).selection().unlocked().contains(path)?1:0).build());
        return state;
    }
    public static void enabled(UIElement parent,Button button,java.util.function.Supplier<Boolean> condition) {
        button.setActive(false);var value=new BindableValue<Boolean>(false);value.setDisplay(false);
        value.registerValueListener(v -> button.setActive(Boolean.TRUE.equals(v)));
        value.bind(DataBindingBuilder.boolS2C(condition).build());parent.addChild(value);
    }
    public static Button action(Player player,String label,Consumer<ServerPlayer> operation,net.minecraft.network.chat.Component[] message) {
        return new Button().setText(label).setOnServerClick(event -> {
            if(event.button!=0 || !(player instanceof ServerPlayer target) || !target.isAlive() || target.isSpectator()) return;
            try { operation.accept(target);message[0]=Texts.component("srps.path_ui_support.text_1", label); }
            catch(IllegalArgumentException | ArithmeticException exception) {message[0]=Texts.component(Texts.message(exception));}
        });
    }
}
