package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerScreen;
import com.lowdragmc.lowdraglib2.gui.ui.elements.*;
import com.lowdragmc.lowdraglib2.gui.ui.event.*;
import net.luoshu.srps.neoforge.SrpsNeoForge;
import net.luoshu.srps.neoforge.ui.ability.PathAbilityCanvas;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

@EventBusSubscriber(modid = SrpsNeoForge.MOD_ID, value = Dist.CLIENT)
public final class PathBackNavigation {
    private PathBackNavigation() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void closeThemePicker(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_RIGHT
            || !(event.getScreen() instanceof ModularUIContainerScreen screen)) return;
        screen.getMenu().getModularUI().select("#path-theme-dialog", Dialog.class)
            .filter(Dialog::isDisplayed).findFirst().ifPresent(dialog -> {
                event.setCanceled(true);
                dialog.close();
            });
    }

    @SubscribeEvent
    public static void pressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_RIGHT
            || !(event.getScreen() instanceof ModularUIContainerScreen screen)) return;
        var ui = screen.getMenu().getModularUI();
        boolean tree = ui.select("#skill-tree-shell").findAny().isPresent();
        boolean abilities = ui.select("#ability-shell").findAny().isPresent();
        boolean energy = ui.select("#imaginary-energy-shell").findAny().isPresent();
        if (!tree && !abilities && !energy && ui.select("#paths-shell").findAny().isEmpty()) return;
        if (energy && !PathPageTransition.active()) {
            var target = ui.hitTestAtScreen((float) event.getMouseX(), (float) event.getMouseY());
            if (target != null && target.hasClass("energy-path-canvas")) return;
        }
        event.setCanceled(true);
        if(PathPageTransition.active())return;
        var media = ui.select("#media-picker-dialog",Dialog.class).filter(Dialog::isDisplayed).findFirst();
        if (media.isPresent()) { media.get().close(); return; }
        var confirmation=ui.select("#path-switch-dialog",Dialog.class).filter(dialog -> dialog.isDisplayed()).findFirst();
        if(confirmation.isPresent()) {confirmation.get().close();return;}
        if(abilities) {
            var target=ui.hitTestAtScreen((float)event.getMouseX(),(float)event.getMouseY());
            for(var element=target;element!=null;element=element.getParent())if(element.hasClass("ability-port")) {
                var mouse=new Matrix4f(ui.getLastDrawPose()).invert().transformPosition(new Vector3f((float)event.getMouseX(),(float)event.getMouseY(),0));
                var click=UIEvent.create(UIEvents.MOUSE_DOWN);click.button=GLFW.GLFW_MOUSE_BUTTON_RIGHT;
                click.x=mouse.x;click.y=mouse.y;click.target=target;UIEventDispatcher.dispatchEvent(click);return;
            }
        }
        if(abilities && ui.select("#ability-canvas",PathAbilityCanvas.class).findFirst().map(PathAbilityCanvas::cancelDisconnection).orElse(false))return;
        if(abilities && ui.select("#ability-node-palette").anyMatch(element -> element.isDisplayed())) {
            var mouse=new Matrix4f(ui.getLastDrawPose()).invert().transformPosition(new Vector3f((float)event.getMouseX(),(float)event.getMouseY(),0));
            var search=ui.select("#graph-palette-search",TextField.class).filter(field -> {
                var local=field.worldToLocalLayoutOffset(new Vector2f(mouse.x,mouse.y));
                return field.isDisplayed() && local.x>=0 && local.y>=0 && local.x<=field.getSizeWidth() && local.y<=field.getSizeHeight();
            }).findFirst();
            if(search.isPresent()) {search.get().setText("");return;}
        }
        if(abilities && ui.select("#ability-canvas",PathAbilityCanvas.class).findFirst()
            .map(PathAbilityCanvas::cancelOrCollapse).orElse(false)) return;
        var back = energy
            ? ui.select("#energy-path-back", Button.class).findFirst()
                .or(() -> ui.select("#main-navigation-paths", Button.class).findFirst())
            : ui.select(abilities ? "#ability-back" : tree ? "#skill-tree-back" : "#path-back", Button.class).findFirst();
        if (back.isPresent()) {
            var click = UIEvent.create(UIEvents.MOUSE_DOWN);
            click.button = GLFW.GLFW_MOUSE_BUTTON_LEFT;
            click.target = back.get();
            UIEventDispatcher.dispatchEvent(click);
        } else if (Minecraft.getInstance().player != null) {
            Minecraft.getInstance().player.closeContainer();
        }
    }
}
