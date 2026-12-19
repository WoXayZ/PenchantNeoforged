package archives.tater.penchant.util;

import archives.tater.penchant.PenchantGameplayConfig;
import archives.tater.penchant.PenchantmentDefinition;
import archives.tater.penchant.api.EnchantmentCompatibleCallback;
import archives.tater.penchant.api.TriState;
import archives.tater.penchant.compat.MaxProtectionCompat;
import archives.tater.penchant.compat.MekanismMachinesCompat;
import archives.tater.penchant.registry.PenchantFlag;
import archives.tater.penchant.registry.PenchantItemTags;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EnchantmentTableBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.state.BlockState;

import net.minecraftforge.fml.ModList;

import java.util.List;
import java.util.Map;

import static java.lang.Math.abs;

public final class PenchantmentHelper {
    public static final boolean ITEM_DESCRIPTIONS_INSTALLED = ModList.get().isLoaded("item_descriptions");

    private PenchantmentHelper() {}

    public static final List<BlockPos> LENIENT_BOOKSHELF_OFFSETS = BlockPos.betweenClosedStream(-3, -2, -3, 3, 2, 3)
            .filter(blockPos -> abs(blockPos.getX()) >= 2 || abs(blockPos.getZ()) >= 2 || blockPos.getY() >= 2 || blockPos.getY() <= -1)
            .map(BlockPos::immutable)
            .toList();

    private static final ThreadLocal<Boolean> NO_LEVEL_NAME_CONTEXT = ThreadLocal.withInitial(() -> false);

    public static boolean isNoLevelNameContext() {
        return NO_LEVEL_NAME_CONTEXT.get();
    }

    public static Component getName(Enchantment enchantment) {
        NO_LEVEL_NAME_CONTEXT.set(true);
        try {
            return enchantment.getFullname(1);
        } finally {
            NO_LEVEL_NAME_CONTEXT.remove();
        }
    }

    public static int getProgressCostFactor(Enchantment enchantment, int targetLevel) {
        return PenchantmentDefinition.getDefinition(enchantment).getProgressCostFactor(targetLevel);
    }

    public static int getBookRequirement(Enchantment enchantment) {
        return PenchantmentDefinition.getDefinition(enchantment).bookRequirement();
    }

    public static int getXpLevelCost(Enchantment enchantment) {
        return PenchantmentDefinition.getDefinition(enchantment).experienceCost();
    }

    /**
     * The level Penchant levels an enchantment up to.
     *
     * <p>Matches NeoForge 1.21+: a global cap injected into {@link Enchantment#getMaxLevel()}
     * (Remove Enchantment Limits) is honoured whether it raises or lowers the vanilla/Penchant
     * value. Subclass overrides never run that base method, so a 1-level enchantment is used as
     * a probe. Without such a cap, Unbreaking stays at 5 with Durability Rework and Protection at 4.
     */
    public static int getMaxLevel(Enchantment enchantment) {
        int global = EnchantmentMaxLevelAccess.injectedGlobalCap();
        int natural = global > 0 ? global : EnchantmentMaxLevelAccess.get(enchantment);
        return PenchantGameplayConfig.cap(enchantment, natural);
    }

    /**
     * Whether an enchanted book is allowed to carry this enchantment.
     * Vanilla accepts every enchantment. A mod that refuses the book makes {@code isAllowedOnBooks} return false,
     * which is how table-only enchantments are told apart from ones a player can shelve.
     */
    public static boolean canBeStoredOnBook(Enchantment enchantment) {
        return enchantment.isAllowedOnBooks();
    }

    /**
     * Books, enchanted books, and anything else tagged as a container. Also any stack that already
     * stores enchantments the way an enchanted book does.
     */
    public static boolean isEnchantmentContainer(ItemStack stack) {
        return stack.is(PenchantItemTags.ENCHANTMENT_CONTAINERS)
                || stack.getTag() != null && stack.getTag().contains(EnchantedBookItem.TAG_STORED_ENCHANTMENTS, 9);
    }

    public static boolean canEnchantItem(ItemStack stack, Enchantment enchantment) {
        if (isEnchantmentContainer(stack)) return enchantment.isAllowedOnBooks();
        if (MekanismMachinesCompat.supports(stack, enchantment)) return true;
        return enchantment.canEnchant(stack.getItem().getDefaultInstance());
    }

