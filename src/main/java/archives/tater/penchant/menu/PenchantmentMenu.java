package archives.tater.penchant.menu;

import archives.tater.penchant.Penchant;
import archives.tater.penchant.PenchantCompat;
import archives.tater.penchant.network.UnlockedEnchantmentsPayload;
import archives.tater.penchant.registry.PenchantAdvancements;
import archives.tater.penchant.registry.PenchantBlockTags;
import archives.tater.penchant.registry.PenchantEnchantmentTags;
import archives.tater.penchant.registry.PenchantItemTags;
import archives.tater.penchant.registry.PenchantMenus;
import archives.tater.penchant.util.PenchantmentHelper;

import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;

import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static archives.tater.penchant.util.PenchantUtil.streamOrdered;
import static net.minecraft.util.Mth.floor;

public class PenchantmentMenu extends AbstractContainerMenu {
    private final Container enchantSlots;
    private final boolean dropOnClose;
    private final DataSlot bookCount = addDataSlot(DataSlot.standalone());
    private final DataSlot hasDisenchanter = addDataSlot(DataSlot.standalone());
    private final ContainerLevelAccess access;
    private final Player player;
    private final RegistryAccess registries;
    private final HolderLookup.RegistryLookup<Enchantment> enchantments;
    private Set<Holder<Enchantment>> availableEnchantments = Set.of();
    private List<Holder<Enchantment>> displayedEnchantments = List.of();

    private Runnable onSlotsChange = () -> {};

