package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.content.*;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Kind;
import net.luoshu.srps.neoforge.system.path.general.ability.*;

import static net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Kind.register;

public final class SrpsAbilityNodes {
    public static final PathNodeRegistry REGISTRY=Kind.TYPES;
    private SrpsAbilityNodes() {}
    public static void bootstrap() {}
    public static final Kind EVENT_VALUE=builtin(BuiltinNode.EVENT_VALUE);
    public static final Kind RATIO=builtin(BuiltinNode.RATIO);
    public static final Kind COUNT=builtin(BuiltinNode.COUNT);
    public static final Kind STORE=builtin(BuiltinNode.STORE);
    public static final Kind SELF=builtin(BuiltinNode.SELF);
    public static final Kind OTHER=builtin(BuiltinNode.OTHER);
    public static final Kind HEAL=builtin(BuiltinNode.HEAL,SrpsPaths.ABUNDANCE);
    public static final Kind EROSION_TRANSFER=register(new ErosionTransferNode());
    public static final Kind CONDENSATION=register(new CondensationNode());
    public static final Kind CURRENT_EROSION=register(new CurrentErosionNode());
    public static final Kind HARM=builtin(BuiltinNode.HARM);
    public static final Kind READ=builtin(BuiltinNode.READ);
    public static final Kind CONSTANT=builtin(BuiltinNode.CONSTANT);
    public static final Kind RANDOM_INTEGER=register(new RandomNode(true));
    public static final Kind RANDOM_DECIMAL=register(new RandomNode(false));
    public static final Kind DIRECTION=register(new DirectionNode());
    public static final Kind WAIT_TRIGGER=register(new WaitTriggerNode());
    public static final Kind RANGE=builtin(BuiltinNode.RANGE);
    public static final Kind FILTER=builtin(BuiltinNode.FILTER);
    public static final Kind MOTION=builtin(BuiltinNode.MOTION,SrpsPaths.TRAILBLAZE);
    public static final Kind SUPPORT=builtin(BuiltinNode.SUPPORT,SrpsPaths.TRAILBLAZE);
    public static final Kind IGNORE_COLLISION=register(new IgnoreCollisionNode());
    public static final Kind TELEPORT=register(new TeleportNode());
    public static final Kind SNEAKING=builtin(BuiltinNode.SNEAKING);
    public static final Kind SPRINTING=builtin(BuiltinNode.SPRINTING);
    public static final Kind JUMPING=builtin(BuiltinNode.JUMPING);
    public static final Kind ENTITY_POSITION=register(new EntityPositionNode());
    public static final Kind ENTITY_TYPE_FILTER=register(new EntityTypeFilterNode());
    public static final Kind ENTITY_BLOCK=register(new EntityBlockNode());
    public static final Kind BLOCK_RANGE=register(new BlockRangeNode());

    public static final Kind TRANSFIGURE=register(new TransfigureNode());
    public static final Kind EXPLOSION=register(new ExplosionNode());
    public static final Kind EX_NIHILO=register(new ExNihiloNode());

    public static final Kind AMBER_CREATE=register(new AmberCrystalNode());
    public static final Kind AMBER_GROWTH=register(new AmberGrowthNode());

    public static final Kind AMBER_STATE=register(new AmberStateNode());

