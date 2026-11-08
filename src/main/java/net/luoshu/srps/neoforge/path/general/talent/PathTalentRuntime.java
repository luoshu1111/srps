package net.luoshu.srps.neoforge.path.general.talent;

import java.util.Map;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.minecraft.world.item.ItemStack;

// 检测时长与周期恢复的小数余量仅在当前玩家会话生效。
public record PathTalentRuntime(long sprintUntil,long defenseUntil,double blockedDamage,
                                Map<PathType,Long> nextPulse,Map<PathType,Double> foodRemainders,Map<String,RepairFraction> repairs,
                                Map<PathType,Long> untils) {
    public record RepairFraction(ItemStack item,double amount) {}
    public static final PathTalentRuntime EMPTY=new PathTalentRuntime(0,0,0);
    public PathTalentRuntime(long sprintUntil,long defenseUntil,double blockedDamage) {this(sprintUntil,defenseUntil,blockedDamage,Map.of(),Map.of(),Map.of(),Map.of());}
    public PathTalentRuntime(long sprintUntil,long defenseUntil,double blockedDamage,Map<PathType,Long> nextPulse,
                             Map<PathType,Double> foodRemainders,Map<String,RepairFraction> repairs) {
        this(sprintUntil,defenseUntil,blockedDamage,nextPulse,foodRemainders,repairs,Map.of());
    }
    public PathTalentRuntime {nextPulse=Map.copyOf(nextPulse);foodRemainders=Map.copyOf(foodRemainders);repairs=Map.copyOf(repairs);untils=Map.copyOf(untils);}
    public long until(PathType path) {
        return switch(path) {
            case TRAILBLAZE -> sprintUntil;
            case PRESERVATION -> defenseUntil;
            default -> untils.getOrDefault(path,0L);
        };
    }
}
