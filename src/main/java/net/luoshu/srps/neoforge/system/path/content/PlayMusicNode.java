package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.luoshu.srps.neoforge.network.NodeMusicPayload;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

public final class PlayMusicNode extends MediaResultNode<PlayMusicNode.Settings> {
    public record Settings(ResourceLocation sound, int volume, int pitch) {
        public static final MapCodec<Settings> FIELDS = RecordCodecBuilder.mapCodec(i -> i.group(
            RESOURCE.fieldOf("sound").forGetter(Settings::sound),
            Codec.intRange(0, 100).fieldOf("volume").forGetter(Settings::volume),
            Codec.intRange(50, 200).fieldOf("pitch").forGetter(Settings::pitch)).apply(i, Settings::new));
    }
    public PlayMusicNode() {
        super("play_music", Settings.FIELDS, new Settings(ResourceLocation.withDefaultNamespace("music_disc.cat"), 100, 100),
            List.of(new PathNodeType.Port("in", PathNodeType.ValueType.FLOW, false)));
    }
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new ResourceChoice(ResourceKind.SOUND, n -> new ResourceValue(parameters(n).sound, ""),
                (n, r) -> configure(n, new Settings(r.id(), parameters(n).volume, parameters(n).pitch))),
            new Adjustment("srps.media.volume", 0, 100, n -> parameters(n).volume,
                (n, v) -> configure(n, new Settings(parameters(n).sound, v, parameters(n).pitch))),
            new Adjustment("srps.media.pitch", 50, 200, n -> parameters(n).pitch,
                (n, v) -> configure(n, new Settings(parameters(n).sound, parameters(n).volume, v))));
    }
    @Override public String parameterText(PathAbilityDesign.Node node) { return parameters(node).sound.toString(); }
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context, PathAbilityDesign.Node node, PathAbilityExecution.Frame input) {
        if (!reserve(context, node, 1, 4)) return null;
        var player = context.player();
        PacketDistributor.sendToPlayersNear(player.serverLevel(),null,player.getX(),player.getY(),player.getZ(),16,
            new NodeMusicPayload(player.getId(),player.level().dimension(),player.position(),parameters(node)));
        return input;
    }
}
