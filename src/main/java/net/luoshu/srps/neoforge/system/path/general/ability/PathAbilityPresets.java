package net.luoshu.srps.neoforge.system.path.general.ability;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.IntStream;
import java.util.zip.*;
import net.luoshu.srps.neoforge.config.PathAbilityConfig;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.content.CrystalShapeMigration;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

public record PathAbilityPresets(Map<String,Map<String,Stored>> paths) {
    public record Snapshot(PathAbilityDesign.Graph graph,List<PathAbilityRule> rules) {
        static final MapCodec<Snapshot> FIELDS=RecordCodecBuilder.mapCodec(i -> i.group(
            PathAbilityDesign.Graph.CODEC.fieldOf("graph").forGetter(Snapshot::graph),
            PathAbilityRule.CODEC.sizeLimitedListOf(5).fieldOf("rules").forGetter(Snapshot::rules)
        ).apply(i,Snapshot::new));
        public static final Codec<Snapshot> CODEC=FIELDS.codec();
        public Snapshot {rules=List.copyOf(rules);if(rules.size()!=5)throw Texts.error("srps.path_ability_circuits.text_18");graph.compile(5);}
    }

    public record Stored(String json) {
        private static final Codec<Stored> CONTENT=Codec.PASSTHROUGH.xmap(
            data -> new Stored(data.convert(JsonOps.INSTANCE).getValue().toString()),
            stored -> new Dynamic<>(JsonOps.INSTANCE,JsonParser.parseString(stored.json)));
        static final Codec<Stored> DISK=Codec.withAlternative(
            Codec.BYTE_BUFFER.xmap(bytes -> new Stored(StandardCharsets.UTF_8.decode(bytes).toString()),stored -> ByteBuffer.wrap(stored.json.getBytes(StandardCharsets.UTF_8))),CONTENT);

        static Stored of(Snapshot snapshot) {
            return new Stored(Snapshot.CODEC.encodeStart(JsonOps.INSTANCE,snapshot).getOrThrow().toString());
        }

