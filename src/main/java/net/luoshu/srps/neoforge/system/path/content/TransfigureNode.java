package net.luoshu.srps.neoforge.system.path.content;

import net.luoshu.srps.neoforge.i18n.Texts;
import net.luoshu.srps.neoforge.system.path.preservation.SettledAmber;
import com.mojang.serialization.MapCodec;
import java.util.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Unit;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.minecraft.world.entity.Entity;

public final class TransfigureNode extends PathGraphNode<Unit> {
    private static final MapCodec<Unit> FIELDS=MapCodec.unit(Unit.INSTANCE);
    public TransfigureNode() {
        super(new PathNodeType<>(ResourceLocation.parse("srps:transfigure"),PathNodeType.Role.RESULT,FIELDS.codec(),Unit.INSTANCE,
            List.of(new PathNodeType.Port("block",PathNodeType.ValueType.BLOCK,false),new PathNodeType.Port("duration",PathNodeType.ValueType.NUMBER,true)),
            List.of(new PathNodeType.Port("targets",PathNodeType.ValueType.ENTITIES,false)),SrpsPaths.ELATION),FIELDS,"srps.transfigure_node.text_8","srps.transfigure_node.text_7",Category.ACTION);
    }
    private static boolean hasBlock(PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {
        return flow.block || trigger.outputs().stream().anyMatch(p -> p.type()==PathNodeType.ValueType.BLOCK);
    }
    @Override public void validateSource(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger) {
        if(!hasBlock(flow,trigger))throw Texts.error("srps.transfigure_node.text_6");
    }
    @Override public void advance(PathAbilityDesign.Node node,PathNodeFlow flow) {flow.target=node.kind();}
    @Override public PathAbilityExecution.Frame execute(PathAbilityExecution context,PathAbilityDesign.Node node,PathAbilityExecution.Frame input) {
        if(input.block()==null || !context.ready(node.id()))return null;
        input.block().confirmGeneration();
        var entities=new ArrayList<Entity>();
        for(var entity:input.block().entities())if(entity.isAlive() && entity.level()==context.player().level())entities.add(entity);
        boolean compact=context.endsUnbranchedRoute(node) && (input.block().generation()==null || !input.block().generation().selected());
        for(var pos:input.block().positions()) {
            var entity=TransfiguredBlocks.create(context.player(),pos,context.optionalNumber(input,1));
            if(entity!=null) {
                if(compact)SettledAmber.enable(context.player().serverLevel(),entity);
                entities.add(entity);
            }
        }
        if(entities.isEmpty())return null;
        context.state().cooldown(node.id(),context.time());
        context.state().status("srps.transfigure_node.text_5");
        return input.withTargets(entities).withFilters(0);
    }
    @Override public List<Requirement> requirements(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger<?> trigger,boolean connected,boolean energy) {
        return List.of(new Requirement("srps.parameter.flow",connected,false),new Requirement("srps.parameter.block",connected && hasBlock(flow,trigger),false),flow.optionalInput(trigger,connected,PathNodeType.ValueType.NUMBER));
    }
    @Override public List<String> provided(PathAbilityDesign.Node node) {return List.of("srps.parameter.entities");}
    @Override public boolean consumes(PathAbilityDesign.Node node,String parameter) {
        return super.consumes(node,parameter) || parameter.equals("srps.parameter.block") || parameter.equals("srps.parameter.number") || parameter.equals("srps.parameter.result_number");
    }
    @Override public boolean overwrites(PathAbilityDesign.Node node,String parameter) {return parameter.equals("srps.parameter.entities");}
    @Override public boolean consumesTriggerParameter(PathAbilityDesign.Node node,PathNodeFlow flow,PathAbilityRule.Trigger.Parameter parameter) {
        return !flow.block && parameter.type()==PathNodeType.ValueType.BLOCK;
    }
    @Override public Set<PathType> affinityPaths(PathAbilityDesign.Node node) {return Set.of(SrpsPaths.ELATION);}
    @Override public boolean configurable() {return false;}
    @Override public List<String> details(PathAbilityDesign.Node node) {
        return List.of("srps.node.transfigure.usage","srps.node.transfigure.example");
    }
}
