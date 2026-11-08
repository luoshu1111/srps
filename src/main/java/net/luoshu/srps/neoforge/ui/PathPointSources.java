package net.luoshu.srps.neoforge.ui;

import java.util.List;
import net.luoshu.srps.neoforge.path.general.PathType;

// 按实际奖励规则提供九命途点数获取说明。
public final class PathPointSources {
    private PathPointSources() {}

    public static List<String> entries(PathType path) {
        return switch (path) {
            case DESTRUCTION -> List.of(
                "击杀普通友好、中立生物：2点；敌对生物：1点；村民：3点",
                "生存模式手动破坏方块：每个0.1点",
                "手动点燃TNT：5点",
                "手动点燃苦力怕：5点");
            case HUNT -> List.of(
                "击杀敌对生物：1点",
                "击杀最近攻击过你的生物：额外2点",
                "击杀首领：最大生命×0.1＋护甲×0.5，单次最多100点",
                "参与并赢得袭击：每场200点");
            case ABUNDANCE -> List.of(
                "食用金胡萝卜：1点",
                "食用金苹果：5点；附魔金苹果：10点",
                "成功触发不死图腾：20点",
                "实际恢复生命：每1点生命获得0.05点，溢出治疗不计");
            case NIHILITY -> List.of(
                "首次获得“潜行100级”进度：50点",
                "首次获得进入末地进度：50点",
                "服用混沌灵药：15点",
                "开启虚无后转化其他命途点数：每100点转为50点，消耗10生命，可致死");
            case PRESERVATION -> List.of(
                "成功放置方块：每个1点",
                "每种护甲首次合成：获得该护甲防御值对应的点数",
                "盾牌成功格挡伤害：2点",
                "参与并赢得袭击：每场200点");
            case ELATION -> List.of(
                "每种食物首次食用：5点",
                "每吃一口蛋糕：2点",
                "首次吃蛋糕：额外100点，并有首次类型奖励5点",
                "亲自发射烟花（含鞘翅助推）：2点",
                "手动点燃TNT：5点",
                "手动点燃苦力怕：5点");
            case VORACITY -> List.of(
                "每次食用食物、每吃一口蛋糕：1点",
                "每种食物首次食用：额外5点",
                "首次吃蛋糕：额外5点");
            case PROPAGATION -> List.of(
                "喂食促成繁殖并成功诞生幼体：5点");
            case TRAILBLAZE -> List.of(
                "进入个人新群系：每种50点",
                "进入个人新维度：每个600点",
                "每天清晨背包持有车票：10点，每天一次");
        };
    }

    public static String note(PathType path) {
        return "以上为基础点数；未选主命途×1，主命途×1.5，其他命途×0.5。首次奖励按个人记录，不同命途奖励可同时获得。"
            + (path == PathType.NIHILITY ? "点数转化不受倍率影响。" : "");
    }
}
