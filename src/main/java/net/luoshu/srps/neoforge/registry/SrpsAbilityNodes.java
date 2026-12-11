package net.luoshu.srps.neoforge.registry;

import net.luoshu.srps.neoforge.system.path.general.PathType;
import net.luoshu.srps.neoforge.system.path.content.*;
import net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Kind;
import net.luoshu.srps.neoforge.system.path.general.ability.*;

import static net.luoshu.srps.neoforge.system.path.general.ability.PathAbilityDesign.Kind.register;

public final class SrpsAbilityNodes {
    private SrpsAbilityNodes() {}
    public static void bootstrap() {}
    public static final Kind DAMAGE_RATIO=register(new DamageRatioNode());
    public static final Kind REPRISAL=register(new ReprisalNode());
    public static final Kind ASSIMILATE=register(new AssimilateNode());
    public static final Kind RATIO=builtin(BuiltinNode.RATIO);
    public static final Kind COUNT=builtin(BuiltinNode.COUNT);
    public static final Kind STORE=builtin(BuiltinNode.STORE);
    public static final Kind SELF=builtin(BuiltinNode.SELF);
    public static final Kind OTHER=builtin(BuiltinNode.OTHER);
    public static final Kind HEAL=builtin(BuiltinNode.HEAL,SrpsPaths.ABUNDANCE);
    public static final Kind EROSION_TRANSFER=register(new ErosionTransferNode());
    public static final Kind CONDENSATION=register(new CondensationNode());
    public static final Kind CURRENT_EROSION=register(new CurrentErosionNode());
    public static final Kind APPLY_HUNT_MARK=register(new HuntMarkNode(true));
    public static final Kind HUNT_ARROW=register(new HuntArrowNode());
    public static final Kind CONVERT_HUNT_MARK=register(new ConvertHuntMarkNode());
    public static final Kind DETONATE_HUNT_MARK=register(new HuntMarkNode(false));
    public static final Kind HARM=builtin(BuiltinNode.HARM);
    public static final Kind READ=builtin(BuiltinNode.READ);
    public static final Kind CONSTANT=builtin(BuiltinNode.CONSTANT);
    public static final Kind RANDOM_INTEGER=register(new RandomNode(true));
    public static final Kind RANDOM_DECIMAL=register(new RandomNode(false));
    public static final Kind DIRECTION=register(new DirectionNode());
    public static final Kind WAIT_TRIGGER=register(new WaitTriggerNode());
    public static final Kind RANGE=builtin(BuiltinNode.RANGE);
    public static final Kind COLLISION=register(new CollisionNode());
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
    public static final Kind PRECISE_SELECTION=register(new PreciseSelectionNode());
    public static final Kind ENTITY_BLOCK=register(new EntityBlockNode());
    public static final Kind BLOCK_RANGE=register(new BlockRangeNode());

    public static final Kind BOX_SELECT=register(new BoxSelectNode());
    public static final Kind TRANSFIGURE=register(new TransfigureNode());
    public static final Kind RESIZE=register(new ResizeNode());
    public static final Kind EXPLOSION=register(new ExplosionNode());
    public static final Kind EX_NIHILO=register(new ExNihiloNode());

    public static final Kind AMBER_CREATE=register(new AmberCrystalNode());
    public static final Kind AMBER_CLUSTER=register(new AmberClusterNode());
    public static final Kind AMBER_GROWTH=register(new AmberGrowthNode());

    public static final Kind AMBER_STATE=register(new AmberStateNode());
    public static final Kind AMBER_COATING=register(new AmberCoatingNode());

    public static final Kind KEY_HELD = register(new KeyHeldNode());
    public static final Kind PLAY_MUSIC = register(new PlayMusicNode());
    public static final Kind PLACE_PARTICLE = register(new PlaceParticleNode());

    private static void common(Kind kind, int level, PathNodeUnlocks.Upgrade... upgrades) {
        PathNodeUnlocks.registerCommon(kind, level, 5, upgrades);
    }

    private static void staged(Kind kind, int level, float middle, float maximum) {
        common(kind, level, new PathNodeUnlocks.Upgrade(40, 10, middle), new PathNodeUnlocks.Upgrade(60, 20, maximum));
    }

    private static float increasePercent(float initial, float target) {
        return Math.round(100 * (target / initial - 1));
    }

