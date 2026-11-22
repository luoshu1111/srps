package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import java.util.*;
import net.luoshu.srps.neoforge.registry.*;
import net.luoshu.srps.neoforge.system.path.content.*;
import net.luoshu.srps.neoforge.system.path.general.ability.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.luoshu.srps.neoforge.system.path.trailblaze.TeleportAnchors;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;
import net.luoshu.srps.neoforge.system.path.general.data.PathData;
import net.luoshu.srps.neoforge.system.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.system.path.general.progression.MainPathManager;
import net.minecraft.network.*;
import net.minecraft.network.protocol.*;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;

@GameTestHolder("srps_teleport")
@PrefixGameTestTemplate(false)
public final class TeleportGameTests {
    static void unlockNodes(ServerPlayer player,PathAbilityDesign.Kind... kinds) {
        var unlocks=new HashSet<>(PathNodeUnlocks.owned(player));
        for(var kind:kinds)for(var branch:PathNodeUnlocks.plan(kind).branches())unlocks.add(branch.id());
        player.setData(SrpsPathData.NODE_UNLOCKS,Set.copyOf(unlocks));
    }
    static ServerPlayer player(GameTestHelper h,String name) {
        var player=new ServerPlayer(h.getLevel().getServer(),h.getLevel(),new GameProfile(UUID.randomUUID(),name),ClientInformation.createDefault());
        var connection=new Connection(PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        player.connection=new ServerGamePacketListenerImpl(h.getLevel().getServer(),
            connection,player,CommonListenerCookie.createInitial(player.getGameProfile(),false)) {
            @Override public void send(Packet<?> packet) {}
            @Override public void send(Packet<?> packet,PacketSendListener listener) {}
        };
        return player;
    }
    @GameTest(template="empty")
    public static void teleportKeepsExperienceAndProvidesPosition(GameTestHelper h) {
        var player=player(h,"TeleportCheck");
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,3,1))));
        player.giveExperiencePoints(73);
        int total=player.totalExperience,level=player.experienceLevel;float progress=player.experienceProgress;
        var pos=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3,3,3)));
        var input=PathAbilityExecution.Frame.empty().withTargets(List.of(player));
        var result=TeleportEntities.apply(player,input,new PathPositionParameter(pos,Optional.empty()));
        h.assertTrue(result!=null && player.position().distanceToSqr(pos)<.001,"teleport_reaches_destination");
        h.assertTrue(result.position().pos().equals(player.position()) && result.position().dimension().orElseThrow().equals(h.getLevel().dimension()),"teleport_provides_arrival_dimension");
        h.assertTrue(player.totalExperience==total && player.experienceLevel==level && player.experienceProgress==progress,"teleport_never_spends_experience");
        h.assertTrue(TeleportEntities.apply(player,input,null)!=null,"missing_destination_defaults_to_entity_position");
        h.assertTrue(TeleportEntities.apply(player,PathAbilityExecution.Frame.empty(),new PathPositionParameter(pos,Optional.empty()))!=null,"missing_entities_defaults_to_self");
        var blocked=h.absolutePos(new BlockPos(4,3,4));h.getLevel().setBlock(blocked,Blocks.STONE.defaultBlockState(),3);
        h.assertTrue(TeleportEntities.apply(player,input,new PathPositionParameter(Vec3.atBottomCenterOf(blocked),Optional.empty()))==null,"solid_destination_rejected");
        h.assertTrue(WaystoneDestinations.resolve(player,UUID.randomUUID())==null,"unknown_waystone_rejected");
        PathRewards.unlock(player,SrpsPaths.TRAILBLAZE);
        PathData.setLevel(player,SrpsPaths.TRAILBLAZE,100);
        PathData.setImaginaryEnergy(player,100);
        MainPathManager.select(player,SrpsPaths.TRAILBLAZE);
        var definition=(TeleportNode)SrpsAbilityNodes.TELEPORT.definition();
        unlockNodes(player,SrpsAbilityNodes.TELEPORT);
        var teleport=new PathAbilityDesign.Node("teleport",SrpsAbilityNodes.TELEPORT,0,0);
        var graph=new PathAbilityDesign.Graph(List.of(teleport),List.of(new PathAbilityDesign.Edge("root.0","teleport")));
        var rules=new ArrayList<>(Collections.nCopies(5,PathAbilityRule.DEFAULT));
        rules.set(0,new PathAbilityRule(SrpsTriggers.BLOCK_INTERACT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.TRAILBLAZE,graph,rules);
        h.assertTrue(PathAbilityCircuits.canConnect(player,SrpsPaths.TRAILBLAZE,"root.1",teleport),"teleport_connects_without_parameters");
        h.assertTrue(definition.requirements(teleport,new PathNodeFlow(),SrpsTriggers.HIT,true,false).stream()
            .filter(requirement -> !requirement.label().equals("srps.parameter.flow")).allMatch(PathGraphNode.Requirement::optional),"entity_and_position_requirements_optional");
        var before=player.position();
        rules.set(0,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.TRAILBLAZE,graph,rules);
        player.fallDistance=5;
        PathAbilityExecution.trigger(player,SrpsTriggers.HIT,null,1);
        h.assertTrue(player.position().equals(before) && player.fallDistance==0,"no_parameters_executes_at_self_position");
        rules.set(0,new PathAbilityRule(SrpsTriggers.BLOCK_INTERACT,List.of()));
        PathAbilityCircuits.applyPreset(player,SrpsPaths.TRAILBLAZE,graph,rules);
        var override=h.absolutePos(new BlockPos(2,2,2));
        PathAbilityExecution.triggerBlock(player,SrpsTriggers.BLOCK_INTERACT,override);
        h.assertTrue(player.position().distanceToSqr(Vec3.atCenterOf(override))<.001,"upstream_position_overrides_default_without_entity_input:"+player.getData(SrpsPathData.CIRCUIT_STATE).status()+":"+player.position()+":"+Vec3.atCenterOf(override));
        h.succeed();
    }
    @GameTest(template="empty")
    public static void boundAnchorFollowsItemAndSuppliesDownstream(GameTestHelper h) {
        var player = player(h,"AnchorCheck");
        var level = h.getLevel();
        var start = h.absolutePos(new BlockPos(1,4,1)).getBottomCenter();
        player.setPos(start);
        var stack = new ItemStack(SrpsBlocks.TELEPORT_ANCHOR.get());
        player.setItemInHand(InteractionHand.MAIN_HAND,stack);
        var otherStack = stack.copy();
        player.getInventory().setItem(1,otherStack);
        h.assertTrue(stack.getMaxStackSize()==1 && TeleportAnchors.bind(player,1,stack)==null,"anchor_bind_checks_exact_inventory_item");
        var id = TeleportAnchors.bind(player,0,stack);
        h.assertTrue(id!=null && id.equals(stack.get(TeleportAnchors.ID)) && !id.equals(TeleportAnchors.bind(player,1,otherStack)),"distinct_physical_anchors");
        h.assertTrue(TeleportAnchors.resolve(player,id).pos().equals(start),"carried_anchor_tracks_player");

        var drop = player.drop(player.getInventory().removeItemNoUpdate(0),false);
        h.assertTrue(drop!=null,"anchor_dropped");
        var landing = h.absolutePos(new BlockPos(4,4,3)).getBottomCenter();
        drop.setPos(landing);
        h.assertTrue(TeleportAnchors.resolve(player,id).pos().equals(landing),"moving_drop_tracks_entity");
        var path = SrpsPaths.TRAILBLAZE;
        PathRewards.unlock(player,path);
        PathData.setLevel(player,path,100);
        MainPathManager.select(player,path);
        unlockNodes(player,SrpsAbilityNodes.TELEPORT);
        var definition = (TeleportNode)SrpsAbilityNodes.TELEPORT.definition();
        var anchor = definition.configure(new PathAbilityDesign.Node("source",SrpsAbilityNodes.TELEPORT,0,0),TeleportNode.Destination.anchor(id));
        var encoded = PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,anchor).getOrThrow();
        var restored = PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow();
        h.assertTrue(definition.parameters(restored).anchor().orElseThrow().equals(id),"anchor_node_codec_round_trip");
        var root = new PathAbilityDesign.Edge("root.0","source");
        var rules = Collections.nCopies(5,new PathAbilityRule(SrpsTriggers.HIT,List.of()));
        PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(List.of(restored),List.of(root)),rules);
        var target = h.spawn(EntityType.PIG,new BlockPos(2,4,1));
        player.attack(target);
        h.assertTrue(target.position().distanceToSqr(landing)<0.001 && player.position().equals(start),"hit_sends_struck_target_to_dropped_anchor");

        unlockNodes(player,SrpsAbilityNodes.SELF);
        var self = new PathAbilityDesign.Node("self",SrpsAbilityNodes.SELF,0,0);
        var selfGraph = new PathAbilityDesign.Graph(List.of(self,anchor),List.of(
            new PathAbilityDesign.Edge("root.0","self"),new PathAbilityDesign.Edge("self","source")));
        PathAbilityCircuits.applyPreset(player,path,selfGraph,rules);
        var nextTarget = h.spawn(EntityType.PIG,new BlockPos(2,4,2));
        var before = nextTarget.position();
        player.attack(nextTarget);
        h.assertTrue(player.position().distanceToSqr(landing)<0.001 && nextTarget.position().equals(before),"hit_with_self_sends_attacker_to_anchor");

        player.setPos(start);
        drop.setNoPickUpDelay();
        drop.playerTouch(player);
        h.assertTrue(drop.isRemoved() && TeleportAnchors.resolve(player,id).pos().equals(start),"picked_up_anchor_follows_player");
        var pos = h.absolutePos(new BlockPos(4,3,4));
        level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
        var hit = new BlockHitResult(pos.getBottomCenter(),Direction.UP,pos.below(),false);
        level.setBlockAndUpdate(pos.above(),Blocks.STONE.defaultBlockState());
        h.assertTrue(!player.getMainHandItem().useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit)).consumesAction()
            && id.equals(player.getMainHandItem().get(TeleportAnchors.ID)),"anchor_requires_two_free_blocks");
        level.removeBlock(pos.above(),false);
        h.assertTrue(player.getMainHandItem().useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit)).consumesAction(),"anchor_places");
        var state = level.getBlockState(pos);
        var block = level.getBlockEntity(pos);
        h.assertTrue(level.getBlockState(pos.above()).is(state.getBlock()) && level.getBlockEntity(pos.above())==null,
            "anchor_has_two_halves_one_identity");
        h.assertTrue(block!=null && id.equals(block.components().get(TeleportAnchors.ID.get())),"placement_copies_anchor_component");
        h.assertTrue(TeleportAnchors.resolve(player,id).pos().equals(pos.getCenter()),"placed_anchor_resolves_block");
        player.attack(h.spawn(EntityType.PIG,new BlockPos(2,4,1)));
        h.assertTrue(player.position().distanceToSqr(pos.getCenter())<0.001,"hit_uses_placed_anchor_position");
        var loot = Block.getDrops(state,level,pos,block);
        h.assertTrue(loot.size()==1 && id.equals(loot.getFirst().get(TeleportAnchors.ID)),"mined_anchor_retains_component");
        level.destroyBlock(pos.above(),true);
        var drops = level.getEntitiesOfClass(ItemEntity.class,new net.minecraft.world.phys.AABB(pos).inflate(1),
            item -> item.getItem().is(state.getBlock().asItem()));
        h.assertTrue(level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above()) && drops.size()==1
            && id.equals(drops.getFirst().getItem().get(TeleportAnchors.ID)), "upper_break_drops_one_bound_anchor");
        var replacement = drops.getFirst();
        h.assertTrue(TeleportAnchors.resolve(player,id).pos().equals(replacement.position()),"mined_drop_preserves_binding");
        replacement.discard();
        h.assertTrue(TeleportAnchors.resolve(player,id)==null,"destroyed_drop_stops_providing_position");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void anchorCraftsAndSurvivesExplosion(GameTestHelper h) {
        var level = h.getLevel();
        var bricks = new ItemStack(Items.STONE_BRICKS);
        var pearl = new ItemStack(Items.ENDER_PEARL);
        var input = CraftingInput.of(3,3,List.of(bricks,bricks,bricks,pearl,new ItemStack(Items.DIAMOND),pearl,bricks,bricks,bricks));
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level).orElseThrow();
        var result = recipe.value().assemble(input,level.registryAccess());
        var block = SrpsBlocks.TELEPORT_ANCHOR.get();
        h.assertTrue(result.is(block.asItem()) && result.getCount() == 1,"crafts_one_anchor");
        var pos = h.absolutePos(new BlockPos(3,3,3));
        level.setBlockAndUpdate(pos,block.defaultBlockState());
        block.setPlacedBy(level,pos,block.defaultBlockState(),null,result);
        level.explode(null,pos.getX()+0.5,pos.getY()+1,pos.getZ()+0.5,2,Level.ExplosionInteraction.TNT);
        h.assertTrue(level.getBlockState(pos).is(block) && level.getBlockState(pos.above()).is(block),"both_halves_survive_explosion");
        h.succeed();
    }

    private static boolean hasTickingTicket(ServerLevel level, ChunkPos chunk) {
        var data = level.getDataStorage().get(ForcedChunksSavedData.factory(),"chunks");
        return data != null && data.getEntityForcedChunks().getTickingChunks().values().stream()
            .anyMatch(chunks -> chunks.contains(chunk.toLong()));
    }

    @GameTest(template="empty")
    public static void droppedAnchorsKeepTheirOwnChunksLoaded(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(256,6,256));
        level.getChunkAt(pos);
        var first = new ItemEntity(level,pos.getX(),pos.getY(),pos.getZ(),new ItemStack(SrpsBlocks.TELEPORT_ANCHOR));
        var second = new ItemEntity(level,pos.getX(),pos.getY(),pos.getZ(),first.getItem().copy());
        for (var drop : List.of(first,second)) {
            drop.setDeltaMovement(Vec3.ZERO);
            drop.setNoGravity(true);
            drop.lifespan = 1;
            level.addFreshEntity(drop);
        }
        var origin = first.chunkPosition();
        var destination = new ChunkPos(pos.offset(64,0,0));
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(hasTickingTicket(level,origin),"unbound_anchor_holds_chunk");
            h.assertTrue(first.tickCount > 1 && first.isAlive(),"unbound_anchor_ticks_past_expiry");
        }).thenExecute(() -> {
            var damage = level.damageSources();
            for (var source : List.of(damage.lava(),damage.inFire(),damage.explosion(null,null),damage.cactus()))
                h.assertTrue(!first.hurt(source,100) && first.isAlive(),"anchor_drop_immune_to_damage");
            first.setPos(pos.offset(64,0,0).getCenter());
            h.assertTrue(hasTickingTicket(level,origin) && hasTickingTicket(level,destination),"each_anchor_holds_its_chunk");
            second.discard();
            h.assertTrue(!hasTickingTicket(level,origin),"last_anchor_releases_old_chunk");
        }).thenWaitUntil(() -> h.assertTrue(level.getEntity(first.getUUID()) == first,"anchor_loaded_at_destination")).thenExecute(() -> {
            first.setNoPickUpDelay();
            first.playerTouch(player(h,"AnchorPickup"));
            h.assertTrue(first.isRemoved() && !hasTickingTicket(level,destination),"pickup_releases_destination");
        }).thenSucceed();
    }

    @GameTest(template="empty")
    public static void arrowHitTeleportsShooterToTarget(GameTestHelper h) {
        var player=player(h,"ArrowTeleport");
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,2,1))));
        var path=SrpsPaths.TRAILBLAZE;
        unlockNodes(player,SrpsAbilityNodes.OTHER,SrpsAbilityNodes.ENTITY_POSITION,SrpsAbilityNodes.SELF,SrpsAbilityNodes.TELEPORT);
        PathRewards.unlock(player,path);
        PathData.setLevel(player,path,100);
        MainPathManager.select(player,path);
        var nodes=List.of(new PathAbilityDesign.Node("other",SrpsAbilityNodes.OTHER,0,0),
            new PathAbilityDesign.Node("position",SrpsAbilityNodes.ENTITY_POSITION,0,0),
            new PathAbilityDesign.Node("self",SrpsAbilityNodes.SELF,0,0),new PathAbilityDesign.Node("teleport",SrpsAbilityNodes.TELEPORT,0,0));
        var edges=List.of(new PathAbilityDesign.Edge("root.0","other"),new PathAbilityDesign.Edge("other","position"),
            new PathAbilityDesign.Edge("position","self"),new PathAbilityDesign.Edge("self","teleport"));
        PathAbilityCircuits.applyPreset(player,path,new PathAbilityDesign.Graph(nodes,edges),Collections.nCopies(5,
            new PathAbilityRule(SrpsTriggers.HIT,List.of())));
        var pig=h.spawn(EntityType.PIG,new BlockPos(3,2,3));pig.setNoAi(true);
        var destination=pig.position();
        var arrow=EntityType.ARROW.create(h.getLevel());arrow.setOwner(player);
        pig.hurt(h.getLevel().damageSources().arrow(arrow,player),1);
        h.assertTrue(player.position().distanceToSqr(destination)<.001,"arrow_hit_teleports_shooter_to_target:"+player.getData(SrpsPathData.CIRCUIT_STATE).status());
        h.succeed();
    }
    @GameTest(template="empty")
    public static void parametersRoundTripAndCrossDimension(GameTestHelper h) {
        var definition=(TeleportNode)SrpsAbilityNodes.TELEPORT.definition();
        var node=new PathAbilityDesign.Node("teleport",SrpsAbilityNodes.TELEPORT,0,0);
        var id=UUID.randomUUID();node=definition.configure(node,TeleportNode.Destination.waystone(id));
        var encoded=PathAbilityDesign.Node.CODEC.encodeStart(JsonOps.INSTANCE,node).getOrThrow();
        var restored=PathAbilityDesign.Node.CODEC.parse(JsonOps.INSTANCE,encoded).getOrThrow();
        h.assertTrue(definition.parameters(restored).waystone().equals(Optional.of(id)) && restored.configuration().exclusivePath()==SrpsPaths.TRAILBLAZE,"waystone_identity_and_exclusive_path_round_trip");
        h.assertTrue(definition.provided(restored).equals(List.of("srps.parameter.position")),"teleport_outputs_position");
        var player=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"TeleportDimension"));
        var pig=h.spawn(EntityType.PIG,new BlockPos(2,3,2));
        var destination=h.getLevel().getServer().getLevel(Level.NETHER);
        var pos=new Vec3(0.5,120,0.5);
        for(int y=120;y<123;y++)destination.setBlock(new BlockPos(0,y,0),Blocks.AIR.defaultBlockState(),3);
        var result=TeleportEntities.apply(player,PathAbilityExecution.Frame.empty().withTargets(List.of(pig)),new PathPositionParameter(pos,Optional.empty(),Optional.of(Level.NETHER)));
        h.assertTrue(result!=null && result.targets().getFirst().level()==destination && result.position().dimension().orElseThrow().equals(Level.NETHER),"cross_dimension_replaces_entity_and_provides_dimension");
        result.targets().getFirst().discard();h.succeed();
    }
}
