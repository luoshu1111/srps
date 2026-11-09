package net.luoshu.srps.neoforge.path.trailblaze;

import java.util.*;
import net.luoshu.srps.neoforge.initial.SrpsPathData;
import net.luoshu.srps.neoforge.path.general.PathType;
import net.luoshu.srps.neoforge.path.general.data.PathData;
import net.luoshu.srps.neoforge.path.general.gameplay.PathRewards;
import net.luoshu.srps.neoforge.path.general.talent.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

// 开拓节点统一定义行进条件、环境读数及消耗虚数能的探索动作。
public enum TrailblazeNode {
    TB_MOVING("行进中",0,"实际水平移动时继续"),
    TB_ASCENDING("向上攀行",0,"实际向上移动时继续"),
    TB_DESCENDING("向下行进",0,"实际向下移动时继续"),
    TB_SKY("露天",0,"头顶可见天空时继续"),
    TB_SHELTER("遮蔽",0,"头顶被遮蔽时继续"),
    TB_DARK("暗处",0,"所在位置亮度不超过7时继续"),
    TB_RAIN("雨中",0,"所在位置正在降雨时继续"),
    TB_CLIMBING("攀附",0,"攀附梯子或藤蔓时继续"),
    TB_SPEED("行进速度",1,"每秒移动10格对应满强度"),
    TB_AIR("剩余氧气",1,"读出剩余氧气比例"),
    TB_FALL("坠落距离",1,"累计下落10格对应满强度"),
    TB_ALTITUDE("世界高度",1,"读出在当前世界建筑高度内的位置比例"),
    TB_FOOD("饱食余量",1,"读出剩余饱食度比例"),
    TB_LIGHT("环境亮度",1,"亮度15对应满强度"),
    TB_WALK_DISTANCE("步行里程",2,"每实际地面行进10格继续一次"),
    TB_SWIM_DISTANCE("游泳里程",2,"每实际水中行进10格继续一次"),
    TB_STEP("越障",3,"向前跨上1格高的障碍"),
    TB_CUSHION("落地缓冲",3,"削减2格累计坠落距离"),
    TB_BREATHE("换气",3,"补充30点氧气"),
    TB_EXTINGUISH("拂灭余火",3,"缩短1秒剩余燃烧时间");

