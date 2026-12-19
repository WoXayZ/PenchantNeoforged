package archives.tater.penchant.compat;

import archives.tater.penchant.component.EnchantmentProgress;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;

import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ArrowLooseEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

import java.util.WeakHashMap;

/**
 * Gear with no durability never enters {@code hurtAndBreak}, so its enchantments would stay at level 1.
 * Mining, hitting, and taking damage grant the same one point of progress a durability hit would.
 */
public final class UndamageableEnchantProgress {
    private UndamageableEnchantProgress() {}

    public static void onBlockBreak(BreakBlockEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        ProgressAction.mark(player, ProgressAction.TOOL);
        grant(player.getMainHandItem(), player, ProgressAction.TOOL);
    }

    public static void onLivingDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer hurt) {
            for (var slot : EquipmentSlot.VALUES) {
                if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) continue;
                grant(hurt.getItemBySlot(slot), hurt, ProgressAction.ANY);
            }
        }
        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            ProgressAction.mark(attacker, ProgressAction.MELEE);
            grant(attacker.getMainHandItem(), attacker, ProgressAction.MELEE);
        }
    }

    /**
     * A bow, crossbow, or other held launcher that never loses durability does not pass through
     * {@code hurtAndBreak}. One point per release that actually produces a projectile.
     * A release too short to fire, or a shot another mod cancels, never gets here.
     * Damageable weapons already gain that point from durability, so they are skipped.
     */
    public static void onArrowLoose(ArrowLooseEvent event) {
        if (event.isCanceled() || event.getCharge() <= 0) return;
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ProgressAction.mark(player, ProgressAction.RANGED);
        if (!markShot(player)) return;
        grant(event.getBow(), player, ProgressAction.RANGED);
    }

    public static void onProjectileJoin(EntityJoinLevelEvent event) {
        if (event.isCanceled() || event.getLevel().isClientSide()) return;
        if (!(event.getEntity() instanceof Projectile projectile)) return;
        if (!(projectile.getOwner() instanceof ServerPlayer player)) return;
        ProgressAction.mark(player, ProgressAction.RANGED);
        if (!markShot(player)) return;
        grant(shotWeapon(player), player, ProgressAction.RANGED);
    }

    private static final WeakHashMap<ServerPlayer, Long> LAST_SHOT = new WeakHashMap<>();

    private static boolean markShot(ServerPlayer player) {
        long now = player.level().getGameTime();
        var previous = LAST_SHOT.get(player);
        if (previous != null && previous == now) return false;
        LAST_SHOT.put(player, now);
        return true;
    }

    private static ItemStack shotWeapon(ServerPlayer player) {
        var used = player.getUseItem();
        if (isUndamageableEnchanted(used)) return used;
        var main = player.getMainHandItem();
        var off = player.getOffhandItem();
        boolean mainRanged = isRangedShot(main);
        boolean offRanged = isRangedShot(off);
        if (mainRanged && !offRanged) return main;
        if (offRanged && !mainRanged) return off;
        if (mainRanged) return main;
        return ItemStack.EMPTY;
    }

    private static boolean isRangedShot(ItemStack stack) {
        if (!isUndamageableEnchanted(stack)) return false;
        var animation = stack.getUseAnimation().name();
        return animation.equals("BOW")
                || animation.equals("CROSSBOW")
                || animation.equals("SPEAR")
                || stack.getItem() instanceof ProjectileWeaponItem;
    }

    private static boolean isUndamageableEnchanted(ItemStack stack) {
        return !stack.isEmpty() && !stack.isDamageableItem() && !stack.getEnchantments().isEmpty();
    }

    private static void grant(ItemStack stack, ServerPlayer player, ProgressAction action) {
        if (!isUndamageableEnchanted(stack)) return;
        SkippedDurabilityProgress.markProgressed(stack);
        EnchantmentProgress.addToProgress(stack, 1, player, action);
    }
}