    public static Map<Enchantment, Integer> getEnchantments(ItemStack stack) {
        return EnchantmentHelper.getEnchantments(stack);
    }

    public static boolean hasEnchantment(ItemStack stack, Enchantment enchantment) {
        return getEnchantments(stack).getOrDefault(enchantment, 0) > 0;
    }

    public static boolean canEnchant(ItemStack stack, Enchantment enchantment) {
        if (hasEnchantment(stack, enchantment)) return false;
        if (!canEnchantItem(stack, enchantment)) return false;
        if (!isEnchantmentContainer(stack) && !enchantment.canEnchant(stack) && !MekanismMachinesCompat.supports(stack, enchantment)) return false;
        for (Enchantment other : getEnchantments(stack).keySet()) {
            if (!areCompatible(enchantment, other, stack)) return false;
        }
        return true;
    }

    public static boolean areCompatible(Enchantment first, Enchantment second) {
        if (MaxProtectionCompat.allowsTogether(first, second)) return true;
        return first.isCompatibleWith(second);
    }

    /**
     * Whether two enchantments can share a stack, including addon rules.
     * A {@link TriState#FALSE} from {@link EnchantmentCompatibleCallback} blocks the enchantment.
     */
    public static boolean areCompatible(Enchantment enchantment, Enchantment existing, ItemStack stack) {
        if (enchantment.equals(existing)) return true;
        TriState result = EnchantmentCompatibleCallback.EVENT.invoke(enchantment, existing, stack);
        if (!result.isDefault()) return result.isTrue();
        return areCompatible(enchantment, existing);
    }

    public static int scaleProgress(int baseCost) {
        return Math.max(1, (int) Math.round(baseCost * PenchantGameplayConfig.progressionMultiplier()));
    }

    /** Add an enchantment at the given level (always 1 for levelable enchants at the table). */
    public static ItemStack enchant(ItemStack stack, Enchantment enchantment, int level) {
        ItemStack result = stack.is(Items.BOOK) ? fixBookType(stack.copy()) : stack.copy();
        if (result.is(Items.BOOK)) {
            result = new ItemStack(Items.ENCHANTED_BOOK);
            if (stack.hasTag()) result.setTag(stack.getTag().copy());
        }
        Map<Enchantment, Integer> map = new java.util.HashMap<>(getEnchantments(result));
        map.put(enchantment, Math.max(level, 1));
        EnchantmentHelper.setEnchantments(map, result);
        return fixBookType(result);
    }

    public static ItemStack enchant(ItemStack stack, Enchantment enchantment) {
        return enchant(stack, enchantment, 1);
    }

    public static ItemStack fixBookType(ItemStack stack) {
        Map<Enchantment, Integer> enchantments = getEnchantments(stack);
        if (enchantments.isEmpty()) {
            if (stack.is(Items.ENCHANTED_BOOK)) {
                ItemStack book = new ItemStack(Items.BOOK, stack.getCount());
                if (stack.hasTag()) book.setTag(stack.getTag().copy());
                return book;
            }
        } else if (stack.is(Items.BOOK)) {
            ItemStack book = new ItemStack(Items.ENCHANTED_BOOK, stack.getCount());
            if (stack.hasTag()) book.setTag(stack.getTag().copy());
            EnchantmentHelper.setEnchantments(enchantments, book);
            return book;
        }
        return stack;
    }

    public static boolean isBookshelfPowerProvider(BlockState state) {
        return state.is(Blocks.BOOKSHELF)
                || state.is(Blocks.CHISELED_BOOKSHELF)
                || (state.getBlock() instanceof LecternBlock && state.hasProperty(LecternBlock.HAS_BOOK));
    }

    /** The lectern recipe consumes a bookshelf, so an empty lectern is worth those 3 books. */
    public static int lecternBookCount(BlockState state) {
        return state.getValue(LecternBlock.HAS_BOOK) ? 4 : 3;
    }

    public static List<BlockPos> bookshelfOffsets() {
        return PenchantFlag.LENIENT_BOOKSHELF_PLACEMENT.isEnabled()
                ? LENIENT_BOOKSHELF_OFFSETS
                : EnchantmentTableBlock.BOOKSHELF_OFFSETS;
    }
}
