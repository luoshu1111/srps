package net.luoshu.srps.neoforge.path.general.command;

import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.progression.PathLeveling;
import net.luoshu.srps.neoforge.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.path.general.data.PathState;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.data.PathSelection;
import net.luoshu.srps.neoforge.path.general.talent.PathAbilityRuntime;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentDurations;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentLoadout;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentPurchases;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentRules;
import net.luoshu.srps.neoforge.path.general.talent.PathTalentRuntime;
import net.minecraft.server.level.ServerPlayer;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

// 查询九命途与虚数能，并提供服务端管理员调试命令。
public final class PathCommands {
    private static final DynamicCommandExceptionType INVALID_VALUE =
        new DynamicCommandExceptionType(message -> Component.literal("srps: " + message));

    private PathCommands() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("srps")
            .then(allChange("unlock_all",true))
            .then(allChange("lock_all",false))
            .then(Commands.literal("ui").executes(context -> perform(context, net.luoshu.srps.neoforge.ui.PathMenu::open)))
            .then(Commands.literal("get")
                .executes(context -> show(context.getSource(), context.getSource().getEntityOrException()))
                .then(Commands.argument("target", EntityArgument.entity()).requires(source -> source.hasPermission(2))
                    .executes(context -> show(context.getSource(), EntityArgument.getEntity(context, "target")))))
            .then(Commands.literal("upgrade").then(Commands.argument("path", StringArgumentType.word())
                .executes(context -> perform(context, player -> PathLeveling.upgrade(player, path(context))))))
            .then(Commands.literal("abandon").then(Commands.argument("path", StringArgumentType.word())
                .executes(context -> perform(context, player -> MainPathManager.abandon(player, path(context))))))
            .then(Commands.literal("main").then(Commands.literal("select")
                .then(Commands.argument("path", StringArgumentType.word())
                    .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                        PathType.ENABLED.stream().map(PathType::getSerializedName), builder))
                    .executes(context -> perform(context, player -> {
                        MainPathManager.select(player, path(context));
                    })))))
            .then(Commands.literal("convert")
                .then(Commands.argument("path", StringArgumentType.word())
                    .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                        PathType.ENABLED.stream().filter(value -> value != PathType.NIHILITY).map(PathType::getSerializedName), builder))
                    .then(Commands.argument("value", DoubleArgumentType.doubleArg(0.000001, PathProgress.MAX_PATH_EXP))
                        .executes(context -> perform(context, player ->
                            net.luoshu.srps.neoforge.path.nihility.NihilityConversion.convert(player, path(context),
                                DoubleArgumentType.getDouble(context, "value")))))))
            .then(Commands.literal("exp").requires(source -> source.hasPermission(2))
                .then(progressChange("set", DoubleArgumentType.doubleArg(0, PathProgress.MAX_PATH_EXP),
                    (context, state) -> state.withProgress(path(context),
                        new PathProgress(DoubleArgumentType.getDouble(context, "value"), state.progress(path(context)).level()))))
                .then(progressChange("add", DoubleArgumentType.doubleArg(),
                    (context, state) -> state.withProgress(path(context),
                        state.progress(path(context)).add(DoubleArgumentType.getDouble(context, "value"))))))
            .then(Commands.literal("level").requires(source -> source.hasPermission(2))
                .then(progressChange("set", LongArgumentType.longArg(0, PathProgress.MAX_LEVEL),
                    (context, state) -> state.withProgress(path(context),
                        state.progress(path(context)).withLevel(LongArgumentType.getLong(context, "value"))))))
            .then(Commands.literal("energy").requires(source -> source.hasPermission(2))
                .then(energyChange("set", DoubleArgumentType.doubleArg(0),
                    (state, value) -> state.withImaginaryEnergy(value)))
                .then(energyChange("add", DoubleArgumentType.doubleArg(),
                    (state, value) -> state.withImaginaryEnergy(state.imaginaryEnergy() + value)))
                .then(energyChange("max", DoubleArgumentType.doubleArg(0),
                    (state, value) -> state.withMaxImaginaryEnergy(value)))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> allChange(String name,boolean unlock) {
        return Commands.literal(name).requires(source -> source.hasPermission(2))
            .executes(context -> changeAll(context.getSource(),java.util.List.of(context.getSource().getPlayerOrException()),unlock))
            .then(Commands.argument("targets",EntityArgument.players())
                .executes(context -> changeAll(context.getSource(),EntityArgument.getPlayers(context,"targets"),unlock)));
    }
    private static int changeAll(CommandSourceStack source,Collection<ServerPlayer> targets,boolean unlock) {
        for(var player:targets) {
            PathTalentPurchases.cancel(player);player.closeContainer();
            var state=PathData.get(player);
            if(unlock) {
                var loadout=player.getData(SrpsPathData.TALENTS);
                var durations=new java.util.EnumMap<PathType,Integer>(PathType.class);
                durations.putAll(player.getData(SrpsPathData.TALENT_DURATIONS).purchased());
                for(var path:PathType.ENABLED) {
                    state=state.withProgress(path,state.progress(path).withLevel(PathProgress.MAX_LEVEL))
                        .withSelection(state.selection().unlock(path));
                    if(!PathTalentRules.supported(path))continue;
                    var interfaces=player.getData(SrpsPathData.INTERFACE_PROGRESS);
                    int growth=net.luoshu.srps.neoforge.path.general.talent.PathInterfaceGrowth.branchBudget(net.luoshu.srps.neoforge.path.general.talent.PathAbilityConfig.interfaceCapacityLimit());
                    player.setData(SrpsPathData.INTERFACE_PROGRESS,interfaces.with(path,new net.luoshu.srps.neoforge.path.general.talent.PathInterfaceProgress.Entry(Math.max(interfaces.entry(path).purchased(),growth),5)));
                    var entry=loadout.entry(path);
                    for(var affix:PathTalentRules.configurableAffixes(path))entry=entry.withUnlocked(affix,PathTalentRules.maxTier(path,affix));
                    loadout=loadout.with(path,entry);durations.put(path,9);
                }
                if(state.selection().primary().filter(PathType::enabled).isEmpty() && !PathType.ENABLED.isEmpty())
                    state=state.withSelection(state.selection().select(PathType.ENABLED.getFirst()));
                player.setData(SrpsPathData.TALENTS,loadout);
                player.setData(SrpsPathData.TALENT_DURATIONS,new PathTalentDurations(durations));
            } else {
                state=new PathState(java.util.Map.of(),state.imaginaryEnergy(),state.baseMaxImaginaryEnergy(),PathSelection.EMPTY);
                player.setData(SrpsPathData.TALENTS,PathTalentLoadout.EMPTY);
                player.setData(SrpsPathData.ABILITY_DESIGNS,net.luoshu.srps.neoforge.path.general.talent.PathAbilityDesign.EMPTY);
                player.getData(SrpsPathData.CIRCUIT_STATE).clear();
                player.setData(SrpsPathData.TALENT_DURATIONS,PathTalentDurations.EMPTY);
                player.setData(SrpsPathData.INTERFACE_PROGRESS,net.luoshu.srps.neoforge.path.general.talent.PathInterfaceProgress.EMPTY);
            }
            player.setData(SrpsPathData.TALENT_RUNTIME,PathTalentRuntime.EMPTY);
            player.setData(SrpsPathData.ABILITY_RUNTIME,PathAbilityRuntime.EMPTY);
            PathData.set(player,state);
            net.luoshu.srps.neoforge.path.trailblaze.TrailblazeExclusiveTalents.refresh(player);
        }
        source.sendSuccess(() -> Component.literal((unlock?"已全开":"已锁定所有命途并重置等级、点数和技能配置")+"："+targets.size()+"名玩家"),true);
        return targets.size();
    }

    private static LiteralArgumentBuilder<CommandSourceStack> progressChange(String operation, ArgumentType<?> argument,
            BiFunction<CommandContext<CommandSourceStack>, PathState, PathState> change) {
        return Commands.literal(operation)
            .then(Commands.argument("targets", EntityArgument.entities())
                .then(Commands.argument("path", StringArgumentType.word())
                    .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                        PathType.ENABLED.stream().map(PathType::getSerializedName), builder))
                    .then(Commands.argument("value", argument)
                        .executes(context -> update(context.getSource(), EntityArgument.getEntities(context, "targets"),
                            entity -> change.apply(context, PathData.get(entity)))))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> energyChange(String operation, ArgumentType<Double> argument,
            BiFunction<PathState, Double, PathState> change) {
        return Commands.literal(operation)
            .then(Commands.argument("targets", EntityArgument.entities())
                .then(Commands.argument("value", argument)
                    .executes(context -> update(context.getSource(), EntityArgument.getEntities(context, "targets"),
                        entity -> change.apply(PathData.get(entity), DoubleArgumentType.getDouble(context, "value"))))));
    }

    private static PathType path(CommandContext<CommandSourceStack> context) {
        var path = PathType.byId(StringArgumentType.getString(context, "path"));
        path.requireEnabled();
        return path;
    }

    private static int show(CommandSourceStack source, Entity entity) {
        PathState state = PathData.get(entity);
        StringBuilder text = new StringBuilder(entity.getName().getString());
        for (PathType path : PathType.ENABLED) {
            PathProgress progress = state.progress(path);
            text.append("\n").append(path.displayName()).append(" (").append(path.getSerializedName())
                .append("): 命途点数=").append(progress.pathExp()).append(", level=").append(progress.level());
        }
        text.append("\nImaginaryEnergy=").append(state.imaginaryEnergy())
            .append(", MAX_ImaginaryEnergy=").append(state.maxImaginaryEnergy());
        text.append("\n主命途=").append(state.selection().primary().map(PathType::displayName).orElse("未选择"));
        text.append("\n已开启=").append(state.selection().unlocked());
        source.sendSuccess(() -> Component.literal(text.toString()), false);
        return 1;
    }

    private static int perform(CommandContext<CommandSourceStack> context,
            java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> action) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        try {
            if (!player.isAlive() || player.isSpectator()) throw new IllegalArgumentException("当前状态不能使用此能力");
            action.accept(player);
        } catch (IllegalArgumentException | ArithmeticException exception) {
            throw INVALID_VALUE.create(exception.getMessage());
        }
        context.getSource().sendSuccess(() -> Component.literal("命途操作完成"), false);
        return 1;
    }

    private static int update(CommandSourceStack source, Collection<? extends Entity> targets,
                              Function<Entity, PathState> change) throws CommandSyntaxException {
        var entities = new ArrayList<>(targets);
        var values = new ArrayList<PathState>();
        try {
            for (Entity entity : entities) values.add(change.apply(entity));
        } catch (IllegalArgumentException | ArithmeticException exception) {
            throw INVALID_VALUE.create(exception.getMessage());
        }
        for (int index = 0; index < entities.size(); index++) PathData.set(entities.get(index), values.get(index));
        source.sendSuccess(() -> Component.literal("Updated path data for " + entities.size() + " entities"), true);
        return entities.size();
    }
}
