package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.system.path.general.ability.*;

final class BuiltinNodeParameters {
    private final PathAbilityDesign.Node node;
    private final BuiltinNode kind;
    private final int preset;
    private final PathAbilityDesign.RangeSettings range;
    private static final int DEFAULT_ACTION_TIER=5;
    BuiltinNodeParameters(PathAbilityDesign.Node node,BuiltinNode kind) {this.node=node;this.kind=kind;this.preset=node.preset();this.range=node.range();}
    private PathAbilityDesign.Node withPreset(int preset) {return node.withPreset(preset);}
    private static String number(double value) {return PathAbilityDesign.Node.number(value);}
    public int actionTier() {
        if(!kind.terminal())return 0;
        int index=kind==BuiltinNode.MOTION?preset/2:preset;
        return index==0?DEFAULT_ACTION_TIER:index<DEFAULT_ACTION_TIER?index:index+1;
    }
    public double parameterExtraCost() {
        if(kind==BuiltinNode.CONSTANT)return preset*.5;
        double steps=kind==BuiltinNode.RATIO?Math.max(0,(setting()-1)*5):Math.max(0,actionTier()-DEFAULT_ACTION_TIER);
        double first=kind==BuiltinNode.RATIO?.15:PathAbilityConfig.skillTierExtraCost();
        return Math.round(first*(Math.pow(1.6,steps)-1)/.6*100)/100.0;
    }
    public double setting() {
        if(kind==BuiltinNode.CONSTANT)return preset+1;
        if(kind==BuiltinNode.RANGE)return range.radius();
        if(kind==BuiltinNode.MOTION)return actionTier()/10.0;
        if(kind.terminal())return actionTier()/5.0;
        if(kind.discrete())return preset+1;
        if(preset>=1000) {
            double value=withPreset(0).setting()*(preset-1000)/100.0;
            return switch(kind) {
                case COUNT -> Math.max(1,Math.round(value));case STORE,RANGE,SUPPORT -> Math.max(.01,value);default -> value;
            };
        }
        return switch(kind) {
            case COUNT -> new double[]{3,2,5}[preset];case RATIO -> new double[]{.2,.1,.05,1,1.5,2}[preset];
            case STORE -> new double[]{2,1}[preset];case RANGE -> new double[]{3,1,6}[preset];case SUPPORT -> new double[]{2,5,10}[preset];default -> 0;
        };
    }
    public double cost() {
        double base=defaultCost();
        if(kind==BuiltinNode.CONSTANT)return base+parameterExtraCost();
        if(kind.terminal())return Math.round((base*Math.clamp(actionTier()/(double)DEFAULT_ACTION_TIER,.5,1)+parameterExtraCost())*100)/100.0;
        return (kind.presets().isEmpty() || kind.discrete())?base:Math.round((base*Math.max(.5,setting()/(kind==BuiltinNode.RANGE?3:withPreset(0).setting()))+parameterExtraCost())*100)/100.0;
    }
    public int defaultCost() {
        return switch(kind) {
            case COUNT,SELF,OTHER,FILTER,SNEAKING,SPRINTING,JUMPING -> 1;case EVENT_VALUE,RATIO,READ,CONSTANT -> 2;case STORE,RANGE -> 3;case HEAL,MOTION,SUPPORT -> 4;case HARM -> 6;
        };
    }
    public String presetLabel() {
        if(kind==BuiltinNode.CONSTANT)return number(setting());
        if(kind==BuiltinNode.RANGE)return Texts.format("srps.builtin_node_parameters.text_13", number(range.radius()), (range.eventCenter()?"srps.builtin_node_parameters.text_10":"srps.builtin_node_parameters.text_9"), (range.excludeSelf()?"srps.builtin_node_parameters.text_12":"srps.builtin_node_parameters.text_11"));
        if(kind.terminal())return Texts.format("srps.builtin_node_parameters.text_8", number(setting()*100), actionTier());
        if(kind.presets().isEmpty())return "";
        if(preset<1000)return kind.presets().get(preset);
        return switch(kind) {
            case COUNT -> Texts.format("srps.unit.times", number(setting()));case STORE -> Texts.format("srps.unit.points", number(setting()));case RANGE -> Texts.format("srps.unit.blocks", number(setting()));case SUPPORT -> Texts.format("srps.unit.seconds", number(setting()));default -> number(setting()*100)+"%";
        };
    }
    public String label() {
        if(kind==BuiltinNode.READ)return kind.label();
        if(kind==BuiltinNode.CONSTANT)return Texts.format("srps.builtin_node_parameters.format_2", kind.label(), presetLabel());
        if(kind.discrete())return Texts.format("srps.builtin_node_parameters.format_1", kind.label(), presetLabel());
        if(preset==0)return kind.label();
        return switch(kind) {
            case COUNT -> Texts.format("srps.builtin_node_parameters.text_3", presetLabel());case RATIO -> Texts.format("srps.builtin_node_parameters.text_2", presetLabel());case STORE -> Texts.format("srps.builtin_node_parameters.text_1", presetLabel());default -> kind.label();
        };
    }
}
