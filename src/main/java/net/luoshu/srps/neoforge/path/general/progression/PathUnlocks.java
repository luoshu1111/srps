package net.luoshu.srps.neoforge.path.general.progression;

import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.data.PathState;
import net.luoshu.srps.neoforge.path.general.PathType;

// 统一命途点数保底开启规则与各命途的条件说明。
@net.neoforged.fml.common.EventBusSubscriber(modid = net.luoshu.srps.neoforge.SrpsNeoForge.MOD_ID)
public final class PathUnlocks {
    public static final double FALLBACK_EXP = 625;
    public static final double DESTRUCTION_EXP = 25;
    public static final double ELATION_EXP = 225;
    private PathUnlocks() {}
    public static PathState apply(PathState state) {
        for (var path : PathType.ENABLED) {
            if (hasFallback(path) && state.progress(path).pathExp() >= FALLBACK_EXP && !state.selection().unlocked().contains(path))
                state = state.withSelection(state.selection().unlock(path));
        }
        // return net.luoshu.srps.neoforge.path.elation.ElationRewards.checkPoints(state);
        return state;
    }
    @net.neoforged.bus.api.SubscribeEvent
    public static void login(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            var state = PathData.get(player);
            var updated = apply(state);
            if (!updated.equals(state)) PathData.set(player, updated);
        }
    }
    public static String condition(PathType path) {
        var lines = new java.util.ArrayList<String>();
        var conditions = specialConditions(path);
        for (int i = 0; i < conditions.size(); i++) lines.add((i + 1) + "，" + conditions.get(i));
        if (hasFallback(path)) lines.add((conditions.size() + 1) + "，" + fallbackCondition());
        return String.join("\n", lines);
    }
    public static String fallbackCondition() {
        return "此命途点数余额达到625点";
    }
    public static boolean hasFallback(PathType path) {
        return path != PathType.NIHILITY;
    }
    public static java.util.List<String> specialConditions(PathType path) {
        return switch (path) {
            case DESTRUCTION -> java.util.List.of("毁灭点数余额达到25点后击杀生物", "毁灭点数余额达到25点后手动点燃TNT", "毁灭点数余额达到25点后手动点燃苦力怕");
            case HUNT -> java.util.List.of("击杀敌对生物", "击杀最近攻击过你的生物");
            case ABUNDANCE -> java.util.List.of("食用金胡萝卜", "食用金苹果", "食用附魔金苹果");
            case NIHILITY -> java.util.List.of("获得“潜行100级”进度", "获得进入末地进度", "服用混沌灵药");
            case PRESERVATION -> java.util.List.of("合成护甲", "用盾牌成功格挡伤害");
            case ELATION -> java.util.List.of("个人首次吃蛋糕", "亲自发射烟花（含鞘翅助推）", "受到雷击并实际受伤", "欢愉点数余额达到225点");
            case VORACITY -> java.util.List.of("满饥饿值食用允许满饥饿进食的食物", "每次食用食物有5%概率开启", "每次吃蛋糕有5%概率开启");
            case PROPAGATION -> java.util.List.of("喂食促成繁殖，成功诞生幼体");
            case TRAILBLAZE -> java.util.List.of("进入个人尚未记录的新群系", "进入个人尚未记录的新维度");
        };
    }
}
