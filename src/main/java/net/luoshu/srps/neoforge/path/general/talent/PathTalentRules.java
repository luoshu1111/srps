package net.luoshu.srps.neoforge.path.general.talent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.luoshu.srps.neoforge.path.general.PathType;

// 定义命途词条范围、专长、档位、价格与接口规则。
public final class PathTalentRules {
    public static final List<PathType> SUPPORTED_PATHS=List.of(PathType.TRAILBLAZE
        // , PathType.PRESERVATION, PathType.HUNT, PathType.ABUNDANCE, PathType.DESTRUCTION, PathType.PROPAGATION, PathType.VORACITY
    );
    private PathTalentRules() {}
    public static boolean supported(PathType path) {return path.enabled() && SUPPORTED_PATHS.contains(path);}
    public static List<AffixType> specialtyAffixes(PathType path) {
        return switch(path) {
            case TRAILBLAZE -> List.of(AffixType.SPEED);
            case PRESERVATION -> List.of(AffixType.DEFENSE);
            case HUNT -> List.of(AffixType.DAMAGE);
            case ABUNDANCE -> List.of(AffixType.HEALING);
            case DESTRUCTION -> List.of(AffixType.DAMAGE,AffixType.HEALING);
            case PROPAGATION -> List.of(AffixType.HEALING,AffixType.DEFENSE);
            case VORACITY -> List.of(AffixType.HEALING,AffixType.DAMAGE);
            default -> List.of();
        };
    }
    public static boolean isSpecialty(PathType path,AffixType affix) {return specialtyAffixes(path).contains(affix);}
    public static AffixType baseAffix(PathType path) {var values=specialtyAffixes(path);return values.isEmpty()?AffixType.SPEED:values.getFirst();}
    public static List<AffixType> availableAffixes(PathType path) {return supported(path)?AffixType.COMMON:List.of();}
    public static List<AffixType> exclusiveAffixes(PathType path) {return Arrays.stream(AffixType.values()).filter(a -> a.owner()==path).toList();}
    public static List<AffixType> configurableAffixes(PathType path) {
        var result=new ArrayList<>(availableAffixes(path));result.addAll(exclusiveAffixes(path));return List.copyOf(result);
    }
    public static int maxTier(PathType path,AffixType affix) {
        if(!supported(path))return -1;
        if(affix.exclusive())return affix.owner()==path?affix.maxLevel()-1:-1;
        if(affix.isRepair())return 9;
        if(affix==AffixType.SPEED)return path==PathType.TRAILBLAZE?8:2;
        if(affix==AffixType.DEFENSE)return path==PathType.PRESERVATION?4:path==PathType.PROPAGATION?2:1;
        if(affix==AffixType.DAMAGE)return path==PathType.HUNT?6:2;
        if(affix==AffixType.HEALING)return path==PathType.ABUNDANCE?6:path==PathType.DESTRUCTION?4:2;
        return 2;
    }
    public static int maxTier(PathType path) {return supported(path)?maxTier(path,baseAffix(path)):0;}
    public static int requiredLevel(PathType path,AffixType affix) {return affix.exclusive()?40:isSpecialty(path,affix)?20:30;}
    public static int price(PathType path,AffixType affix,int tier) {
        if(tier<0 || tier>maxTier(path,affix))throw new IllegalArgumentException("词条档位无效");
        if(affix.exclusive())return affix.maxLevel()==10?10+5*tier:10*(tier+1);
        return 10*(tier+(isSpecialty(path,affix)?0:1));
    }
    public static int price(int tier) {
        if(tier<1 || tier>8)throw new IllegalArgumentException("倍率档位无效");
        return tier*10;
    }
    public static double multiplier(int tier) {return 1+tier*.5;}
    public static int slotCount(long level) {return (int)Math.clamp(level/20,0,5);}
    public static String affixName(PathType path) {return baseAffix(path).displayName();}
    public static String detectorName(PathType path) {
        return switch(path) {
            case TRAILBLAZE -> "疾跑检测";
            case PRESERVATION -> "防御减伤检测";
            case HUNT -> "伤害命中检测";
            case ABUNDANCE -> "实际治疗检测";
            case DESTRUCTION -> "生命不满检测";
            case PROPAGATION -> "繁殖检测";
            case VORACITY -> "进食检测";
            default -> "检测组件待配置";
        };
    }
}
