package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.content.BuiltinNode;
import net.luoshu.srps.neoforge.system.path.content.BuiltinGraphNode;
import net.luoshu.srps.neoforge.system.path.general.ability.*;

public final class SrpsAbilityNodes {
    public static final PathNodeRegistry REGISTRY=PathAbilityDesign.Kind.TYPES;
    private SrpsAbilityNodes() {}
    public static void bootstrap() {}
    public static final PathAbilityDesign.Kind EVENT_VALUE=builtin(BuiltinNode.EVENT_VALUE);
    public static final PathAbilityDesign.Kind RATIO=builtin(BuiltinNode.RATIO);
    public static final PathAbilityDesign.Kind COUNT=builtin(BuiltinNode.COUNT);
    public static final PathAbilityDesign.Kind STORE=builtin(BuiltinNode.STORE);
    public static final PathAbilityDesign.Kind SELF=builtin(BuiltinNode.SELF);
    public static final PathAbilityDesign.Kind OTHER=builtin(BuiltinNode.OTHER);
    public static final PathAbilityDesign.Kind HEAL=builtin(BuiltinNode.HEAL,SrpsPaths.ABUNDANCE);
    public static final PathAbilityDesign.Kind EROSION_TRANSFER=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.ErosionTransferNode());
    public static final PathAbilityDesign.Kind CONDENSATION=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.CondensationNode());
    public static final PathAbilityDesign.Kind CURRENT_EROSION=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.CurrentErosionNode());
    public static final PathAbilityDesign.Kind HARM=builtin(BuiltinNode.HARM);
    public static final PathAbilityDesign.Kind READ=builtin(BuiltinNode.READ);
    public static final PathAbilityDesign.Kind CONSTANT=builtin(BuiltinNode.CONSTANT);
    public static final PathAbilityDesign.Kind DIRECTION=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.DirectionNode());
    public static final PathAbilityDesign.Kind WAIT_TRIGGER=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.WaitTriggerNode());
    public static final PathAbilityDesign.Kind RANGE=builtin(BuiltinNode.RANGE);
    public static final PathAbilityDesign.Kind FILTER=builtin(BuiltinNode.FILTER);
    public static final PathAbilityDesign.Kind MOTION=builtin(BuiltinNode.MOTION,SrpsPaths.TRAILBLAZE);
    public static final PathAbilityDesign.Kind SUPPORT=builtin(BuiltinNode.SUPPORT,SrpsPaths.TRAILBLAZE);
    public static final PathAbilityDesign.Kind IGNORE_COLLISION=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.IgnoreCollisionNode());
    public static final PathAbilityDesign.Kind TELEPORT=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.TeleportNode());
    public static final PathAbilityDesign.Kind SNEAKING=builtin(BuiltinNode.SNEAKING);
    public static final PathAbilityDesign.Kind SPRINTING=builtin(BuiltinNode.SPRINTING);
    public static final PathAbilityDesign.Kind JUMPING=builtin(BuiltinNode.JUMPING);
    public static final PathAbilityDesign.Kind ENTITY_POSITION=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.EntityPositionNode());
    public static final PathAbilityDesign.Kind ENTITY_TYPE_FILTER=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.EntityTypeFilterNode());
    public static final PathAbilityDesign.Kind ENTITY_BLOCK=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.EntityBlockNode());
    public static final PathAbilityDesign.Kind BLOCK_RANGE=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.BlockRangeNode());

    public static final PathAbilityDesign.Kind TRANSFIGURE=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.TransfigureNode());
    public static final PathAbilityDesign.Kind EX_NIHILO=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.ExNihiloNode());

    public static final PathAbilityDesign.Kind AMBER_CREATE=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.AmberCrystalNode());
    public static final PathAbilityDesign.Kind AMBER_GROWTH=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.AmberGrowthNode());

    public static final PathAbilityDesign.Kind AMBER_STATE=PathAbilityDesign.Kind.register(new net.luoshu.srps.neoforge.system.path.content.AmberStateNode());

    static {
        PathNodeAffinities.register(SrpsPaths.ERUDITION,"reasoning",node -> switch(node.kind().definition().category()) {
            case NUMBER,OPERATOR,JUDGMENT -> true;
            default -> false;
        });
        PathNodeAffinities.register(SrpsPaths.ABUNDANCE,"movement",PathNodeAffinities.Status.POOR,
            node -> node.kind().definition().affinityPaths(node).contains(SrpsPaths.TRAILBLAZE));
        PathNodeAffinities.register(SrpsPaths.ABUNDANCE,"mathematics",PathNodeAffinities.Status.POOR,
            node -> node.kind()==RATIO || node.kind()==COUNT || node.kind()==STORE || node.kind()==CONSTANT);
    }

    private static PathAbilityDesign.Kind builtin(BuiltinNode node) {return builtin(node,null);}
    private static PathAbilityDesign.Kind builtin(BuiltinNode node,PathType owner) {
        return PathAbilityDesign.Kind.register(new BuiltinGraphNode(node,owner));
    }
}
