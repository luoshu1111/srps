package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.function.Consumer;
import net.luoshu.srps.neoforge.path.abundance.AbundanceExclusiveTalents;
import net.luoshu.srps.neoforge.path.trailblaze.TrailblazeExclusiveTalents;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.*;

// 验证开拓碰撞边界、丰饶真实治疗与保护区骨粉事务。
@GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WorldExclusiveTalentTests {
    private static ServerPlayer player(GameTestHelper h,PathType path) {
        var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"World"+UUID.randomUUID().toString().substring(0,8)));
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        PathRewards.unlock(p,path);PathData.setLevel(p,path,100);PathData.setPathExp(p,path,10000);
        MainPathManager.select(p,path);PathData.setMaxImaginaryEnergy(p,1000);PathData.setImaginaryEnergy(p,100);
        var pos=h.absolutePos(new BlockPos(2,2,2));p.setPos(pos.getX()+0.5,pos.getY(),pos.getZ()+0.5);return p;
    }
    private static void install(ServerPlayer p,AffixType affix,int level,int slot) {
        for(int i=0;i<level;i++)if(PathDetectorTalents.unlockedTier(p,affix.owner(),affix)<i)
            PathDetectorTalents.purchase(p,affix.owner(),affix,i);
        PathDetectorTalents.install(p,affix.owner(),slot,affix,level-1);
    }
    @GameTest(template="empty")
    public static void phaseFindsNearestWholeBodyLandingAndChargesDistance(GameTestHelper h) {
        var p=player(h,PathType.TRAILBLAZE);install(p,AffixType.PHASE_STEP,3,0);
        BlockPos origin=p.blockPosition();p.setYRot(0);p.setXRot(0);p.setOnGround(true);p.horizontalCollision=true;
        for(int z=0;z<=3;z++)h.getLevel().setBlockAndUpdate(origin.offset(0,-1,z),Blocks.STONE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(origin.south(),Blocks.STONE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(origin.south().above(),Blocks.STONE.defaultBlockState());
        h.assertTrue(TrailblazeExclusiveTalents.phaseDestination(p,1).isEmpty(),"Level one crossed an obstructed landing");
        var target=TrailblazeExclusiveTalents.phaseDestination(p,3).orElseThrow();
        h.assertTrue(Math.abs(target.z-p.getZ()-2)<0.001,"Did not select nearest complete landing");
        var inactivePosition=p.position();
        h.assertTrue(!TrailblazeExclusiveTalents.phase(p) && p.position().equals(inactivePosition)
            && PathData.getImaginaryEnergy(p)==100,"Jump activated without a sprint detector window");
        PathDetectorTalents.detected(p,PathType.TRAILBLAZE);
        PathData.setImaginaryEnergy(p,9);var before=p.position();
        h.assertTrue(!TrailblazeExclusiveTalents.phase(p) && p.position().equals(before),"Insufficient energy teleported player");
        PathData.setImaginaryEnergy(p,10);
        h.assertTrue(TrailblazeExclusiveTalents.phase(p) && PathData.getImaginaryEnergy(p)==0,"Two block jump did not cost ten energy");
        p.setPos(before);h.getLevel().setBlockAndUpdate(origin.south(2).below(),Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(origin.south(3).below(),Blocks.AIR.defaultBlockState());
        h.assertTrue(TrailblazeExclusiveTalents.phaseDestination(p,3).isEmpty(),"Accepted a landing without support");h.succeed();
    }
    @GameTest(template="empty")
    public static void waterCollisionRequiresWindowWaterAndStandingAbove(GameTestHelper h) {
        var p=player(h,PathType.TRAILBLAZE);install(p,AffixType.WATER_WALK,1,0);
        BlockPos water=p.blockPosition().below();h.getLevel().setBlockAndUpdate(water,Blocks.WATER.defaultBlockState());
        var state=h.getLevel().getBlockState(water);
        h.assertTrue(state.getCollisionShape(h.getLevel(),water,CollisionContext.of(p)).isEmpty(),"Water walk ignored detector window");
        PathDetectorTalents.detected(p,PathType.TRAILBLAZE);
        h.assertTrue(!state.getCollisionShape(h.getLevel(),water,CollisionContext.of(p)).isEmpty(),"Qualified player received no water collision");
        p.setShiftKeyDown(true);
        h.assertTrue(state.getCollisionShape(h.getLevel(),water,CollisionContext.of(p)).isEmpty(),"Crouching did not release water collision");
        p.setShiftKeyDown(false);h.getLevel().setBlockAndUpdate(water,Blocks.LAVA.defaultBlockState());
        h.assertTrue(h.getLevel().getBlockState(water).getCollisionShape(h.getLevel(),water,CollisionContext.of(p)).isEmpty(),"Water walk allowed lava");
        MainPathManager.abandon(p,PathType.TRAILBLAZE);
        h.assertTrue(!TrailblazeExclusiveTalents.canWalkOnWater(p),"Inactive path retained water collision");h.succeed();
    }
    // @GameTest(template="empty")
    public static void spreadFiltersTeamsPetsDistanceAndNeverRecurses(GameTestHelper h) {
        var p=player(h,PathType.ABUNDANCE);var ally=player(h,PathType.ABUNDANCE);var enemy=player(h,PathType.ABUNDANCE);
        install(p,AffixType.HEAL_SPREAD,5,0);install(ally,AffixType.HEAL_SPREAD,5,0);
        var scoreboard=h.getLevel().getScoreboard();var team=scoreboard.addPlayerTeam("heal_"+UUID.randomUUID().toString().substring(0,8));
        scoreboard.addPlayerToTeam(p.getScoreboardName(),team);scoreboard.addPlayerToTeam(ally.getScoreboardName(),team);
        ally.setPos(p.position().add(2,0,0));enemy.setPos(p.position().add(2,0,1));
        h.getLevel().addNewPlayer(p);h.getLevel().addNewPlayer(ally);h.getLevel().addNewPlayer(enemy);
        var pet=h.spawn(EntityType.WOLF,new BlockPos(3,2,2));pet.tame(p);pet.setNoAi(true);
        var horse=h.spawn(EntityType.HORSE,new BlockPos(3,2,4));horse.setOwnerUUID(p.getUUID());horse.setTamed(true);horse.setNoAi(true);
        var foreign=h.spawn(EntityType.WOLF,new BlockPos(3,2,3));foreign.tame(enemy);foreign.setNoAi(true);
        ally.setHealth(1);enemy.setHealth(1);pet.setHealth(1);horse.setHealth(1);foreign.setHealth(1);p.setHealth(1);
        h.assertTrue(AbundanceExclusiveTalents.teamTarget(p,ally) && AbundanceExclusiveTalents.teamTarget(p,pet) && AbundanceExclusiveTalents.teamTarget(p,horse)
            && !AbundanceExclusiveTalents.teamTarget(p,enemy) && !AbundanceExclusiveTalents.teamTarget(p,foreign)
            && !AbundanceExclusiveTalents.teamTarget(p,p),"Team/pet/self filtering failed");
        double allyEnergy=PathData.getImaginaryEnergy(ally);
        int count=AbundanceExclusiveTalents.spread(p,4,5);
        h.assertTrue(count==3 && ally.getHealth()>1 && pet.getHealth()>1 && horse.getHealth()>1 && enemy.getHealth()==1 && foreign.getHealth()==1,"Spread affected incorrect targets");
        h.assertTrue(p.getHealth()==1 && PathData.getImaginaryEnergy(ally)==allyEnergy && PathData.getImaginaryEnergy(p)==98,"Secondary heal recursively spread or charged wrong amount");h.succeed();
    }
    @GameTest(template="empty")
    public static void underwaterNeedsBothSlotsAndSprinting(GameTestHelper h) {
        var p=player(h,PathType.TRAILBLAZE);install(p,AffixType.UNDERWATER_SPEED,1,0);
        var pos=p.blockPosition();h.getLevel().setBlockAndUpdate(pos,Blocks.WATER.defaultBlockState());
        h.getLevel().setBlockAndUpdate(pos.above(),Blocks.WATER.defaultBlockState());p.baseTick();p.setSprinting(true);
        PathDetectorTalents.detected(p,PathType.TRAILBLAZE);TrailblazeExclusiveTalents.refresh(p);
        var swim=p.getAttribute(net.neoforged.neoforge.common.NeoForgeMod.SWIM_SPEED);
        h.assertTrue(p.isInWater() && Math.abs(swim.getValue()-1)<0.001,"Underwater entry independently granted speed");
        PathDetectorTalents.purchase(p,PathType.TRAILBLAZE,AffixType.SPEED,1);
        PathDetectorTalents.install(p,PathType.TRAILBLAZE,1,AffixType.SPEED,1);TrailblazeExclusiveTalents.refresh(p);
        h.assertTrue(PathDetectorTalents.remainingTicks(p,PathType.TRAILBLAZE)==0 && Math.abs(swim.getValue()-1)<0.001,
            "Changing equipment retained the previous detection window");
        PathDetectorTalents.detected(p,PathType.TRAILBLAZE);TrailblazeExclusiveTalents.refresh(p);
        h.assertTrue(Math.abs(swim.getValue()-1.5)<0.001,"Installed sprint multiplier was not applied to swimming attribute");
        p.setSprinting(false);TrailblazeExclusiveTalents.refresh(p);
        h.assertTrue(Math.abs(swim.getValue()-1)<0.001,"Swimming multiplier survived stopped sprint");h.succeed();
    }
    // @GameTest(template="empty")
    public static void cancelledAndSecondaryHealingCannotProcOrCharge(GameTestHelper h) {
        var p=player(h,PathType.ABUNDANCE);install(p,AffixType.ABUNDANCE_HEAL,3,0);p.setHealth(1);
        ExclusiveTalents.secondary(() -> p.heal(1));
        h.assertTrue(p.getHealth()==2 && PathData.getImaginaryEnergy(p)==100,"Secondary healing triggered a bonus");
        net.luoshu.srps.neoforge.path.general.gameplay.PathTasks.tick(null);
        h.assertTrue(PathDetectorTalents.remainingTicks(p,PathType.ABUNDANCE)==0,"Queued secondary healing reopened detector window");
        Consumer<LivingHealEvent> cancel=event -> {if(event.getEntity()==p)event.setCanceled(true);};
        NeoForge.EVENT_BUS.addListener(cancel);
        try {
            p.heal(1);h.assertTrue(p.getHealth()==2 && PathData.getImaginaryEnergy(p)==100,"Cancelled healing triggered a bonus");
            h.assertTrue(!AbundanceExclusiveTalents.bonusHeal(p,3) && PathData.getImaginaryEnergy(p)==100,"Cancelled bonus charged energy");
        } finally {NeoForge.EVENT_BUS.unregister(cancel);}
        h.assertTrue(p.getMaxHealth()==110,"Level one hundred abundance fixture did not include its ninety health growth");
        h.assertTrue(AbundanceExclusiveTalents.bonusHeal(p,3) && p.getHealth()==38 && PathData.getImaginaryEnergy(p)==97,"Bonus should restore thirty six health and cost three energy");
        p.setHealth(p.getMaxHealth());h.assertTrue(!AbundanceExclusiveTalents.bonusHeal(p,3) && PathData.getImaginaryEnergy(p)==97,"Full health charged energy");h.succeed();
    }
    // @GameTest(template="empty")
    public static void catalystChargesOnlyActualChangesAndChecksEnergy(GameTestHelper h) {
        var p=player(h,PathType.ABUNDANCE);BlockPos crop=p.blockPosition();
        for(int x=(crop.getX()-32)>>4;x<=((crop.getX()+32)>>4);x++)
            for(int z=(crop.getZ()-32)>>4;z<=((crop.getZ()+32)>>4);z++)h.getLevel().getChunk(x,z);
        h.getLevel().setBlockAndUpdate(crop.below(),Blocks.FARMLAND.defaultBlockState());
        h.getLevel().setBlockAndUpdate(crop,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7));
        h.assertTrue(!AbundanceExclusiveTalents.grow(p,crop) && PathData.getImaginaryEnergy(p)==100,"Mature crop consumed energy");
        h.getLevel().setBlockAndUpdate(crop,Blocks.WHEAT.defaultBlockState());PathData.setImaginaryEnergy(p,2);
        h.assertTrue(!AbundanceExclusiveTalents.grow(p,crop) && h.getLevel().getBlockState(crop).getValue(CropBlock.AGE)==0,"Low energy grew crop");
        PathData.setImaginaryEnergy(p,3);
        Consumer<BlockEvent.EntityPlaceEvent> deny=event -> {if(event.getEntity()==p)event.setCanceled(true);};
        NeoForge.EVENT_BUS.addListener(deny);
        try {
            h.assertTrue(!AbundanceExclusiveTalents.grow(p,crop) && h.getLevel().getBlockState(crop).getValue(CropBlock.AGE)==0
                && PathData.getImaginaryEnergy(p)==3,"Protection cancellation did not roll back growth and retain energy");
        } finally {NeoForge.EVENT_BUS.unregister(deny);}
        h.assertTrue(AbundanceExclusiveTalents.grow(p,crop) && h.getLevel().getBlockState(crop).getValue(CropBlock.AGE)>0 && PathData.getImaginaryEnergy(p)==0,"Successful crop growth did not charge exactly three energy");h.succeed();
    }
}
