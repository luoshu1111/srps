package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.system.path.general.ability.*;

import java.util.List;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

// 现有内置节点的参数约定，仅供内置内容定义使用。
public enum BuiltinNode implements StringRepresentable {
        EVENT_VALUE("event_value","事件数值"), RATIO("ratio","取两成"), COUNT("count","每三次触发"), STORE("store","积攒"),
        SELF("self","自身"), OTHER("other","事件中的任何生物"), HEAL("heal","治疗"), HARM("harm","伤害"),
        READ("read","读取"), CONSTANT("constant","常数"), DIRECTION("direction","方向"), RANGE("range","范围选择任何生物"), FILTER("filter","筛选"),
        MOTION("motion","施加运动"), SUPPORT("support","承托"),
        SNEAKING("sneaking","下蹲"), SPRINTING("sprinting","疾跑"), JUMPING("jumping","跳跃");

        private final String id,label;
        BuiltinNode(String id,String label) {this.id=id;this.label=label;}
        public String getSerializedName() {return id;}
        public String label() {return label;}
        public boolean terminal() {return this==HEAL || this==HARM || this==MOTION || this==SUPPORT;}
        public boolean configurable() {return this==CONSTANT || terminal() || !presets().isEmpty();}
        public boolean judgment() {return this==SNEAKING || this==SPRINTING || this==JUMPING;}
        public boolean discrete() {return judgment() || this==READ || this==DIRECTION || this==FILTER || this==MOTION;}
        public int maximumPreset() {return this==RATIO?2000:this==RANGE?1200:1500;}
        public List<String> presets() {
            return switch(this) {
                case SNEAKING,SPRINTING,JUMPING -> List.of("满足","不满足");
                case COUNT -> List.of("3次","2次","5次");case RATIO -> List.of("20%","10%","5%","100%","150%","200%");
                case STORE -> List.of("2点","1点");
                case READ -> List.of("运动速度","生命","损失生命");
                case DIRECTION -> List.of("运动方向","视线方向","水平运动","向上","向下","反向");
                case RANGE -> List.of("3格","1格","6格");
                case FILTER -> List.of("接触生物","浸在水中","脚下水面","下方有碰撞","下方无碰撞");
                case MOTION -> List.of("叠加","设定");default -> List.of();
            };
        }
        public static final Codec<BuiltinNode> CODEC=StringRepresentable.fromEnum(BuiltinNode::values);
    }
