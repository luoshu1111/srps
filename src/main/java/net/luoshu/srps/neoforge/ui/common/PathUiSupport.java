package net.luoshu.srps.neoforge.ui.common;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.config.PathUiConfig;
import com.lowdragmc.lowdraglib2.gui.sync.bindings.impl.DataBindingBuilder;
import com.lowdragmc.lowdraglib2.gui.ui.*;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.style.StylesheetManager;
import dev.vfyjxf.taffy.style.TaffyPosition;
import java.util.function.*;
import net.luoshu.srps.neoforge.client.ui.*;
import net.luoshu.srps.neoforge.client.hud.ImaginaryEnergyHud;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import com.lowdragmc.lowdraglib2.gui.factory.PlayerUIMenuType;
import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import com.lowdragmc.lowdraglib2.gui.ui.data.*;
import com.lowdragmc.lowdraglib2.math.Size;
import java.math.*;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class PathUiSupport {
    private PathUiSupport() {}
    public static void open(ServerPlayer player,ResourceLocation id) {
        if(player.containerMenu instanceof ModularUIContainerMenu menu
            && Stream.of("#paths-shell","#skill-tree-shell","#ability-shell","#imaginary-energy-shell")
                .anyMatch(selector -> menu.getModularUI().select(selector).findAny().isPresent()))player.doCloseContainer();
        PlayerUIMenuType.openUI(player,id);
    }
    public static String points(double value) {
        return BigDecimal.valueOf(value).setScale(2,RoundingMode.DOWN).stripTrailingZeros().toPlainString();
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
        if (navigation != null) root.addChild(navigation);
        if (player.level().isClientSide()) {
            PathVisuals.frame(root, true);
            decorateButtons(root);
        }
        var viewport=new ScrollerView();viewport.setId("path-ui-viewport");
        viewport.scrollerStyle(s -> s.mode(ScrollerMode.BOTH)
            .verticalScrollDisplay(ScrollDisplay.AUTO)
            .horizontalScrollDisplay(ScrollDisplay.AUTO).scrollerViewStyle(4));
        viewport.viewPort.layout(l -> l.paddingAll(0));
        viewport.viewContainer.layout(l -> l.paddingAll(0));
        viewport.horizontalScroller.addClass("path-ui-scroller");viewport.verticalScroller.addClass("path-ui-scroller");
        viewport.horizontalScroller.layout(l -> l.height(4));viewport.verticalScroller.layout(l -> l.width(4));
        if(player.level().isClientSide())viewport.viewPort.style(s -> s.backgroundTexture(IGuiTexture.EMPTY));
        var scaledBounds=new UIElement();scaledBounds.setAllowHitTest(false);
        scaledBounds.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0));
        root.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).left(0).top(0));
        scaledBounds.addChild(root);viewport.addScrollViewChild(scaledBounds);
        if(player.level().isClientSide())UiSounds.attach(viewport);
        var ui=ModularUI.of(UI.of(viewport, player.level().isClientSide()?PathUiSkin.stylesheets():List.of(StylesheetManager.INSTANCE.getStylesheetSafe(StylesheetManager.MC),
            StylesheetManager.INSTANCE.getStylesheetSafe(ResourceLocation.fromNamespaceAndPath("srps", "lss/paths.lss")),
            StylesheetManager.INSTANCE.getStylesheetSafe(ResourceLocation.fromNamespaceAndPath("srps", "lss/ability_graph.lss")),
            StylesheetManager.INSTANCE.getStylesheetSafe(ResourceLocation.fromNamespaceAndPath("srps", "lss/path_theme.lss"))),
            size -> {
                float preferred=player.level().isClientSide()?PathUiConfig.SCALE.get().floatValue():1f;
                float availableWidth=Math.max(1,size.getWidth()-16),availableHeight=Math.max(1,size.getHeight()-16);
                float referenceWidth=size.getWidth(),referenceHeight=size.getHeight();
                if(player.level().isClientSide()) {
                    var window=Minecraft.getInstance().getWindow();
                    int referenceScale=window.calculateScale(5,false);
                    referenceWidth=(float)Math.ceil(window.getWidth()/(double)referenceScale);
                    referenceHeight=(float)Math.ceil(window.getHeight()/(double)referenceScale);
                }
                float baseWidth=Math.min(640,Math.max(1,referenceWidth-16)),baseHeight=Math.min(360,Math.max(1,referenceHeight-16));
                float scale=preferred;
                root.layout(l -> l.width(baseWidth).height(baseHeight));
                root.transform(t -> t.pivot(0,0).scale(scale));
                float width=Math.round(baseWidth*scale),height=Math.round(baseHeight*scale);
                var display=width>availableWidth || height>availableHeight
                    ?ScrollDisplay.AUTO:ScrollDisplay.NEVER;
                viewport.scrollerStyle(s -> s.horizontalScrollDisplay(display).verticalScrollDisplay(display));
                scaledBounds.layout(l -> l.width(width).height(height));
                viewport.viewContainer.layout(l -> l.width(width).height(height));
                return Size.of(Math.round(Math.min(availableWidth,width)),Math.round(Math.min(availableHeight,height)));
            }), player);
        if(player.level().isClientSide()) {
            PathUiSkin.attach(ui,root);
            if(navigation!=null)ImaginaryEnergyHud.installEditorButton(root);
        }
        return ui;
    }
    public static BindableValue<Integer> state(Player player, PathType path) {
        var state=new BindableValue<Integer>(0);state.setDisplay(false);
        state.bind(DataBindingBuilder.intValS2C(() -> PathData.get(player).selection().primary().filter(path::equals).isPresent()?2:PathData.get(player).selection().unlocked().contains(path)?1:0).build());
        return state;
    }
    public static void enabled(UIElement parent,Button button,Supplier<Boolean> condition) {
        button.setActive(false);var value=new BindableValue<Boolean>(false);value.setDisplay(false);
        value.registerValueListener(v -> button.setActive(Boolean.TRUE.equals(v)));
        value.bind(DataBindingBuilder.boolS2C(condition).build());parent.addChild(value);
    }
    public static Button action(Player player,String label,Consumer<ServerPlayer> operation,Component[] message) {
        return new Button().setText(label).setOnServerClick(event -> {
            if(event.button!=0 || !(player instanceof ServerPlayer target) || !target.isAlive() || target.isSpectator()) return;
            try { operation.accept(target);message[0]=Texts.component("srps.path_ui_support.text_1", label); }
            catch(IllegalArgumentException | ArithmeticException exception) {message[0]=Texts.component(Texts.message(exception));}
        });
    }
    public static UIElement markedSlider(Slider.Horizontal slider, float min, float max, float[] marks, String[] labels) {
        var scale=new UIElement().addClass("ability-slider-scale");scale.setAllowHitTest(false);
        for(int i=0;i<marks.length;i++) {
            float percent=(marks[i]-min)/(max-min)*100;
            var tick=new UIElement().addClass("ability-slider-tick");tick.setAllowHitTest(false);
            tick.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).leftPercent(percent).top(0));scale.addChild(tick);
            var label=new Label().setText(labels[i]);label.addClass("ability-slider-tick-label");label.setAllowHitTest(false);
            if(i==0)label.addClass("first-tick");else if(i==marks.length-1)label.addClass("last-tick");
            float pivot=i==0?0:i==marks.length-1?1:.5f;
            label.layout(l -> l.positionType(TaffyPosition.ABSOLUTE).leftPercent(percent).top(3).marginLeft(-24*pivot));scale.addChild(label);
        }
        return new UIElement().addClass("ability-slider-control").addChildren(slider,scale);
    }
}
