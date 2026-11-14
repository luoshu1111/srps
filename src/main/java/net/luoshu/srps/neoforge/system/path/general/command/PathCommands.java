package net.luoshu.srps.neoforge.system.path.general.command;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.system.path.content.BuiltinAbilityPresets;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.progression.PathLeveling;
import net.luoshu.srps.neoforge.system.path.general.data.PathProgress;
import net.luoshu.srps.neoforge.system.path.general.data.PathState;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.data.PathSelection;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilitySources;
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

public final class PathCommands {
    public static final String OPEN_UI = "srps ui";
    private static final DynamicCommandExceptionType INVALID_VALUE =
        new DynamicCommandExceptionType(message -> (Component)message);

    private PathCommands() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("srps")
            .then(net.luoshu.srps.neoforge.system.path.abundance.ErosionCommands.root())
            .then(allChange("unlock_all",true))
            .then(allChange("lock_all",false))
            .then(Commands.literal("ui").executes(context -> perform(context, net.luoshu.srps.neoforge.ui.overview.PathMenu::open)))
            .then(Commands.literal("node_demo").executes(context -> perform(context, player -> {
                BuiltinAbilityPresets.storeTrials(player);
                net.luoshu.srps.neoforge.ui.ability.PathAbilityMenu.open(player,SrpsPaths.TRAILBLAZE);
            })))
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
                        PathType.enabledValues().stream().map(PathType::getSerializedName), builder))
                    .executes(context -> perform(context, player -> {
                        MainPathManager.select(player, path(context));
                    })))))
            .then(Commands.literal("convert")
                .then(Commands.argument("path", StringArgumentType.word())
                    .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                        PathType.enabledValues().stream().filter(value -> value != SrpsPaths.NIHILITY).map(PathType::getSerializedName), builder))
                    .then(Commands.argument("value", DoubleArgumentType.doubleArg(0.000001, PathProgress.MAX_PATH_EXP))
                        .executes(context -> perform(context, player ->
                            net.luoshu.srps.neoforge.system.path.nihility.NihilityConversion.convert(player, path(context),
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
            player.closeContainer();
            var state=PathData.get(player);
            if(unlock) {
                for(var path:PathType.enabledValues()) {
                    state=state.withProgress(path,state.progress(path).withLevel(PathProgress.MAX_LEVEL))
                        .withSelection(state.selection().unlock(path));
                    if(!PathAbilitySources.supported(path))continue;
                    var interfaces=player.getData(SrpsPathData.INTERFACE_PROGRESS);
                    int growth=net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceGrowth.branchBudget(PathAbilityConfig.interfaceCapacityLimit());
                    player.setData(SrpsPathData.INTERFACE_PROGRESS,interfaces.with(path,new net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceProgress.Entry(Math.max(interfaces.entry(path).purchased(),growth),5)));
                }
                if(state.selection().primary().filter(PathType::enabled).isEmpty() && !PathType.enabledValues().isEmpty())
                    state=state.withSelection(state.selection().select(PathType.enabledValues().getFirst()));
            } else {
                state=new PathState(java.util.Map.of(),state.imaginaryEnergy(),state.baseMaxImaginaryEnergy(),PathSelection.EMPTY);
                player.setData(SrpsPathData.ABILITY_SOURCES,net.luoshu.srps.neoforge.system.path.general.ability.PathAbilitySourceConfig.EMPTY);
                player.setData(SrpsPathData.ABILITY_DESIGNS,net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.EMPTY);
                player.getData(SrpsPathData.CIRCUIT_STATE).clear();
                player.setData(SrpsPathData.INTERFACE_PROGRESS,net.luoshu.srps.neoforge.system.path.general.ability.PathInterfaceProgress.EMPTY);
            }
            PathData.set(player,state);
        }
        source.sendSuccess(() -> Texts.component("srps.path_commands.text_10", (unlock?"srps.path_commands.text_9":"srps.path_commands.text_8"), targets.size()),true);
        return targets.size();
    }

    private static LiteralArgumentBuilder<CommandSourceStack> progressChange(String operation, ArgumentType<?> argument,
            BiFunction<CommandContext<CommandSourceStack>, PathState, PathState> change) {
        return Commands.literal(operation)
            .then(Commands.argument("targets", EntityArgument.entities())
                .then(Commands.argument("path", StringArgumentType.word())
                    .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                        PathType.enabledValues().stream().map(PathType::getSerializedName), builder))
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
        var text = entity.getName().copy();
        for (PathType path : PathType.enabledValues()) {
            PathProgress progress = state.progress(path);
            text.append(Texts.component("srps.command.path_status", path.displayName(), path.getSerializedName(), progress.pathExp(), progress.level()));
        }
        text.append(Texts.component("srps.command.energy_status", state.imaginaryEnergy(), state.maxImaginaryEnergy()));
        text.append(Texts.component("srps.command.primary_status", state.selection().primary().map(PathType::displayName).orElse("srps.path_commands.text_5")));
        text.append(Texts.component("srps.command.unlocked_status", Texts.list(", ", state.selection().unlocked().stream().map(PathType::displayName).toList())));
        source.sendSuccess(() -> text, false);
        return 1;
    }

    private static int perform(CommandContext<CommandSourceStack> context,
            java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> action) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        try {
            if (!player.isAlive() || player.isSpectator()) throw Texts.error("srps.path_commands.text_3");
            action.accept(player);
        } catch (IllegalArgumentException | ArithmeticException exception) {
            throw INVALID_VALUE.create(Texts.message(exception));
        }
        context.getSource().sendSuccess(() -> Texts.component("srps.path_commands.text_2"), false);
        return 1;
    }

    private static int update(CommandSourceStack source, Collection<? extends Entity> targets,
                              Function<Entity, PathState> change) throws CommandSyntaxException {
        var entities = new ArrayList<>(targets);
        var values = new ArrayList<PathState>();
        try {
            for (Entity entity : entities) values.add(change.apply(entity));
        } catch (IllegalArgumentException | ArithmeticException exception) {
            throw INVALID_VALUE.create(Texts.message(exception));
        }
        for (int index = 0; index < entities.size(); index++) PathData.set(entities.get(index), values.get(index));
        source.sendSuccess(() -> Texts.component("srps.path_commands.text_1", entities.size()), true);
        return entities.size();
    }
}
