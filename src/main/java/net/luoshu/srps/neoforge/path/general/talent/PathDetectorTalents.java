package net.luoshu.srps.neoforge.path.general.talent;

import net.luoshu.srps.neoforge.initial.SrpsPathData;

import java.util.*;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.progression.PathGrowth;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.initial.SrpsAttributes;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

// 校验逐词条购买和连线配置，按检测状态刷新独立属性来源。
@EventBusSubscriber(modid="srps")
public final class PathDetectorTalents {
    public static final int DURATION_TICKS=200;
    private PathDetectorTalents() {}
    public static int unlockedTier(Player player,PathType path,AffixType affix) {
        return player.getData(SrpsPathData.TALENTS).entry(path).unlockedAffixes().getOrDefault(affix,PathTalentRules.isSpecialty(path,affix)?0:-1);
    }
    public static PathTalentLoadout.Slot slot(Player player,PathType path,int index) {
        return player.getData(SrpsPathData.TALENTS).entry(path).connections().get(index);
    }
    public static boolean eligible(ServerPlayer player,PathType path) {
        return PathTalentRules.supported(path) && player.isAlive() && !player.isSpectator() && PathData.getLevel(player,path)>=20
            && PathGrowth.isActive(PathData.get(player),path);
    }
    private static void validate(ServerPlayer player,PathType path) {
        if(player.getServer()==null || !player.getServer().isSameThread())throw new IllegalArgumentException("请在服务端操作");
        if(!PathTalentRules.supported(path))throw new IllegalArgumentException("此命途的检测词条尚未开放");
        if(!player.isAlive() || player.isSpectator())throw new IllegalArgumentException("当前无法配置词条");
        if(!PathData.get(player).selection().unlocked().contains(path) || PathData.getLevel(player,path)<20)
            throw new IllegalArgumentException("达到20级后开放检测节点");
    }
    public static void purchase(ServerPlayer player,PathType path,int tier) {purchase(player,path,PathTalentRules.baseAffix(path),tier);}
    public static void purchase(ServerPlayer player,PathType path,AffixType affix,int tier) {
        validate(player,path);Objects.requireNonNull(affix);
        if(affix.exclusive() && affix.owner()!=path)throw new IllegalArgumentException("此专有词条不属于当前命途");
        if(PathData.getLevel(player,path)<PathTalentRules.requiredLevel(path,affix))throw new IllegalArgumentException("达到"+PathTalentRules.requiredLevel(path,affix)+"级后开放词条库");
        if(tier<0 || tier>PathTalentRules.maxTier(path,affix))throw new IllegalArgumentException("词条档位无效");
        int owned=unlockedTier(player,path,affix);
        if(tier<=owned)throw new IllegalArgumentException("此档位已解锁，无需重复购买");
        if(tier!=owned+1)throw new IllegalArgumentException("请先解锁上一档");
        int cost=PathTalentRules.price(path,affix,tier);double points=PathData.getPathExp(player,path);
        if(points<cost)throw new IllegalArgumentException("命途点数不足：需要"+cost+"点，当前"+points+"点");
        var loadout=player.getData(SrpsPathData.TALENTS);
        var updated=loadout.with(path,loadout.entry(path).withUnlocked(affix,tier));
        PathData.setPathExp(player,path,points-cost);player.setData(SrpsPathData.TALENTS,updated);
    }
    public static int bulkPrice(Player player,PathType path,AffixType affix,int tier) {
        if(tier<0 || tier>PathTalentRules.maxTier(path,affix))throw new IllegalArgumentException("词条档位无效");
        int total=0;for(int i=unlockedTier(player,path,affix)+1;i<=tier;i++)total+=PathTalentRules.price(path,affix,i);return total;
    }
    public static void validateBulk(ServerPlayer player,PathType path,AffixType affix,int tier) {
        validate(player,path);
        if(affix.exclusive() && affix.owner()!=path)throw new IllegalArgumentException("此专有词条不属于当前命途");
        if(PathData.getLevel(player,path)<PathTalentRules.requiredLevel(path,affix))throw new IllegalArgumentException("词条库等级不足");
        int cost=bulkPrice(player,path,affix,tier);
        if(tier<=unlockedTier(player,path,affix))throw new IllegalArgumentException("此档位已解锁");
        if(!Double.isFinite(PathData.getPathExp(player,path)) || PathData.getPathExp(player,path)<cost)throw new IllegalArgumentException("命途点数不足：累计需要"+cost+"点");
    }
    public static void purchaseBulk(ServerPlayer player,PathType path,AffixType affix,int tier) {
        validateBulk(player,path,affix,tier);int cost=bulkPrice(player,path,affix,tier);
        var loadout=player.getData(SrpsPathData.TALENTS);var updated=loadout.with(path,loadout.entry(path).withUnlocked(affix,tier));
        PathData.setPathExp(player,path,PathData.getPathExp(player,path)-cost);player.setData(SrpsPathData.TALENTS,updated);
    }
    public static void install(ServerPlayer player,PathType path,int index,int tier) {
        if(tier<0)uninstall(player,path,index);else install(player,path,index,PathTalentRules.baseAffix(path),tier);
    }
    public static void install(ServerPlayer player,PathType path,int index,AffixType affix,int tier) {
        validateSlot(player,path,index);
        install(player,path,index,affix,tier,slot(player,path,index).rule());
    }
    public static void install(ServerPlayer player,PathType path,int index,AffixType affix,int tier,PathAbilityRule rule) {
        validate(player,path);validateSlot(player,path,index);Objects.requireNonNull(affix);
        Objects.requireNonNull(rule);
        if(!PathAbilityCircuits.managed(player,path) || !PathAbilityCircuits.composable(affix))rule.validate(affix);
        if(affix.exclusive() && affix.owner()!=path)throw new IllegalArgumentException("此专有词条不属于当前命途");
        if(PathData.getLevel(player,path)<PathTalentRules.requiredLevel(path,affix))throw new IllegalArgumentException("达到"+PathTalentRules.requiredLevel(path,affix)+"级后才能连接词条");
        if(tier<0 || tier>PathTalentRules.maxTier(path,affix) || tier>unlockedTier(player,path,affix))throw new IllegalArgumentException("请先解锁此词条档位");
        var loadout=player.getData(SrpsPathData.TALENTS);var entry=loadout.entry(path);
        for(int i=0;i<5;i++)if(!PathAbilityCircuits.managed(player,path) && i!=index && !entry.connections().get(i).isEmpty() && entry.connections().get(i).affix()==affix)
            throw new IllegalArgumentException("同一种词条只能连接一份，请先断开原接口");
        var graph=PathAbilityCircuits.managed(player,path)?PathAbilityCircuits.direct(player,path,index,affix,tier):null;
        if(graph!=null)PathAbilityCircuits.validate(player,path,graph,index,rule);
        var installed=graph==null?new PathTalentLoadout.Slot(affix,tier,rule):new PathTalentLoadout.Slot(AffixType.SPEED,-1,rule);
        player.setData(SrpsPathData.TALENTS,loadout.with(path,entry.withSlot(index,installed)));
        if(graph!=null)PathAbilityCircuits.commit(player,path,graph);
        clearRuntime(player,path);refresh(player);
    }
    public static void configureRule(ServerPlayer player,PathType path,int index,PathAbilityRule rule) {
        validate(player,path);validateSlot(player,path,index);Objects.requireNonNull(rule);
        var loadout=player.getData(SrpsPathData.TALENTS);var entry=loadout.entry(path);var slot=entry.connections().get(index);
        if(PathAbilityCircuits.managed(player,path))PathAbilityCircuits.validate(player,path,PathAbilityCircuits.graph(player,path),index,rule);
        else rule.validate(slot.affix());
        var updated=PathAbilityCircuits.managed(player,path)?new PathTalentLoadout.Slot(AffixType.SPEED,-1,rule):new PathTalentLoadout.Slot(slot.affix(),slot.tier(),rule);
        player.setData(SrpsPathData.TALENTS,loadout.with(path,entry.withSlot(index,updated)));
        clearRuntime(player,path);refresh(player);
    }
    public static void uninstall(ServerPlayer player,PathType path,int index) {
        validate(player,path);validateSlot(player,path,index);
        var graph=PathAbilityCircuits.managed(player,path)?PathAbilityCircuits.direct(player,path,index,null,0):null;
        var loadout=player.getData(SrpsPathData.TALENTS);
        player.setData(SrpsPathData.TALENTS,loadout.with(path,loadout.entry(path).withSlot(index,PathTalentLoadout.Slot.EMPTY)));
        if(graph!=null)PathAbilityCircuits.commit(player,path,graph);
        clearRuntime(player,path);refresh(player);
    }
    private static void validateSlot(Player player,PathType path,int index) {
        if(index<0 || index>=PathInterfaceGrowth.slotCount(player,path))throw new IllegalArgumentException("此接口尚未开放");
    }
    public static int installedTier(Player player,PathType path) {return installedTier(player,path,PathTalentRules.baseAffix(path));}
    public static int installedTier(Player player,PathType path,AffixType affix) {
        if(!PathTalentRules.supported(path) || PathData.getLevel(player,path)<PathTalentRules.requiredLevel(path,affix))return -1;
        if(PathAbilityCircuits.managed(player,path))return PathAbilityCircuits.installedTier(player,path,affix);
        for(int i=0;i<PathInterfaceGrowth.slotCount(player,path);i++) {
            var slot=slot(player,path,i);
            if(!slot.isEmpty() && slot.affix()==affix && slot.tier()<=PathTalentRules.maxTier(path,affix) && slot.tier()<=unlockedTier(player,path,affix))return slot.tier();
        }
        return -1;
    }
    public static boolean hasInstalled(Player player,PathType path) {
        if(PathAbilityCircuits.managed(player,path))try {return !PathAbilityCircuits.activeRoutes(player,path).isEmpty();}catch(IllegalArgumentException exception) {return false;}
        return PathTalentRules.configurableAffixes(path).stream().anyMatch(a -> installedTier(player,path,a)>=0);
    }
    public static void defenseBlocked(ServerPlayer player,double amount) {
        if(amount<=0 || !Double.isFinite(amount) || !eligible(player,PathType.PRESERVATION) || !hasInstalled(player,PathType.PRESERVATION))return;
        trigger(player,PathType.PRESERVATION,amount);refresh(player);
        net.luoshu.srps.neoforge.path.preservation.PreservationExclusiveTalents.defenseBlocked(player,(float)amount);
    }
    public static void detected(ServerPlayer player,PathType path) {
        if(!eligible(player,path) || !hasInstalled(player,path))return;
        trigger(player,path,0);refresh(player);
    }
    private static void trigger(ServerPlayer player,PathType path,double blocked) {
        PathAbilityRuntime.trigger(player,path,PathAbilityRule.Trigger.PATH);
        var r=player.getData(SrpsPathData.TALENT_RUNTIME);long now=PathRewards.time(player);
        var pulses=new EnumMap<PathType,Long>(PathType.class);pulses.putAll(r.nextPulse());
        if(r.until(path)<=now || !pulses.containsKey(path))pulses.put(path,now+20);
        long until=now+PathTalentDurationUpgrades.seconds(player,path)*20L;
        var untils=new EnumMap<PathType,Long>(PathType.class);untils.putAll(r.untils());untils.put(path,until);
        player.setData(SrpsPathData.TALENT_RUNTIME,new PathTalentRuntime(path==PathType.TRAILBLAZE?until:r.sprintUntil(),
            path==PathType.PRESERVATION?until:r.defenseUntil(),path==PathType.PRESERVATION?blocked:r.blockedDamage(),pulses,r.foodRemainders(),r.repairs(),untils));
    }
    public static void clearRuntime(ServerPlayer player,PathType path) {
        player.getData(SrpsPathData.CIRCUIT_STATE).clearPath(path);
        var branches=player.getData(SrpsPathData.ABILITY_RUNTIME);var cleared=branches.without(path);
        if(cleared!=branches)player.setData(SrpsPathData.ABILITY_RUNTIME,cleared);
        var r=player.getData(SrpsPathData.TALENT_RUNTIME);
        if(r.until(path)==0 && !r.nextPulse().containsKey(path) && !r.foodRemainders().containsKey(path)
            && r.repairs().keySet().stream().noneMatch(key -> key.startsWith(path.getSerializedName()+"/")))return;
        var pulses=new EnumMap<PathType,Long>(PathType.class);pulses.putAll(r.nextPulse());pulses.remove(path);
        var food=new EnumMap<PathType,Double>(PathType.class);food.putAll(r.foodRemainders());food.remove(path);
        var repairs=new HashMap<>(r.repairs());repairs.keySet().removeIf(key -> key.startsWith(path.getSerializedName()+"/"));
        var untils=new EnumMap<PathType,Long>(PathType.class);untils.putAll(r.untils());untils.remove(path);
        player.setData(SrpsPathData.TALENT_RUNTIME,new PathTalentRuntime(path==PathType.TRAILBLAZE?0:r.sprintUntil(),path==PathType.PRESERVATION?0:r.defenseUntil(),
            path==PathType.PRESERVATION?0:r.blockedDamage(),pulses,food,repairs,untils));
    }
    public static long remainingTicks(ServerPlayer player,PathType path) {return Math.max(0,player.getData(SrpsPathData.TALENT_RUNTIME).until(path)-PathRewards.time(player));}
    public static int activeTier(ServerPlayer player,PathType path,AffixType affix) {
        if(PathAbilityCircuits.managed(player,path))return PathAbilityExecutor.activeTier(player,path,affix);
        int tier=installedTier(player,path,affix);
        if(!eligible(player,path) || tier<0)return -1;
        long now=PathRewards.time(player);
        for(int i=0;i<PathInterfaceGrowth.slotCount(player,path);i++) {
            var slot=slot(player,path,i);
            if(slot.isEmpty() || slot.affix()!=affix)continue;
            long until=slot.rule().equals(PathAbilityRule.DEFAULT)?player.getData(SrpsPathData.TALENT_RUNTIME).until(path)
                :player.getData(SrpsPathData.ABILITY_RUNTIME).until(path,i);
            return until>now && slot.rule().matches(player)?tier:-1;
        }
        return -1;
    }
    public static double activeMultiplier(ServerPlayer player,AffixType affix) {
        double result=1;
        for(var path:PathTalentRules.SUPPORTED_PATHS) {int tier=activeTier(player,path,affix);if(tier>=0)result=Math.max(result,1+(affix.value(tier)-1)*activeStrength(player,path,affix));}
        return result;
    }
    public static double activeStrength(ServerPlayer player,PathType path,AffixType affix) {
        return PathAbilityCircuits.managed(player,path)?player.getData(SrpsPathData.CIRCUIT_STATE).strength(PathAbilityDesign.effectId(affix)):1;
    }
    public static void refresh(ServerPlayer player) {
        var active=PathData.get(player).selection().primary().orElse(null);
        player.getData(SrpsPathData.CIRCUIT_STATE).activate(active!=null && eligible(player,active)?active:null);
        for(var path:PathType.values()) {
            if(!eligible(player,path) || !hasInstalled(player,path))clearRuntime(player,path);
            int speed=activeTier(player,path,AffixType.SPEED),defense=activeTier(player,path,AffixType.DEFENSE);
            update(player,Attributes.MOVEMENT_SPEED,path,speed<0 || player.isInWater()?0:(AffixType.SPEED.value(speed)-1)*activeStrength(player,path,AffixType.SPEED));
            double base=unboostedDefense(player,path),factor=defense<0?1:1+(AffixType.DEFENSE.value(defense)-1)*activeStrength(player,path,AffixType.DEFENSE);
            update(player,SrpsAttributes.DEFENSE,path,base<=0?0:PathTalentRules.boostedDefense(base,factor)/base-1);
        }
    }
    private static void update(ServerPlayer player,Holder<Attribute> attribute,PathType path,double amount) {
        var instance=player.getAttribute(attribute);if(instance==null)return;
        var id=ResourceLocation.fromNamespaceAndPath("srps","detector/"+path.getSerializedName());
        var previous=instance.getModifier(id);
        if(previous!=null && previous.amount()==amount)return;
        if(previous!=null)instance.removeModifier(id);
        if(amount!=0)instance.addTransientModifier(new AttributeModifier(id,amount,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
    public static double unboostedDefense(Player player) {return unboostedDefense(player,PathType.PRESERVATION);}
    public static double unboostedDefense(Player player,PathType path) {
        var attribute=player.getAttribute(SrpsAttributes.DEFENSE);if(attribute==null)return 0;
        double value=attribute.getBaseValue();var own=ResourceLocation.fromNamespaceAndPath("srps","detector/"+path.getSerializedName());
        for(var m:attribute.getModifiers())if(!m.id().equals(own) && m.operation()==AttributeModifier.Operation.ADD_VALUE)value+=m.amount();
        double base=value;
        for(var m:attribute.getModifiers())if(!m.id().equals(own) && m.operation()==AttributeModifier.Operation.ADD_MULTIPLIED_BASE)value+=base*m.amount();
        for(var m:attribute.getModifiers())if(!m.id().equals(own) && m.operation()==AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL)value*=1+m.amount();
        return Math.max(0,value);
    }
    public static String preview(Player player,PathType path,AffixType affix,int tier) {
        double value=affix.value(tier);
        return switch(affix) {
            case SPEED -> "地面移速为原来的"+(int)(value*100)+"%，走路、疾跑、潜行都生效";
            case DEFENSE -> {double defense=Math.min(9000,PathTalentRules.boostedDefense(unboostedDefense(player,path),value));yield String.format(Locale.ROOT,"防御 %.0f，减伤 %.1f%%；额外减伤不超过剩余伤害20%%",defense,defense/100);}
            case DAMAGE -> "打出的伤害变为"+value+"倍";
            case HEALING -> "回血效果变为"+value+"倍，不会自动回血";
            case ARMOR_REPAIR,WEAPON_REPAIR,SHIELD_REPAIR -> affix.tierLabel(tier)+"；所有装备每秒合计至多1耐久，每点耗2虚数能";
            case FOOD -> String.format(Locale.ROOT,"每秒回%.1f饱食度，每点耗2虚数能；不加饱和度",value);
            default -> ExclusiveTalents.description(affix,tier+1);
        };
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        PathInterfaceGrowth.reconcile(player);
        player.getData(SrpsPathData.CIRCUIT_STATE).trackMovement(player);
        if(player.isSprinting())PathAbilityRuntime.trigger(player,PathAbilityRule.Trigger.SPRINT);
        if(eligible(player,PathType.TRAILBLAZE) && hasInstalled(player,PathType.TRAILBLAZE) && player.isSprinting())trigger(player,PathType.TRAILBLAZE,0);
        if(eligible(player,PathType.DESTRUCTION) && hasInstalled(player,PathType.DESTRUCTION) && player.getHealth()<player.getMaxHealth())trigger(player,PathType.DESTRUCTION,0);
        PathTalentEffects.pulse(player);refresh(player);
    }
}
