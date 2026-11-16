package net.luoshu.srps.neoforge.system.path.preservation;

import java.util.*;
import com.mojang.authlib.GameProfile;
import net.luoshu.srps.neoforge.registry.SrpsPaths;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.ability.PathShapeParameter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("srps_preservation")
@PrefixGameTestTemplate(false)
public final class AmberGrowthIndexGameTests {
    @GameTest(template="growth",timeoutTicks=40)
    public static void indexedSourcesMatchLinearSearch(GameTestHelper h) {
        var level=h.getLevel();var center=h.absolutePos(new BlockPos(10,14,10));
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"AmberIndex"));
        player.setPos(center.above(8).getCenter());player.setNoGravity(true);level.addNewPlayer(player);
        PathData.setLevel(player,SrpsPaths.PRESERVATION,100);
        var shape=new PathShapeParameter(PathShapeParameter.Form.SHELL,Direction.NORTH);
        var members=new ArrayList<AmberCrystalGrowth.Member>();
        for(var block:AmberCrystals.create(player,center.getCenter(),shape,98))members.add(new AmberCrystalGrowth.Member(block,null));
        h.assertTrue(members.size()==98,"index_initial_members");
        var index=new AmberCrystalGrowth.Sources(members);
        for(var block:AmberCrystals.create(player,center.offset(12,0,0).getCenter(),shape,98)) {
            var member=new AmberCrystalGrowth.Member(block,null);members.add(member);index.add(member);
        }
        h.assertTrue(members.size()==196,"index_insert_and_rebalance");
        for(int i=0;i<members.size();i+=3)members.get(i).remove(level);
        for(var offset:BlockPos.betweenClosed(-6,-6,-6,6,6,6)) {
            var expected=members.stream().filter(member -> member.live(level))
                .min(Comparator.comparingDouble(member -> member.offset().distSqr(offset))).orElseThrow();
            h.assertTrue(index.nearest(level,offset,null)==expected,"index_preserves_distance_ties_and_removed_members");
        }
        members.forEach(member -> member.remove(level));player.discard();h.succeed();
    }
}
