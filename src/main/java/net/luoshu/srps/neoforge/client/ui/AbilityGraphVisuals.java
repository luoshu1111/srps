package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.*;

// 中间节点沿用现有图标语言，图形只表示运算职责而不承载执行逻辑。
@OnlyIn(Dist.CLIENT)
public final class AbilityGraphVisuals {
    private AbilityGraphVisuals() {}
    public static void controls(com.lowdragmc.lowdraglib2.gui.ui.UIElement root) {
        root.select("button",Button.class).forEach(button -> {
            if(button.hasClass("ability-square") || button.hasClass("ability-port") || button.hasClass("preset-control"))return;
            button.addClass("ability-control");
            button.style(st -> st.overlayTexture((g,mx,my,x,y,w,h,pt) -> {
                int color=button.hasClass("selected-rule")?0xFF9B906F:button.isSelfOrChildHover()?0xFF678799:0xFF2D414F;
                PathVisuals.line(g,x,y,x+w,y,.5f,color);PathVisuals.line(g,x,y+h,x+w,y+h,.5f,color);
                PathVisuals.line(g,x,y,x,y+h,.5f,color);PathVisuals.line(g,x+w,y,x+w,y+h,.5f,color);
            }));
        });
    }
    public static void skillIcon(Button button,AffixType affix) {
        switch(affix) {
            case SPEED -> PathVisuals.abilityRuleIcon(button,PathAbilityRule.Trigger.SPRINT);
            case DEFENSE -> PathVisuals.abilityRuleIcon(button,PathAbilityRule.Trigger.HURT);
            case DAMAGE -> PathVisuals.abilityRuleIcon(button,PathAbilityRule.Trigger.HIT);
            case HEALING -> nodeIcon(button,"heal");
            case ARMOR_REPAIR,WEAPON_REPAIR,SHIELD_REPAIR,FOOD,PHASE_STEP,WATER_WALK,UNDERWATER_SPEED,
                ARMOR_BURST,SHIELD_BURST,WEAPON_BURST,ARROW_REFUND,HOMING,ABUNDANCE_HEAL,HEAL_SPREAD,GROWTH,
                THORNS,THORNS_SPREAD,DESTRUCTION_HEAL,TWINS,INHERITANCE,DEVOUR_ENTITY,DEVOUR_BLOCK,DEVOUR_ITEM ->
                nodeIcon(button,"affix_"+affix.getSerializedName());
        }
    }
    public static void icon(Button button,PathAbilityDesign.Kind kind,PathAbilityRule.Modifier condition) {
        switch(kind) {
            case CONDITION -> PathVisuals.abilityRuleIcon(button,condition);
            case HARM -> PathVisuals.abilityRuleIcon(button,PathAbilityRule.Trigger.HIT);
            case COUNT,CHANCE,EVENT_VALUE,RATIO,STORE,SELF,OTHER,ALLY,ENEMIES,HEAL,REPAIR,AFFIX,
                HEALTH,MISSING_HEALTH,ENERGY,TARGET_HEALTH,TARGET_MISSING,EQUIPMENT,BASE_VALUE,STRENGTH,
                BELOW,ABOVE,INTERVAL,DISTANCE -> nodeIcon(button,kind.getSerializedName());
        }
    }
    private static void nodeIcon(Button button,String id) {
        PathVisuals.pixelIcon(button,ResourceLocation.fromNamespaceAndPath("srps","textures/ui/ability_nodes/"+id+".png"),0);
    }
}
