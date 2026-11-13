package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.abundance.AbundanceErosion;
import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;

// 验证智识跨命途触发、主命途切换与分支侵蚀的提供及结算。
@GameTestHolder("srps_erudition")
@PrefixGameTestTemplate(false)
public final class EruditionAbilityGameTests {
    private static ServerPlayer player(GameTestHelper h) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"EruditionCheck"));
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,4,2))));
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(),
            new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(),false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        PathRewards.unlock(player,SrpsPaths.ERUDITION);PathData.setLevel(player,SrpsPaths.ERUDITION,100);
        MainPathManager.select(player,SrpsPaths.ERUDITION);player.setHealth(10);
        return player;
    }
    private static void graph(ServerPlayer player,PathAbilityRule.Trigger<?> trigger,PathAbilityDesign.Kind... kinds) {
        var nodes=new ArrayList<PathAbilityDesign.Node>();var edges=new ArrayList<PathAbilityDesign.Edge>();
        for(int i=0;i<kinds.length;i++) {
            nodes.add(new PathAbilityDesign.Node("n"+i,kinds[i],0,0));
            edges.add(new PathAbilityDesign.Edge(i==0?"root.0":"n"+(i-1),"n"+i));
        }
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(trigger,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.ERUDITION,new PathAbilityDesign.Graph(nodes,edges),rules);
    }
    @GameTest(template="empty") public static void movementAndPrimarySwitch(GameTestHelper h) {
        var player=player(h);graph(player,SrpsTriggers.MOVE,IGNORE_COLLISION,SUPPORT,EX_NIHILO,CONSTANT,HEAL);
        PathAbilityMovement.record(player,player.getBoundingBox(),new Vec3(.2,0,0));
        PathAbilityMovement.tick(new PlayerTickEvent.Post(player));
        h.assertTrue(player.getHealth()>10 && PhasingEntities.active(player),"Movement executes foreign nodes without unlocking trailblaze");
        PathAbilitySources.refresh(player);
        h.assertTrue(PhasingEntities.active(player) && PathAbilityMovement.authorizedFlight(player),"Inactive trailblaze cannot clear erudition effects");
        h.assertTrue(AbundanceErosion.snapshot(player).points()==2,"Only constant and heal after generation add erosion");
        PathRewards.unlock(player,SrpsPaths.TRAILBLAZE);MainPathManager.select(player,SrpsPaths.TRAILBLAZE);
        h.assertTrue(!PhasingEntities.active(player) && !PathAbilityMovement.authorizedFlight(player),"Switching primary clears erudition movement effects");
        PathAbilityEffects.secondary(() -> player.setHealth(10));
        PathAbilityMovement.record(player,player.getBoundingBox(),new Vec3(.2,0,0));PathAbilityMovement.tick(new PlayerTickEvent.Post(player));
        h.assertTrue(player.getHealth()==10,"Secondary erudition does not trigger");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void exNihiloReadsExactCurrentErosion(GameTestHelper h) {
        var player=player(h);graph(player,SrpsTriggers.HIT,CONSTANT,EX_NIHILO,EX_NIHILO,STORE,HARM);
        AbundanceErosion.replace(player,37.125,0);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,999);
        var state=player.getData(SrpsPathData.CIRCUIT_STATE);
        h.assertTrue(state.charge("n3",PathRewards.time(player))==37.125,"Read stored player erosion exactly, even after temporary effects expire");
        h.assertTrue(AbundanceErosion.snapshot(player).points()==39.125,"Repeated reads do not re-add existing erosion; only downstream nodes contribute");
        state.consume("n3");AbundanceErosion.replace(player,84.375,800);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,999);
        h.assertTrue(state.charge("n3",PathRewards.time(player))==84.375,"Each execution reads the latest value without rounding or caching");
        state.consume("n3");AbundanceErosion.replace(player,0,0);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,999);
        h.assertTrue(state.charge("n3",PathRewards.time(player))==0,"Zero erosion replaces the incoming number with zero");
        h.assertTrue(AbundanceErosion.snapshot(player).points()==1,"Failed downstream accumulation does not add erosion");
        h.succeed();
    }
    @GameTest(template="empty") public static void healthChangeWithGeneratedErosion(GameTestHelper h) {
        var player=player(h);graph(player,SrpsTriggers.HEALTH_CHANGE,EX_NIHILO,EVENT_VALUE,OTHER,HEAL);
        player.setHealth(11);
        h.assertTrue(player.getHealth()==12,"Health hook dispatches the abundance trigger to erudition once");
        h.assertTrue(AbundanceErosion.snapshot(player).points()==3,"Every downstream passed node contributes once");
        h.succeed();
    }
    @GameTest(template="empty") public static void transferGeneratedErosion(GameTestHelper h) {
        var player=player(h);var target=h.spawn(EntityType.PIG,new BlockPos(3,4,2));target.setNoAi(true);
        graph(player,SrpsTriggers.HIT,OTHER,EX_NIHILO,EROSION_TRANSFER,CONSTANT,IGNORE_COLLISION);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,target,1);
        h.assertTrue(PhasingEntities.active(target),"Transfer preserves targets and continues downstream");
        h.assertTrue(Math.abs(AbundanceErosion.snapshot(player).points()-2.7)<.001 && Math.abs(net.luoshu.srps.neoforge.system.path.abundance.MobErosion.points(target)-.3)<.001,"Transfer settles generated erosion including later nodes");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void summonsReturnGeneratedErosion(GameTestHelper h) {
        var player=player(h);
        for(int x=0;x<5;x++)for(int z=0;z<5;z++)h.setBlock(new BlockPos(x,3,z),net.minecraft.world.level.block.Blocks.STONE);
        graph(player,SrpsTriggers.HIT,EX_NIHILO,CONDENSATION);PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var summons=h.getLevel().getEntitiesOfClass(net.luoshu.srps.neoforge.entity.monster.CondensedZombie.class,player.getBoundingBox().inflate(8),mob -> player.getUUID().equals(mob.ownerId()));
        h.assertTrue(summons.size()==1,"Borrowed condensation summons a zombie");
        var zombie=summons.getFirst();net.luoshu.srps.neoforge.system.path.abundance.MobErosion.replace(zombie,75);
        var saved=new net.minecraft.nbt.CompoundTag();zombie.saveWithoutId(saved);
        h.assertTrue(saved.getBoolean("ReturnsErosion"),"Generated erosion restores ordinary summon return");
        saved.putLong("ExpiresAt",PathRewards.time(player));zombie.load(saved);zombie.tick();AbundanceErosion.collectSummonReturns(player);
        h.assertTrue(zombie.isRemoved() && AbundanceErosion.snapshot(player).points()==26,"Condensation cost and returned excess settle after reload");
        h.succeed();
    }
    @GameTest(template="empty") public static void abundanceNodesRequireErosion(GameTestHelper h) {
        var player=player(h);
        for(var kind:PathAbilityDesign.Kind.availableTypes())if(kind.definition().type().exclusivePath()==SrpsPaths.ABUNDANCE) {
            boolean rejected=false;
            try {graph(player,SrpsTriggers.HIT,SELF,kind);}catch(IllegalArgumentException error) {rejected=error.getMessage().contains("侵蚀");}
            h.assertTrue(rejected,"Abundance node requires erosion: "+kind);
        }
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=60) public static void generatedErosionSurvivesWaitWithoutLeaking(GameTestHelper h) {
        var player=player(h);
        var nodes=List.of(new PathAbilityDesign.Node("generate",EX_NIHILO,0,0),new PathAbilityDesign.Node("number",CONSTANT,0,0),
            new PathAbilityDesign.Node("wait",WAIT_TRIGGER,0,0),new PathAbilityDesign.Node("phase",IGNORE_COLLISION,0,0),
            new PathAbilityDesign.Node("sibling",IGNORE_COLLISION,0,0));
        var edges=List.of(new PathAbilityDesign.Edge("root.0","generate"),new PathAbilityDesign.Edge("generate","number"),
            new PathAbilityDesign.Edge("number","wait"),new PathAbilityDesign.Edge("wait","phase"),new PathAbilityDesign.Edge("root.0","sibling"));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.ERUDITION,new PathAbilityDesign.Graph(nodes,edges),rules);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        h.assertTrue(AbundanceErosion.snapshot(player).points()==0,"Settlement waits for the delayed branch");
        h.runAfterDelay(21,() -> {
            player.getData(SrpsPathData.CIRCUIT_STATE).resume(PathRewards.time(player));
            h.assertTrue(AbundanceErosion.snapshot(player).points()==3,"Only generated number, wait and phase contribute; sibling stays isolated");
            PathAbilityMovement.clear(player);h.succeed();
        });
    }
}