        Snapshot resolve() {
            try {
                return Snapshot.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseString(json)).getOrThrow();
            } catch(RuntimeException error) {
                throw Texts.error("srps.preset.incompatible");
            }
        }
    }

    public record ShareData(int version,PathType path,Optional<String> name,Stored preset) {
        public static final Codec<ShareData> CODEC=RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(2,2).fieldOf("version").forGetter(ShareData::version),
            PathType.CODEC.fieldOf("path").forGetter(ShareData::path),
            Codec.STRING.optionalFieldOf("name").forGetter(ShareData::name),
            Stored.CONTENT.fieldOf("preset").forGetter(ShareData::preset)
        ).apply(i,ShareData::new));

        public ShareData {name.ifPresent(PathAbilityPresets::name);}
        public ShareData(int version,PathType path,Snapshot snapshot) {this(version,path,Optional.empty(),Stored.of(snapshot));}

        public String code() {
            var json=CODEC.encodeStart(JsonOps.INSTANCE,this).getOrThrow().toString().getBytes(StandardCharsets.UTF_8);
            if(json.length>32768)throw Texts.error("srps.path_ability_presets.text_7");
            try {
                var bytes=new ByteArrayOutputStream();
                try(var gzip=new GZIPOutputStream(bytes)) {gzip.write(json);}
                return "SRPS2:"+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
            } catch(IOException error) {throw Texts.error("srps.path_ability_presets.text_10");}
        }
    }

    public static String share(PathType path,Snapshot preset) {return new ShareData(2,path,preset).code();}
    public static String share(Player player,PathType path,String key) {
        return new ShareData(2,path,isBuiltin(key)?Optional.empty():Optional.of(key),stored(player,path,key)).code();
    }
    public static Snapshot unshare(PathType path,String code) {return readShare(path,code).preset().resolve();}

    static ShareData readShare(PathType path,String code) {
        var data=readShare(code);
        if(data.path()!=path)throw Texts.error("srps.path_ability_presets.text_5",data.path().displayName());
        return data;
    }

    static ShareData readShare(String code) {
        if(code==null || code.length()>45000)throw Texts.error("srps.path_ability_presets.text_9");
        code=code.strip();
        if(!code.startsWith("SRPS2:"))throw Texts.error("srps.path_ability_presets.text_8");
        byte[] bytes;
        try(var gzip=new GZIPInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(code.substring(6))))) {
            bytes=gzip.readNBytes(32769);
        } catch(IOException | IllegalArgumentException error) {throw Texts.error("srps.path_ability_presets.text_6");}
        if(bytes.length>32768)throw Texts.error("srps.path_ability_presets.text_7");
        ShareData data;
        try {
            var json=JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
            checkDepth(json,0);
            var preset=json.getAsJsonObject("preset");
            var graph=preset.getAsJsonObject("graph");
            var nodes=graph.getAsJsonArray("nodes");
            var edges=graph.getAsJsonArray("edges");
            var rules=preset.getAsJsonArray("rules");
            if(nodes.size()>PathAbilityConfig.MAX_NODE_LIMIT || edges.size()>PathAbilityConfig.MAX_EDGE_LIMIT || rules.size()!=5)
                throw Texts.error("srps.path_ability_presets.text_6");
            var ids=new HashSet<String>();
            for(var node:nodes) {
                var fields=node.getAsJsonObject();
                var id=fields.get("id").getAsString();
                if(!id.matches("[a-z0-9_.-]{1,48}") || id.startsWith("root.") || !ids.add(id)
                    || !fields.getAsJsonPrimitive("kind").isString() || !fields.getAsJsonPrimitive("x").isNumber()
                    || !fields.getAsJsonPrimitive("y").isNumber())throw Texts.error("srps.path_ability_presets.text_6");
            }
            for(var entry:edges) {
                var edge=PathAbilityDesign.Edge.CODEC.parse(JsonOps.INSTANCE,entry).getOrThrow();
                if(!ids.contains(edge.to()) || !ids.contains(edge.from()) && !edge.from().matches("root\\.[0-4]"))
                    throw Texts.error("srps.path_ability_design.text_4");
            }
            for(var rule:rules) {
                var fields=rule.getAsJsonObject();
                if(!fields.getAsJsonPrimitive("trigger").isString() || fields.getAsJsonArray("modifiers").size()>3)throw Texts.error("srps.path_ability_rule.text_3");
            }
            data=ShareData.CODEC.parse(JsonOps.INSTANCE,json).getOrThrow();
        } catch(RuntimeException error) {throw Texts.error("srps.path_ability_presets.text_6");}
        return data;
    }
    private static void checkDepth(JsonElement value,int depth) {
        if(depth>64)throw Texts.error("srps.path_ability_presets.text_6");
        if(value.isJsonArray())value.getAsJsonArray().forEach(child -> checkDepth(child,depth+1));
        if(value.isJsonObject())value.getAsJsonObject().asMap().values().forEach(child -> checkDepth(child,depth+1));
    }

    public static final PathAbilityPresets EMPTY=new PathAbilityPresets(Map.of());
    public static final Codec<PathAbilityPresets> CODEC=Codec.unboundedMap(Codec.STRING,Codec.unboundedMap(Codec.STRING,Stored.DISK))
        .xmap(PathAbilityPresets::new,PathAbilityPresets::paths);
    public PathAbilityPresets {
        var copy=new LinkedHashMap<String,Map<String,Stored>>();
        paths.forEach((path,entries) -> {if(entries.size()>16)throw Texts.error("srps.path_ability_presets.text_4");entries.keySet().forEach(PathAbilityPresets::name);copy.put(path,Map.copyOf(entries));});
        paths=Map.copyOf(copy);
    }
    public static String name(String value) {
        if(value==null || !value.matches("[\\p{L}\\p{N}_-]{1,32}"))throw Texts.error("srps.path_ability_presets.text_3");
        return value;
    }
    public Map<String,Stored> entries(PathType path) {return paths.getOrDefault(path.getSerializedName(),Map.of());}
    public static Snapshot capture(Player player,PathType path) {
        return new Snapshot(PathAbilityCircuits.graph(player,path),IntStream.range(0,5).mapToObj(i -> PathAbilitySources.rule(player,path,i)).toList());
    }
    public static void storeMissing(ServerPlayer player,PathType path,Map<String,Snapshot> additions) {
        PathAbilityCircuits.validateEditorAccess(player,path);
        var before=player.getData(SrpsPathData.ABILITY_PRESETS);
        var entries=new LinkedHashMap<>(before.entries(path));
        additions.forEach((key,snapshot) -> entries.computeIfAbsent(key,k -> Stored.of(snapshot)));
        player.setData(SrpsPathData.ABILITY_PRESETS,before.withEntries(path,entries));
    }
    private PathAbilityPresets withEntries(PathType path,Map<String,Stored> entries) {
        var updated=new LinkedHashMap<>(paths);
        updated.put(path.getSerializedName(),entries);
        return new PathAbilityPresets(updated);
    }
    private PathAbilityPresets withNew(PathType path,String key,Stored preset) {
        var entries=new LinkedHashMap<>(entries(path));
        if(entries.putIfAbsent(name(key),preset)!=null)throw Texts.error("srps.path_ability_presets.text_2");
        return withEntries(path,entries);
    }
    private String nextName(PathType path) {
        var entries=entries(path);
        for(int i=1;i<=entries.size()+1;i++) {
            var key=Texts.format("srps.path_ability_preset_u_i.text_10",i);
            if(!entries.containsKey(key))return name(key);
        }
        throw Texts.error("srps.path_ability_presets.text_4");
    }
    public static String store(ServerPlayer player,PathType path,String key,Snapshot snapshot) {
        return store(player,path,key,Stored.of(snapshot));
    }
    private static String store(ServerPlayer player,PathType path,String key,Stored preset) {
        PathAbilityCircuits.validateEditorAccess(player,path);
        var before=player.getData(SrpsPathData.ABILITY_PRESETS);
        if(key.isBlank())key=before.nextName(path);
        player.setData(SrpsPathData.ABILITY_PRESETS,before.withNew(path,key,preset));
        return key;
    }
    public static String importShare(ServerPlayer player,PathType path,String key,String code) {
        var data=readShare(path,code);
        return store(player,path,key.isBlank()?data.name().orElse(""):key,data.preset());
    }
    public static boolean isBuiltin(String key) {return key!=null && key.indexOf(':')>=0;}
    public static String titleKey(Player player,String key) {
        var reference=player.getData(SrpsPathData.REFERENCE_LIBRARY).get(key);
        return reference==null?"":reference.titleKey(player.registryAccess());
    }
    public static Component displayName(String key,String titleKey) {
        return isBuiltin(key)?Texts.component("srps.reference.builtin",Texts.component(titleKey)):Component.literal(key);
    }
    public static List<String> names(Player player,PathType path) {
        var names=new ArrayList<>(player.getData(SrpsPathData.ABILITY_PRESETS).entries(path).keySet().stream().sorted().toList());
        player.getData(SrpsPathData.REFERENCE_LIBRARY).values().stream().filter(ref -> ref.path()==path)
            .map(ref -> ref.id().toString()).sorted().forEach(names::add);
        return names;
    }
    public static boolean learn(ServerPlayer player,PathReferencePreset.Reference ref) {
        var library=new LinkedHashMap<>(player.getData(SrpsPathData.REFERENCE_LIBRARY));
        if(library.putIfAbsent(ref.id().toString(),ref)!=null)return false;
        player.setData(SrpsPathData.REFERENCE_LIBRARY,Map.copyOf(library));
        return true;
    }
    private static Stored stored(Player player,PathType path,String key) {
        if(isBuiltin(key)) {
            var ref=player.getData(SrpsPathData.REFERENCE_LIBRARY).get(key);
            if(ref==null || ref.path()!=path)throw Texts.error("srps.path_ability_presets.text_1");
            var preset=ref.resolve(player.registryAccess());
            return preset==null?ref.backup():Stored.of(preset.snapshot);
        }
        var preset=player.getData(SrpsPathData.ABILITY_PRESETS).entries(path).get(name(key));
        if(preset==null)throw Texts.error("srps.path_ability_presets.text_1");
        return preset;
    }
    public static Snapshot get(Player player,PathType path,String key) {return stored(player,path,key).resolve();}
    public static void apply(ServerPlayer player,PathType path,String key) {
        var preset=get(player,path,key);
        PathAbilityCircuits.applyPreset(player,path,preset.graph,preset.rules);
    }
    public record Load(String name,Stored source,Snapshot snapshot,int skippedNodes,int skippedEdges,int skippedRules) {}

    public static Load prepare(Player player,PathType path,String key) {
        var source=stored(player,path,key);
        try {
            return new Load(key,source,source.resolve(),0,0,0);
        } catch(IllegalArgumentException incompatible) {
            try {return recover(key,source);}
            catch(RuntimeException invalid) {throw incompatible;}
        }
    }

    private static Load recover(String key,Stored source) {
        var raw=JsonParser.parseString(source.json()).getAsJsonObject();
        var graph=CrystalShapeMigration.inline(new Dynamic<>(JsonOps.INSTANCE,raw.get("graph"))).getValue().getAsJsonObject();
        var nodes=new ArrayList<PathAbilityDesign.Node>();
        var removed=new HashSet<String>();
        for(var node:graph.getAsJsonArray("nodes")) {
            var decoded=decodeEntry(PathAbilityDesign.Node.CODEC,node);
            if(decoded.isPresent())nodes.add(decoded.get());
            else removed.add(node.getAsJsonObject().get("id").getAsString());
        }
        var rules=new ArrayList<PathAbilityRule>();
        var disabled=new HashSet<String>();
        for(var rule:raw.getAsJsonArray("rules")) {
            var decoded=decodeEntry(PathAbilityRule.CODEC,rule);
            if(decoded.isEmpty())disabled.add(PathAbilityDesign.rootId(rules.size()));
            rules.add(decoded.orElse(PathAbilityRule.DEFAULT));
        }
        if(removed.isEmpty() && disabled.isEmpty()
            || nodes.isEmpty() && rules.stream().allMatch(PathAbilityRule.DEFAULT::equals))throw Texts.error("srps.preset.incompatible");
        var edges=new ArrayList<PathAbilityDesign.Edge>();
        var originalEdges=graph.getAsJsonArray("edges");
        for(var rawEdge:originalEdges) {
            var edge=PathAbilityDesign.Edge.CODEC.parse(JsonOps.INSTANCE,rawEdge).getOrThrow();
            if(!removed.contains(edge.from()) && !removed.contains(edge.to()) && !disabled.contains(edge.from()))edges.add(edge);
        }
        var recovered=new Snapshot(new PathAbilityDesign.Graph(nodes,edges),rules);
        return new Load(key,source,recovered,removed.size(),originalEdges.size()-edges.size(),disabled.size());
    }

    private static <T> Optional<T> decodeEntry(Codec<T> codec,JsonElement entry) {
        try {return codec.parse(JsonOps.INSTANCE,entry).result();}
        catch(RuntimeException invalidParameters) {return Optional.empty();}
    }

    public static Optional<String> applyConfirmed(ServerPlayer player,PathType path,Load load,boolean saveCurrent) {
        if(!stored(player,path,load.name()).equals(load.source()))throw Texts.error("srps.preset.selection_changed");
        var before=player.getData(SrpsPathData.ABILITY_PRESETS);
        var backup=saveCurrent?Optional.of(before.nextName(path)):Optional.<String>empty();
        var updated=backup.map(key -> before.withNew(path,key,Stored.of(capture(player,path))));
        PathAbilityEditHistory.edit(player,path,() -> PathAbilityCircuits.applyPreset(player,path,load.snapshot().graph(),load.snapshot().rules()));
        updated.ifPresent(presets -> player.setData(SrpsPathData.ABILITY_PRESETS,presets));
        return backup;
    }
    public static void delete(ServerPlayer player,PathType path,String key) {
        PathAbilityCircuits.validateEditorAccess(player,path);
        if(isBuiltin(key))throw Texts.error("srps.reference.protected");
        stored(player,path,key);
        var before=player.getData(SrpsPathData.ABILITY_PRESETS);
        var entries=new LinkedHashMap<>(before.entries(path));entries.remove(key);
        player.setData(SrpsPathData.ABILITY_PRESETS,before.withEntries(path,entries));
    }
}
