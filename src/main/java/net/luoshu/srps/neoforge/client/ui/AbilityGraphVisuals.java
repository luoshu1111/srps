package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.ui.elements.Button;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.*;

// 中间节点沿用现有图标语言，图形只表示运算职责而不承载执行逻辑。
@OnlyIn(Dist.CLIENT)
public final class AbilityGraphVisuals {
    private AbilityGraphVisuals() {}
    public static void skillIcon(Button button,AffixType affix) {
        if(!button.hasClass("graph-choice-icon"))PathVisuals.exclusiveState(button,affix.owner());
        switch(affix) {
            case SPEED -> PathVisuals.abilityRuleIcon(button,PathAbilityRule.Trigger.SPRINT);
            case DEFENSE -> PathVisuals.abilityRuleIcon(button,PathAbilityRule.Trigger.HURT);
            case DAMAGE -> PathVisuals.abilityRuleIcon(button,PathAbilityRule.Trigger.HIT);
            case HEALING -> nodeIcon(button,"heal");
            case LONG_JUMP,CLIMBING,AIR_STEER,ARMOR_REPAIR,WEAPON_REPAIR,SHIELD_REPAIR,FOOD,PHASE_STEP,WATER_WALK,UNDERWATER_SPEED,
                ARMOR_BURST,SHIELD_BURST,WEAPON_BURST,ARROW_REFUND,HOMING,ABUNDANCE_HEAL,HEAL_SPREAD,GROWTH,
                THORNS,THORNS_SPREAD,DESTRUCTION_HEAL,TWINS,INHERITANCE,DEVOUR_ENTITY,DEVOUR_BLOCK,DEVOUR_ITEM ->
                nodeIcon(button,"affix_"+affix.getSerializedName());
        }
    }
    public static void icon(Button button,PathAbilityDesign.Kind kind,PathAbilityRule.Modifier condition) {
        if(kind.trailblaze()) {nodeIcon(button,kind.getSerializedName());if(!button.hasClass("graph-choice-icon"))PathVisuals.exclusiveState(button,net.luoshu.srps.neoforge.path.general.PathType.TRAILBLAZE);return;}
        switch(kind) {
            case CONDITION -> PathVisuals.abilityRuleIcon(button,condition);
            case HARM -> PathVisuals.abilityRuleIcon(button,PathAbilityRule.Trigger.HIT);
            case TB_FOOD,COUNT,CHANCE,EVENT_VALUE,RATIO,STORE,SELF,OTHER,ALLY,ENEMIES,HEAL,REPAIR,AFFIX,
                HEALTH,MISSING_HEALTH,ENERGY,TARGET_HEALTH,TARGET_MISSING,EQUIPMENT,BASE_VALUE,STRENGTH,
                BELOW,ABOVE,INTERVAL,DISTANCE -> nodeIcon(button,kind.getSerializedName());
        }
    }
    private static void nodeIcon(Button button,String id) {
        PathVisuals.pixelIcon(button,ResourceLocation.fromNamespaceAndPath("srps","textures/ui/ability_nodes/"+id+".png"),0);
    }
}
