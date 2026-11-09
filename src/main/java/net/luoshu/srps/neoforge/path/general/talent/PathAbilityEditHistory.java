package net.luoshu.srps.neoforge.path.general.talent;

import com.lowdragmc.lowdraglib2.utils.HistoryStack;
import java.util.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.minecraft.server.level.ServerPlayer;

// 按编辑会话记录服务端快照，恢复时沿用当前解锁和节点图校验。
public final class PathAbilityEditHistory {
    private static final Map<ServerPlayer,EnumMap<PathType,HistoryStack<PathAbilityPresets.Snapshot>>> HISTORIES=new WeakHashMap<>();
    private PathAbilityEditHistory() {}
    public static void begin(ServerPlayer player,PathType path) {
        var history=new HistoryStack<PathAbilityPresets.Snapshot>(65);
        history.record(PathAbilityPresets.capture(player,path));
        HISTORIES.computeIfAbsent(player,p -> new EnumMap<>(PathType.class)).put(path,history);
    }
    private static HistoryStack<PathAbilityPresets.Snapshot> history(ServerPlayer player,PathType path) {
        var paths=HISTORIES.get(player);
        if(paths==null || !paths.containsKey(path))begin(player,path);
        return HISTORIES.get(player).get(path);
    }
    public static void edit(ServerPlayer player,PathType path,Runnable operation) {
        var history=history(player,path);var before=PathAbilityPresets.capture(player,path);
        if(!before.equals(history.getCurrent())) {history.clear();history.record(before);}
        operation.run();history.record(PathAbilityPresets.capture(player,path));
    }
    public static PathAbilityDesign.Graph restore(ServerPlayer player,PathType path,boolean redo) {
        var history=history(player,path);var before=PathAbilityPresets.capture(player,path);
        if(!before.equals(history.getCurrent())) {
            history.clear();history.record(before);throw new IllegalArgumentException("节点图已变化，历史记录已重置");
        }
        if(!(redo?history.redo():history.undo()))throw new IllegalArgumentException(redo?"没有可重做的操作":"没有可撤销的操作");
        var target=history.getCurrent();
        try {
            if(layoutOnly(before,target))PathAbilityCircuits.restoreLayout(player,path,target.graph());
            else PathAbilityCircuits.applyPreset(player,path,target.graph(),target.rules());
        } catch(RuntimeException error) {
            if(redo)history.undo();else history.redo();throw error;
        }
        var previous=new HashMap<String,PathAbilityDesign.Node>();before.graph().nodes().forEach(n -> previous.put(n.id(),n));
        return new PathAbilityDesign.Graph(target.graph().nodes().stream().filter(n -> !n.equals(previous.get(n.id()))).toList(),List.of());
    }
    private static boolean layoutOnly(PathAbilityPresets.Snapshot before,PathAbilityPresets.Snapshot after) {
        if(!before.rules().equals(after.rules()) || !before.graph().edges().equals(after.graph().edges()) || before.graph().nodes().size()!=after.graph().nodes().size())return false;
        var previous=new HashMap<String,PathAbilityDesign.Node>();before.graph().nodes().forEach(n -> previous.put(n.id(),n));
        for(var node:after.graph().nodes()) {
            var old=previous.get(node.id());
            if(old==null || !old.equals(new PathAbilityDesign.Node(node.id(),node.kind(),node.affix(),node.tier(),node.condition(),old.x(),old.y(),node.preset())))return false;
        }
        return true;
    }
}
