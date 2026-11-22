package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import java.util.List;
import net.luoshu.srps.neoforge.network.HeldKeysPayload;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

public final class KeyHeldNode extends PathGraphNode<Integer> {
    public static final int LAST_KEY = 348;
    public static final int LAST_MOUSE = 7;
    public static boolean isMouse(int code) { return code >= 0 && code <= LAST_MOUSE; }
    private static final MapCodec<Integer> FIELDS = Codec.intRange(0, LAST_KEY).validate(code ->
        isMouse(code) || code >= 32 ? DataResult.success(code) : DataResult.error(() -> "srps.media.invalid_binding")).fieldOf("key");

    public KeyHeldNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:key_held"), PathNodeType.Role.MODIFIER,
            FIELDS.codec(), 32, List.of(new PathNodeType.Port("in", PathNodeType.ValueType.FLOW, false)),
            List.of(new PathNodeType.Port("next", PathNodeType.ValueType.FLOW, false))), FIELDS,
            "srps.node.key_held.name", "srps.node.key_held.effect", Category.JUDGMENT);
    }

    @Override public boolean judgment() { return true; }
    @Override public int defaultCost() { return 0; }
    @Override public void advance(PathAbilityDesign.Node node, PathNodeFlow flow) {}
    @Override public boolean matches(Player player, PathAbilityDesign.Node node) {
        return HeldKeysPayload.held(player, parameters(node));
    }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context, PathAbilityDesign.Node node, PathAbilityExecution.Frame input) {
        return matches(context.player(), node) ? input : null;
    }
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new KeyBinding(this::parameters, this::configure));
    }
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("srps.node.key_held.usage", "srps.node.key_held.example");
    }
}
