package archives.tater.penchant.compat;

import archives.tater.penchant.registry.PenchantFlag;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * Mekanism: Enchantable MekaSuit applies books to the Powered Enchantment Unit at an anvil.
 * With {@code no_anvil_books} that path is closed, so the reworked table accepts armor enchantments.
 */
public final class MekaSuitModuleCompat {
    private static final ResourceLocation MODULE = ResourceLocation.fromNamespaceAndPath(
            "enchantablemekasuit", "module_powered_enchantment_unit");

    private MekaSuitModuleCompat() {}

    public static boolean allows(ItemStack stack, Holder<Enchantment> enchantment) {
        if (!PenchantFlag.NO_ANVIL_BOOKS.isEnabled()) return false;
        if (!MODULE.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) return false;
        return isArmorEnchantment(enchantment);
    }

    private static boolean isArmorEnchantment(Holder<Enchantment> enchantment) {
        var armor = Items.DIAMOND_HELMET.getDefaultInstance().supportsEnchantment(enchantment)
                || Items.DIAMOND_CHESTPLATE.getDefaultInstance().supportsEnchantment(enchantment)
                || Items.DIAMOND_LEGGINGS.getDefaultInstance().supportsEnchantment(enchantment)
                || Items.DIAMOND_BOOTS.getDefaultInstance().supportsEnchantment(enchantment);
        if (!armor) return false;
        return !Items.DIAMOND_PICKAXE.getDefaultInstance().supportsEnchantment(enchantment)
                && !Items.DIAMOND_SWORD.getDefaultInstance().supportsEnchantment(enchantment)
                && !Items.BOW.getDefaultInstance().supportsEnchantment(enchantment);
    }
}
