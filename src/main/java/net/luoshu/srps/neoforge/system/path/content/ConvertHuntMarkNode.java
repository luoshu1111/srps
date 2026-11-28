package net.luoshu.srps.neoforge.system.path.content;

import com.mojang.serialization.*;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.hunt.HuntConversion;
import net.minecraft.world.entity.LivingEntity;

public final class ConvertHuntMarkNode extends HuntTargetNode<ConvertHuntMarkNode.Settings> {
    public record Settings(int limit,boolean vulnerable) {}
    private static final MapCodec<Settings> FIELDS=RecordCodecBuilder.mapCodec(i -> i.group(
        Codec.intRange(1,100).optionalFieldOf("tier",1).forGetter(Settings::limit),
        Codec.BOOL.optionalFieldOf("vulnerability",false).forGetter(Settings::vulnerable)
    ).apply(i,Settings::new));

    public ConvertHuntMarkNode() {super("convert_hunt_mark",FIELDS,new Settings(1,false));}
    @Override double affect(PathAbilityExecution context,PathAbilityDesign.Node node,LivingEntity target) {
        var settings=parameters(node);
        return HuntConversion.convert(target,settings.limit,settings.vulnerable);
    }
    @Override public Tier tier(PathAbilityDesign.Node node) {return new Tier(parameters(node).limit,1,1);}
    @Override public PathAbilityDesign.Node withActionTier(PathAbilityDesign.Node node,int tier) {
        return configure(node,new Settings(tier,parameters(node).vulnerable));
    }
    private Option option(boolean vulnerable,String id) {
        return new Option(id,"srps.hunt."+id,n -> parameters(n).vulnerable==vulnerable,
            n -> configure(n,new Settings(parameters(n).limit,vulnerable)));
    }
    @Override public List<Control> controls(PathAbilityDesign.Node node) {
        return List.of(new Choice(List.of(option(false,"heal_reduction"),option(true,"vulnerability"))),
            new NumberControl("conversion-limit",1,100,1,n -> parameters(n).limit,(n,v) -> withActionTier(n,Math.round(v)),
                new float[]{1,25,50,75,100},new String[]{"1","25","50","75","100"}));
    }
    @Override public String presetLabel(PathAbilityDesign.Node node) {
        var settings=parameters(node);
        return Texts.format("srps.hunt.conversion_settings",Texts.resolve(settings.vulnerable?"srps.hunt.vulnerability":"srps.hunt.heal_reduction"),settings.limit);
    }
}