    private final String label,summary;
    private final int category;
    TrailblazeNode(String label,int category,String summary) {this.label=label;this.category=category;this.summary=summary;}
    public String label() {return label;}
    public String summary() {return summary;}
    public int category() {return category;}
    public PathAbilityDesign.Kind kind() {return PathAbilityDesign.Kind.valueOf(name());}
    public static TrailblazeNode of(PathAbilityDesign.Kind kind) {return kind.trailblaze()?valueOf(kind.name()):null;}
    public boolean action() {return category==3;}
    public boolean number() {return category==1;}
    public int cost() {return action()?8:number()?2:1;}
    public int level(PathAbilityDesign.Node node) {return action()?40+20*(Math.max(1,(int)Math.ceil(node.setting()))-1):20;}
    public boolean available(Player player,PathType path,PathAbilityDesign.Node node) {
        return path==PathType.TRAILBLAZE && PathData.getLevel(player,path)>=level(node);
    }
    public List<String> details(PathAbilityDesign.Node node) {
        if(action())return List.of("开拓"+level(node)+"级开放；随等级提升可调强度",effect(node),"探索动作与跃迁共用1秒冷却", "仅作用于自身，成功后继续下游");
        if(number())return List.of("开拓20级开放","读数范围0～1；仅用于比较或转为强度");
        return List.of("开拓20级开放",category==2?"排除乘骑、飞行、跨维度与异常位移":"触发时重新检查条件");
    }
    public String effect(PathAbilityDesign.Node node) {
        double scale=node.setting();
        return switch(this) {
            case TB_WALK_DISTANCE -> "每实际地面行进"+node.presetLabel()+"继续一次";
            case TB_SWIM_DISTANCE -> "每实际水中行进"+node.presetLabel()+"继续一次";
            case TB_STEP -> "越过1格障碍；每次耗"+PathAbilityDesign.Node.number(10/scale)+"虚数能";
            case TB_CUSHION -> "削减至多"+PathAbilityDesign.Node.number(2*scale)+"格坠落；每格耗5虚数能";
            case TB_BREATHE -> "补充至多"+PathAbilityDesign.Node.number(30*scale)+"氧气；每点耗0.2虚数能";
            case TB_EXTINGUISH -> "缩短至多"+PathAbilityDesign.Node.number(scale)+"秒燃烧；每秒耗2虚数能";
            default -> summary;
        };
    }
    public boolean matches(ServerPlayer p) {
        var motion=p.getData(SrpsPathData.CIRCUIT_STATE).travelMotion();
        return switch(this) {
            case TB_MOVING -> motion.horizontalDistanceSqr()>.0001;
            case TB_ASCENDING -> motion.y>.01;
            case TB_DESCENDING -> motion.y<-.01;
            case TB_SKY -> p.level().canSeeSky(p.blockPosition().above());
            case TB_SHELTER -> !p.level().canSeeSky(p.blockPosition().above());
            case TB_DARK -> p.level().getMaxLocalRawBrightness(p.blockPosition())<=7;
            case TB_RAIN -> p.level().isRainingAt(p.blockPosition());
            case TB_CLIMBING -> p.onClimbable();
            default -> false;
        };
    }
    public double read(ServerPlayer p) {
        double result=switch(this) {
            case TB_SPEED -> p.getData(SrpsPathData.CIRCUIT_STATE).travelMotion().horizontalDistance()*2;
            case TB_AIR -> (double)p.getAirSupply()/Math.max(1,p.getMaxAirSupply());
            case TB_FALL -> p.fallDistance/10.0;
            case TB_ALTITUDE -> (p.getY()-p.level().getMinBuildHeight())/(p.level().getMaxBuildHeight()-p.level().getMinBuildHeight());
            case TB_FOOD -> p.getFoodData().getFoodLevel()/20.0;
            case TB_LIGHT -> p.level().getMaxLocalRawBrightness(p.blockPosition())/15.0;
            default -> 0;
        };
        return Math.clamp(result,0,1);
    }
    public boolean execute(ServerPlayer p,PathAbilityDesign.Node node) {
        if(node.kind()!=kind() || !PathDetectorTalents.eligible(p,PathType.TRAILBLAZE) || !available(p,PathType.TRAILBLAZE,node) || !p.isAlive() || p.isSpectator() || p.isPassenger())return false;
        var state=p.getData(SrpsPathData.CIRCUIT_STATE);long now=PathRewards.time(p);
        if(!state.canPhase(now))return false;
        double scale=node.setting(),amount,cost;Vec3 destination=null;
        switch(this) {
            case TB_STEP -> {
                if(!p.onGround() || !p.horizontalCollision || p.getAbilities().flying)return false;
                var look=p.getLookAngle();var direction=new Vec3(look.x,0,look.z);
                if(direction.lengthSqr()<.0001)return false;
                var delta=direction.normalize().scale(.8).add(0,1,0);var box=p.getBoundingBox();var bounds=box.move(delta);
                var corridor=box.expandTowards(delta);var level=p.serverLevel();
                if(bounds.minY<level.getMinBuildHeight() || bounds.maxY>level.getMaxBuildHeight() || !level.getWorldBorder().isWithinBounds(bounds)
                    || !level.hasChunksAt(BlockPos.containing(corridor.minX,corridor.minY,corridor.minZ),BlockPos.containing(corridor.maxX,corridor.maxY,corridor.maxZ))
                    || !level.noCollision(p,box.expandTowards(0,1,0)) || !level.noCollision(p,box.move(0,1,0).expandTowards(delta.x,0,delta.z))
                    || level.containsAnyLiquid(bounds) || level.noCollision(p,bounds.move(0,-.12,0)))return false;
                destination=p.position().add(delta);amount=1;cost=10/scale;
            }
            case TB_CUSHION -> {if(p.onGround() || p.getDeltaMovement().y>=0)return false;amount=Math.min(p.fallDistance,2*scale);cost=amount*5;}
            case TB_BREATHE -> {if(!p.isUnderWater())return false;amount=Math.min(p.getMaxAirSupply()-p.getAirSupply(),Math.floor(30*scale));cost=amount*.2;}
            case TB_EXTINGUISH -> {amount=Math.min(p.getRemainingFireTicks(),Math.floor(20*scale));cost=amount*.1;}
            default -> {return false;}
        }
        if(amount<=0 || !ExclusiveTalents.spend(p,cost))return false;
        state.phased(now);
        switch(this) {
            case TB_STEP -> {state.resetTravelSample();p.teleportTo(destination.x,destination.y,destination.z);}
            case TB_CUSHION -> p.fallDistance-= (float)amount;
            case TB_BREATHE -> p.setAirSupply(p.getAirSupply()+(int)amount);
            case TB_EXTINGUISH -> p.setRemainingFireTicks(p.getRemainingFireTicks()-(int)amount);
            default -> {}
        }
        return true;
    }
}
