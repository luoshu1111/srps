package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.Dynamic;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import java.util.*;

public final class CrystalShapeMigration {
    private CrystalShapeMigration() {}
    public static <T> Dynamic<T> inline(Dynamic<T> input) {
        var nodeStream=input.get("nodes").asStreamOpt().result();
        var edgeStream=input.get("edges").asStreamOpt().result();
        if(nodeStream.isEmpty() || edgeStream.isEmpty())return input;
        var nodes=nodeStream.get().limit(PathAbilityConfig.MAX_NODE_LIMIT+1L).toList();
        if(nodes.stream().noneMatch(CrystalShapeMigration::retired))return input;
        var edges=edgeStream.get().limit(PathAbilityConfig.MAX_EDGE_LIMIT+1L).toList();
        if(nodes.size()>PathAbilityConfig.MAX_NODE_LIMIT || edges.size()>PathAbilityConfig.MAX_EDGE_LIMIT)return input;
        var byId=new HashMap<String,Dynamic<T>>();var incoming=new HashMap<String,String>();var removed=new HashSet<String>();
        for(var node:nodes) {
            if(node.get("id").asString().error().isPresent() || node.get("kind").asString().error().isPresent())return input;
            var shell=node.get("shell").result();
            if(legacy(node) && shell.isPresent() && input.getOps().getBooleanValue(shell.get().getValue()).error().isPresent())return input;
            String id=node.get("id").asString("");byId.put(id,node);if(retired(node))removed.add(id);
        }
        for(var edge:edges) {
            if(edge.get("from").asString().error().isPresent() || edge.get("to").asString().error().isPresent())return input;
            incoming.putIfAbsent(edge.get("to").asString(""),edge.get("from").asString(""));
        }
        var keptNodes=new ArrayList<Dynamic<T>>();
        for(var node:nodes) {
            if(retired(node))continue;
            if(node.get("kind").asString("").equals("amber_create") && node.get("shell").result().isEmpty()) {
                var visited=new HashSet<String>();var current=incoming.get(node.get("id").asString(""));
                while(current!=null && visited.add(current)) {
                    var parent=byId.get(current);
                    if(parent!=null && legacy(parent)) {node=node.set("shell",input.createBoolean(parent.get("shell").asBoolean(false)));break;}
                    current=incoming.get(current);
                }
            }
            keptNodes.add(node);
        }
        var keptEdges=new ArrayList<Dynamic<T>>();var seen=new HashSet<List<String>>();
        for(var edge:edges) {
            String to=edge.get("to").asString(""),from=edge.get("from").asString("");if(removed.contains(to))continue;
            var visited=new HashSet<String>();while(removed.contains(from) && visited.add(from)) {
                if(!legacy(byId.get(from))) {from=null;break;}
                from=incoming.get(from);
            }
            if(from==null || removed.contains(from))continue;
            if(seen.add(List.of(from,to)))keptEdges.add(edge.set("from",input.createString(from)));
        }
        return input.set("nodes",input.createList(keptNodes.stream())).set("edges",input.createList(keptEdges.stream()));
    }
    private static boolean retired(Dynamic<?> node) {
        return legacy(node) || node.get("kind").asString("").equals("event_value");
    }
    private static boolean legacy(Dynamic<?> node) {
        return node.get("kind").asString("").equals("crystal_shape");
    }
}
