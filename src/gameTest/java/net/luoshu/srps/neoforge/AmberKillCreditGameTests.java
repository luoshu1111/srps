package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.luoshu.srps.neoforge.block.entity.AmberCrystalBlockEntity;
import net.luoshu.srps.neoforge.registry.SrpsBlocks;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("srps_amber_credit")
@PrefixGameTestTemplate(false)
public final class AmberKillCreditGameTests {
    @GameTest(template="empty")
    public static void suffocationCreditsOnlyIntersectingOwnedAmber(GameTestHelper h) {
        var level=h.getLevel();
        var owner=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"AmberOwner"));
        var previous=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"PreviousAttacker"));
        level.addNewPlayer(owner);level.addNewPlayer(previous);
        for(int mode=0;mode<6;mode++) {
            var victim=h.spawn(EntityType.COW,new BlockPos(1,2,1));
            victim.setNoAi(true);victim.tickCount=20;
            victim.setLastHurtByPlayer(previous);
            var pos=BlockPos.containing(victim.getEyePosition());
            var blockPos=mode==4?pos.above():pos;
            level.setBlock(blockPos,mode==1?Blocks.STONE.defaultBlockState():SrpsBlocks.AMBER_CRYSTAL.get().defaultBlockState(),3);
            if(level.getBlockEntity(blockPos) instanceof AmberCrystalBlockEntity crystal) {
                crystal.owner=mode==2?null:mode==3?UUID.randomUUID():owner.getUUID();
                crystal.retained=true;crystal.expires=Long.MAX_VALUE;
            }
            var source=mode==5?victim.damageSources().generic():victim.damageSources().inWall();
            victim.setHealth(1);victim.hurt(source,2);
            h.assertTrue(victim.isDeadOrDying(),"amber_credit_actual_death_"+mode);
            var expected=mode==0?owner:previous;
            h.assertTrue(victim.getKillCredit()==expected,"amber_credit_vanilla_"+mode);
            h.assertTrue(PathRewards.killer(victim,source)==expected,"amber_credit_path_rewards_"+mode);
            h.assertTrue(source.getEntity()==null,"amber_credit_preserves_damage_source_"+mode);
            level.removeBlock(blockPos,false);victim.discard();
        }
        owner.discard();previous.discard();h.succeed();
    }
}
