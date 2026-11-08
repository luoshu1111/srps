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
    private record RepairTarget(ItemStack stack,String key,double rate) {}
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
        var budget=player.getData(SrpsPathData.CIRCUIT_STATE);
        for(var path:PathTalentRules.SUPPORTED_PATHS) {
            if(!PathDetectorTalents.eligible(player,path) || !PathDetectorTalents.hasInstalled(player,path)
                || PathTalentRules.configurableAffixes(path).stream().noneMatch(a -> PathDetectorTalents.activeTier(player,path,a)>=0))continue;
            if(!pulses.containsKey(path)) {pulses.put(path,now+20);changed=true;continue;}
            if(pulses.get(path)>now)continue;
            changed=true;pulses.put(path,now+20);
            int tier=PathDetectorTalents.activeTier(player,path,AffixType.FOOD);
            if(tier>=0) {
                if(player.getFoodData().getFoodLevel()<20) {
                    double total=food.getOrDefault(path,0.0)+AffixType.FOOD.value(tier)*PathDetectorTalents.activeStrength(player,path,AffixType.FOOD);
                    int whole=Math.min(20-player.getFoodData().getFoodLevel(),Math.min((int)Math.floor(total+1e-9),(int)budget.foodAllowance(now)));
                    if(whole>0 && ExclusiveTalents.spend(player,whole*2)) {player.getFoodData().setFoodLevel(player.getFoodData().getFoodLevel()+whole);budget.feed(now,whole);total-=whole;}
                    food.put(path,player.getFoodData().getFoodLevel()==20?0:Math.min(1,total));
                } else food.remove(path);
            }
            var targets=new ArrayList<RepairTarget>();
            for(var equipment:List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET,EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND)) {
                var stack=player.getItemBySlot(equipment);boolean hand=equipment==EquipmentSlot.MAINHAND || equipment==EquipmentSlot.OFFHAND;double rate=0;
                for(var affix:List.of(AffixType.ARMOR_REPAIR,AffixType.WEAPON_REPAIR,AffixType.SHIELD_REPAIR)) {
                    int rank=PathDetectorTalents.activeTier(player,path,affix);
                    boolean matching=affix==AffixType.ARMOR_REPAIR?!hand && stack.getItem() instanceof ArmorItem:hand && (affix==AffixType.WEAPON_REPAIR?isWeapon(stack):stack.canPerformAction(ItemAbilities.SHIELD_BLOCK));
                    if(rank>=0 && matching)rate=Math.max(rate,PathTalentRules.repairRate(stack.getMaxDamage(),affix.value(rank),PathDetectorTalents.activeStrength(player,path,affix)));
                }
                String key=path.getSerializedName()+"/equipment/"+equipment.getName();
                if(!stack.isDamageableItem() || !stack.isDamaged() || rate<=0) {repairs.remove(key);continue;}
                targets.add(new RepairTarget(stack,key,rate));
            }
            targets.sort(Comparator.comparingDouble((RepairTarget target) -> (double)target.stack().getDamageValue()/target.stack().getMaxDamage()).reversed());
            int remaining=Math.min(1,(int)budget.repairAllowance(now));
            for(var target:targets) {
                var stack=target.stack();var previous=repairs.get(target.key());
                double total=(previous!=null && previous.item()==stack?previous.amount():0)+target.rate();
                int whole=Math.min(remaining,Math.min(stack.getDamageValue(),(int)Math.floor(total+1e-9)));
                if(whole>0 && ExclusiveTalents.spend(player,whole*2)) {budget.repaired(now,whole);remaining-=whole;stack.setDamageValue(stack.getDamageValue()-whole);total-=whole;}
                if(!stack.isDamaged())repairs.remove(target.key());else repairs.put(target.key(),new PathTalentRuntime.RepairFraction(stack,Math.min(1,total)));
            }
        }
        if(changed)player.setData(SrpsPathData.TALENT_RUNTIME,new PathTalentRuntime(runtime.sprintUntil(),runtime.defenseUntil(),runtime.blockedDamage(),pulses,food,repairs,runtime.untils()));
    }
    private static boolean isWeapon(ItemStack stack) {
        var item=stack.getItem();
        return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || item instanceof SwordItem || item instanceof AxeItem
            || item instanceof ProjectileWeaponItem || item instanceof TridentItem || item instanceof MaceItem;
    }
}
