package net.luoshu.srps.neoforge.path.general.talent;

import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.minecraft.server.level.ServerPlayer;

// 提供专有词条等级、虚数能与次生效果递归保护。
public final class ExclusiveTalents {
    private static final ThreadLocal<Boolean> SECONDARY=ThreadLocal.withInitial(() -> false);
    private ExclusiveTalents() {}
    public static int level(ServerPlayer player,AffixType affix) {
        if(!affix.exclusive() || !PathDetectorTalents.eligible(player,affix.owner()))return 0;
        if(PathAbilityCircuits.managed(player,affix.owner()))return PathAbilityExecutor.activeTier(player,affix.owner(),affix)+1;
        return PathDetectorTalents.installedTier(player,affix.owner(),affix)+1;
    }
    public static int activeLevel(ServerPlayer player,AffixType affix) {
        int level=level(player,affix);
        if(PathAbilityCircuits.managed(player,affix.owner()))return level;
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
            case LONG_JUMP -> "疾跑起跳向前跃出，水平速度"+PathAbilityDesign.Node.number(.6+.3*n)+"格/刻\n耗4虚数能，冷却1秒";
            case CLIMBING -> "按住疾跑键和前进键，在任意位置以"+PathAbilityDesign.Node.number(.15+.1*n)+"格/刻攀升\n每秒耗2虚数能，松键停止";
            case AIR_STEER -> "空中再次按跳跃键，朝视线以"+PathAbilityDesign.Node.number(.7+.3*n)+"格/刻冲刺并止住下坠\n每次耗4虚数能，落地恢复一次";
            case PHASE_STEP -> "撞墙时向前闪到"+n+"格内的安全位置，每格耗5虚数能，共用1秒冷却";
            case WATER_WALK -> n==1?"可在水上行走，下蹲落水":"可在水上行走和疾跑，下蹲落水";
            case UNDERWATER_SPEED -> "已装的疾跑加速在水下也能用";
            case ARMOR_BURST -> "触发时修好盔甲"+(10*n)+"%耐久，每修100耐久耗1虚数能";
            case SHIELD_BURST -> "触发时修好双手盾牌"+(10*n)+"%耐久，每修100耐久耗1虚数能";
            case WEAPON_BURST -> "命中时修好武器"+(10*n)+"%耐久，每修100耐久耗1虚数能";
            case ARROW_REFUND -> "花掉的箭第一次命中后返还1支，药箭效果保留，不耗能";
            case HOMING -> "追踪"+(2*n)+"格内可见的已标记敌人，每刻转向不超"+(2*n)+"度；锁定耗"+(n+1)+"虚数能";
            case ABUNDANCE_HEAL -> (10*n)+"%概率回"+n+"点血，再加最大血量的"+(10*n)+"%；触发耗3虚数能";
            case HEAL_SPREAD -> "回血时分给"+(2*n)+"格内队友和队伍宠物"+(10*n)+"%，远处效果最低减半，不连锁；生效耗2虚数能";
            case GROWTH -> "生效时每2秒催生"+(2*n)+"格内最多"+n+"处植物，成功率"+(5*n)+"%；每处成功耗3虚数能";
            case THORNS -> "把掉血的"+(10*n)+"%反弹回去，反伤不再反弹；每点基础反伤耗0.5虚数能";
            case THORNS_SPREAD -> "向"+(3*n)+"格内攻击者和敌怪扩散"+(5*n)+"%反伤；每点基础反伤耗0.5虚数能";
            case DESTRUCTION_HEAL -> "受伤缺血时，"+(20*n)+"%概率回最大血量的"+(5*n)+"%；每点基础回血耗0.5虚数能";
            case TWINS -> "繁殖时有"+(10*n)+"%概率多生一只，成功耗5虚数能";
            case INHERITANCE -> "幼崽随机继承最多"+n+"项生效中的移速、防御、增伤或回血强化；新遗传每项耗2能，已有遗传免费";
            case DEVOUR_ENTITY -> "空手按住右键吞生物，造成伤害并回"+(2*n)+"血；距离1到5格、需1到6秒，每口耗"+n+"虚数能";
            case DEVOUR_BLOCK -> "空手持续右键吞食方块，挖掘速度"+String.format(java.util.Locale.ROOT,"%.2f",net.luoshu.srps.neoforge.path.voracity.VoracityExclusiveTalents.blockSpeed(n))+"倍；完成获得"+n+"点吸收护盾，上限最大生命20%；成功每块耗2点虚数能";
            case DEVOUR_ITEM -> "空手右键优先吞副手物品，随机得"+n+"级力量或抗性、回10%到30%血或"+n+"点黄心；容器不能吞，每件耗2虚数能";
            default -> affix.displayName();
        };
    }
}
