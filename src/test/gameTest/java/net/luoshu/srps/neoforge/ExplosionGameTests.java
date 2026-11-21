package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.content.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.gametest.*;
import java.util.function.Consumer;
import net.minecraft.world.level.*;

@GameTestHolder("srps_explosion")
@PrefixGameTestTemplate(false)
public final class ExplosionGameTests {
    @GameTest(template="empty")
    public static void movementSuppliesExplosionDirection(GameTestHelper h) {
        var player=TeleportGameTests.player(h,"MoveExplosion");
        var center=Vec3.atCenterOf(h.absolutePos(new BlockPos(2,16,2)));
        player.setPos(center);
        var path=SrpsPaths.TRAILBLAZE;
        PathRewards.unlock(player,path);
        PathData.setLevel(player,path,100);
        MainPathManager.select(player,path);
        var kind=SrpsAbilityNodes.EXPLOSION;
        var definition=(ExplosionNode)kind.definition();
        var blast=definition.configure(new PathAbilityDesign.Node("blast",kind,0,0),
            new ExplosionNode.Settings(ExplosionNode.Mode.DAMAGE_ONLY,2));
        player.setData(SrpsPathData.NODE_UNLOCKS,PathNodeUnlocks.plan(kind).branches().stream()
            .map(PathNodeUnlocks.Branch::id).collect(java.util.stream.Collectors.toSet()));
        var graph=new PathAbilityDesign.Graph(List.of(blast),List.of(new PathAbilityDesign.Edge("root.0","blast")));
        PathAbilityCircuits.applyPreset(player,path,graph,Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.MOVE,List.of())));
        var target=h.spawn(EntityType.COW,new BlockPos(4,16,2));
        target.setNoAi(true);
        var movement=new PathAbilityMovement.Sample(new Vec3(0,0,1),1,List.of());
        PathAbilityExecution.trigger(player,SrpsTriggers.MOVE,null,1,movement);
        var impulse=target.getDeltaMovement();
        h.assertTrue(impulse.z>0 && Math.abs(impulse.x)<1e-8 && Math.abs(impulse.y)<1e-8,"move_direction_overrides_radial_knockback");
        target.discard();
        h.succeed();
    }

    @GameTest(template="empty") public static void modesDamageDirectionAndDefaults(GameTestHelper h) {
        var level=h.getLevel();
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"ExplosionCheck"));
        for(var mode:ExplosionNode.Mode.values()) {
            var block=h.absolutePos(new BlockPos(3,5+mode.ordinal()*8,3));
            var center=Vec3.atCenterOf(block);
            player.setPos(center.x,center.y,center.z);
            var target=EntityType.COW.create(level);
            target.setPos(center.x+1.5,center.y,center.z);target.setNoAi(true);
            target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);target.setHealth(200);
            level.addFreshEntity(target);
            level.setBlockAndUpdate(block.below(),Blocks.WHITE_WOOL.defaultBlockState());
            var captured=new ArrayList<Explosion>();
            Consumer<ExplosionEvent.Start> listener=event -> {
                if(event.getLevel()==level) {
                    captured.add(event.getExplosion());
                    h.assertTrue(PathAbilityEffects.isSecondary(),"explosion_secondary_during_execution");
                }
            };
            NeoForge.EVENT_BUS.addListener(listener);
            try {
                var frame=PathAbilityExecution.Frame.empty().withDirection(new Vec3(0,1,0));
                if(mode!=ExplosionNode.Mode.TNT) {
                    frame=frame.withPosition(new PathPositionParameter(center,Optional.empty()));
                    player.setPos(center.x+20,center.y,center.z);
                }
                h.assertTrue(NodeExplosions.apply(player,new ExplosionNode.Settings(mode,2),frame),"explosion_applied");
            } finally {NeoForge.EVENT_BUS.unregister(listener);}
            h.assertTrue(captured.size()==1 && captured.getFirst().center().distanceTo(center)<1e-8,"explosion_position_input_or_default");
            h.assertTrue(captured.getFirst().radius()==4,"explosion_second_tier_has_strength_four");
            h.assertTrue((captured.getFirst().getDirectSourceEntity() instanceof PrimedTnt)==(mode==ExplosionNode.Mode.TNT),"explosion_tnt_source_only_in_tnt_mode");
            h.assertTrue(target.getHealth()<200,"explosion_damages_target");
            h.assertTrue(target.getDeltaMovement().y>0 && Math.abs(target.getDeltaMovement().x)<1e-8 && Math.abs(target.getDeltaMovement().z)<1e-8,"explosion_direction_controls_knockback");
            h.assertTrue(level.getBlockState(block.below()).is(Blocks.WHITE_WOOL)==(mode==ExplosionNode.Mode.DAMAGE_ONLY),"explosion_damage_only_preserves_blocks");
            h.assertTrue(!PathAbilityEffects.isSecondary(),"explosion_secondary_scope_restored");
            target.discard();
        }
        var before=player.getHealth();
        h.assertTrue(NodeExplosions.apply(player,new ExplosionNode.Settings(ExplosionNode.Mode.DAMAGE_ONLY,1),PathAbilityExecution.Frame.empty()),"explosion_all_inputs_optional");
        h.assertTrue(player.getHealth()==before,"explosion_preserves_caster");
        var foreign=PathAbilityExecution.Frame.empty().withPosition(new PathPositionParameter(player.position(),Optional.empty(),Optional.of(Level.NETHER)));
        h.assertTrue(!NodeExplosions.apply(player,new ExplosionNode.Settings(ExplosionNode.Mode.TNT,1),foreign),"explosion_rejects_foreign_dimension");
        h.succeed();
    }
}
