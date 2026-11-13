package net.luoshu.srps.neoforge;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.luoshu.srps.neoforge.registry.SrpsPathData;
import net.luoshu.srps.neoforge.system.path.abundance.ErosionState;
import net.luoshu.srps.neoforge.system.path.abundance.MobErosion;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

// 验证 Jade 可选加载、真实插件发现及观察其他玩家和生物时的服务端阶段与颜色。
@GameTestHolder("srps_jade")
@PrefixGameTestTemplate(false)
public final class JadeErosionGameTests {
    @GameTest(template="empty",timeoutTicks=30) public static void optionalPluginAndStages(GameTestHelper helper) {
        var cow=helper.spawn(EntityType.COW,2,2,2);cow.setNoAi(true);
        if(Boolean.getBoolean("srps.testWithoutJade")) {
            helper.assertTrue(!ModList.get().isLoaded("jade"),"Jade is absent from the actual server runtime");
            MobErosion.replace(cow,80);helper.assertTrue(MobErosion.stage(MobErosion.points(cow))==3,"Erosion still works without Jade");
            helper.succeed();return;
        }
        helper.assertTrue(ModList.get().isLoaded("jade"),"Jade is loaded for the compatibility test");
        var observer=new FakePlayer(helper.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"JadeObserver"));
        var player=new FakePlayer(helper.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"JadeTarget"));
        double[] mobPoints={0,.01,19.99,20,79.99,80,99.99,100,0};
        double[] playerPoints={0,.01,349.99,350,649.99,650,999.99,1000,0};
        int[] stages={0,1,1,2,2,3,3,4,0};
        for(int index=0;index<stages.length;index++) {
            MobErosion.replace(cow,mobPoints[index]);Installed.checkTooltip(helper,observer,cow,stages[index]);
            player.setData(SrpsPathData.EROSION,new ErosionState(playerPoints[index],0,playerPoints[index]==1000));
            Installed.checkTooltip(helper,observer,player,stages[index]);
        }
        player.setData(SrpsPathData.EROSION,new ErosionState(1,0,true));Installed.checkTooltip(helper,observer,player,4);
        helper.succeed();
    }
    private static final class Installed {
        private static void checkTooltip(GameTestHelper helper,FakePlayer observer,LivingEntity target,int expected) {
            var providers=snownee.jade.impl.WailaCommonRegistration.instance().getEntityNBTProviders(target);
            var provider=providers.stream().filter(candidate -> candidate.getUid().equals(ResourceLocation.parse("srps:erosion"))).findFirst().orElseThrow();
            var data=new CompoundTag();
            var accessor=new snownee.jade.impl.EntityAccessorImpl.Builder().level(helper.getLevel()).player(observer)
                .entity(() -> target).hit(() -> new net.minecraft.world.phys.EntityHitResult(target)).serverData(data).serverConnected(true).build();
            provider.appendServerData(data,accessor);
            helper.assertTrue(data.getInt("srps:erosion_stage")==expected,"Server sends the viewed entity's stage rather than the observer's state");
            var received=new snownee.jade.impl.EntityAccessorImpl.Builder().from(accessor).serverData(data).build();
            List<Component> lines=new ArrayList<>();
            var tooltip=(snownee.jade.api.ITooltip)java.lang.reflect.Proxy.newProxyInstance(JadeErosionGameTests.class.getClassLoader(),new Class<?>[]{snownee.jade.api.ITooltip.class},
                (proxy,method,args) -> {if(method.getName().equals("add") && args[0] instanceof Component line) {lines.add(line);return null;}throw new AssertionError(method.getName());});
            ((snownee.jade.api.IEntityComponentProvider)provider).appendTooltip(tooltip,received,null);
            helper.assertTrue(lines.size()==(expected==0?0:1),"Healthy targets have no illness row; affected targets have exactly one");
            if(expected==0)return;
            var label=(TranslatableContents)lines.getFirst().getContents();
            var name=(Component)label.getArgs()[0];
            helper.assertTrue(label.getKey().equals("srps.erosion.status") && ((TranslatableContents)name.getContents()).getKey().equals("srps.erosion.stage."+expected),"Tooltip uses the localized stage name");
            int[] colors={0,0x55FF55,0xFFFF55,0xFF9900,0xFF5555};
            helper.assertTrue(name.getStyle().getColor().getValue()==colors[expected],"Stage colors are green, yellow, orange and red");
        }
    }
}
