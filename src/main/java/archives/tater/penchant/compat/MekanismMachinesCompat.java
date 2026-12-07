package archives.tater.penchant.compat;

import archives.tater.penchant.PenchantCompat;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

import java.lang.reflect.Method;

/**
 * Mekanism Enchantable Machines decides what a block or item can take, then applies the effect from a capability
 * filled from the item's normal enchantment tag when the block is placed. The reworked table has to ask that list,
 * because blast protection and the digital miner's tool enchantments are not vanilla enchanting-table targets.
 */
public final class MekanismMachinesCompat {
    private static final String MOD_ID = "mekanism_enchantable_machines";
    private static boolean resolved;
    private static Object itemSupporters;
    private static Object blockSupporters;
    private static Method isSupported;

    private MekanismMachinesCompat() {}

    public static boolean supports(ItemStack stack, Enchantment enchantment) {
        if (!PenchantCompat.isLoaded(MOD_ID)) return false;
        if (!resolved) resolve();
        if (isSupported == null) return false;
        try {
            if (itemSupporters != null && (Boolean) isSupported.invoke(itemSupporters, stack.getItem(), enchantment))
                return true;
            if (blockSupporters != null && stack.getItem() instanceof BlockItem block)
                return (Boolean) isSupported.invoke(blockSupporters, block.getBlock(), enchantment);
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
        return false;
    }

    private static void resolve() {
        resolved = true;
        try {
            var type = Class.forName("dev.toapuro.mekanism_enchantable_machines.enchant.MEMSupportedEnchantments");
            var supporters = Class.forName("dev.toapuro.mekanism_enchantable_machines.enchant.EnchantmentSupporters");
            itemSupporters = type.getField("ITEM_ENCHANTMENTS").get(null);
            blockSupporters = type.getField("BLOCK_ENCHANTMENTS").get(null);
            isSupported = supporters.getMethod("isEnchantmentSupported", Object.class, Enchantment.class);
        } catch (ReflectiveOperationException ignored) {
            itemSupporters = null;
            blockSupporters = null;
            isSupported = null;
        }
    }
}
