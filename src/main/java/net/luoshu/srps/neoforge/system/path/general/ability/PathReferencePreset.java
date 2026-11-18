package net.luoshu.srps.neoforge.system.path.general.ability;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import com.mojang.datafixers.util.Either;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.registry.SrpsTriggers;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;

public final class PathReferencePreset {
    public static final ResourceKey<Registry<PathReferencePreset>> REGISTRY=ResourceKey.createRegistryKey(ResourceLocation.parse("srps:reference_preset"));
    public static final Codec<PathReferencePreset> CODEC=RecordCodecBuilder.create(i -> i.group(
        PathType.CODEC.fieldOf("path").forGetter(p -> p.path),
        Codec.either(PathAbilityPresets.Snapshot.CODEC,Codec.string(1,45000)).fieldOf("preset")
            .forGetter(p -> Either.left(p.snapshot)),
        Codec.intRange(0,10000).optionalFieldOf("weight",1).forGetter(p -> p.weight)
    ).apply(i,(path,source,weight) -> new PathReferencePreset(path,
        source.map(snapshot -> snapshot,code -> PathAbilityPresets.unshare(path,code)),weight)));

    public final PathType path;
    public final PathAbilityPresets.Snapshot snapshot;
    public final List<PathAbilityDesign.Route> routes;
    public final int weight,wear;
    private final PathAbilityPresets.Stored stored;

    public PathReferencePreset(PathType path,PathAbilityPresets.Snapshot snapshot,int weight) {
        this.path=path;
        this.snapshot=snapshot;
        this.stored=PathAbilityPresets.Stored.of(snapshot);
        this.weight=weight;
        routes=snapshot.graph().compile(5);
        if(routes.isEmpty())throw Texts.error("srps.reference.no_route");
        int complexity=snapshot.graph().nodes().size();
        for(int root=0;root<5;root++) {
            var rule=snapshot.rules().get(root);
            rule.validateAvailable(path);
            PathAbilityCircuits.validateRulePrefix(snapshot.graph(),PathAbilityDesign.rootId(root),rule,new HashSet<>(),new PathNodeFlow(rule.trigger().pathParameters(path)));
            complexity+=rule.modifiers().size();
        }
        for(var route:routes)if(snapshot.rules().get(route.root()).trigger()==SrpsTriggers.NONE)throw Texts.error("srps.reference.no_route");
        for(var node:snapshot.graph().nodes())node.configuration().validateAvailable(path);
        long branches=snapshot.graph().edges().stream().map(PathAbilityDesign.Edge::from).distinct().count();
        complexity+=snapshot.graph().edges().size()-(int)branches;
        wear=Math.min(21,1+(int)Math.sqrt(1.5*(complexity-1)));
    }

    public double graphCost(long level) {
        double cost=0;
        for(int i=0;i<5;i++)cost+=PathAbilityCircuits.descendantsCost(snapshot.graph(),path,PathAbilityDesign.rootId(i),level);
        return cost;
    }

    public record Reference(ResourceLocation id,PathType path,PathAbilityPresets.Stored backup) {
        public static final Codec<Reference> CODEC=RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(Reference::id),
            PathType.CODEC.fieldOf("path").forGetter(Reference::path),
            PathAbilityPresets.Stored.DISK.fieldOf("snapshot").forGetter(Reference::backup)
        ).apply(i,Reference::new));
        private static final Map<Reference,Optional<PathReferencePreset>> ARCHIVE=Collections.synchronizedMap(new WeakHashMap<>());
        public Reference(ResourceLocation id,PathReferencePreset preset) {
            this(id,preset.path,preset.stored);
        }
        public PathReferencePreset resolve(RegistryAccess access) {
            var current=access.registryOrThrow(REGISTRY).get(id);
            if(current!=null && current.path!=path)current=null;
            if(current!=null && current.stored.equals(backup))return current;
            return ARCHIVE.computeIfAbsent(this,ref -> {
                try {return Optional.of(new PathReferencePreset(ref.path,ref.backup.resolve(),0));}
                catch(IllegalArgumentException incompatible) {return Optional.empty();}
            }).orElse(current);
        }
    }

    public static Component title(ResourceLocation id) {return Texts.component(id.toLanguageKey("reference_preset"));}
    public static Component description(ResourceLocation id) {return Texts.component(id.toLanguageKey("reference_preset","description"));}

    public List<Component> missing(Set<String> owned) {
        var required=new LinkedHashMap<PathAbilityDesign.Kind,LinkedHashSet<PathNodeUnlocks.Branch>>();
        var nodes=new ArrayList<>(snapshot.graph().nodes());
        for(var rule:snapshot.rules())for(var modifier:rule.modifiers())nodes.add(modifier.node());
        for(var node:nodes) {
            var plan=PathNodeUnlocks.plan(node.kind());
            if(plan==null)required.computeIfAbsent(node.kind(),key -> new LinkedHashSet<>());
            else for(var branch:plan.branches())if(!branch.ownedBy(owned) && branch.required().test(node))
                required.computeIfAbsent(node.kind(),key -> new LinkedHashSet<>()).add(branch);
        }
        var lines=new ArrayList<Component>();
        required.forEach((kind,branches) -> {
            if(branches.isEmpty() || branches.stream().allMatch(b -> b.type()==PathNodeUnlocks.BranchType.NODE)) {
                lines.add(Texts.component(kind.label()));
                return;
            }
            var labels=branches.stream().map(b -> b.type()==PathNodeUnlocks.BranchType.NODE
                ?Texts.component("srps.reference.node_type"):b.label()).toList();
            lines.add(Texts.component("srps.reference.missing_tier",kind.label(),
                net.minecraft.network.chat.ComponentUtils.formatList(labels,Component.literal(" · "))));
        });
        return lines;
    }
}
