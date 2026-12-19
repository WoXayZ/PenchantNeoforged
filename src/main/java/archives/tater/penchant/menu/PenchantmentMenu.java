package archives.tater.penchant.menu;

import archives.tater.penchant.network.PenchantNetworking;
import archives.tater.penchant.network.SelectEnchantmentPacket;
import archives.tater.penchant.registry.PenchantEnchantmentTags;
import archives.tater.penchant.registry.PenchantFlag;
import archives.tater.penchant.registry.PenchantItemTags;
import archives.tater.penchant.registry.PenchantMenus;
import archives.tater.penchant.util.PenchantmentHelper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EnchantmentTableBlock;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class PenchantmentMenu extends AbstractContainerMenu {
    private final Container enchantSlots;
    private final boolean dropOnClose;

    private final DataSlot bookCount = addDataSlot(DataSlot.standalone());
    private final DataSlot hasDisenchanter = addDataSlot(DataSlot.standalone());
    private final ContainerLevelAccess access;
    private final Player player;
    private Set<Enchantment> availableEnchantments = Set.of();
    private List<Enchantment> displayedEnchantments = List.of();
    private Runnable onSlotsChange = () -> {};
    private int unlockRefreshTicker;

    public static PenchantmentMenu fromNetwork(int id, Inventory inv, FriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        Set<Enchantment> unlocked = readEnchantmentSet(buf);
        int books = buf.readVarInt();
        boolean disenchanter = buf.readBoolean();
        PenchantmentMenu menu = new PenchantmentMenu(id, inv, ContainerLevelAccess.create(inv.player.level(), pos), null, true, false);
        menu.applyClientOpenState(unlocked, books, disenchanter);
        return menu;
    }

    public static void writeOpenData(FriendlyByteBuf buf, Level level, BlockPos pos, Player player) {
        buf.writeBlockPos(pos);
        Set<Enchantment> unlocked = player.getAbilities().instabuild
                ? new HashSet<>(BuiltInRegistries.ENCHANTMENT.stream().toList())
                : getUnlockedEnchantments(level, pos);
        writeEnchantmentSet(buf, unlocked);
        buf.writeVarInt(countBooks(level, pos));
        buf.writeBoolean(player.getAbilities().instabuild || hasDisenchanter(level, pos));
    }

    private static void writeEnchantmentSet(FriendlyByteBuf buf, Set<Enchantment> set) {
        buf.writeVarInt(set.size());
        for (Enchantment enchantment : set) {
            buf.writeVarInt(BuiltInRegistries.ENCHANTMENT.getId(enchantment));
        }
    }

    private static Set<Enchantment> readEnchantmentSet(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        Set<Enchantment> set = new HashSet<>(size);
        for (int i = 0; i < size; i++) {
            Enchantment enchantment = BuiltInRegistries.ENCHANTMENT.byId(buf.readVarInt());
            if (enchantment != null) set.add(enchantment);
        }
        return set;
    }

    public PenchantmentMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, ContainerLevelAccess.NULL, null, true, true);
    }

    public PenchantmentMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access) {
        this(containerId, playerInventory, access, null, true, true);
    }

    /**
     * @param enchantSlots the table inventory, or null for the usual menu that drops its items on close
     * @param dropOnClose false when the slots belong to the block, as Easy Magic's table does.
     *                    Those items stay in the table after the screen closes.
     */
    public PenchantmentMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access, Container enchantSlots, boolean dropOnClose) {
        this(containerId, playerInventory, access, enchantSlots, dropOnClose, true);
    }

    private PenchantmentMenu(int containerId, Inventory playerInventory, ContainerLevelAccess access, Container enchantSlots, boolean dropOnClose, boolean refresh) {
        super(PenchantMenus.PENCHANTMENT_MENU.get(), containerId);
        this.player = playerInventory.player;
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
                return isEnchantingIngredient(stack) || (canDisenchant() && isDisenchantingIngredient(stack));
            }

            @Override
            public int getMaxStackSize(ItemStack stack) {
                return isDisenchantingIngredient(stack) ? 1 : super.getMaxStackSize(stack);
            }
        });

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 23 + col * 18, 95 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 23 + col * 18, 153));
        }

        // Do not send unlock packet here _ it races ahead of the open-container packet and is
        // dropped on the client. Unlocks arrive via writeOpenData / sendEnchantments().
        if (refresh) {
            refreshTableState(false);
        }
    }

    /** Applied on the client from the open-screen buffer (authoritative initial unlocks). */
    public void applyClientOpenState(Set<Enchantment> unlocked, int books, boolean disenchanter) {
        this.availableEnchantments = unlocked;
        this.bookCount.set(books);
        this.hasDisenchanter.set(disenchanter ? 1 : 0);
        rebuildDisplayed();
    }

    /** Force-sync unlocks after the container is open (NeoForge parity). */
    public void sendEnchantments() {
        access.execute((level, pos) -> {
            if (level.isClientSide) return;
            bookCount.set(countBooks(level, pos));
            hasDisenchanter.set(player.getAbilities().instabuild || hasDisenchanter(level, pos) ? 1 : 0);
            Set<Enchantment> unlocked = getUnlockedEnchantments(level, pos);
            availableEnchantments = player.getAbilities().instabuild
                    ? new HashSet<>(BuiltInRegistries.ENCHANTMENT.stream().toList())
                    : unlocked;
            if (player instanceof ServerPlayer serverPlayer) {
                PenchantNetworking.sendUnlocked(serverPlayer, availableEnchantments);
            }
        });
    }

    public void setSlotChangeListener(Runnable listener) {
        this.onSlotsChange = listener;
    }

    public ItemStack getEnchantingStack() {
        return enchantSlots.getItem(0);
    }

    public ItemStack getIngredientStack() {
        return enchantSlots.getItem(1);
    }

    public int getBookCount() {
        return bookCount.get();
    }

    public boolean hasDisenchanter() {
        return hasDisenchanter.get() != 0;
    }

    public int getPlayerXp() {
        return player.experienceLevel;
    }

    public List<Enchantment> getDisplayedEnchantments() {
        return displayedEnchantments;
    }

    public boolean isAvailable(Enchantment enchantment) {
        return player.getAbilities().instabuild || availableEnchantments.contains(enchantment);
    }

    /** Ingredient is fuel (lapis by default) or empty. */
    public boolean isEnchanting() {
        ItemStack ingredient = getIngredientStack();
        return isEnchantingIngredient(ingredient) || ingredient.isEmpty();
    }

    /** Book in ingredient + grindstone nearby + (empty or enchanted) item. */
    public boolean isDisenchanting() {
        return canDisenchant() && isDisenchantingIngredient(getIngredientStack());
    }

    public boolean canDisenchant() {
        if (!hasDisenchanter()) return false;
        ItemStack stack = getEnchantingStack();
        return stack.isEmpty() || !PenchantmentHelper.getEnchantments(stack).isEmpty();
    }

    public static boolean isEnchantingIngredient(ItemStack stack) {
        return stack.is(PenchantItemTags.ENCHANTMENT_FUEL);
    }

    public static boolean isDisenchantingIngredient(ItemStack stack) {
        return PenchantmentHelper.isEnchantmentContainer(stack);
    }

    private void refreshTableState(boolean sendPacket) {
        // Unlocks + bookshelf scans are server-authoritative. The client must not recompute them:
        // chiseled-bookshelf contents are often incomplete client-side, which overwrote the sync
        // packet every second and made Fire Aspect / Looting flicker in/out.
        access.execute((level, pos) -> {
            if (level.isClientSide) return;

            bookCount.set(countBooks(level, pos));
            hasDisenchanter.set(player.getAbilities().instabuild || hasDisenchanter(level, pos) ? 1 : 0);

            Set<Enchantment> unlocked = getUnlockedEnchantments(level, pos);
            Set<Enchantment> next = player.getAbilities().instabuild
                    ? new HashSet<>(BuiltInRegistries.ENCHANTMENT.stream().toList())
                    : unlocked;

            // Only sync when the set actually changes _ resending every second rebuilt the
            // slot widgets and made enchantment hover tooltips flicker.
            if (next.equals(availableEnchantments)) return;
            availableEnchantments = next;

            if (sendPacket && player instanceof ServerPlayer serverPlayer) {
                PenchantNetworking.sendUnlocked(serverPlayer, availableEnchantments);
            }
        });
        if (access == ContainerLevelAccess.NULL && player.getAbilities().instabuild) {
            availableEnchantments = new HashSet<>(BuiltInRegistries.ENCHANTMENT.stream().toList());
        }
    }

    public void setUnlockedFromClient(Set<Enchantment> unlocked) {
        if (unlocked.equals(availableEnchantments)) return;
        this.availableEnchantments = unlocked;
        rebuildDisplayed();
        onSlotsChange.run();
    }

    private static boolean isValidShelfOffset(Level level, BlockPos tablePos, BlockPos offset) {
        if (PenchantFlag.LENIENT_BOOKSHELF_PLACEMENT.isEnabled()) {
            return true;
        }
        return EnchantmentTableBlock.isValidBookShelf(level, tablePos, offset);
    }

    private static int countBooks(Level level, BlockPos tablePos) {
        int count = 0;
        for (BlockPos offset : PenchantmentHelper.bookshelfOffsets()) {
            if (!isValidShelfOffset(level, tablePos, offset)) continue;
            BlockPos pos = tablePos.offset(offset);
            var state = level.getBlockState(pos);
            if (state.is(Blocks.BOOKSHELF)) {
                count += 3;
            } else if (state.is(Blocks.CHISELED_BOOKSHELF) && level.getBlockEntity(pos) instanceof ChiseledBookShelfBlockEntity shelf) {
                for (int i = 0; i < shelf.getContainerSize(); i++) {
                    if (!shelf.getItem(i).isEmpty()) count++;
                }
            } else if (state.getBlock() instanceof net.minecraft.world.level.block.LecternBlock && state.hasProperty(net.minecraft.world.level.block.LecternBlock.HAS_BOOK)) {
                count += PenchantmentHelper.lecternBookCount(state);
            } else if (PenchantmentHelper.isBookshelfPowerProvider(state)) {
                count += 1;
            } else {
                float bonus = state.getEnchantPowerBonus(level, pos);
                if (bonus > 0f) {
                    count += (int) Math.floor(3 * bonus);
                }
            }
        }
        return count;
    }

    public static boolean hasDisenchanter(Level level, BlockPos tablePos) {
        for (BlockPos offset : PenchantmentHelper.bookshelfOffsets()) {
            if (level.getBlockState(tablePos.offset(offset)).is(Blocks.GRINDSTONE)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Base pool (in enchanting table) + enchantments in nearby chiseled bookshelves.
     * With loot rework: base = {@code #penchant:common} only.
     */
    public static Set<Enchantment> getUnlockedEnchantments(Level level, BlockPos tablePos) {
        Set<Enchantment> unlocked = new HashSet<>();

        BuiltInRegistries.ENCHANTMENT.forEach(enchantment -> {
            if (PenchantEnchantmentTags.isDisabled(enchantment)) return;
            if (PenchantEnchantmentTags.isAlwaysAvailable(enchantment) || !PenchantmentHelper.canBeStoredOnBook(enchantment)) {
                unlocked.add(enchantment);
            } else if (PenchantFlag.LOOT_REWORK.isEnabled()) {
                if (PenchantEnchantmentTags.isCommon(enchantment)) unlocked.add(enchantment);
            } else if (!enchantment.isTreasureOnly() && !enchantment.isCurse() && enchantment.isDiscoverable()) {
                unlocked.add(enchantment);
            }
        });

        for (BlockPos offset : PenchantmentHelper.bookshelfOffsets()) {
            if (!isValidShelfOffset(level, tablePos, offset)) continue;
            BlockPos pos = tablePos.offset(offset);
            if (!(level.getBlockEntity(pos) instanceof ChiseledBookShelfBlockEntity shelf)) continue;
            for (int i = 0; i < shelf.getContainerSize(); i++) {
                ItemStack book = shelf.getItem(i);
                if (book.isEmpty()) continue;
                for (Enchantment enchantment : EnchantmentHelper.getEnchantments(book).keySet()) {
                    if (!PenchantEnchantmentTags.isDisabled(enchantment)) {
                        unlocked.add(enchantment);
                    }
                }
            }
        }
        return unlocked;
    }

    public void clientSelect(Enchantment enchantment) {
        PenchantNetworking.sendToServer(new SelectEnchantmentPacket(BuiltInRegistries.ENCHANTMENT.getId(enchantment)));
    }

    public void handleEnchant(Enchantment enchantment) {
        ItemStack stack = getEnchantingStack();
        if (stack.isEmpty()) return;

        // Re-read chiseled bookshelves so newly placed books unlock immediately
        refreshTableState(false);

        if (isDisenchanting()) {
            if (!PenchantmentHelper.hasEnchantment(stack, enchantment)) return;
            boolean creative = player.getAbilities().instabuild;
            int booksNeeded = PenchantmentHelper.getBookRequirement(enchantment);
            if (!creative && getBookCount() < booksNeeded) return;

            Map<Enchantment, Integer> map = new java.util.HashMap<>(PenchantmentHelper.getEnchantments(stack));
            int enchantLevel = map.getOrDefault(enchantment, 1);
            map.remove(enchantment);
            // Vanilla setEnchantments only adds to an enchanted book's StoredEnchantments.
            // An empty map clears "Enchantments" and leaves the book unchanged, so the
            // same book can be copied onto another book and ground for XP forever.
            if (stack.is(Items.ENCHANTED_BOOK)) {
                stack.removeTagKey(EnchantedBookItem.TAG_STORED_ENCHANTMENTS);
            }
            if (!map.isEmpty() || !stack.is(Items.ENCHANTED_BOOK)) {
                EnchantmentHelper.setEnchantments(map, stack);
            }

            ItemStack ingredient = getIngredientStack();
            ItemStack out = PenchantmentHelper.enchant(ingredient.isEmpty() ? new ItemStack(Items.BOOK) : ingredient.copyWithCount(1), enchantment, enchantLevel);
            if (ingredient.getCount() <= 1) enchantSlots.setItem(1, out);
            else {
                ingredient.shrink(1);
                if (!player.getInventory().add(out)) player.drop(out, false);
            }
            enchantSlots.setItem(0, PenchantmentHelper.fixBookType(stack));
            access.execute((world, pos) -> world.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 1f, 1f));
            enchantSlots.setChanged();
            return;
        }

        if (!isEnchanting()) return;
        if (getIngredientStack().isEmpty() && !player.getAbilities().instabuild) return;
        if (!player.getAbilities().instabuild && !isEnchantingIngredient(getIngredientStack())) return;
        if (!isAvailable(enchantment)) return;
        if (!PenchantmentHelper.canEnchant(stack, enchantment)) return;

        boolean creative = player.getAbilities().instabuild;
        int xpCost = PenchantmentHelper.getXpLevelCost(enchantment);
        int booksNeeded = PenchantmentHelper.getBookRequirement(enchantment);
        if (!creative) {
            if (player.experienceLevel < xpCost) return;
            if (getBookCount() < booksNeeded) return;
        }

        ItemStack result = PenchantmentHelper.enchant(stack, enchantment, 1);
        enchantSlots.setItem(0, result);

        if (!creative) {
            player.giveExperienceLevels(-xpCost);
            getIngredientStack().shrink(1);
        }

        access.execute((world, pos) -> world.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1f, 1f));
        enchantSlots.setChanged();
    }

    private void rebuildDisplayed() {
        ItemStack stack = getEnchantingStack();
        if (stack.isEmpty()) {
            displayedEnchantments = List.of();
            return;
        }

        if (isDisenchanting()) {
            displayedEnchantments = PenchantmentHelper.getEnchantments(stack).keySet().stream()
                    .sorted(Comparator.comparing(e -> String.valueOf(BuiltInRegistries.ENCHANTMENT.getKey(e))))
                    .toList();
        } else if (isEnchanting() && (stack.isEnchantable() || PenchantmentHelper.isEnchantmentContainer(stack) || !PenchantmentHelper.getEnchantments(stack).isEmpty())) {
            boolean creative = player.getAbilities().instabuild;
            List<Enchantment> list = new ArrayList<>();
            for (Enchantment enchantment : BuiltInRegistries.ENCHANTMENT) {
                if (PenchantEnchantmentTags.isDisabled(enchantment)) continue;
                if (!PenchantmentHelper.canEnchantItem(stack, enchantment) && !PenchantmentHelper.hasEnchantment(stack, enchantment)) continue;
                if (enchantment.isCurse() && !availableEnchantments.contains(enchantment) && !PenchantmentHelper.hasEnchantment(stack, enchantment)) continue;
                list.add(enchantment);
            }
            list.sort(Comparator
                    .comparingInt((Enchantment e) -> creative || availableEnchantments.contains(e) || PenchantmentHelper.hasEnchantment(stack, e) ? 0 : 2)
                    .thenComparingInt(e -> e.isCurse() ? 1 : 0)
                    .thenComparing(e -> String.valueOf(BuiltInRegistries.ENCHANTMENT.getKey(e))));
            displayedEnchantments = list;
        } else {
            displayedEnchantments = List.of();
        }
    }

    @Override
    public void slotsChanged(Container container) {
        super.slotsChanged(container);
        if (container != enchantSlots) return;
        refreshTableState(true);
        rebuildDisplayed();
        onSlotsChange.run();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            if (index < 2) {
                if (!moveItemStackTo(stack, 2, slots.size(), true)) return ItemStack.EMPTY;
            } else if (isEnchantingIngredient(stack) || (canDisenchant() && isDisenchantingIngredient(stack))) {
                if (!moveItemStackTo(stack, 1, 2, false)) return ItemStack.EMPTY;
            } else {
                if (!getEnchantingStack().isEmpty()) return ItemStack.EMPTY;
                ItemStack one = stack.copyWithCount(1);
                stack.shrink(1);
                slots.get(0).setByPlayer(one);
            }
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        if (!player.level().isClientSide && (++unlockRefreshTicker % 20) == 0) {
            refreshTableState(true);
        }
        if (!dropOnClose) return enchantSlots.stillValid(player);
        return stillValid(access, player, Blocks.ENCHANTING_TABLE);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (dropOnClose)
            access.execute((level, pos) -> clearContainer(player, enchantSlots));
    }
}
