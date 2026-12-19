package archives.tater.penchant.mixin.compat.melded;

import archives.tater.penchant.compat.ProgressAction;
import archives.tater.penchant.compat.SkippedDurabilityProgress;
import archives.tater.penchant.component.EnchantmentProgress;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * Melded tools spend durability themselves and never call {@code hurtAndBreak}.
 * One point of progress is granted here, including when a modifier skips the durability loss.
 */
@Mixin(targets = "jf.crimson.melded.tool.ModularToolDurability", remap = false)
public class ModularToolDurabilityMixin {
    @Inject(method = "damage", at = @At("HEAD"), remap = false)
    private static void penchant$levelOnCustomDurability(ItemStack stack, int amount, LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (amount <= 0 || !(entity instanceof ServerPlayer player)) return;
        if (stack.isEmpty() || stack.getEnchantments().isEmpty()) return;
        SkippedDurabilityProgress.markProgressed(stack);
        EnchantmentProgress.addToProgress(stack, 1, player, ProgressAction.current(player));
    }
}
