package archives.tater.penchant.compat;

import archives.tater.penchant.component.EnchantmentProgress;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Some tools, Melded ones among them, spend durability with {@code setDamageValue} and never call
 * {@code hurtAndBreak}. Penchant's progress hook sits on {@code hurtAndBreak}, so those tools stayed at level 1.
 * Uses are remembered during the tick and, if durability never went through {@code hurtAndBreak},
 * the same one point is granted at the end of the tick.
 */
public final class SkippedDurabilityProgress {
    private SkippedDurabilityProgress() {}

    private static final Map<ItemStack, Boolean> PROGRESSED = new IdentityHashMap<>();
    private static final List<Pending> PENDING = new ArrayList<>();

    public static void markProgressed(ItemStack stack) {
        if (!stack.isEmpty()) PROGRESSED.put(stack, Boolean.TRUE);
    }

    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        ProgressAction.mark(player, ProgressAction.TOOL);
        remember(player, player.getMainHandItem(), ProgressAction.TOOL);
    }

    public static void onAttack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ProgressAction.mark(player, ProgressAction.MELEE);
    }

    public static void rememberArmor(ServerPlayer player) {
        for (var slot : EquipmentSlot.values()) {
            if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;
            remember(player, player.getItemBySlot(slot), ProgressAction.ANY);
        }
    }

    public static void onTick(ServerTickEvent.Post event) {
        for (var pending : PENDING) {
            if (PROGRESSED.containsKey(pending.stack)) continue;
            if (pending.stack.isEmpty() || pending.stack.getEnchantments().isEmpty()) continue;
            // Damageable stacks that skipped hurtAndBreak, and stacks whose durability lives elsewhere.
            if (!pending.stack.isDamageableItem() && pending.action != ProgressAction.TOOL && pending.action != ProgressAction.MELEE)
                continue;
            if (pending.player.isRemoved()) continue;
            EnchantmentProgress.addToProgress(pending.stack, 1, pending.player, pending.action);
        }
        PENDING.clear();
        PROGRESSED.clear();
        ProgressAction.clear();
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING.removeIf(pending -> pending.player == event.getEntity());
    }

    private static void remember(ServerPlayer player, ItemStack stack, ProgressAction action) {
        if (stack.isEmpty() || stack.getEnchantments().isEmpty()) return;
        PENDING.add(new Pending(player, stack, action));
    }

    private record Pending(ServerPlayer player, ItemStack stack, ProgressAction action) {}
}
