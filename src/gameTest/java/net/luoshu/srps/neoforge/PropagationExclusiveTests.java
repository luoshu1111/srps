package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.initial.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.luoshu.srps.neoforge.path.propagation.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

// 验证遗传池、亲代合并、永久被动及卵存档孵化。
// @GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PropagationExclusiveTests {
    private static ServerPlayer player(GameTestHelper h) {
        var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"GenesTest"));h.getLevel().addNewPlayer(p);
        PathRewards.unlock(p,PathType.PROPAGATION);PathData.setLevel(p,PathType.PROPAGATION,100);PathData.setPathExp(p,PathType.PROPAGATION,10000);MainPathManager.select(p,PathType.PROPAGATION);
        PathData.setMaxImaginaryEnergy(p,100);PathData.setImaginaryEnergy(p,100);return p;
    }
    private static void install(ServerPlayer p,AffixType a,int tier,int slot) {
        for(int i=PathDetectorTalents.unlockedTier(p,PathType.PROPAGATION,a)+1;i<=tier;i++)PathDetectorTalents.purchase(p,PathType.PROPAGATION,a,i);
        PathDetectorTalents.install(p,PathType.PROPAGATION,slot,a,tier);
    }
    @GameTest(template="empty")
    public static void inheritanceFiltersPoolAndPreservesHighestParents(GameTestHelper h) {
        var first=h.spawn(EntityType.COW,new BlockPos(2,2,2));var second=h.spawn(EntityType.COW,new BlockPos(3,2,2));
        PropagationExclusiveTalents.apply(first,new InheritedGenes(Map.of(AffixType.SPEED,1,AffixType.DAMAGE,1)));
        PropagationExclusiveTalents.apply(second,new InheritedGenes(Map.of(AffixType.SPEED,2,AffixType.HEALING,2)));
        var selected=PropagationExclusiveTalents.choose(first,second,null);
        h.assertTrue(selected.tiers().size()==2 && (!selected.tiers().containsKey(AffixType.SPEED) || selected.tier(AffixType.SPEED)==2),"Parent union or cap changed");
        var p=player(h);install(p,AffixType.INHERITANCE,2,0);install(p,AffixType.HEALING,2,1);install(p,AffixType.FOOD,2,2);
        selected=PropagationExclusiveTalents.choose(first,second,p);
        h.assertTrue(selected.tiers().size()<=3 && selected.tiers().keySet().stream().allMatch(InheritedGenes.POOL::contains),"Non-entity affix entered inheritance pool");
        var nbt=InheritedGenes.CODEC.encodeStart(NbtOps.INSTANCE,selected).getOrThrow();
        h.assertTrue(InheritedGenes.CODEC.parse(NbtOps.INSTANCE,nbt).getOrThrow().equals(selected),"Inherited tiers did not persist");h.succeed();
    }
    @GameTest(template="empty")
    public static void inheritedPassivesPersistWithoutPlayerAndHealCooldown(GameTestHelper h) {
        var cow=h.spawn(EntityType.COW,new BlockPos(2,2,2));double speed=cow.getAttributeValue(Attributes.MOVEMENT_SPEED);
        PropagationExclusiveTalents.apply(cow,new InheritedGenes(Map.of(AffixType.SPEED,2,AffixType.HEALING,2,AffixType.DEFENSE,1)));
        h.assertTrue(Math.abs(cow.getAttributeValue(Attributes.MOVEMENT_SPEED)-speed*2)<.00001,"Inherited speed did not apply");
        cow.setHealth(1);cow.heal(1);h.assertTrue(cow.getHealth()==3,"Inherited healing did not amplify");cow.heal(1);h.assertTrue(cow.getHealth()==4,"Healing cooldown missing");
        var saved=new CompoundTag();cow.saveWithoutId(saved);var restored=EntityType.COW.create(h.getLevel());restored.load(saved);
        h.assertTrue(PropagationExclusiveTalents.genes(restored).equals(PropagationExclusiveTalents.genes(cow)),"Entity NBT lost genes");
        h.getLevel().addFreshEntity(restored);
        h.assertTrue(Math.abs(restored.getAttributeValue(Attributes.MOVEMENT_SPEED)-speed*2)<.00001,"Reload did not refresh inherited speed");h.succeed();
    }
    @GameTest(template="empty")
    public static void eggSaveSurvivesMotherAndSpawnsRealBabyTwins(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(2,2,2));var store=EggInheritanceStore.get(h.getLevel());
        var selected=new InheritedGenes(Map.of(AffixType.SPEED,2));store.put(pos,selected,true);
        var saved=store.save(new CompoundTag(),h.getLevel().registryAccess());
        var restored=EggInheritanceStore.load(saved,h.getLevel().registryAccess());
        h.assertTrue(restored.get(pos).genes().equals(selected) && restored.get(pos).extra(),"Egg store did not preserve brood");
        var baby=EntityType.TURTLE.create(h.getLevel());baby.setBaby(true);baby.moveTo(pos.getX(),pos.getY(),pos.getZ());
        h.assertTrue(PropagationExclusiveTalents.hatch(h.getLevel(),pos,baby),"Hatch failed");
        h.assertTrue(baby.isBaby() && PropagationExclusiveTalents.genes(baby).equals(selected) && !store.get(pos).extra(),"Egg genetics or twin one-shot failed");
        store.remove(pos);h.succeed();
    }
    @GameTest(template="empty")
    public static void actualFrogspawnAndTurtleEggHatchingRetainGenes(GameTestHelper h) {
        var level=h.getLevel();var frogPos=h.absolutePos(new BlockPos(2,3,2));var turtlePos=h.absolutePos(new BlockPos(5,3,5));
        var genes=new InheritedGenes(Map.of(AffixType.SPEED,1));var store=EggInheritanceStore.get(level);
        level.setBlock(frogPos.below(),net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(),3);
        level.setBlock(frogPos,net.minecraft.world.level.block.Blocks.FROGSPAWN.defaultBlockState(),3);store.put(frogPos,genes,true);
        level.getBlockState(frogPos).tick(level,frogPos,net.minecraft.util.RandomSource.create(17));
        var tadpoles=level.getEntitiesOfClass(net.minecraft.world.entity.animal.frog.Tadpole.class,new net.minecraft.world.phys.AABB(frogPos).inflate(2));
        h.assertTrue(tadpoles.size()>=3 && tadpoles.stream().allMatch(t -> PropagationExclusiveTalents.genes(t).equals(genes)),"Actual frogspawn did not inherit or add one real tadpole");
        h.assertTrue(store.get(frogPos)==null,"Hatched frogspawn retained stale position record");
        level.setBlock(turtlePos.below(),net.minecraft.world.level.block.Blocks.SAND.defaultBlockState(),3);
        var state=net.minecraft.world.level.block.Blocks.TURTLE_EGG.defaultBlockState().setValue(net.minecraft.world.level.block.TurtleEggBlock.HATCH,2).setValue(net.minecraft.world.level.block.TurtleEggBlock.EGGS,2);
        level.setBlock(turtlePos,state,3);store.put(turtlePos,genes,true);var random=net.minecraft.util.RandomSource.create(17);
        for(int i=0;i<10000 && level.getBlockState(turtlePos).is(net.minecraft.world.level.block.Blocks.TURTLE_EGG);i++)state.randomTick(level,turtlePos,random);
        var turtles=level.getEntitiesOfClass(net.minecraft.world.entity.animal.Turtle.class,new net.minecraft.world.phys.AABB(turtlePos).inflate(2));
        h.assertTrue(turtles.size()==3 && turtles.stream().allMatch(t -> t.isBaby() && PropagationExclusiveTalents.genes(t).equals(genes)),"Actual turtle eggs lost baby status, genetics or one-shot twins");
        h.assertTrue(store.get(turtlePos)==null,"Hatched turtle egg retained stale record");h.succeed();
    }

}
