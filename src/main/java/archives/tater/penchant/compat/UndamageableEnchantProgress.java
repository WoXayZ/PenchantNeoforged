package archives.tater.penchant.compat;

import archives.tater.penchant.component.EnchantmentProgress;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Gear with no durability never enters {@code hurtAndBreak}, so its enchantments would stay at level 1.
 * Mining, hitting, and taking damage grant the same one point of progress a durability hit would.
 */
public final class UndamageableEnchantProgress {
    private UndamageableEnchantProgress() {}

    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        grant(player.getMainHandItem(), player);
    }

    public static void onLivingDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer hurt) {
            for (var slot : EquipmentSlot.values()) {
                if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;
                grant(hurt.getItemBySlot(slot), hurt);
            }
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker)
            grant(attacker.getMainHandItem(), attacker);
    }

    private static void grant(ItemStack stack, ServerPlayer player) {
        if (stack.isEmpty() || stack.isDamageableItem() || stack.getEnchantments().isEmpty()) return;
        EnchantmentProgress.addToProgress(stack, 1, player);
    }
}
