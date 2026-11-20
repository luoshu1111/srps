package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.*;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;

@OnlyIn(Dist.CLIENT)
public final class AbilityGraphVisuals {
    private AbilityGraphVisuals() {}
    public static void icon(Button button,PathAbilityDesign.Kind kind) {
        PathVisuals.pixelIcon(button,kind.definition().icon(),0);
    }
    public static void exclusive(UIElement element,PathAbilityDesign.Node node) {
        if(node.kind().definition().imaginaryEnergyExclusive()) {
            PathVisuals.imaginaryEnergyGlow(element);
            return;
        }
        element.removeClass("imaginary-energy-exclusive");
        var owner=node.configuration().exclusivePath();
        PathVisuals.exclusiveWatermark(element,owner);PathVisuals.exclusiveState(element,owner);
    }
    private static void nodeIcon(Button button,String id) {
        PathVisuals.pixelIcon(button,ResourceLocation.fromNamespaceAndPath("srps","textures/ui/ability_nodes/"+id+".png"),0);
    }
}
