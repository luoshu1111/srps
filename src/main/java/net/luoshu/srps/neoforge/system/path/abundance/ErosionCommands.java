package net.luoshu.srps.neoforge.system.path.abundance;

import net.luoshu.srps.neoforge.i18n.Texts;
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
        if(targets.isEmpty())throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Texts.component("srps.erosion_commands.text_11")).create();
        return targets;
    }
    private static int update(CommandSourceStack source,Collection<? extends Entity> entities,double value,boolean rate) throws CommandSyntaxException {
        if(!Double.isFinite(value))throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Texts.component("srps.erosion_commands.text_10")).create();
        var targets=living(entities);
        if(!rate && value>MobErosion.MAX_POINTS && targets.stream().anyMatch(entity -> !(entity instanceof ServerPlayer)))
            throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Texts.component("srps.erosion_commands.text_9")).create();
        for(var entity:targets) {
            if(entity instanceof ServerPlayer player) {
                if(rate)AbundanceErosion.multiplier(player,value);
                else AbundanceErosion.replace(player,value,AbundanceErosion.curve(value).durationTicks());
            } else MobErosion.replace(entity,value);
        }
        source.sendSuccess(() -> Texts.component("srps.erosion_commands.text_8", (rate?Texts.component("srps.erosion_commands.text_7", value):"srps.erosion_commands.text_6"), targets.size()),true);
        if(!rate)show(source,targets);
        return targets.size();
    }
    private static int show(CommandSourceStack source,Collection<? extends Entity> entities) throws CommandSyntaxException {
        var targets=living(entities);
        for(var entity:targets) {
            if(!(entity instanceof ServerPlayer player)) {
                source.sendSuccess(() -> Texts.component("srps.erosion_commands.text_5",entity.getName(),String.format(java.util.Locale.ROOT,"%.6f",MobErosion.points(entity))),false);
                continue;
            }
            var state=AbundanceErosion.syncLevel(player);long now=PathRewards.time(player);
            source.sendSuccess(() -> Texts.component("srps.erosion_commands.text_4",
                player.getName(),String.format(java.util.Locale.ROOT,"%.6f",state.points()),String.format(java.util.Locale.ROOT,"%.2f",state.levelBase()),
                String.format(java.util.Locale.ROOT,"%.6f",Math.max(0,state.points()-state.levelBase())),String.format(java.util.Locale.ROOT,"%.2f",state.workloadAt(now)/60),
                String.format(java.util.Locale.ROOT,"%.3f",state.multiplier()),
                Texts.component(state.terminal()?(AbundanceErosion.terminal(player)?"srps.erosion_commands.text_3":"effect.srps.last_reprieve"):state.activePoints(now)>0?"srps.erosion_commands.text_2":"srps.erosion_commands.text_1")),false);
        }
        return targets.size();
    }
}
