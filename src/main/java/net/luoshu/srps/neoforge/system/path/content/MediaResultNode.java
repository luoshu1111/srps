package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

abstract class MediaResultNode<P> extends PathGraphNode<P> {
    static final Codec<ResourceLocation> RESOURCE = ResourceLocation.CODEC.validate(id -> id.toString().length() <= 32767
        ? DataResult.success(id) : DataResult.error(() -> "srps.media.invalid_resource"));
    private static final class Window {
        int start, used;
    }
    private final Map<ServerPlayer,Window> windows = new WeakHashMap<>();
    private final String name;
    MediaResultNode(String name, MapCodec<P> fields, P defaults, List<PathNodeType.Port> inputs) {
        super(new PathNodeType<>(ResourceLocation.fromNamespaceAndPath("srps", name), PathNodeType.Role.RESULT,
            fields.codec(), defaults, inputs, List.of(new PathNodeType.Port("next", PathNodeType.ValueType.FLOW, false))),
            fields, "srps.node." + name + ".name", "srps.node." + name + ".effect", Category.ACTION);
        this.name = name;
    }
    @Override public int defaultCost() { return 0; }
    @Override public void advance(PathAbilityDesign.Node node, PathNodeFlow flow) {}
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("srps.node." + name + ".usage", "srps.node." + name + ".example");
    }
    boolean canReserve(PathAbilityExecution context, PathAbilityDesign.Node node, int count, int perSecond) {
        if (!context.state().ready(node.id(),context.time())) return false;
        var player = context.player();
        var window = windows.get(player);
        return window == null || player.tickCount - window.start >= 20 || window.used + count <= perSecond;
    }
    boolean reserve(PathAbilityExecution context, PathAbilityDesign.Node node, int count, int perSecond) {
        if (!canReserve(context,node,count,perSecond)) return false;
        var player = context.player();
        var window = windows.computeIfAbsent(player, ignored -> new Window());
        if (player.tickCount - window.start >= 20) {
            window.start = player.tickCount;
            window.used = 0;
        }
        window.used += count;
        context.state().cooldown(node.id(), context.time());
        return true;
    }
}