    static {
        PathNodeUnlocks.register(EVENT_VALUE,20,new int[]{});
        PathNodeUnlocks.register(SELF,20,new int[]{});
        PathNodeUnlocks.register(OTHER,20,new int[]{});
        PathNodeUnlocks.register(CONSTANT,20,new int[]{});
        PathNodeUnlocks.register(RATIO,20,new int[]{});
        PathNodeUnlocks.register(READ,20,new int[]{},40,60);
        PathNodeUnlocks.register(COUNT,20,new int[]{});
        PathNodeUnlocks.register(STORE,20,new int[]{});
        PathNodeUnlocks.register(RANGE,20,new int[]{},40,0);
        PathNodeUnlocks.register(FILTER,20,new int[]{},20,40,60,60);
        PathNodeUnlocks.shareOptions(FILTER,"graph-choice-unlock-3","graph-choice-unlock-4",
            net.luoshu.srps.neoforge.i18n.Texts.component("srps.node_unlock.collision_below"));
        PathNodeUnlocks.register(DIRECTION,20,new int[]{},20,40,20,20,60,80);
        PathNodeUnlocks.register(SNEAKING,20,new int[]{},0);
        PathNodeUnlocks.register(SPRINTING,20,new int[]{},0);
        PathNodeUnlocks.register(JUMPING,20,new int[]{},0);
        PathNodeUnlocks.register(ENTITY_POSITION,20,new int[]{},20);
        PathNodeUnlocks.register(ENTITY_TYPE_FILTER,20,new int[]{},40,60);
        PathNodeUnlocks.register(ENTITY_BLOCK,20,new int[]{},20,40,40,60,60,80);
        PathNodeUnlocks.register(BLOCK_RANGE,20,new int[]{});
        PathNodeUnlocks.register(RANDOM_DECIMAL,20,new int[]{});
        PathNodeUnlocks.register(WAIT_TRIGGER,20,new int[]{});
        PathNodeUnlocks.register(HARM,20,new int[]{10,10,20,20,30,30,40,40,50});
        PathNodeUnlocks.register(MOTION,20,new int[]{10,10,20,20,30,30,40,40,50},40);
        PathNodeUnlocks.register(SUPPORT,40,new int[]{20,20,30,30,40,40,50,50,50});
        PathNodeUnlocks.register(IGNORE_COLLISION,60,new int[]{});
        PathNodeUnlocks.register(TELEPORT,80,new int[]{});
        var teleport=(TeleportNode)TELEPORT.definition();
        PathNodeUnlocks.option(TELEPORT,"waystone",100,net.luoshu.srps.neoforge.i18n.Texts.component("srps.node.teleport.waystone"),
            teleport.configure(PathNodeUnlocks.plan(TELEPORT).initial(),java.util.Optional.of(new java.util.UUID(0,0))),n -> teleport.parameters(n).isPresent());
        PathNodeUnlocks.register(HEAL,20,new int[]{10,10,20,20,30,30,40,40,50});
        PathNodeUnlocks.register(CURRENT_EROSION,40,new int[]{});
        PathNodeUnlocks.register(EROSION_TRANSFER,60,new int[]{30,30,40,40,40,50,50,50,50});
        PathNodeUnlocks.register(CONDENSATION,80,new int[]{40,50,50,50});
        PathNodeUnlocks.register(RANDOM_INTEGER,20,new int[]{});
        PathNodeUnlocks.register(TRANSFIGURE,40,new int[]{});
        PathNodeUnlocks.register(EXPLOSION,60,new int[]{30,40,50,50},100,60);
        PathNodeUnlocks.register(AMBER_CREATE,20,new int[]{10,10,20,20,30,30,40,40,50},40,60,80);
        PathNodeUnlocks.register(AMBER_GROWTH,40,new int[]{20,30,40,50});
        PathNodeUnlocks.register(AMBER_STATE,60,new int[]{},80);
        PathNodeUnlocks.register(EX_NIHILO,20,new int[]{});

        PathNodeAffinities.register(SrpsPaths.ERUDITION,"reasoning",node -> switch(node.kind().definition().category()) {
            case NUMBER,OPERATOR,JUDGMENT -> true;
            default -> false;
        });
        PathNodeAffinities.register(SrpsPaths.PRESERVATION,"life_continuance",PathNodeAffinities.Status.POOR,
            node -> node.kind()==HARM || node.kind()==ENTITY_BLOCK || node.kind()==BLOCK_RANGE
                || node.kind()==AMBER_CREATE || node.kind()==AMBER_GROWTH || node.kind()==AMBER_STATE
                || node.kind()==DIRECTION || node.kind().definition().category()==PathGraphNode.Category.NUMBER
                || node.kind()==RATIO || node.kind()==COUNT || node.kind()==STORE
                || node.kind().definition() instanceof EntityTypeFilterNode filter && filter.parameters(node)==2);
        PathNodeAffinities.register(SrpsPaths.ELATION,"unpredictability",
            node -> node.kind()==RANDOM_INTEGER || node.kind()==RANDOM_DECIMAL);
        PathNodeAffinities.register(SrpsPaths.ABUNDANCE,"life",
            node -> node.configuration().exclusivePath()==SrpsPaths.ABUNDANCE
                || node.kind()==SELF || node.kind()==OTHER || node.kind()==RANGE || node.kind()==ENTITY_POSITION
                || node.kind()==READ && node.preset()!=0
                || node.kind().definition() instanceof EntityTypeFilterNode filter && filter.parameters(node)!=2);
    }

    private static Kind builtin(BuiltinNode node) {return builtin(node,null);}
    private static Kind builtin(BuiltinNode node,PathType owner) {
        return register(new BuiltinGraphNode(node,owner));
    }
}
