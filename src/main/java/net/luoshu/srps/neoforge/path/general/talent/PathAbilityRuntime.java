package net.luoshu.srps.neoforge.path.general.talent;

import java.util.HashMap;
import java.util.Map;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

// 独立记录技能分支触发窗口，实际伤害事件只激活匹配的分支。
@EventBusSubscriber(modid="srps")
public record PathAbilityRuntime(Map<String,Long> untils) {
    public static final PathAbilityRuntime EMPTY=new PathAbilityRuntime(Map.of());
    public PathAbilityRuntime {untils=Map.copyOf(untils);}
    private static String key(PathType path,int slot) {return path.getSerializedName()+"/"+slot;}
    public long until(PathType path,int slot) {return untils.getOrDefault(key(path,slot),0L);}
    public PathAbilityRuntime without(PathType path) {
        var copy=new HashMap<>(untils);copy.keySet().removeIf(k -> k.startsWith(path.getSerializedName()+"/"));
        return copy.size()==untils.size()?this:new PathAbilityRuntime(copy);
    }
    public static void trigger(ServerPlayer player,PathAbilityRule.Trigger trigger) {
        trigger(player,null,trigger);
    }
    public static void trigger(ServerPlayer player,PathType source,PathAbilityRule.Trigger trigger) {
        trigger(player,source,trigger,null,0);
    }
    public static void trigger(ServerPlayer player,PathType source,PathAbilityRule.Trigger trigger,net.minecraft.world.entity.LivingEntity other,double actual) {
        if(ExclusiveTalents.isSecondary())return;
        PathAbilityExecutor.signal(player,source,trigger,other,actual);
        var before=player.getData(SrpsPathData.ABILITY_RUNTIME);var copy=new HashMap<>(before.untils);
        for(var path:PathTalentRules.SUPPORTED_PATHS) {
            if(source!=null && source!=path)continue;
            if(!PathDetectorTalents.eligible(player,path))continue;
            if(PathAbilityCircuits.managed(player,path))continue;
            for(int i=0;i<PathTalentRules.slotCount(net.luoshu.srps.neoforge.path.general.data.PathData.getLevel(player,path));i++) {
                var slot=PathDetectorTalents.slot(player,path,i);
                if(!slot.isEmpty() && !slot.rule().equals(PathAbilityRule.DEFAULT) && slot.rule().trigger()==trigger && slot.rule().matches(player)
                    && PathDetectorTalents.installedTier(player,path,slot.affix())>=0)
                    copy.put(key(path,i),PathRewards.time(player)+PathTalentDurationUpgrades.seconds(player,path)*20L);
            }
        }
        if(!copy.equals(before.untils))player.setData(SrpsPathData.ABILITY_RUNTIME,new PathAbilityRuntime(copy));
    }
    @SubscribeEvent public static void damaged(LivingDamageEvent.Post event) {
        if(!(event.getNewDamage()>0) || !Float.isFinite(event.getNewDamage()) || ExclusiveTalents.isSecondary())return;
        if(event.getEntity() instanceof ServerPlayer player)trigger(player,null,PathAbilityRule.Trigger.HURT,
            event.getSource().getEntity() instanceof net.minecraft.world.entity.LivingEntity other?other:null,event.getNewDamage());
        if(event.getSource().getEntity() instanceof ServerPlayer player && player!=event.getEntity())trigger(player,null,PathAbilityRule.Trigger.HIT,event.getEntity(),event.getNewDamage());
    }
}
