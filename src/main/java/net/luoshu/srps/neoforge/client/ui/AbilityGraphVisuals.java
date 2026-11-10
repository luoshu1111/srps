package net.luoshu.srps.neoforge.client.ui;

import net.luoshu.srps.neoforge.path.general.ability.PathAbilityDesign;
import net.luoshu.srps.neoforge.path.general.ability.PathAbilityRule;
import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.*;

// 中间节点沿用现有图标语言，图形只表示运算职责而不承载执行逻辑。
@OnlyIn(Dist.CLIENT)
public final class AbilityGraphVisuals {
    private AbilityGraphVisuals() {}
    public static void icon(Button button,PathAbilityDesign.Kind kind) {
        if(kind==PathAbilityDesign.Kind.HARM)PathVisuals.abilityRuleIcon(button,PathAbilityRule.Trigger.HIT);
        else nodeIcon(button,kind.getSerializedName());
    }
    public static void exclusive(com.lowdragmc.lowdraglib2.gui.ui.UIElement element,PathAbilityDesign.Node node) {
        var owner=net.luoshu.srps.neoforge.initial.SrpsAbilityNodes.exclusivePath(node);
        PathVisuals.exclusiveWatermark(element,owner);PathVisuals.exclusiveState(element,owner);
    }
    private static void nodeIcon(Button button,String id) {
        PathVisuals.pixelIcon(button,ResourceLocation.fromNamespaceAndPath("srps","textures/ui/ability_nodes/"+id+".png"),0);
    }
}
