package net.luoshu.srps.neoforge.system.path.general.ability;

import net.luoshu.srps.neoforge.i18n.Texts;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public record PathAbilityPresets(Map<PathType,Map<String,Snapshot>> paths) {
    public record Snapshot(PathAbilityDesign.Graph graph,List<PathAbilityRule> rules) {
        public static final Codec<Snapshot> CODEC=RecordCodecBuilder.create(i -> i.group(
            PathAbilityDesign.Graph.CODEC.fieldOf("graph").forGetter(Snapshot::graph),
            PathAbilityRule.CODEC.sizeLimitedListOf(5).fieldOf("rules").forGetter(Snapshot::rules)
        ).apply(i,Snapshot::new));
        public Snapshot {rules=List.copyOf(rules);if(rules.size()!=5)throw Texts.error("srps.path_ability_circuits.text_18");graph.compile(5);}
    }
    public record ShareData(int version,PathType path,Snapshot preset) {
        public static final Codec<ShareData> CODEC=RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(2,2).fieldOf("version").forGetter(ShareData::version),PathType.CODEC.fieldOf("path").forGetter(ShareData::path),
            Snapshot.CODEC.fieldOf("preset").forGetter(ShareData::preset)
        ).apply(i,ShareData::new));
    }
    public static String share(PathType path,Snapshot preset) {
        var json=ShareData.CODEC.encodeStart(JsonOps.INSTANCE,new ShareData(2,path,preset)).getOrThrow().toString().getBytes(StandardCharsets.UTF_8);
        if(json.length>32768)throw Texts.error("srps.path_ability_presets.text_7");
        try {
            var bytes=new ByteArrayOutputStream();
            try(var gzip=new GZIPOutputStream(bytes)) {gzip.write(json);}
            return "SRPS2:"+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
        } catch(IOException error) {throw Texts.error("srps.path_ability_presets.text_10");}
    }
    public static Snapshot unshare(PathType path,String code) {
        if(code==null || code.length()>45000)throw Texts.error("srps.path_ability_presets.text_9");
        code=code.strip();
        if(!code.startsWith("SRPS2:"))throw Texts.error("srps.path_ability_presets.text_8");
        ShareData data;
        try(var gzip=new GZIPInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(code.substring(6))))) {
            var bytes=gzip.readNBytes(32769);
            if(bytes.length>32768)throw Texts.error("srps.path_ability_presets.text_7");
            data=ShareData.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8))).getOrThrow();
        } catch(IOException | RuntimeException error) {throw Texts.error("srps.path_ability_presets.text_6");}
        if(data.path()!=path)throw Texts.error("srps.path_ability_presets.text_5", data.path().displayName());
        return data.preset();
    }
    public static final PathAbilityPresets EMPTY=new PathAbilityPresets(Map.of());
    public static final Codec<PathAbilityPresets> CODEC=Codec.unboundedMap(PathType.CODEC,Codec.unboundedMap(Codec.STRING,Snapshot.CODEC))
        .xmap(PathAbilityPresets::new,PathAbilityPresets::paths);
    public PathAbilityPresets {
        var copy=new java.util.LinkedHashMap<PathType,Map<String,Snapshot>>();
        paths.forEach((path,entries) -> {if(entries.size()>16)throw Texts.error("srps.path_ability_presets.text_4");entries.keySet().forEach(PathAbilityPresets::name);copy.put(path,Map.copyOf(entries));});
        paths=Map.copyOf(copy);
    }
    public static String name(String value) {
        if(value==null || !value.matches("[\\p{L}\\p{N}_-]{1,32}"))throw Texts.error("srps.path_ability_presets.text_3");
        return value;
    }
    public Map<String,Snapshot> entries(PathType path) {return paths.getOrDefault(path,Map.of());}
    public static Snapshot capture(Player player,PathType path) {
        return new Snapshot(PathAbilityCircuits.graph(player,path),java.util.stream.IntStream.range(0,5).mapToObj(i -> PathAbilitySources.rule(player,path,i)).toList());
    }
    public static void storeMissing(ServerPlayer player,PathType path,Map<String,Snapshot> additions) {
        PathAbilityCircuits.validate(player,path,PathAbilityCircuits.graph(player,path));
        var before=player.getData(SrpsPathData.ABILITY_PRESETS);
        var entries=new LinkedHashMap<>(before.entries(path));
        additions.forEach(entries::putIfAbsent);
        player.setData(SrpsPathData.ABILITY_PRESETS,before.withEntries(path,entries));
    }
    private PathAbilityPresets withEntries(PathType path,Map<String,Snapshot> entries) {
        var updated=new LinkedHashMap<>(paths);
        updated.put(path,entries);
        return new PathAbilityPresets(updated);
    }
    public static void store(ServerPlayer player,PathType path,String name,Snapshot snapshot) {
        name(name);PathAbilityCircuits.validate(player,path,PathAbilityCircuits.graph(player,path));
        var before=player.getData(SrpsPathData.ABILITY_PRESETS);var entries=new HashMap<>(before.entries(path));
        if(entries.containsKey(name))throw Texts.error("srps.path_ability_presets.text_2");
        entries.put(name,snapshot);
        player.setData(SrpsPathData.ABILITY_PRESETS,before.withEntries(path,entries));
    }
    public static Snapshot get(Player player,PathType path,String name) {
        var preset=player.getData(SrpsPathData.ABILITY_PRESETS).entries(path).get(name(name));
        if(preset==null)throw Texts.error("srps.path_ability_presets.text_1");return preset;
    }
    public static void apply(ServerPlayer player,PathType path,String name) {
        var preset=get(player,path,name);PathAbilityCircuits.applyPreset(player,path,preset.graph,preset.rules);
    }
    public static void delete(ServerPlayer player,PathType path,String name) {
        get(player,path,name);PathAbilityCircuits.validate(player,path,PathAbilityCircuits.graph(player,path));
        var before=player.getData(SrpsPathData.ABILITY_PRESETS);var entries=new HashMap<>(before.entries(path));entries.remove(name);
        player.setData(SrpsPathData.ABILITY_PRESETS,before.withEntries(path,entries));
    }
}
