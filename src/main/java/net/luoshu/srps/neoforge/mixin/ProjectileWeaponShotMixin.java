package net.luoshu.srps.neoforge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.luoshu.srps.neoforge.path.hunt.HuntExclusiveTalents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// 在弹射物创建后记录实际发射武器与弹药，避免换手后修错装备。
@Mixin(ProjectileWeaponItem.class)
public abstract class ProjectileWeaponShotMixin {
    @WrapOperation(method="shoot",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ProjectileWeaponItem;createProjectile(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/projectile/Projectile;"))
    private Projectile srps$recordShot(ProjectileWeaponItem instance,Level level,LivingEntity shooter,ItemStack weapon,ItemStack ammo,boolean critical,Operation<Projectile> original) {
        var ammunition=ammo.copy();
        var projectile=original.call(instance,level,shooter,weapon,ammo,critical);
        HuntExclusiveTalents.fired(projectile,shooter,weapon,ammunition);
        return projectile;
    }
}
