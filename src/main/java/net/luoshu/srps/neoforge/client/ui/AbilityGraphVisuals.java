package net.luoshu.srps.neoforge.client.ui;

import com.lowdragmc.lowdraglib2.gui.texture.*;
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
            if(button.hasClass("ability-square") || button.hasClass("ability-port"))return;
            button.addClass("ability-control");
            button.style(st -> st.overlayTexture((g,mx,my,x,y,w,h,pt) -> {
                int color=button.hasClass("selected-rule")?0xFF9B906F:button.isSelfOrChildHover()?0xFF678799:0xFF2D414F;
                PathVisuals.line(g,x,y,x+w,y,.5f,color);PathVisuals.line(g,x,y+h,x+w,y+h,.5f,color);
                PathVisuals.line(g,x,y,x,y+h,.5f,color);PathVisuals.line(g,x+w,y,x+w,y+h,.5f,color);
            }));
        });
    }
    public static void skillIcon(Button button,AffixType affix) {
        if(affix==AffixType.SPEED) {PathVisuals.abilityRuleIcon(button,PathAbilityRule.Trigger.SPRINT);return;}
        if(affix==AffixType.DEFENSE) {PathVisuals.abilityRuleIcon(button,PathAbilityRule.Trigger.HURT);return;}
        if(affix==AffixType.DAMAGE) {PathVisuals.abilityRuleIcon(button,PathAbilityRule.Trigger.HIT);return;}
        if(affix==AffixType.HEALING) {icon(button,PathAbilityDesign.Kind.HEAL,PathAbilityRule.Modifier.LOW_HEALTH);return;}
        if(affix.isRepair()) {icon(button,PathAbilityDesign.Kind.REPAIR,PathAbilityRule.Modifier.LOW_HEALTH);return;}
        IGuiTexture glyph=(g,mx,my,x,y,w,h,pt) -> {
            float cx=x+w/2,cy=y+h/2;int color=button.isSelfOrChildHover()?0xFFF1F6FA:0xFFB6CBD9;
            if(affix==AffixType.FOOD) {
                PathVisuals.arc(g,cx,cy-1,7,0,180,1,color);PathVisuals.line(g,cx-7,cy-1,cx+7,cy-1,1,color);PathVisuals.line(g,cx-3,cy+7,cx+3,cy+7,1,color);
                for(int i=0;i<3;i++)PathVisuals.line(g,cx-4+i*4,cy-6,cx-4+i*4,cy-3,.8f,color);
            } else if(affix==AffixType.PHASE_STEP) {
                PathVisuals.arc(g,cx-6,cy,4,90,180,1,color);PathVisuals.arc(g,cx+6,cy,4,-90,180,1,color);
                PathVisuals.line(g,cx-4,cy,cx+4,cy,1,color);PathVisuals.line(g,cx+1,cy-3,cx+4,cy,1,color);PathVisuals.line(g,cx+1,cy+3,cx+4,cy,1,color);
            } else {
                for(int i=0;i<3;i++)PathVisuals.line(g,cx-8,cy-1+i*4,cx+8,cy-1+i*4,.8f,color);
                if(affix==AffixType.WATER_WALK) {PathVisuals.line(g,cx-5,cy-7,cx,cy-4,2,color);PathVisuals.line(g,cx,cy-4,cx+5,cy-4,2,color);}
                else {PathVisuals.line(g,cx-4,cy-7,cx+5,cy-7,1,color);PathVisuals.line(g,cx+2,cy-10,cx+5,cy-7,1,color);}
            }
        };
        button.buttonStyle(style -> style.baseTexture(glyph).hoverTexture(glyph).pressedTexture(glyph));
    }
    public static void icon(Button button,PathAbilityDesign.Kind kind,PathAbilityRule.Modifier condition) {
        if(kind==PathAbilityDesign.Kind.CONDITION) {PathVisuals.abilityRuleIcon(button,condition);return;}
        if(kind==PathAbilityDesign.Kind.HARM) {PathVisuals.abilityRuleIcon(button,PathAbilityRule.Trigger.HIT);return;}
        IGuiTexture glyph=(g,mx,my,x,y,w,h,pt) -> {
            float cx=x+w/2,cy=y+h/2,r=Math.min(w,h)*.31f;int color=button.isSelfOrChildHover()?0xFFF1F6FA:0xFFB6CBD9;
            if(kind==PathAbilityDesign.Kind.HEAL) {
                SpriteTexture.of(ResourceLocation.fromNamespaceAndPath("srps","textures/mob_effect/heal.png")).draw(g,mx,my,cx-7,cy-7,14,14,pt);return;
            }
            PathVisuals.arc(g,cx,cy,r+3,-60,290,.6f,0xFF668294);
            switch(kind) {
                case EVENT_VALUE -> {
                    PathVisuals.line(g,cx-r,cy-r,cx-r,cy+r,1,color);PathVisuals.line(g,cx+r,cy-r,cx+r,cy+r,1,color);
                    PathVisuals.rect(g,cx-2,cy-2,4,4,color);
                }
                case RATIO -> {
                    PathVisuals.line(g,cx-r,cy+r,cx+r,cy-r,1,color);PathVisuals.arc(g,cx-4,cy-4,2,0,360,1,color);PathVisuals.arc(g,cx+4,cy+4,2,0,360,1,color);
                }
                case STORE,COUNT -> {
                    for(int i=0;i<3;i++)PathVisuals.rect(g,cx-6+i*5,cy+4-i*3,3,3+i*3,color);
                }
                case CHANCE -> {
                    PathVisuals.line(g,cx,cy-r,cx+r,cy,1,color);PathVisuals.line(g,cx+r,cy,cx,cy+r,1,color);
                    PathVisuals.line(g,cx,cy+r,cx-r,cy,1,color);PathVisuals.line(g,cx-r,cy,cx,cy-r,1,color);PathVisuals.rect(g,cx-1,cy-1,2,2,color);
                }
                case SELF,OTHER,ALLY,ENEMIES -> {
                    PathVisuals.arc(g,cx,cy-3,3,0,360,1,color);PathVisuals.arc(g,cx,cy+6,6,190,160,1,color);
                    if(kind!=PathAbilityDesign.Kind.SELF)PathVisuals.line(g,cx-9,cy,cx-5,cy,1,color);
                    if(kind==PathAbilityDesign.Kind.ALLY || kind==PathAbilityDesign.Kind.ENEMIES) {
                        PathVisuals.arc(g,cx-8,cy-3,2,0,360,.8f,color);PathVisuals.arc(g,cx+8,cy-3,2,0,360,.8f,color);
                    }
                }
                case REPAIR -> {
                    PathVisuals.line(g,cx-6,cy+6,cx+5,cy-5,2,color);PathVisuals.arc(g,cx+5,cy-5,4,0,280,1,color);
                }
                default -> {}
            }
        };
        button.buttonStyle(style -> style.baseTexture(glyph).hoverTexture(glyph).pressedTexture(glyph));
    }
}