    static {
        PathNodeUnlocks.registerExclusive(DAMAGE_RATIO,20);
        PathNodeUnlocks.registerExclusive(REPRISAL,20,10,20,30,40);
        PathNodeUnlocks.registerExclusive(ASSIMILATE,40);
        common(SELF, 20);
        common(OTHER, 20);
        common(CONSTANT, 20, new PathNodeUnlocks.Upgrade(40, 10, 3, "10"),
            new PathNodeUnlocks.Upgrade(60, 20, PathAbilityDesign.Node.MAX_CONSTANT, "20"));
        staged(RATIO, 20, increasePercent(20, 110), increasePercent(20, 200));
        common(READ, 20);
        staged(COUNT, 20, 9, 15);
        staged(STORE, 20, increasePercent(2, 6), increasePercent(2, 10));
        staged(RANGE, 20, 6, 8);
        common(FILTER, 20);
        staged(COLLISION, 20, 3, 5);
        common(DIRECTION, 20);
        common(SNEAKING, 20);
        common(SPRINTING, 20);
        common(JUMPING, 20);
        common(KEY_HELD, 20);
        common(PLAY_MUSIC, 20);
        common(PLACE_PARTICLE, 20);
        common(ENTITY_POSITION, 20);
        common(ENTITY_TYPE_FILTER, 20);
        common(ENTITY_BLOCK, 20);
        staged(BLOCK_RANGE, 20, 5, 8);
        common(BOX_SELECT, 20);
        common(RANDOM_DECIMAL, 20);
        staged(WAIT_TRIGGER, 20, 3, 5);
        PathNodeUnlocks.registerExclusive(APPLY_HUNT_MARK,20,10,20,30,40);
        PathNodeUnlocks.registerExclusive(HUNT_ARROW,20,30,45,68,101,152,228,342);
        PathNodeUnlocks.registerExclusive(CONVERT_HUNT_MARK,40,java.util.stream.IntStream.range(1,100).map(tier -> 1).toArray());
        PathNodeUnlocks.registerExclusive(DETONATE_HUNT_MARK,40);
        staged(HARM, 20, 5, 10);
        PathNodeUnlocks.registerExclusive(MOTION,20,27,37,49,67,90,122,164,222,300);
        PathNodeUnlocks.registerExclusive(SUPPORT,40,20,20,30,30,40,40,50,50,50);
        PathNodeUnlocks.registerExclusive(IGNORE_COLLISION,60);
        PathNodeUnlocks.registerExclusive(TELEPORT,60);
        PathNodeUnlocks.registerExclusive(HEAL,20,10,10,20,20,30,30,40,40,50);
        PathNodeUnlocks.registerExclusive(CURRENT_EROSION,40);
        PathNodeUnlocks.registerExclusive(EROSION_TRANSFER,40,30,30,40,40,40,50,50,50,50);
        PathNodeUnlocks.registerExclusive(CONDENSATION,60,40,50,50,50);
        PathNodeUnlocks.registerExclusive(RANDOM_INTEGER,20);
        PathNodeUnlocks.registerExclusive(TRANSFIGURE,40);
        PathNodeUnlocks.registerExclusive(RESIZE,20,27,36,49,66,90,121,163,221,298);
        PathNodeUnlocks.registerExclusive(EXPLOSION,60,30,40,50,50);
        PathNodeUnlocks.registerExclusive(AMBER_CREATE,40,10,10,20,20,30,30,40,40,50);
        PathNodeUnlocks.registerExclusive(AMBER_CLUSTER,20);
        PathNodeUnlocks.registerExclusive(AMBER_GROWTH,40,20,30,40,50);
        PathNodeUnlocks.registerExclusive(AMBER_STATE,60);
        PathNodeUnlocks.registerExclusive(AMBER_COATING,40,10,20,20,30,30,40,50);
        PathNodeUnlocks.registerExclusive(EX_NIHILO,20);
        PathNodeUnlocks.registerExclusive(PRECISE_SELECTION,20);

        PathNodeAffinities.register(SrpsPaths.ERUDITION,"reasoning",node -> switch(node.kind().definition().category()) {
            case NUMBER,OPERATOR,JUDGMENT -> true;
            default -> false;
        });
        PathNodeAffinities.register(SrpsPaths.PRESERVATION,"life_continuance",PathNodeAffinities.Status.POOR,
            node -> node.kind()==HARM || node.kind()==ENTITY_BLOCK || node.kind()==BLOCK_RANGE
                || node.kind()==AMBER_CREATE || node.kind()==AMBER_CLUSTER || node.kind()==AMBER_GROWTH || node.kind()==AMBER_STATE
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
