package net.luoshu.srps.neoforge.path.general.ability;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

// 按玩家和命途保存节点图预设，应用时重新校验当前解锁状态。
public record PathAbilityPresets(Map<PathType,Map<String,Snapshot>> paths) {
    public record Snapshot(PathAbilityDesign.Graph graph,List<PathAbilityRule> rules) {
        public static final Codec<Snapshot> CODEC=RecordCodecBuilder.create(i -> i.group(
            PathAbilityDesign.Graph.CODEC.fieldOf("graph").forGetter(Snapshot::graph),
            PathAbilityRule.CODEC.sizeLimitedListOf(5).fieldOf("rules").forGetter(Snapshot::rules)
        ).apply(i,Snapshot::new));
        public Snapshot {rules=List.copyOf(rules);if(rules.size()!=5)throw new IllegalArgumentException("预设必须包含五个来源规则");graph.compile(5);}
    }
    public record ShareData(int version,PathType path,Snapshot preset) {
        public static final Codec<ShareData> CODEC=RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(2,2).fieldOf("version").forGetter(ShareData::version),PathType.CODEC.fieldOf("path").forGetter(ShareData::path),
            Snapshot.CODEC.fieldOf("preset").forGetter(ShareData::preset)
        ).apply(i,ShareData::new));
    }
    public static String share(PathType path,Snapshot preset) {
        var json=ShareData.CODEC.encodeStart(JsonOps.INSTANCE,new ShareData(2,path,preset)).getOrThrow().toString().getBytes(StandardCharsets.UTF_8);
        if(json.length>32768)throw new IllegalArgumentException("预设内容超过32KB");
        try {
            var bytes=new ByteArrayOutputStream();
            try(var gzip=new GZIPOutputStream(bytes)) {gzip.write(json);}
            return "SRPS2:"+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes.toByteArray());
        } catch(IOException error) {throw new IllegalArgumentException("分享码生成失败");}
    }
    public static Snapshot unshare(PathType path,String code) {
        if(code==null || code.length()>45000)throw new IllegalArgumentException("分享码为空或过长");
        code=code.strip();
        if(!code.startsWith("SRPS2:"))throw new IllegalArgumentException("请粘贴完整的 SRPS2: 分享码");
        ShareData data;
        try(var gzip=new GZIPInputStream(new ByteArrayInputStream(Base64.getUrlDecoder().decode(code.substring(6))))) {
            var bytes=gzip.readNBytes(32769);
            if(bytes.length>32768)throw new IllegalArgumentException("预设内容超过32KB");
            data=ShareData.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8))).getOrThrow();
        } catch(IOException | RuntimeException error) {throw new IllegalArgumentException("分享码损坏、版本不支持或内容无效");}
        if(data.path()!=path)throw new IllegalArgumentException("该分享码属于"+data.path().displayName()+"，请在对应命途导入");
        return data.preset();
    }
    public static final PathAbilityPresets EMPTY=new PathAbilityPresets(Map.of());
    public static final Codec<PathAbilityPresets> CODEC=Codec.unboundedMap(PathType.CODEC,Codec.unboundedMap(Codec.STRING,Snapshot.CODEC))
        .xmap(PathAbilityPresets::new,PathAbilityPresets::paths);
    public PathAbilityPresets {
        var copy=new EnumMap<PathType,Map<String,Snapshot>>(PathType.class);
        paths.forEach((path,entries) -> {if(entries.size()>16)throw new IllegalArgumentException("每个命途最多16个预设");entries.keySet().forEach(PathAbilityPresets::name);copy.put(path,Map.copyOf(entries));});
        paths=Map.copyOf(copy);
    }
    public static String name(String value) {
        if(value==null || !value.matches("[\\p{L}\\p{N}_-]{1,32}"))throw new IllegalArgumentException("预设名限1至32个中英文、数字、下划线或短横线");
        return value;
    }
    public Map<String,Snapshot> entries(PathType path) {return paths.getOrDefault(path,Map.of());}
    public static Snapshot capture(Player player,PathType path) {
        return new Snapshot(PathAbilityCircuits.graph(player,path),java.util.stream.IntStream.range(0,5).mapToObj(i -> PathAbilitySources.rule(player,path,i)).toList());
    }
    public static Map<String,Snapshot> trialPresets() {
        var examples=new LinkedHashMap<String,Snapshot>();
        examples.put("试用_吸血",trial(PathAbilityRule.Trigger.HIT,List.of("EVENT_VALUE","RATIO","SELF","HEAL"),false));
        examples.put("试用_反击",trial(PathAbilityRule.Trigger.HURT,List.of("EVENT_VALUE","RATIO","OTHER","HARM"),false));
        examples.put("试用_蓄力分流",trial(PathAbilityRule.Trigger.HIT,List.of("COUNT","EVENT_VALUE","RATIO","STORE","SELF","HEAL","OTHER","HARM"),true));
        return Collections.unmodifiableMap(examples);
    }
    private static Snapshot trial(PathAbilityRule.Trigger trigger,List<String> kinds,boolean fork) {
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<kinds.size();i++) {
            int column=fork && i>=6?i-2:i;
            nodes.add(PathAbilityDesign.Node.module("trial."+i,PathAbilityDesign.Kind.valueOf(kinds.get(i)),240+column*105,fork && i>=6?370:240));
            edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"trial."+(fork && i==6?3:i-1),"trial."+i));
        }
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(trigger,List.of()));
        return new Snapshot(new PathAbilityDesign.Graph(nodes,edges),rules);
    }
    public static void storeTrials(ServerPlayer player) {
        var path=PathType.TRAILBLAZE;PathAbilityCircuits.validate(player,path,PathAbilityCircuits.graph(player,path));
        var before=player.getData(SrpsPathData.ABILITY_PRESETS);var entries=new LinkedHashMap<>(before.entries(path));
        trialPresets().forEach(entries::putIfAbsent);
        var copy=new EnumMap<PathType,Map<String,Snapshot>>(PathType.class);copy.putAll(before.paths());copy.put(path,entries);
        player.setData(SrpsPathData.ABILITY_PRESETS,new PathAbilityPresets(copy));
    }
    public static void store(ServerPlayer player,PathType path,String name,Snapshot snapshot) {
        name(name);PathAbilityCircuits.validate(player,path,PathAbilityCircuits.graph(player,path));
        var before=player.getData(SrpsPathData.ABILITY_PRESETS);var entries=new HashMap<>(before.entries(path));
        if(entries.containsKey(name))throw new IllegalArgumentException("同名预设已存在，请先删除或使用新名字");
        entries.put(name,snapshot);var paths=new EnumMap<PathType,Map<String,Snapshot>>(PathType.class);paths.putAll(before.paths);paths.put(path,entries);
        player.setData(SrpsPathData.ABILITY_PRESETS,new PathAbilityPresets(paths));
    }
    public static Snapshot get(Player player,PathType path,String name) {
        var preset=player.getData(SrpsPathData.ABILITY_PRESETS).entries(path).get(name(name));
        if(preset==null)throw new IllegalArgumentException("指定预设不存在");return preset;
    }
    public static void apply(ServerPlayer player,PathType path,String name) {
        var preset=get(player,path,name);PathAbilityCircuits.applyPreset(player,path,preset.graph,preset.rules);
    }
    public static void delete(ServerPlayer player,PathType path,String name) {
        get(player,path,name);PathAbilityCircuits.validate(player,path,PathAbilityCircuits.graph(player,path));
        var before=player.getData(SrpsPathData.ABILITY_PRESETS);var entries=new HashMap<>(before.entries(path));entries.remove(name);
        var paths=new EnumMap<PathType,Map<String,Snapshot>>(PathType.class);paths.putAll(before.paths);paths.put(path,entries);
        player.setData(SrpsPathData.ABILITY_PRESETS,new PathAbilityPresets(paths));
    }
}
