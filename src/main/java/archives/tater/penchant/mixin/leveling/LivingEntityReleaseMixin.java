package archives.tater.penchant.mixin.leveling;

import archives.tater.penchant.compat.ProgressAction;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;

/**
 * Marks a release as a shot before the weapon spends durability, so a hybrid weapon
 * does not feed its melee enchantments from the shot.
 */
@Mixin(LivingEntity.class)
public class LivingEntityReleaseMixin {
    @Inject(method = "releaseUsingItem", at = @At("HEAD"))
    private void penchant$markShot(CallbackInfo ci) {
        var self = (LivingEntity) (Object) this;
        if (!(self instanceof Player player)) return;
        var stack = self.getUseItem();
        if (isLauncher(stack)) ProgressAction.mark(player, ProgressAction.RANGED);
    }

    private static boolean isLauncher(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.getItem() instanceof ProjectileWeaponItem) return true;
        var animation = stack.getUseAnimation().name();
        return animation.equals("BOW") || animation.equals("CROSSBOW") || animation.equals("SPEAR");
    }
}
