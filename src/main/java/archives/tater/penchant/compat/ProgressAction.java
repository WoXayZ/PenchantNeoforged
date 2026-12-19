package archives.tater.penchant.compat;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentCategory;

import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A hybrid weapon, such as a musket with a bayonet, loses durability both when it fires and when it hits.
 * Melee enchantments then crawl if every shot also feeds them. The action recorded for this tick
 * decides which enchantments receive the point.
 */
public enum ProgressAction {
    ANY,
    MELEE,
    RANGED,
    TOOL;

    private static final Map<UUID, ProgressAction> CURRENT = new HashMap<>();
    private static final Map<UUID, Long> WHEN = new HashMap<>();

    public static void mark(Player player, ProgressAction action) {
        var id = player.getUUID();
        long now = player.level().getGameTime();
        var previous = WHEN.get(id);
        // A shot and a melee hit in the same tick should not hide either family.
        if (previous != null && previous == now && CURRENT.get(id) != action && CURRENT.get(id) != ANY)
            CURRENT.put(id, ANY);
        else
            CURRENT.put(id, action);
        WHEN.put(id, now);
    }

    public static ProgressAction current(@Nullable LivingEntity user) {
        if (!(user instanceof Player player)) return ANY;
        var id = player.getUUID();
        var when = WHEN.get(id);
        if (when == null || when != player.level().getGameTime()) return ANY;
        return CURRENT.getOrDefault(id, ANY);
    }

    public static void clear() {
        CURRENT.clear();
        WHEN.clear();
    }

    public boolean levels(Enchantment enchantment) {
        return switch (this) {
            case ANY, TOOL -> true;
            case MELEE -> !rangedOnly(enchantment);
            case RANGED -> !meleeOnly(enchantment);
        };
    }

    private static boolean rangedOnly(Enchantment enchantment) {
        return supportsRanged(enchantment) && !supportsMelee(enchantment);
    }

    private static boolean meleeOnly(Enchantment enchantment) {
        return supportsMelee(enchantment) && !supportsRanged(enchantment);
    }

    private static boolean supportsRanged(Enchantment enchantment) {
        return supports(Items.BOW.getDefaultInstance(), enchantment)
                || supports(Items.CROSSBOW.getDefaultInstance(), enchantment)
                || supports(Items.TRIDENT.getDefaultInstance(), enchantment)
                || enchantment.category == EnchantmentCategory.BOW
                || enchantment.category == EnchantmentCategory.CROSSBOW
                || enchantment.category == EnchantmentCategory.TRIDENT;
    }

    private static boolean supportsMelee(Enchantment enchantment) {
        return supports(Items.IRON_SWORD.getDefaultInstance(), enchantment)
                || supports(Items.IRON_AXE.getDefaultInstance(), enchantment)
                || enchantment.category == EnchantmentCategory.WEAPON;
    }

    private static boolean supports(ItemStack stack, Enchantment enchantment) {
        return enchantment.canEnchant(stack) || enchantment.canApplyAtEnchantingTable(stack);
    }
}
