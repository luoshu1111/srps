package net.luoshu.srps.neoforge.path.general.talent;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;
import net.luoshu.srps.neoforge.path.general.PathType;
import java.util.List;

// 通用与专有词条使用稳定标识，归属和等级上限集中定义。
public enum AffixType implements StringRepresentable {
    SPEED("speed","移动速度"), DEFENSE("defense","防御提升"), DAMAGE("damage","增伤"),
    HEALING("healing","回血强化"), ARMOR_REPAIR("armor_repair","盔甲耐久恢复"),
    WEAPON_REPAIR("weapon_repair","武器耐久恢复"), SHIELD_REPAIR("shield_repair","盾牌耐久恢复"),
    FOOD("food","饱食度恢复"),
    PHASE_STEP("phase_step","虚数跃迁",PathType.TRAILBLAZE,3),
    WATER_WALK("water_walk","水上行走",PathType.TRAILBLAZE,2),
    UNDERWATER_SPEED("underwater_speed","水下加速",PathType.TRAILBLAZE,1),
    LONG_JUMP("long_jump","奋跃",PathType.TRAILBLAZE,6),
    CLIMBING("climbing","攀援",PathType.TRAILBLAZE,6),
    AIR_STEER("air_steer","踏空冲刺",PathType.TRAILBLAZE,6),
    ARMOR_BURST("armor_burst","护甲耐久瞬间恢复",PathType.PRESERVATION,10),
    SHIELD_BURST("shield_burst","盾牌耐久瞬间恢复",PathType.PRESERVATION,10),
    WEAPON_BURST("weapon_burst","武器耐久瞬间恢复",PathType.HUNT,10),
    ARROW_REFUND("arrow_refund","箭矢返还",PathType.HUNT,1),
    HOMING("homing","弹射物追踪",PathType.HUNT,5),
    ABUNDANCE_HEAL("abundance_heal","概率回血",PathType.ABUNDANCE,3),
    HEAL_SPREAD("heal_spread","回血扩散",PathType.ABUNDANCE,5),
    GROWTH("growth","生机催化",PathType.ABUNDANCE,10),
    THORNS("thorns","反伤",PathType.DESTRUCTION,5),
    THORNS_SPREAD("thorns_spread","扩散反伤",PathType.DESTRUCTION,3),
    DESTRUCTION_HEAL("destruction_heal","概率回血",PathType.DESTRUCTION,3),
    TWINS("twins","意外繁育",PathType.PROPAGATION,5),
    INHERITANCE("inheritance","词条遗传",PathType.PROPAGATION,3),
    DEVOUR_ENTITY("devour_entity","暴食I",PathType.VORACITY,10),
    DEVOUR_BLOCK("devour_block","暴食II",PathType.VORACITY,10),
    DEVOUR_ITEM("devour_item","暴食III",PathType.VORACITY,3);
    public static final Codec<AffixType> CODEC=StringRepresentable.fromEnum(AffixType::values);
    public static final List<AffixType> COMMON=List.of(SPEED,DEFENSE,DAMAGE,HEALING,ARMOR_REPAIR,WEAPON_REPAIR,SHIELD_REPAIR,FOOD);
    private final String id,name;
    private final PathType owner;
    private final int maxLevel;
    AffixType(String id,String name) {this(id,name,null,0);}
    AffixType(String id,String name,PathType owner,int maxLevel) {this.id=id;this.name=name;this.owner=owner;this.maxLevel=maxLevel;}
    public boolean exclusive() {return owner!=null;}
    public PathType owner() {return owner;}
    public int maxLevel() {return maxLevel;}
    @Override public String getSerializedName() {return id;}
    public String displayName() {return name;}
    public boolean isRepair() {return this==ARMOR_REPAIR || this==WEAPON_REPAIR || this==SHIELD_REPAIR;}
    public double value(int tier) {return PathTalentRules.value(this,tier);}
    public String tierLabel(int tier) {
        String value=java.math.BigDecimal.valueOf(value(tier)).setScale(4,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
        return exclusive()?"Lv."+(tier+1):isRepair()?value+"%/秒":this==FOOD?value+"点/秒":"×"+value;
    }
}
