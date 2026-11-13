package net.luoshu.srps.neoforge.system.path.abundance;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.Collection;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;

// 管理员按实体选择器查询和设定侵蚀，累积倍率仍仅适用于玩家。
public final class ErosionCommands {
    private ErosionCommands() {}
    public static LiteralArgumentBuilder<CommandSourceStack> root() {
        return Commands.literal("erosion").requires(source -> source.hasPermission(2))
            .executes(context -> show(context.getSource(),List.of(context.getSource().getPlayerOrException())))
            .then(Commands.literal("get")
                .executes(context -> show(context.getSource(),List.of(context.getSource().getPlayerOrException())))
                .then(Commands.argument("targets",EntityArgument.entities()).executes(context -> show(context.getSource(),EntityArgument.getEntities(context,"targets")))))
            .then(change("rate",ErosionState.MAX_MULTIPLIER,true))
            .then(change("set",ErosionState.MAX_POINTS,false));
    }
    private static LiteralArgumentBuilder<CommandSourceStack> change(String name,double maximum,boolean rate) {
        return Commands.literal(name).then(Commands.argument("value",DoubleArgumentType.doubleArg(0,maximum))
            .executes(context -> update(context.getSource(),List.of(context.getSource().getPlayerOrException()),DoubleArgumentType.getDouble(context,"value"),rate))
            .then(Commands.argument("targets",rate?EntityArgument.players():EntityArgument.entities()).executes(context -> update(context.getSource(),EntityArgument.getEntities(context,"targets"),DoubleArgumentType.getDouble(context,"value"),rate))));
    }
    private static List<LivingEntity> living(Collection<? extends Entity> entities) throws CommandSyntaxException {
        var targets=entities.stream().filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast).toList();
        if(targets.isEmpty())throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.literal("未选中玩家或生物")).create();
        return targets;
    }
    private static int update(CommandSourceStack source,Collection<? extends Entity> entities,double value,boolean rate) throws CommandSyntaxException {
        if(!Double.isFinite(value))throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.literal("数值必须有限")).create();
        var targets=living(entities);
        if(!rate && value>MobErosion.MAX_POINTS && targets.stream().anyMatch(entity -> !(entity instanceof ServerPlayer)))
            throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.literal("普通生物侵蚀上限为100，本次未修改任何目标")).create();
        for(var entity:targets) {
            if(entity instanceof ServerPlayer player) {
                if(rate)AbundanceErosion.multiplier(player,value);
                else AbundanceErosion.replace(player,value,AbundanceErosion.curve(value).durationTicks());
            } else MobErosion.replace(entity,value);
        }
        source.sendSuccess(() -> Component.literal((rate?"侵蚀累积倍率已设为 "+value:"累计侵蚀已更新，玩家保留等级底值")+" · "+targets.size()+"个目标"),true);
        if(!rate)show(source,targets);
        return targets.size();
    }
    private static int show(CommandSourceStack source,Collection<? extends Entity> entities) throws CommandSyntaxException {
        var targets=living(entities);
        for(var entity:targets) {
            if(!(entity instanceof ServerPlayer player)) {
                source.sendSuccess(() -> Component.literal(String.format(java.util.Locale.ROOT,"%s · 生物侵蚀 %.6f / 100",entity.getScoreboardName(),MobErosion.points(entity))),false);
                continue;
            }
            var state=AbundanceErosion.syncLevel(player);long now=PathRewards.time(player);
            source.sendSuccess(() -> Component.literal(String.format(java.util.Locale.ROOT,"%s · 累计侵蚀 %.6f · 等级底值 %.2f · 节点累积 %.6f · 近期负荷 %.2f 点/秒 · 倍率 %.3f · %s",
                player.getScoreboardName(),state.points(),state.levelBase(),Math.max(0,state.points()-state.levelBase()),state.workloadAt(now)/60,state.multiplier(),
                state.terminal()?(AbundanceErosion.terminal(player)?"终末":"回光返照"):state.activePoints(now)>0?"效果生效中":"效果休止")),false);
        }
        return targets.size();
    }
}
