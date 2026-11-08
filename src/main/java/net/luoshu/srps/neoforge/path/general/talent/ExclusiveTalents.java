package net.luoshu.srps.neoforge.path.general.talent;

import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.minecraft.server.level.ServerPlayer;

// 提供专有词条等级、虚数能与次生效果递归保护。
public final class ExclusiveTalents {
    private static final ThreadLocal<Boolean> SECONDARY=ThreadLocal.withInitial(() -> false);
    private ExclusiveTalents() {}
    public static int level(ServerPlayer player,AffixType affix) {
        if(!affix.exclusive() || !PathDetectorTalents.eligible(player,affix.owner()))return 0;
        return PathDetectorTalents.installedTier(player,affix.owner(),affix)+1;
    }
    public static int activeLevel(ServerPlayer player,AffixType affix) {
        int level=level(player,affix);
        return level>0 && PathDetectorTalents.remainingTicks(player,affix.owner())>0?level:0;
    }
    public static boolean spend(ServerPlayer player,double amount) {
        if(!Double.isFinite(amount) || amount<0)return false;
        double points=PathData.getImaginaryEnergy(player);
        if(points<amount)return false;
        PathData.setImaginaryEnergy(player,points-amount);return true;
    }
    public static void secondary(Runnable action) {
        boolean previous=SECONDARY.get();SECONDARY.set(true);
        try {action.run();} finally {if(previous)SECONDARY.set(true);else SECONDARY.remove();}
    }
    public static boolean isSecondary() {return SECONDARY.get();}
    public static String description(AffixType affix,int level) {
        int n=Math.clamp(level,1,Math.max(1,affix.maxLevel()));
        return switch(affix) {
            case PHASE_STEP -> "撞墙时向前跃迁至"+n+"格内最近安全位置；每实际移动1格耗5点虚数能";
            case WATER_WALK -> n==1?"可在水上行走，下蹲落水":"可在水上行走和疾跑，下蹲落水";
            case UNDERWATER_SPEED -> "水下疾跑时使已安装的疾跑加速生效";
            case ARMOR_BURST -> "检测触发时瞬间恢复护甲"+(10*n)+"%耐久；每实际修复100耐久耗1点虚数能";
            case SHIELD_BURST -> "检测触发时瞬间恢复双手盾牌"+(10*n)+"%耐久；每实际修复100耐久耗1点虚数能";
            case WEAPON_BURST -> "命中时恢复攻击所用武器"+(10*n)+"%耐久；每实际修复100耐久耗1点虚数能";
            case ARROW_REFUND -> "实际消耗弹药的箭首次有效命中返还同种箭1支，保留药箭数据，不消耗虚数能";
            case HOMING -> "搜索"+(2*n)+"格内无遮挡标记敌人，每刻最多转向"+(2*n)+"°；首次锁定耗"+(n+1)+"点虚数能";
            case ABUNDANCE_HEAL -> (10*n)+"%概率恢复"+n+"＋"+(10*n)+"%最大生命；实际触发额外治疗耗3点虚数能";
            case HEAL_SPREAD -> "自身实际回血时扩散至"+(2*n)+"格内队友及队伍宠物，治疗量"+(10*n)+"%，随距离衰减至50%，不再次扩散；有实际受益者时每次耗2点虚数能";
            case GROWTH -> "检测期间每2秒选"+(2*n)+"格内至多"+n+"处，以"+(5*n)+"%概率尝试骨粉生长；成功每处耗3点虚数能";
            case THORNS -> "反弹实际掉血的"+(10*n)+"%，耗反伤基础伤害一半虚数能；不会再次触发反伤";
            case THORNS_SPREAD -> "向"+(3*n)+"格内攻击者及敌对生物扩散"+(5*n)+"%反伤，每目标耗基础伤害一半虚数能";
            case DESTRUCTION_HEAL -> "受击且缺血时"+(20*n)+"%概率恢复"+(5*n)+"%最大生命；耗基础治疗量一半虚数能";
            case TWINS -> "成功繁殖时"+(10*n)+"%概率额外产生一个子代；成功耗5点虚数能";
            case INHERITANCE -> "子代随机继承至多"+n+"个已安装且生效的速度、防御、伤害、治疗词条；每条新遗传耗2虚数能，亲代遗传免费；子代防御使承伤除以档位倍率";
            case DEVOUR_ENTITY -> "空手持续右键吞食生物，伤害并回血"+(2*n)+"点；距离1～5格、时长6～1秒；每口耗"+n+"点虚数能";
            case DEVOUR_BLOCK -> "空手持续右键吞食方块，挖掘速度"+String.format(java.util.Locale.ROOT,"%.2f",net.luoshu.srps.neoforge.path.voracity.VoracityExclusiveTalents.blockSpeed(n))+"倍；完成获得"+n+"点吸收护盾，上限最大生命20%；成功每块耗2点虚数能";
            case DEVOUR_ITEM -> "空手右键食用副手物品，获得"+n+"级力量、抗性、10%～30%随机回血或"+n+"点吸收护盾；每件耗2点虚数能；禁止内部容器，持有副手物品时优先吞食副手";
            default -> affix.displayName();
        };
    }
}
