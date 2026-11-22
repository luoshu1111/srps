package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.*;

import java.util.*;
import net.luoshu.srps.neoforge.item.PathReferencePage;
import net.luoshu.srps.neoforge.system.path.general.data.*;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@EventBusSubscriber(modid="srps")
public final class PathAbilitySources {
    private PathAbilitySources() {}
    public static PathAbilityRule rule(Player player,PathType path,int index) {
        return player.getData(SrpsPathData.ABILITY_SOURCES).rules(path).get(index);
    }
    public static boolean supported(PathType path) {return path.enabled() && path.definition().abilities();}
    public static boolean eligible(ServerPlayer player,PathType path) {
        return player.isAlive() && !player.isSpectator() && eligible(PathData.get(player),path);
    }
    public static boolean eligible(PathState state,PathType path) {
        return supported(path) && state.progress(path).level()>=20 && state.selection().unlocked().contains(path)
            && state.selection().primary().orElse(null)==path;
    }
    private static void validate(ServerPlayer player,PathType path) {
        if(player.getServer()==null || !player.getServer().isSameThread())throw Texts.error("srps.path_ability_sources.text_4");
        if(!supported(path))throw Texts.error("srps.path_ability_sources.text_3");
        if(!player.isAlive() || player.isSpectator())throw Texts.error("srps.path_ability_sources.text_2");
        if(!PathData.get(player).selection().unlocked().contains(path) || PathData.getLevel(player,path)<20)
            throw Texts.error("srps.path_ability_sources.text_1");
    }
    public static void configureRule(ServerPlayer player,PathType path,int index,PathAbilityRule rule) {
        validate(player,path);validateSlot(player,path,index);Objects.requireNonNull(rule).validateAvailable(path);
        PathAbilityCircuits.validate(player,path,PathAbilityCircuits.graph(player,path),index,rule);
        var sources=player.getData(SrpsPathData.ABILITY_SOURCES);
        player.setData(SrpsPathData.ABILITY_SOURCES,sources.with(path,index,rule));
        clearRuntime(player,path);
    }
    public static void resetSource(ServerPlayer player,PathType path,int index) {
        validate(player,path);validateSlot(player,path,index);
        var before=PathAbilityCircuits.graph(player,path);
        var graph=new PathAbilityDesign.Graph(before.nodes(),before.edges().stream().filter(edge -> !edge.from().equals(PathAbilityDesign.rootId(index))).toList());
        var sources=player.getData(SrpsPathData.ABILITY_SOURCES);
        player.setData(SrpsPathData.ABILITY_SOURCES,sources.with(path,index,PathAbilityRule.DEFAULT));
        PathAbilityCircuits.commit(player,path,graph);
    }
    private static void validateSlot(Player player,PathType path,int index) {
        if(index<0 || index>=PathInterfaceGrowth.slotCount(player,path))throw Texts.error("srps.path_ability_circuits.text_4");
    }
    public static void clearRuntime(ServerPlayer player,PathType path) {player.getData(SrpsPathData.CIRCUIT_STATE).clearPath(path);PathAbilityMovement.clearOwned(player,path);}
    public static void refresh(ServerPlayer player) {
        for(var path:PathType.values())if(!eligible(player,path))clearRuntime(player,path);
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if(event.getEntity() instanceof ServerPlayer player) {
            PathInterfaceGrowth.reconcile(player);
            for(var path:PathType.values())if(!eligible(player,path))clearRuntime(player,path);
            long now=PathRewards.time(player);
            player.getData(SrpsPathData.CIRCUIT_STATE).resume(now);
            var states=player.getExistingData(SrpsPathData.REFERENCE_STATES).orElse(null);
            if(states!=null && !states.isEmpty()) {
                var carried=new HashSet<UUID>();
                var inventory=player.getInventory();
                for(int i=0;i<inventory.getContainerSize();i++) {
                    var page=PathReferencePage.chargedContent(inventory.getItem(i));
                    if(page!=null)carried.add(page.copy());
                }
                for(var entry:List.copyOf(states.entrySet())) {
                    entry.getValue().resume(now);
                    if(!carried.contains(entry.getKey()) && !entry.getValue().hasPending())states.remove(entry.getKey());
                }
            }
        }
    }
    private static void clearAll(ServerPlayer player) {
        player.getData(SrpsPathData.CIRCUIT_STATE).clear();
        player.getExistingData(SrpsPathData.REFERENCE_STATES).ifPresent(states -> {
            states.values().forEach(PathAbilityCircuitState::clear);
            states.clear();
        });
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if(event.getEntity() instanceof ServerPlayer player)clearAll(player);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void clonePlayer(PlayerEvent.Clone event) {
        if(event.getOriginal() instanceof ServerPlayer player)clearAll(player);
    }
}