    public PenchantmentMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, ContainerLevelAccess.NULL);
    }

    public PenchantmentMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access) {
        this(containerId, playerInventory, access, null, true);
    }

    /**
     * @param enchantSlots the table inventory, or null for the usual menu that drops its items on close
     * @param dropOnClose false when the slots belong to the block, as Easy Magic's table does.
     *                    Those items stay in the table after the screen closes.
     */
    public PenchantmentMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access, Container enchantSlots, boolean dropOnClose) {
        super(PenchantMenus.PENCHANTMENT_MENU, containerId);
        player = playerInventory.player;
        registries = player.registryAccess();
        enchantments = registries.lookupOrThrow(Registries.ENCHANTMENT);
        this.access = access;
        this.dropOnClose = dropOnClose;
        this.enchantSlots = enchantSlots != null ? enchantSlots : new SimpleContainer(2) {
            @Override
            public void setChanged() {
                super.setChanged();
                slotsChanged(this);
            }
        };
        addSlot(new Slot(this.enchantSlots, 0, 15, 63) {
            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
        addSlot(new Slot(this.enchantSlots, 1, 35, 63) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return isEnchantingIngredient(stack) || canDisenchant() && isDisenchantingIngredient(stack);
            }

            @Override
            public int getMaxStackSize(ItemStack stack) {
                return isDisenchantingIngredient(stack) ? 1 : super.getMaxStackSize(stack);
            }
        });
        addPlayerInventory(playerInventory, 23, 95);

        access.execute((level, pos) -> {
            bookCount.set(getBookCount(level, pos));
            hasDisenchanter.set(player.isCreative() || hasDisenchanter(level, pos) ? 1 : 0);
        });
    }

    private void addPlayerInventory(Inventory playerInventory, int leftCol, int topRow) {
        for (int row = 0; row < 3; ++row) {
            for (int col = 0; col < 9; ++col) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, leftCol + col * 18, topRow + row * 18));
            }
        }
        for (int col = 0; col < 9; ++col) {
            addSlot(new Slot(playerInventory, col, leftCol + col * 18, topRow + 58));
        }
    }

    public void setUnlockedEnchantments(Set<Holder<Enchantment>> unlockedEnchantments) {
        var available = new HashSet<Holder<Enchantment>>();
        available.addAll(unlockedEnchantments);
        enchantments.get(EnchantmentTags.IN_ENCHANTING_TABLE).ifPresent(set -> set.forEach(available::add));
        enchantments.listElements().forEach(enchantment -> {
            if (enchantment.is(PenchantEnchantmentTags.ALWAYS_AVAILABLE) || !PenchantmentHelper.canBeStoredOnBook(enchantment))
                available.add(enchantment);
        });
        this.availableEnchantments = Set.copyOf(available);
    }

    public boolean isAvailable(Holder<Enchantment> enchantment) {
        return availableEnchantments.contains(enchantment);
    }

    public List<Holder<Enchantment>> getDisplayedEnchantments() {
        return displayedEnchantments;
    }

    public int getBookCount() {
       return bookCount.get();
    }

    public boolean hasDisenchanter() {
        return hasDisenchanter.get() != 0;
    }

    public ItemStack getEnchantingStack() {
        return enchantSlots.getItem(0);
    }

    public ItemStack getIngredientStack() {
        return enchantSlots.getItem(1);
    }

    public int getPlayerXp() {
        return player.experienceLevel;
    }

    public boolean canDisenchant() {
        if (!hasDisenchanter()) return false;
        var stack = getEnchantingStack();
        return stack.isEmpty() || !PenchantmentHelper.getEnchantments(stack).isEmpty();
    }

    public boolean isEnchanting() {
        var ingredientStack = getIngredientStack();
        return isEnchantingIngredient(ingredientStack) || ingredientStack.isEmpty();
    }

    public boolean isDisenchanting() {
        return canDisenchant() && isDisenchantingIngredient(getIngredientStack());
    }

    public static boolean isEnchantingIngredient(ItemStack stack) {
        return stack.is(PenchantItemTags.ENCHANTMENT_FUEL);
    }

    public static boolean isDisenchantingIngredient(ItemStack stack) {
        return PenchantmentHelper.isEnchantmentContainer(stack);
    }

    public static Set<Holder<Enchantment>> getUnlockedEnchantments(Level level, BlockPos pos) {
        return PenchantmentHelper.getBookshelfOffsets().stream()
                .filter(offset -> EnchantingTableBlock.isValidBookShelf(level, pos, offset))
                .map(pos::offset)
                .map(level::getBlockEntity)
                .flatMap(entity -> {
                    if (!(entity instanceof ChiseledBookShelfBlockEntity bookshelf)) return Stream.<ItemStack>empty();
                    return java.util.stream.IntStream.range(0, 6).mapToObj(bookshelf::getItem);
                })
                .flatMap(stack -> PenchantmentHelper.getEnchantments(stack).keySet().stream())
                .distinct()
                .filter(enchantment -> !enchantment.is(EnchantmentTags.IN_ENCHANTING_TABLE))
                .collect(Collectors.toSet());
    }

    public static int getBookCount(Level level, BlockPos pos) {
        return floor(PenchantmentHelper.getBookshelfOffsets().stream()
                .filter(offset -> EnchantingTableBlock.isValidBookShelf(level, pos, offset))
                .map(pos::offset)
                .mapToDouble(offsetPos -> PenchantmentHelper.getBookCount(level, offsetPos))
                .sum());
    }

    public static boolean hasDisenchanter(Level level, BlockPos pos) {
        return PenchantmentHelper.getBookshelfOffsets().stream()
                .anyMatch(offset -> level.getBlockState(pos.offset(offset)).is(PenchantBlockTags.DISENCHANTER));
    }

    public void sendEnchantments() {
        access.execute((level, pos) -> {
            var unlockedEnchantments = getUnlockedEnchantments(level, pos);
            var effectiveUnlockedEnchantments = player.isCreative()
                    ? enchantments.listElements().<Holder<Enchantment>>map(Function.identity()).collect(Collectors.toSet())
                    : unlockedEnchantments;
            setUnlockedEnchantments(effectiveUnlockedEnchantments);
            PacketDistributor.sendToPlayer((ServerPlayer) player, new UnlockedEnchantmentsPayload(effectiveUnlockedEnchantments));

            PenchantAdvancements.OPEN_TABLE.trigger((ServerPlayer) player, getBookCount(), unlockedEnchantments);
        });
    }

    public void handleEnchant(Holder<Enchantment> enchantment) {
        var stack = getEnchantingStack();
        if (isEnchanting()) {
            var levelCost = PenchantmentHelper.getXpLevelCost(enchantment);
            if (!player.isCreative() && (
                    !PenchantmentHelper.canEnchant(stack, enchantment, registries)
                            || !availableEnchantments.contains(enchantment)
                            || getIngredientStack().isEmpty()
                            || getBookCount() < PenchantmentHelper.getBookRequirement(enchantment)
                            || getPlayerXp() < levelCost
            )) {
                Penchant.LOGGER.warn("Cannot enchant!");
                return;
            }
            access.execute((level, pos) -> {
                player.onEnchantmentPerformed(stack, levelCost);
                var result = PenchantmentHelper.enchant(stack, enchantment);
                enchantSlots.setItem(0, result);

                if (!player.isCreative())
                    getIngredientStack().shrink(1);

                player.awardStat(Stats.ENCHANT_ITEM);
                if (player instanceof ServerPlayer serverPlayer)
                    CriteriaTriggers.ENCHANTED_ITEM.trigger(serverPlayer, result, levelCost);

                level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
                enchantSlots.setChanged();
                slotsChanged(enchantSlots);
            });
        } else if (isDisenchanting()) {
            var ingredientStack = getIngredientStack();
            if (!player.isCreative() &&
                    (!PenchantmentHelper.hasEnchantment(stack, enchantment)
                    || getBookCount() < PenchantmentHelper.getBookRequirement(enchantment)
                    || !PenchantmentHelper.isCompatibleWithExisting(ingredientStack, enchantment, registries))) {
                Penchant.LOGGER.warn("Cannot disenchant!");
                return;
            }
            access.execute((level, pos) -> {
                var newStack = PenchantmentHelper.updateEnchantments(stack, enchantments -> {
                    enchantments.set(enchantment, 0);
                });
                enchantSlots.setItem(0, newStack);

                enchantSlots.setItem(1, PenchantmentHelper.enchant(ingredientStack, enchantment));

                if (player instanceof ServerPlayer serverPlayer)
                    PenchantAdvancements.EXTRACT_ENCHANTMENT.trigger(serverPlayer, newStack, enchantment);

                level.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 1.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
                enchantSlots.setChanged();
                slotsChanged(enchantSlots);
            });
        } else
            Penchant.LOGGER.warn("Cannot enchant or disenchant, no ingredient is present");
    }

    @Override
    public void slotsChanged(Container container) {
        super.slotsChanged(container);
        if (container != this.enchantSlots) return;
        var stack = getEnchantingStack();
        if (stack.isEmpty()) {
            displayedEnchantments = List.of();
            onSlotsChange.run();
            return;
        }
        if (isEnchanting()) {
            var creative = player.isCreative();
            displayedEnchantments = streamOrdered(enchantments, EnchantmentTags.TOOLTIP_ORDER)
                    .filter(enchantment ->
                            !enchantment.is(PenchantEnchantmentTags.DISABLED) &&
                            PenchantmentHelper.canEnchantItem(stack, enchantment) &&
                            (!enchantment.is(EnchantmentTags.CURSE) || availableEnchantments.contains(enchantment) || PenchantmentHelper.hasEnchantment(stack, enchantment))
                    )
                    .sorted(displayOrder(creative, stack))
                    .toList();
        } else if (isDisenchanting()) {
            displayedEnchantments = streamOrdered(enchantments, EnchantmentTags.TOOLTIP_ORDER)
                    .filter(enchantment -> PenchantmentHelper.hasEnchantment(stack, enchantment))
                    .toList();
        } else {
            displayedEnchantments = List.of();
        }
        onSlotsChange.run();
    }

    private Comparator<Holder<Enchantment>> displayOrder(boolean creative, ItemStack stack) {
        var base = Comparator.<Holder<Enchantment>>comparingInt(enchantment ->
                (!creative && !availableEnchantments.contains(enchantment)) && !PenchantmentHelper.hasEnchantment(stack, enchantment) ? 2
                        : enchantment.is(EnchantmentTags.CURSE) ? 1
                        : 0
        );
        if (!PenchantCompat.ENCHIRIDION_INSTALLED) return base;
        return base.thenComparingInt(enchantment -> -PenchantCompat.getCategoryOrUncategorized(enchantment, registries).value().priority());
    }

    public void setSlotChangeListener(Runnable onSlotsChange) {
        this.onSlotsChange = onSlotsChange;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;

        ItemStack itemStack2 = slot.getItem();
        var itemStack = itemStack2.copy();
        if (index == 0) {
            if (!moveItemStackTo(itemStack2, 2, Inventory.INVENTORY_SIZE + 2, true))
                return ItemStack.EMPTY;
        } else if (index == 1) {
            if (!moveItemStackTo(itemStack2, 2, Inventory.INVENTORY_SIZE + 2, true))
                return ItemStack.EMPTY;
        } else if (isEnchantingIngredient(itemStack2) || !getEnchantingStack().isEmpty() && canDisenchant() && isDisenchantingIngredient(itemStack2)) {
            if (!moveItemStackTo(itemStack2, 1, 2, true))
                return ItemStack.EMPTY;
        } else {
            if (slots.getFirst().hasItem() || !slots.getFirst().mayPlace(itemStack2))
                return ItemStack.EMPTY;

            ItemStack itemStack3 = itemStack2.copyWithCount(1);
            itemStack2.shrink(1);
            slots.getFirst().setByPlayer(itemStack3);
        }

        if (itemStack2.isEmpty())
            slot.setByPlayer(ItemStack.EMPTY);
        else
            slot.setChanged();

        if (itemStack2.getCount() == itemStack.getCount())
            return ItemStack.EMPTY;

        slot.onTake(player, itemStack2);

        return itemStack;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (dropOnClose)
            access.execute((level, blockPos) -> clearContainer(player, enchantSlots));
    }

    @Override
    public boolean stillValid(Player player) {
        if (!dropOnClose) return enchantSlots.stillValid(player);
        return stillValid(access, player, Blocks.ENCHANTING_TABLE);
    }
}
