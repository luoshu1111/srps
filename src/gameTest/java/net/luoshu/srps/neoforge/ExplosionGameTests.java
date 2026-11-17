package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.Optional;
import java.util.UUID;
import net.luoshu.srps.neoforge.system.path.content.ExplosionNode;
import net.luoshu.srps.neoforge.system.path.content.NodeExplosions;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("srps_explosion")
@PrefixGameTestTemplate(false)
public final class ExplosionGameTests {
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
            var captured=new java.util.ArrayList<net.minecraft.world.level.Explosion>();
            java.util.function.Consumer<ExplosionEvent.Start> listener=event -> {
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
        var foreign=PathAbilityExecution.Frame.empty().withPosition(new PathPositionParameter(player.position(),Optional.empty(),Optional.of(net.minecraft.world.level.Level.NETHER)));
        h.assertTrue(!NodeExplosions.apply(player,new ExplosionNode.Settings(ExplosionNode.Mode.TNT,1),foreign),"explosion_rejects_foreign_dimension");
        h.succeed();
    }
}
