package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.system.path.voracity.VoracityRewards;
import net.luoshu.srps.neoforge.system.path.trailblaze.TrailblazeRewards;
import net.luoshu.srps.neoforge.system.path.propagation.PropagationRewards;
import net.luoshu.srps.neoforge.system.path.preservation.PreservationRewards;
import net.luoshu.srps.neoforge.system.path.nihility.NihilityRewards;
import net.luoshu.srps.neoforge.system.path.hunt.HuntRewards;
import net.luoshu.srps.neoforge.system.path.general.ability.PathNodeAffinities;
import net.luoshu.srps.neoforge.system.path.elation.ElationRewards;
import net.luoshu.srps.neoforge.system.path.destruction.DestructionRewards;
import net.luoshu.srps.neoforge.system.path.abundance.AbundanceRewards;
import java.util.List;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.general.PathDefinition;

// 集中声明命途入口、成长、解锁、奖励说明和独立主题。
public final class SrpsPaths {
    private SrpsPaths() {}
    public static void bootstrap() {}
    public static final PathDefinition.Parameter EROSION=new PathDefinition.Parameter(net.minecraft.resources.ResourceLocation.parse("srps:erosion"),"侵蚀",0,
        net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion::contribution,net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion::add,
        level -> 0,net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion::levelDescription);
    public static final PathType DESTRUCTION=destruction();
    public static final PathType HUNT=hunt();
    public static final PathType ABUNDANCE=abundance();
    public static final PathType NIHILITY=nihility();
    public static final PathType PRESERVATION=preservation();
    public static final PathType ELATION=elation();
    public static final PathType VORACITY=voracity();
    public static final PathType PROPAGATION=propagation();
    public static final PathType TRAILBLAZE=trailblaze();
    public static final PathType ERUDITION=erudition();

    private static PathType erudition() {
        return PathType.register("erudition",new PathDefinition("智识",net.minecraft.resources.ResourceLocation.parse("srps:textures/path_logo/erudition.png"),true,true,
            List.of(18,18,18,18,18),true,List.of(),List.of("暂未配置专属点数来源"),List.of(
                new PathDefinition.Milestone(20,"博采众长","仅主命途触发接口；可用全部触发器，外命途专属节点相性为冲突"),
                new PathDefinition.Milestone(20,"理性推演","处理、数字、判定节点相性良好，其余通用节点相性不良"),
                new PathDefinition.Milestone(20,"无中生有","提供侵蚀，后续节点正常累加；丰饶专属节点必须持有侵蚀")),
            bus -> {},java.util.Optional.of(new PathDefinition.Palette(0xFF0036,0x354354,0x668AA0,List.of(2,1,1,0,0,1,1,2))),PathNodeAffinities.Status.POOR,List.of(),new PathDefinition.AbilityAccess(true,true,true)));
    }

