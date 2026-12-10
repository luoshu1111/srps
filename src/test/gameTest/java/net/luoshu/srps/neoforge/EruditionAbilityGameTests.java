package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.item.PathAccessory;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.abundance.*;
import net.luoshu.srps.neoforge.system.path.content.PhasingEntities;
import net.luoshu.srps.neoforge.system.path.erudition.EruditionRewards;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.behavior.StartAttacking;
import net.minecraft.world.entity.monster.Zoglin;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.*;
import static net.luoshu.srps.neoforge.registry.SrpsAbilityNodes.*;
import net.luoshu.srps.neoforge.entity.monster.CondensedZombie;
import net.luoshu.srps.neoforge.i18n.Texts;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.BusBuilder;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

@GameTestHolder("srps_erudition")
@PrefixGameTestTemplate(false)
public final class EruditionAbilityGameTests {
    @GameTest(template="empty")
    public static void gunmuCancelsTargetAcquisition(GameTestHelper h) {
        var wearer = player(h);
        var accessory = PathAccessory.GUNMU.get();
        wearer.getInventory().setItem(0, accessory.getDefaultInstance());
        wearer.getInventory().tick();
        var level = h.getLevel();
        var zombie = EntityType.ZOMBIE.create(level);
        var original = EntityType.COW.create(level);
        long roll29 = 113, roll30 = 27;
        zombie.getRandom().setSeed(roll29);
        zombie.setTarget(wearer);
        h.assertTrue(zombie.getTarget() == wearer, "gunmu_unworn_no_protection");
        accessory.equip(wearer, 0);
        zombie.setTarget(original);
        zombie.getRandom().setSeed(roll29);
        zombie.setTarget(wearer);
        h.assertTrue(zombie.getTarget() == original, "gunmu_roll_29_keeps_previous_target");
        zombie.getRandom().setSeed(roll30);
        zombie.setTarget(wearer);
        h.assertTrue(zombie.getTarget() == wearer, "gunmu_roll_30_allows_target");
        zombie.getRandom().setSeed(roll29);
        zombie.setTarget(wearer);
        h.assertTrue(zombie.getRandom().nextInt(100) == 29, "gunmu_does_not_reroll_current_target");

        var zoglin = EntityType.ZOGLIN.create(level);
        var startAttacking = StartAttacking.<Zoglin>create(mob -> Optional.of(wearer));
        zoglin.getRandom().setSeed(roll29);
        h.assertTrue(!startAttacking.tryStart(level, zoglin, level.getGameTime()) && zoglin.getTarget() == null,
            "gunmu_brain_acquisition_cancelled");
        zoglin.getRandom().setSeed(roll30);
        h.assertTrue(startAttacking.tryStart(level, zoglin, level.getGameTime()) && zoglin.getTarget() == wearer,
            "gunmu_brain_acquisition_allowed");
        accessory.setStrength(wearer, 0);
        zombie.setTarget(original);
        zombie.getRandom().setSeed(roll29);
        zombie.setTarget(wearer);
        h.assertTrue(zombie.getTarget() == wearer, "gunmu_disabled_no_protection");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void advancementAndRecipeRewards(GameTestHelper h) {
        var level = h.getLevel();
        var server = level.getServer();
        var player = new ServerPlayer(server, level, new GameProfile(UUID.randomUUID(), "EruditionRewards"), ClientInformation.createDefault());
        player.connection = new ServerGamePacketListenerImpl(server, new Connection(PacketFlow.SERVERBOUND), player,
            CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(Packet<?> packet) {}
        };
        var path = SrpsPaths.ERUDITION;
        var table = server.getRecipeManager().byKey(ResourceLocation.withDefaultNamespace("crafting_table")).orElseThrow();
        var door = server.getRecipeManager().byKey(ResourceLocation.withDefaultNamespace("iron_door")).orElseThrow();
        player.awardRecipes(List.of(table, door, table));
        player.awardRecipes(List.of(door));
        h.assertTrue(PathData.getPathExp(player, path) == 2, "two_new_recipes_reward_two_points");
        var beforeAdvancement = PathData.get(player);
        h.assertTrue(!beforeAdvancement.selection().unlocked().contains(path), "recipe_rewards_can_precede_unlock");

        var ironTools = server.getAdvancements().get(ResourceLocation.withDefaultNamespace("story/iron_tools"));
        for (var criterion : ironTools.value().criteria().keySet()) player.getAdvancements().award(ironTools, criterion);
        h.assertTrue(PathData.get(player).selection().unlocked().contains(path), "iron_tools_unlocks_erudition");
        PathData.set(player, beforeAdvancement);
        var loginBus = BusBuilder.builder().build();
        EruditionRewards.register(loginBus);
        loginBus.post(new PlayerEvent.PlayerLoggedInEvent(player));
        h.assertTrue(PathData.get(player).selection().unlocked().contains(path), "existing_iron_tools_unlocks_on_login");
        h.assertTrue(PathData.getPathExp(player, path) == 2, "login_does_not_reward_known_recipes");
        h.succeed();
    }

    private static ServerPlayer player(GameTestHelper h) {
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"EruditionCheck"));
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2,4,2))));
        player.connection=new ServerGamePacketListenerImpl(h.getLevel().getServer(),
            new Connection(PacketFlow.SERVERBOUND),player,
            CommonListenerCookie.createInitial(player.getGameProfile(),false)) {
            @Override public void send(Packet<?> packet) {}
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
    @GameTest(template="empty") public static void preciseSelectionFiltersMixedTargets(GameTestHelper h) {
        var erodedPlayer = player(h);
        AbundanceErosion.replace(erodedPlayer, 1, 20);
        var erodedMob = h.spawn(EntityType.COW, new BlockPos(2, 3, 2));
        MobErosion.replace(erodedMob, .5);
        var healthyMob = h.spawn(EntityType.PIG, new BlockPos(3, 3, 2));
        var huntArrow = SrpsEntities.HUNT_ARROW.get().create(h.getLevel());
        var arrow = EntityType.ARROW.create(h.getLevel());
        var input = PathAbilityExecution.Frame.empty().withValue(3.0)
            .withTargets(List.of(erodedMob, arrow, huntArrow, healthyMob, erodedPlayer));
        var initial = PathNodeUnlocks.plan(PRECISE_SELECTION).initial();
        var definition = PRECISE_SELECTION.definition();
        var eroded = definition.execute(null, initial, input);
        h.assertTrue(eroded.targets().equals(List.of(erodedMob, erodedPlayer)) && eroded.value() == 3, "only_eroded_entities_in_order");
        var choices = (PathGraphNode.Choice)definition.controls(initial).getFirst();
        var arrows = ((PathGraphNode.Option)choices.options().get(1)).update().apply(initial);
        h.assertTrue(definition.execute(null, arrows, input).targets().equals(List.of(huntArrow)), "only_hunt_arrows");
        h.assertTrue(definition.execute(null, arrows, eroded) == null, "unmatched_filter_ends_branch");
        var level = h.getLevel();
        var zombie = EntityType.ZOMBIE.create(level);
        var enderman = EntityType.ENDERMAN.create(level);
        var spider = EntityType.SPIDER.create(level);
        var cod = EntityType.COD.create(level);
        var pillager = EntityType.PILLAGER.create(level);
        var killerBunny = EntityType.RABBIT.create(level);
        killerBunny.setVariant(Rabbit.Variant.EVIL);
        var mobs = input.withTargets(List.of(erodedPlayer, huntArrow, zombie, enderman, healthyMob, spider, cod, pillager, killerBunny));
        var expected = List.<List<Entity>>of(List.of(zombie, pillager, killerBunny), List.of(enderman, spider),
            List.of(healthyMob, cod), List.of(zombie), List.of(spider), List.of(cod), List.of(pillager));
        for (int i = 0; i < expected.size(); i++) {
            var option = (PathGraphNode.Option)choices.options().get(i + 2);
            var result = definition.execute(null, option.update().apply(initial), mobs);
            h.assertTrue(result != null && result.targets().equals(expected.get(i)), option.id());
        }
        h.succeed();
    }
    @GameTest(template="empty") public static void movementAndPrimarySwitch(GameTestHelper h) {
        var player=player(h);graph(player,SrpsTriggers.MOVE,IGNORE_COLLISION,SUPPORT,EX_NIHILO,CONSTANT,HEAL);
        PathAbilityMovement.record(player,player.getBoundingBox(),new Vec3(.2,0,0));
        PathAbilityMovement.tick(new PlayerTickEvent.Post(player));
        h.assertTrue(player.getHealth()>10 && PhasingEntities.active(player),"movement_executes_foreign_nodes_without_unlocking_trailblaze");
        PathAbilitySources.refresh(player);
        h.assertTrue(PhasingEntities.active(player) && PathAbilityMovement.authorizedFlight(player),"inactive_trailblaze_cannot_clear_erudition_effects");
        h.assertTrue(AbundanceErosion.snapshot(player).points()==2,"only_constant_and_heal_after_generation_add_erosion");
        PathRewards.unlock(player,SrpsPaths.TRAILBLAZE);MainPathManager.select(player,SrpsPaths.TRAILBLAZE);
        h.assertTrue(!PhasingEntities.active(player) && !PathAbilityMovement.authorizedFlight(player),"switching_primary_clears_erudition_movement_effects");
        PathAbilityEffects.secondary(() -> player.setHealth(10));
        PathAbilityMovement.record(player,player.getBoundingBox(),new Vec3(.2,0,0));PathAbilityMovement.tick(new PlayerTickEvent.Post(player));
        h.assertTrue(player.getHealth()==10,"secondary_erudition_does_not_trigger");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void exNihiloPreservesNumberUntilDedicatedRead(GameTestHelper h) {
        var player=player(h);graph(player,SrpsTriggers.HIT,CONSTANT,EX_NIHILO,EX_NIHILO,STORE,HARM);
        var state=player.getData(SrpsPathData.CIRCUIT_STATE);
        for(double erosion:new double[]{37.125,84.375,0}) {
            state.consume("n3");AbundanceErosion.replace(player,erosion,0);
            PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,999);
            h.assertTrue(state.charge("n3",PathRewards.time(player))==1,"repeated_generation_preserves_the_incoming_constant_regardless_of_current_erosion");
            h.assertTrue(AbundanceErosion.snapshot(player).points()==erosion+2,"only_downstream_nodes_contribute_without_re_adding_existing_erosion");
        }
        graph(player,SrpsTriggers.HIT,EX_NIHILO,CURRENT_EROSION,STORE,HARM);
        state.consume("n2");AbundanceErosion.replace(player,84.375,0);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,999);
        h.assertTrue(state.charge("n2",PathRewards.time(player))==8.4375,"dedicated_abundance_reader_supplies_only_ten_percent_of_current_erosion");
        h.succeed();
    }
    @GameTest(template="empty") public static void healthChangeWithGeneratedErosion(GameTestHelper h) {
        var player=player(h);graph(player,SrpsTriggers.HEALTH_CHANGE,EX_NIHILO,EVENT_VALUE,OTHER,HEAL);
        player.setHealth(11);
        h.assertTrue(player.getHealth()==12,"health_hook_dispatches_the_abundance_trigger_to_erudition_once");
        h.assertTrue(AbundanceErosion.snapshot(player).points()==3,"every_downstream_passed_node_contributes_once");
        h.succeed();
    }
    @GameTest(template="empty") public static void transferGeneratedErosion(GameTestHelper h) {
        var player=player(h);var target=h.spawn(EntityType.PIG,new BlockPos(3,4,2));target.setNoAi(true);
        graph(player,SrpsTriggers.HIT,OTHER,EX_NIHILO,EROSION_TRANSFER,CONSTANT,IGNORE_COLLISION);
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,target,1);
        h.assertTrue(PhasingEntities.active(target),"transfer_preserves_targets_and_continues_downstream");
        h.assertTrue(Math.abs(AbundanceErosion.snapshot(player).points()-2.7)<.001 && Math.abs(MobErosion.points(target)-.3)<.001,"transfer_settles_generated_erosion_including_later_nodes");
        PathAbilityMovement.clear(player);h.succeed();
    }
    @GameTest(template="empty") public static void summonsReturnGeneratedErosion(GameTestHelper h) {
        var player=player(h);
        for(int x=0;x<5;x++)for(int z=0;z<5;z++)h.setBlock(new BlockPos(x,3,z),Blocks.STONE);
        graph(player,SrpsTriggers.HIT,EX_NIHILO,CONDENSATION);PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        var summons=h.getLevel().getEntitiesOfClass(CondensedZombie.class,player.getBoundingBox().inflate(8),mob -> player.getUUID().equals(mob.ownerId()));
        h.assertTrue(summons.size()==1,"borrowed_condensation_summons_a_zombie");
        var zombie=summons.getFirst();MobErosion.replace(zombie,75);
        var saved=new CompoundTag();zombie.saveWithoutId(saved);
        h.assertTrue(saved.getBoolean("ReturnsErosion"),"generated_erosion_restores_ordinary_summon_return");
        saved.putLong("ExpiresAt",PathRewards.time(player));zombie.load(saved);zombie.tick();AbundanceErosion.collectSummonReturns(player);
        h.assertTrue(zombie.isRemoved() && AbundanceErosion.snapshot(player).points()==26,"condensation_cost_and_returned_excess_settle_after_reload");
        h.succeed();
    }
    @GameTest(template="empty") public static void abundanceNodesRequireErosion(GameTestHelper h) {
        var player=player(h);
        for(var kind:PathAbilityDesign.Kind.availableTypes())if(kind.definition().type().exclusivePath()==SrpsPaths.ABUNDANCE) {
            boolean rejected=false;
            try {graph(player,SrpsTriggers.HIT,SELF,kind);}catch(IllegalArgumentException error) {rejected=Texts.message(error).getString().contains(Texts.resolve("srps.parameter.erosion"));}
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
        h.assertTrue(AbundanceErosion.snapshot(player).points()==0,"settlement_waits_for_the_delayed_branch");
        h.runAfterDelay(21,() -> {
            player.getData(SrpsPathData.CIRCUIT_STATE).resume(PathRewards.time(player));
            h.assertTrue(AbundanceErosion.snapshot(player).points()==3,"only_generated_number_wait_and_phase_contribute_sibling_stays_isolated");
            PathAbilityMovement.clear(player);h.succeed();
        });
    }
}
