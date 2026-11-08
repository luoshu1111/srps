package net.luoshu.srps.neoforge.path.general.talent;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import java.util.*;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;

// 生效期间按秒结算装备和饱食度恢复，治疗强化只放大已有治疗。
@EventBusSubscriber(modid="srps")
public final class PathTalentEffects {
    private PathTalentEffects() {}
    @SubscribeEvent(priority=EventPriority.LOW) public static void heal(LivingHealEvent event) {
        if(event.getEntity() instanceof ServerPlayer player && event.getAmount()>0)
            event.setAmount((float)(event.getAmount()*PathDetectorTalents.activeMultiplier(player,AffixType.HEALING)));
    }
    public static void pulse(ServerPlayer player) {
        var runtime=player.getData(SrpsPathData.TALENT_RUNTIME);long now=PathRewards.time(player);
        var pulses=new EnumMap<PathType,Long>(PathType.class);pulses.putAll(runtime.nextPulse());
        var food=new EnumMap<PathType,Double>(PathType.class);food.putAll(runtime.foodRemainders());
        var repairs=new HashMap<>(runtime.repairs());boolean changed=false;
        for(var path:PathTalentRules.SUPPORTED_PATHS) {
            if(!PathDetectorTalents.eligible(player,path) || !PathDetectorTalents.hasInstalled(player,path)
                || PathTalentRules.configurableAffixes(path).stream().noneMatch(a -> PathDetectorTalents.activeTier(player,path,a)>=0))continue;
            if(!pulses.containsKey(path)) {pulses.put(path,now+20);changed=true;continue;}
            if(pulses.get(path)>now)continue;
            changed=true;pulses.put(path,now+20);
            int tier=PathDetectorTalents.activeTier(player,path,AffixType.FOOD);
            if(tier>=0) {
                if(player.getFoodData().getFoodLevel()<20) {
                    double total=food.getOrDefault(path,0.0)+AffixType.FOOD.value(tier);int whole=(int)Math.floor(total+1e-9);
                    player.getFoodData().setFoodLevel(Math.min(20,player.getFoodData().getFoodLevel()+whole));
                    food.put(path,player.getFoodData().getFoodLevel()==20?0:total-whole);
                } else food.remove(path);
            }
            int armor=PathDetectorTalents.activeTier(player,path,AffixType.ARMOR_REPAIR);
            if(armor>=0)for(var equipment:List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET)) {
                var stack=player.getItemBySlot(equipment);
                repair(stack,path,"armor/"+equipment.getName(),armor,stack.getItem() instanceof ArmorItem,repairs);
            }
            int weapon=PathDetectorTalents.activeTier(player,path,AffixType.WEAPON_REPAIR);
            int shield=PathDetectorTalents.activeTier(player,path,AffixType.SHIELD_REPAIR);
            for(var equipment:List.of(EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND)) {
                var stack=player.getItemBySlot(equipment);
                if(weapon>=0)repair(stack,path,"weapon/"+equipment.getName(),weapon,isWeapon(stack),repairs);
                if(shield>=0)repair(stack,path,"shield/"+equipment.getName(),shield,stack.canPerformAction(ItemAbilities.SHIELD_BLOCK),repairs);
            }
        }
        if(changed)player.setData(SrpsPathData.TALENT_RUNTIME,new PathTalentRuntime(runtime.sprintUntil(),runtime.defenseUntil(),runtime.blockedDamage(),pulses,food,repairs,runtime.untils()));
    }
    private static boolean isWeapon(ItemStack stack) {
        var item=stack.getItem();
        return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || item instanceof SwordItem || item instanceof AxeItem
            || item instanceof ProjectileWeaponItem || item instanceof TridentItem || item instanceof MaceItem;
    }
    private static void repair(ItemStack stack,PathType path,String equipment,int tier,boolean matching,Map<String,PathTalentRuntime.RepairFraction> fractions) {
        String key=path.getSerializedName()+"/"+equipment;
        if(!matching || !stack.isDamageableItem() || !stack.isDamaged()) {fractions.remove(key);return;}
        var previous=fractions.get(key);double remainder=previous!=null && previous.item()==stack?previous.amount():0;
        double total=remainder+stack.getMaxDamage()*(tier+1)/100.0;int whole=(int)Math.floor(total+1e-9);
        stack.setDamageValue(Math.max(0,stack.getDamageValue()-whole));
        if(!stack.isDamaged())fractions.remove(key);
        else fractions.put(key,new PathTalentRuntime.RepairFraction(stack,total-whole));
    }
}