    private static PathType destruction() {
        return PathType.register("destruction",new PathDefinition("毁灭",net.minecraft.resources.ResourceLocation.parse("srps:textures/path_logo/destruction.png"),false,false,
            List.of(30, 45, 15, 0, 0),true,List.of("毁灭点数余额达到25点后击杀生物", "毁灭点数余额达到25点后手动点燃TNT", "毁灭点数余额达到25点后手动点燃苦力怕"),List.of(
                "击杀普通友好、中立生物：2点；敌对生物：1点；村民：3点",
                "生存模式手动破坏方块：每个0.1点",
                "手动点燃TNT：5点",
                "手动点燃苦力怕：5点"),
            List.of(
            new PathDefinition.Milestone(10, "毁灭意志", "生命低于70%/50%/30%分别获得短时抗性I/II/III，随生命实时调整"),
            new PathDefinition.Milestone(20, "生命不满检测", "生命不满持续刷新；增伤专长×1～2、回血强化专长×1～3；20级仅一个接口"),
            new PathDefinition.Milestone(30, "通用词条库", "解锁通用词条；购买档位后在能力编辑中连接接口"),
            new PathDefinition.Milestone(40, "专有词条库", "反伤、扩散反伤、概率回血；与通用词条共用检测插槽，逐级购买并装配生效；各档效果与虚数能消耗详见能力编辑")),DestructionRewards::register,java.util.Optional.empty(),PathNodeAffinities.Status.GOOD));
    }
    private static PathType hunt() {
        return PathType.register("hunt",new PathDefinition("巡猎",net.minecraft.resources.ResourceLocation.parse("srps:textures/path_logo/hunt.png"),false,false,
            List.of(15, 60, 0, 0, 15),true,List.of("击杀敌对生物", "击杀最近攻击过你的生物"),List.of(
                "击杀敌对生物：1点",
                "击杀最近攻击过你的生物：额外2点",
                "击杀首领：最大生命×0.1＋护甲×0.5，单次最多100点",
                "参与并赢得袭击：每场200点"),
            List.of(
            new PathDefinition.Milestone(10, "追猎", "各目标分别累计造成或受到的三次命中，10秒断档清零；标记60秒，隔墙可见"),
            new PathDefinition.Milestone(20, "伤害命中检测", "任何来源实体为玩家的实际伤害刷新检测窗口；增伤专长×1～4"),
            new PathDefinition.Milestone(30, "通用词条库", "解锁通用词条；购买档位后在能力编辑中连接接口"),
            new PathDefinition.Milestone(40, "专有词条库", "武器耐久瞬间恢复、箭矢返还、弹射物追踪；与通用词条共用检测插槽，逐级购买并装配生效；各档效果与虚数能消耗详见能力编辑")),HuntRewards::register,java.util.Optional.empty(),PathNodeAffinities.Status.GOOD));
    }
    private static PathType abundance() {
        return PathType.register("abundance",new PathDefinition("丰饶",net.minecraft.resources.ResourceLocation.parse("srps:textures/path_logo/abundance.png"),true,true,
            List.of(45, 0, 0, 0, 45),true,List.of("食用金胡萝卜", "食用金苹果", "食用附魔金苹果"),List.of(
                "食用金胡萝卜：1点",
                "食用金苹果：5点；附魔金苹果：10点",
                "成功触发不死图腾：20点",
                "实际恢复生命：每1点生命获得0.05点，溢出治疗不计"),
            List.of(
            new PathDefinition.Milestone(20, "血量变动", "开放能力编辑；专属触发器锁定正向血量变动")),AbundanceRewards::register,java.util.Optional.of(new PathDefinition.Palette(0x7B7B01,0xCBC004,0xFFEEA9)),PathNodeAffinities.Status.GOOD,List.of(EROSION)));
    }
    private static PathType nihility() {
        return PathType.register("nihility",new PathDefinition("虚无",net.minecraft.resources.ResourceLocation.parse("srps:textures/path_logo/nihility.png"),false,false,
            List.of(0, 0, 0, 75, 15),false,List.of("获得“潜行100级”进度", "获得进入末地进度"),List.of(
                "首次获得“潜行100级”进度：50点",
                "首次获得进入末地进度：50点",
                "开启虚无后转化其他命途点数：每100点转为50点，消耗10生命，可致死"),
            List.of(
            new PathDefinition.Milestone(0, "吞没命途", "开启虚无后，每次以100源点为单位转化")),NihilityRewards::register,java.util.Optional.empty(),PathNodeAffinities.Status.GOOD));
    }
    private static PathType preservation() {
        return PathType.register("preservation",new PathDefinition("存护",net.minecraft.resources.ResourceLocation.parse("srps:textures/path_logo/preservation.png"),false,false,
            List.of(10, 0, 60, 20, 0),true,List.of("合成护甲", "用盾牌成功格挡伤害"),List.of(
                "成功放置方块：每个1点",
                "每种护甲首次合成：获得该护甲防御值对应的点数",
                "盾牌成功格挡伤害：2点",
                "参与并赢得袭击：每场200点"),
            List.of(
            new PathDefinition.Milestone(0, "守护", "放置、格挡、首次护甲与袭击奖励"),
            new PathDefinition.Milestone(10, "存护意志", "每10秒补至2点伤害吸收护盾，不叠加；存护主命途生效"),
            new PathDefinition.Milestone(20, "防御减伤检测", "独立防御实际减伤后刷新增益；倍率1.0～3.0，防御最高9000"),
            new PathDefinition.Milestone(30, "通用词条库", "点击上方通用库分支或进入能力编辑解锁档位；在能力编辑连接接口"),
            new PathDefinition.Milestone(40, "专有词条库", "护甲耐久瞬间恢复、手持盾牌耐久瞬间恢复；与通用词条共用检测插槽，逐级购买并装配生效；各档效果与虚数能消耗详见能力编辑")),PreservationRewards::register,java.util.Optional.empty(),PathNodeAffinities.Status.GOOD));
    }
    private static PathType elation() {
        return PathType.register("elation",new PathDefinition("欢愉",net.minecraft.resources.ResourceLocation.parse("srps:textures/path_logo/elation.png"),false,false,
            List.of(0, 0, 0, 15, 75),true,List.of("个人首次吃蛋糕", "亲自发射烟花（含鞘翅助推）", "受到雷击并实际受伤", "欢愉点数余额达到225点"),List.of(
                "每种食物首次食用：5点",
                "每吃一口蛋糕：2点",
                "首次吃蛋糕：额外100点，并有首次类型奖励5点",
                "发射烟花或用烟花助推：2点",
                "手动点燃TNT：5点",
                "手动点燃苦力怕：5点"),
            List.of(
            new PathDefinition.Milestone(0, "新奇体验", "新食物、蛋糕、烟花与点燃奖励")),ElationRewards::register,java.util.Optional.empty(),PathNodeAffinities.Status.GOOD));
    }
    private static PathType voracity() {
        return PathType.register("voracity",new PathDefinition("贪饕",net.minecraft.resources.ResourceLocation.parse("srps:textures/path_logo/voracity.png"),false,false,
            List.of(45, 30, 0, 15, 0),true,List.of("满饥饿值食用允许满饥饿进食的食物", "每次食用食物有5%概率开启", "每次吃蛋糕有5%概率开启"),List.of(
                "每次食用食物、每吃一口蛋糕：1点",
                "每种食物首次食用：额外5点",
                "首次吃蛋糕：额外5点"),
            List.of(
            new PathDefinition.Milestone(10, "贪吃", "满饱食度也可以进食"),
            new PathDefinition.Milestone(20, "进食检测", "完成食物、药水、牛奶等饮食时触发；回血强化、增伤专长均×1～2；20级仅一个接口"),
            new PathDefinition.Milestone(30, "通用词条库", "解锁通用词条；购买档位后在能力编辑中连接接口"),
            new PathDefinition.Milestone(40, "专有词条库", "暴食I、暴食II、暴食III；与通用词条共用检测插槽，逐级购买并装配生效；各档效果与虚数能消耗详见能力编辑")),VoracityRewards::register,java.util.Optional.empty(),PathNodeAffinities.Status.GOOD));
    }
    private static PathType propagation() {
        return PathType.register("propagation",new PathDefinition("繁育",net.minecraft.resources.ResourceLocation.parse("srps:textures/path_logo/propagation.png"),false,false,
            List.of(50, 0, 20, 20, 0),true,List.of("喂食促成繁殖，成功诞生幼体"),List.of(
                "喂食促成繁殖并成功诞生幼体：5点"),
            List.of(
            new PathDefinition.Milestone(10, "生殖隔离失效", "空手右键成年且不在冷却的可繁殖生物，消耗其最大生命值的一半；扣除后必须存活"),
            new PathDefinition.Milestone(20, "繁殖检测", "自身天赋或喂食促成繁殖时触发；回血强化、防御提升专长均×1～2；20级仅一个接口"),
            new PathDefinition.Milestone(30, "通用词条库", "解锁通用词条；购买档位后在能力编辑中连接接口"),
            new PathDefinition.Milestone(40, "专有词条库", "意外繁育、词条遗传；与通用词条共用检测插槽，逐级购买并装配生效；各档效果与虚数能消耗详见能力编辑")),PropagationRewards::register,java.util.Optional.empty(),PathNodeAffinities.Status.GOOD));
    }
    private static PathType trailblaze() {
        return PathType.register("trailblaze",new PathDefinition("开拓",net.minecraft.resources.ResourceLocation.parse("srps:textures/path_logo/trailblaze.png"),true,true,
            List.of(30, 20, 20, 0, 20),true,List.of("进入个人尚未记录的新群系", "进入个人尚未记录的新维度"),List.of(
                "进入个人新群系：每种50点",
                "进入个人新维度：每个600点"),
            List.of(
            new PathDefinition.Milestone(0, "远行", "首次群系与首次维度奖励"),
            new PathDefinition.Milestone(10, "开拓的萌芽", "疾跑及疾跑跳跃不产生额外饱食度消耗；开拓主命途生效"),
            new PathDefinition.Milestone(20, "技能接口", "20级开放首个接口，费用达到配置上限后自动开放下一个；升级与费用成长分支均可提升；连接时选择触发器与修饰器，移动速度1.0～5.0在触发窗口内生效"),
            new PathDefinition.Milestone(30, "通用词条库", "点击上方通用库分支或进入能力编辑解锁档位；在能力编辑连接接口"),
            new PathDefinition.Milestone(40, "专有词条库", "虚数跃迁、水上行走、水下加速；与通用词条共用检测插槽，逐级购买并装配生效；各档效果与虚数能消耗详见能力编辑")),TrailblazeRewards::register,java.util.Optional.of(new PathDefinition.Palette(0xFEC860,0xAA672D,0x40403E)),PathNodeAffinities.Status.POOR));
    }
}
