package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.ability.*;

import java.util.List;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

public enum BuiltinNode implements StringRepresentable {
        EVENT_VALUE("event_value","srps.parameter.event_value"), RATIO("ratio","srps.builtin_node.text_31"), COUNT("count","srps.builtin_node.text_30"), STORE("store","srps.builtin_node.text_29"),
        SELF("self","srps.builtin_node.text_28"), OTHER("other","srps.parameter.event_entity"), HEAL("heal","srps.builtin_node.text_27"), HARM("harm","srps.srps_triggers.text_15"),
        READ("read","srps.builtin_node.text_26"), CONSTANT("constant","srps.builtin_node.text_25"), RANGE("range","srps.builtin_node.text_24"), FILTER("filter","srps.builtin_node.text_23"),
        MOTION("motion","srps.builtin_node.text_22"), SUPPORT("support","srps.builtin_node.text_21"),
        SNEAKING("sneaking","srps.builtin_node.text_20"), SPRINTING("sprinting","srps.builtin_node.text_19"), JUMPING("jumping","srps.builtin_node.text_18");

        private final String id,label;
        BuiltinNode(String id,String label) {this.id=id;this.label=label;}
        public String getSerializedName() {return id;}
        public String label() {return label;}
        public boolean terminal() {return this==HEAL || this==HARM || this==MOTION || this==SUPPORT;}
        public boolean configurable() {return this==CONSTANT || terminal() || !presets().isEmpty();}
        public boolean judgment() {return this==SNEAKING || this==SPRINTING || this==JUMPING;}
        public boolean discrete() {return judgment() || this==READ || this==FILTER || this==MOTION;}
        public int maximumPreset() {return this==RATIO?2000:this==RANGE?1200:1500;}
        public List<String> presets() {
            return switch(this) {
                case SNEAKING,SPRINTING,JUMPING -> List.of("srps.builtin_node.text_17","srps.builtin_node.text_16");
                case COUNT -> List.of(Texts.format("srps.unit.times", 3),Texts.format("srps.unit.times", 2),Texts.format("srps.unit.times", 5));case RATIO -> List.of("20%","10%","5%","100%","150%","200%");
                case STORE -> List.of(Texts.format("srps.unit.points", 2),Texts.format("srps.unit.points", 1));
                case READ -> List.of("srps.srps_triggers.text_10","srps.builtin_node.text_10","srps.builtin_node.text_9");
                case RANGE -> List.of(Texts.format("srps.unit.blocks", 3),Texts.format("srps.unit.blocks", 1),Texts.format("srps.unit.blocks", 6));
                case FILTER -> List.of("srps.builtin_node.text_7","srps.builtin_node.text_6","srps.builtin_node.text_5","srps.builtin_node.text_4","srps.builtin_node.text_3");
                case MOTION -> List.of("srps.builtin_node.text_2","srps.builtin_node.text_1");default -> List.of();
            };
        }
        public static final Codec<BuiltinNode> CODEC=StringRepresentable.fromEnum(BuiltinNode::values);
    }
