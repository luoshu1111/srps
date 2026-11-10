package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.system.path.general.ability.*;

// 保持内置节点当前档位与费用算法，公共图模型只访问注册契约。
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
        if(kind.terminal())return Math.round((base*Math.clamp(setting(),.5,1)+parameterExtraCost())*100)/100.0;
        return (kind.presets().isEmpty() || kind.discrete())?base:Math.round((base*Math.max(.5,setting()/(kind==BuiltinNode.RANGE?3:withPreset(0).setting()))+parameterExtraCost())*100)/100.0;
    }
    public int defaultCost() {
        return switch(kind) {
            case COUNT,SELF,OTHER,DIRECTION,FILTER,SNEAKING,SPRINTING,JUMPING -> 1;case EVENT_VALUE,RATIO,READ,CONSTANT -> 2;case STORE,RANGE -> 3;case HEAL,MOTION,SUPPORT -> 4;case HARM -> 6;
        };
    }
    public String presetLabel() {
        if(kind==BuiltinNode.CONSTANT)return number(setting());
        if(kind==BuiltinNode.RANGE)return number(range.radius())+"格 · "+(range.eventCenter()?"事件对方中心":"自身中心")+" · "+(range.excludeSelf()?"排除自己":"包含自己");
        if(kind.terminal())return (kind==BuiltinNode.MOTION?kind.presets().get(node.motionMode())+" · ":"")+number(setting()*100)+"% · "+actionTier()+"档";
        if(kind.presets().isEmpty())return "";
        if(preset<1000)return kind.presets().get(preset);
        return switch(kind) {
            case COUNT -> number(setting())+"次";case STORE -> number(setting())+"点";case RANGE -> number(setting())+"格";case SUPPORT -> number(setting())+"秒";default -> number(setting()*100)+"%";
        };
    }
    public String label() {
        if(kind==BuiltinNode.READ)return kind.label();
        if(kind==BuiltinNode.CONSTANT)return kind.label()+"·"+presetLabel();
        if(kind.discrete())return kind.label()+"·"+presetLabel();
        if(preset==0)return kind.label();
        return switch(kind) {
            case COUNT -> "每"+presetLabel()+"触发";case RATIO -> "取"+presetLabel();case STORE -> "积攒"+presetLabel();default -> kind.label();
        };
    }
}
