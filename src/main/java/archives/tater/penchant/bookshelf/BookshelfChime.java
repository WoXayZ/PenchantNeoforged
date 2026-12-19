package archives.tater.penchant.bookshelf;

import archives.tater.penchant.menu.PenchantmentMenu;
import archives.tater.penchant.registry.PenchantEnchantmentTags;
import archives.tater.penchant.registry.PenchantFlag;
import archives.tater.penchant.util.PenchantmentHelper;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EnchantmentTableBlock;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Plays once when a book placed in a chiseled bookshelf unlocks an enchantment for a table
 * that already counts that shelf. A shelf with no table in range stays silent.
 */
public final class BookshelfChime {
    private static final ThreadLocal<Map<BlockPos, Set<Enchantment>>> BEFORE = new ThreadLocal<>();

    private BookshelfChime() {}

    public static void capture(Level level, BlockPos shelfPos) {
        if (level.isClientSide) return;
        var known = new HashMap<BlockPos, Set<Enchantment>>();
        for (var table : PenchantmentHelper.bookshelfOffsets()) {
            var tablePos = shelfPos.subtract(table);
            if (!isLinked(level, shelfPos, tablePos, table)) continue;
            known.put(tablePos.immutable(), PenchantmentMenu.getUnlockedEnchantments(level, tablePos));
        }
        BEFORE.set(known);
    }

    public static void afterPlace(Level level, BlockPos shelfPos, boolean placed) {
        var before = BEFORE.get();
        BEFORE.remove();
        if (!placed || before == null || before.isEmpty() || level.isClientSide) return;
        for (var entry : before.entrySet()) {
            var tablePos = entry.getKey();
            var offset = shelfPos.subtract(tablePos);
            if (!isLinked(level, shelfPos, tablePos, offset)) continue;
            if (!unlocksSomethingNew(entry.getValue(), PenchantmentMenu.getUnlockedEnchantments(level, tablePos))) continue;
            level.playSound(null, tablePos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8F, 1.2F);
        }
    }

    private static boolean unlocksSomethingNew(Set<Enchantment> before, Set<Enchantment> after) {
        for (var enchantment : after) {
            if (before.contains(enchantment)) continue;
            if (PenchantEnchantmentTags.isAlwaysAvailable(enchantment)) continue;
            if (!PenchantmentHelper.canBeStoredOnBook(enchantment)) continue;
            return true;
        }
        return false;
    }

    private static boolean isLinked(Level level, BlockPos shelfPos, BlockPos tablePos, BlockPos offset) {
        if (!level.getBlockState(tablePos).is(Blocks.ENCHANTING_TABLE)) return false;
        if (!shelfPos.equals(tablePos.offset(offset))) return false;
        if (PenchantFlag.LENIENT_BOOKSHELF_PLACEMENT.isEnabled()) return true;
        return EnchantmentTableBlock.isValidBookShelf(level, tablePos, offset);
    }
}
