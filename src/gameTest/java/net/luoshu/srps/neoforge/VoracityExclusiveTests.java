package net.luoshu.srps.neoforge;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.luoshu.srps.neoforge.initial.SrpsDevourData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.progression.MainPathManager;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.luoshu.srps.neoforge.path.voracity.VoracityExclusiveTalents;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.*;

// 验证服务端吞食计时、中断、容器拒绝和护盾上限。
// @GameTestHolder(SrpsNeoForge.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VoracityExclusiveTests {
    private static ServerPlayer player(GameTestHelper h,AffixType a,int tier) {
        var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"DevourTest"));h.getLevel().addNewPlayer(p);
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);PathRewards.unlock(p,PathType.VORACITY);PathData.setLevel(p,PathType.VORACITY,40);PathData.setPathExp(p,PathType.VORACITY,10000);MainPathManager.select(p,PathType.VORACITY);
        PathData.setMaxImaginaryEnergy(p,100);PathData.setImaginaryEnergy(p,100);
        for(int i=0;i<=tier;i++)PathDetectorTalents.purchase(p,PathType.VORACITY,a,i);PathDetectorTalents.install(p,PathType.VORACITY,0,a,tier);return p;
    }
    private static void tick(ServerPlayer p) {VoracityExclusiveTalents.tick(new PlayerTickEvent.Post(p));}
    @GameTest(template="empty")
    public static void devourContainersAndShieldCap(GameTestHelper h) {
        var p=player(h,AffixType.DEVOUR_ITEM,2);
        h.assertTrue(!VoracityExclusiveTalents.edible(new ItemStack(Items.SHULKER_BOX),p) && !VoracityExclusiveTalents.edible(new ItemStack(Items.CHEST),p),"Container block was edible");
        var apple=new ItemStack(Items.APPLE);apple.set(DataComponents.CONTAINER,ItemContainerContents.EMPTY);
        h.assertTrue(!VoracityExclusiveTalents.edible(apple,p),"Empty internal container component was edible");
        h.assertTrue(VoracityExclusiveTalents.edible(new ItemStack(Items.IRON_SWORD),p) && VoracityExclusiveTalents.edible(new ItemStack(Items.APPLE),p),"Allowed food or weapon rejected");
        p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_ABSORPTION).setBaseValue(0);
        p.setAbsorptionAmount(0);VoracityExclusiveTalents.shield(p,1);
        h.assertTrue(p.getAbsorptionAmount()==1,"Devour shield failed with default zero absorption capacity");
        VoracityExclusiveTalents.shield(p,100);
        h.assertTrue(Math.abs(p.getAbsorptionAmount()-p.getMaxHealth()*.2f)<.001f,"Devour shield exceeded total cap");
        h.assertTrue(VoracityExclusiveTalents.entityTicks(1)==120 && VoracityExclusiveTalents.entityTicks(10)==20
            && VoracityExclusiveTalents.entityRange(1)==1 && VoracityExclusiveTalents.entityRange(10)==5,"Entity devour level mapping changed");
        h.assertTrue(VoracityExclusiveTalents.blockSpeed(1)==1 && VoracityExclusiveTalents.blockSpeed(10)==5,"Block devour speed endpoints changed");h.succeed();
    }
    @GameTest(template="empty")
    public static void devourItemRequiresHoldAndConsumesOnce(GameTestHelper h) {
        var p=player(h,AffixType.DEVOUR_ITEM,2);p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.IRON_SWORD));
        tick(p);h.assertTrue(p.getData(SrpsDevourData.ACTIVITY)==0,"Devour started without held input");
        VoracityExclusiveTalents.hold(p,true);for(int i=0;i<30;i++)tick(p);
        h.assertTrue(!p.getOffhandItem().isEmpty(),"Nonfood devour skipped five-second charge");
        VoracityExclusiveTalents.hold(p,false);tick(p);h.assertTrue(VoracityExclusiveTalents.progress(p)==0,"Release did not cancel progress");
        VoracityExclusiveTalents.hold(p,true);for(int i=0;i<100;i++)tick(p);
        h.assertTrue(p.getOffhandItem().isEmpty() && p.hasEffect(net.minecraft.world.effect.MobEffects.DAMAGE_BOOST),"Completed weapon devour missing effect/consumption");
        h.assertTrue(PathData.getImaginaryEnergy(p)==98 && PathDetectorTalents.remainingTicks(p,PathType.VORACITY)>0,"Devour energy or eating detection missing");h.succeed();
    }
    @GameTest(template="empty")
    public static void insufficientEnergyAndSwitchingItemsCancel(GameTestHelper h) {
        var p=player(h,AffixType.DEVOUR_ITEM,0);p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.IRON_SWORD));
        PathData.setImaginaryEnergy(p,1);VoracityExclusiveTalents.hold(p,true);for(int i=0;i<110;i++)tick(p);
        h.assertTrue(!p.getOffhandItem().isEmpty() && VoracityExclusiveTalents.progress(p)==0,"Insufficient energy consumed an item");
        PathData.setImaginaryEnergy(p,10);for(int i=0;i<50;i++)tick(p);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.STICK));tick(p);
        h.assertTrue(!p.getOffhandItem().isEmpty() && p.getData(SrpsDevourData.ACTIVITY)==0,"Mainhand switch did not cancel meal");h.succeed();
    }
}
