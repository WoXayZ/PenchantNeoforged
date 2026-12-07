package archives.tater.penchant.compat;

import archives.tater.penchant.component.EnchantmentProgress;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Create: Enchantable Machinery keeps the enchantments on the placed block, which never takes durability.
 * A running kinetic machine gains one point of progress each second. Crushing a stack also grants a point per item,
 * on the wheels that hold the enchantment. The dropped item receives that progress: the machine drop only copies
 * the enchantments.
 */
public final class CreateMachineryProgress {
    private static final String TAG = "penchant:progress";
    private static final Map<Class<?>, Access> ACCESS = new HashMap<>();
    private static final Map<Class<?>, Method> CONTROLLER_SYNC = new HashMap<>();
    private static final Map<BlockEntity, State> STATES = new java.util.WeakHashMap<>();
    private static final Access NONE = new Access(null, null);

    private CreateMachineryProgress() {}

    public static void onTick(BlockEntity be, float speed) {
        if (speed == 0) return;
        grant(be, 1, true);
    }

    /** One crushed item. Progress goes to the neighboring wheels, which are the items the player enchanted. */
    public static void onCrushed(BlockEntity controller) {
        Level level = controller.getLevel();
        if (level == null || level.isClientSide()) return;
        BlockPos pos = controller.getBlockPos();
        for (Direction direction : Direction.values()) {
            BlockEntity neighbor = level.getBlockEntity(pos.relative(direction));
            if (neighbor != null) grant(neighbor, 1, false);
        }
    }

    public static void capturePlaced(Level level, BlockPos pos, ItemStack stack) {
        if (level.isClientSide() || stack == null || stack.isEmpty()) return;
        EnchantmentProgress progress = EnchantmentProgress.getProgress(stack);
        if (progress == EnchantmentProgress.EMPTY) return;
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null || access(be.getClass()) == NONE) return;
        State state = STATES.computeIfAbsent(be, ignored -> new State());
        state.progress = progress;
        be.setChanged();
    }

    public static void copyOntoDrops(@Nullable BlockEntity be, List<ItemStack> drops) {
        if (be == null || drops == null || drops.isEmpty()) return;
        Map<Enchantment, Integer> levels = levelsOf(be);
        EnchantmentProgress progress = progressOf(be);
        boolean hasProgress = progress != null && progress != EnchantmentProgress.EMPTY;
        if (levels.isEmpty() && !hasProgress) return;
        for (ItemStack stack : drops) {
            if (stack.isEmpty()) continue;
            // Create copies levels with ItemStack.enchant, which Penchant caps at 1.
            if (!levels.isEmpty()) EnchantmentHelper.setEnchantments(new HashMap<>(levels), stack);
            if (hasProgress && !EnchantmentHelper.getEnchantments(stack).isEmpty())
                EnchantmentProgress.setProgress(stack, progress);
        }
    }

    public static void write(BlockEntity be, CompoundTag compound) {
        EnchantmentProgress progress = progressOf(be);
        if (progress == null || progress == EnchantmentProgress.EMPTY) return;
        ItemStack carrier = new ItemStack(Items.PAPER);
        EnchantmentProgress.setProgress(carrier, progress);
        CompoundTag root = carrier.getTagElement(EnchantmentProgress.ROOT_KEY);
        if (root != null) compound.put(TAG, root.copy());
    }

    public static void read(BlockEntity be, CompoundTag compound) {
        if (!compound.contains(TAG, CompoundTag.TAG_COMPOUND)) return;
        ItemStack carrier = new ItemStack(Items.PAPER);
        carrier.getOrCreateTag().put(EnchantmentProgress.ROOT_KEY, compound.getCompound(TAG).copy());
        EnchantmentProgress progress = EnchantmentProgress.getProgress(carrier);
        if (progress == EnchantmentProgress.EMPTY) return;
        STATES.computeIfAbsent(be, ignored -> new State()).progress = progress;
    }

    private static void grant(BlockEntity be, int amount, boolean paced) {
        Level level = be.getLevel();
        if (level == null || level.isClientSide()) return;
        Access access = access(be.getClass());
        if (access == NONE) return;

        Map<Enchantment, Integer> enchantments;
        try {
            enchantments = enchantmentsOf(access.get.invoke(be));
        } catch (ReflectiveOperationException e) {
            return;
        }
        if (enchantments.isEmpty()) return;

        State state = STATES.computeIfAbsent(be, ignored -> new State());
        if (paced) {
            if (++state.work < 20) return;
            state.work = 0;
        }

        ItemStack stack = new ItemStack(be.getBlockState().getBlock().asItem());
        if (stack.isEmpty()) stack = new ItemStack(Items.PAPER);
        EnchantmentHelper.setEnchantments(new HashMap<>(enchantments), stack);
        if (state.progress != null) EnchantmentProgress.setProgress(stack, state.progress);
        EnchantmentProgress.addToProgress(stack, amount, null);
        state.progress = EnchantmentProgress.getProgress(stack);

        Map<Enchantment, Integer> updated = EnchantmentHelper.getEnchantments(stack);
        boolean leveled = !updated.equals(enchantments);
        if (leveled) {
            try {
                access.set.invoke(be, stack.getEnchantmentTags());
            } catch (ReflectiveOperationException ignored) {
                leveled = false;
            }
        }
        if (!state.synced || leveled) {
            syncController(be);
            state.synced = true;
        }
        be.setChanged();
    }

    private static Map<Enchantment, Integer> levelsOf(BlockEntity be) {
        Access access = access(be.getClass());
        if (access == NONE) return Map.of();
        try {
            return enchantmentsOf(access.get.invoke(be));
        } catch (ReflectiveOperationException e) {
            return Map.of();
        }
    }

    private static Map<Enchantment, Integer> enchantmentsOf(@Nullable Object value) {
        Map<Enchantment, Integer> enchantments = new HashMap<>();
        if (!(value instanceof List<?> instances)) return enchantments;
        for (Object instance : instances) {
            if (instance instanceof EnchantmentInstance enchantment)
                enchantments.put(enchantment.enchantment, enchantment.level);
        }
        return enchantments;
    }

    /**
     * The crushing controller applies Efficiency from its own enchantments, which are copied from the wheels.
     * Placement copies the wheel enchantments after that copy, so the controller would otherwise stay at 0.
     */
    private static void syncController(BlockEntity be) {
        var block = be.getBlockState().getBlock();
        Method method = controllerSync(block.getClass());
        if (method == null || be.getLevel() == null) return;
        var state = be.getBlockState();
        Direction side = state.hasProperty(BlockStateProperties.AXIS) && state.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y
                ? Direction.NORTH
                : Direction.UP;
        try {
            method.invoke(block, state, be.getLevel(), be.getBlockPos(), side);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    private static @Nullable Method controllerSync(Class<?> type) {
        if (CONTROLLER_SYNC.containsKey(type)) return CONTROLLER_SYNC.get(type);
        Method found = null;
        try {
            found = type.getMethod("updateControllers",
                    net.minecraft.world.level.block.state.BlockState.class,
                    Level.class,
                    BlockPos.class,
                    Direction.class);
        } catch (NoSuchMethodException ignored) {
        }
        CONTROLLER_SYNC.put(type, found);
        return found;
    }

    private static @Nullable EnchantmentProgress progressOf(BlockEntity be) {
        State state = STATES.get(be);
        return state == null ? null : state.progress;
    }

    private static Access access(Class<?> type) {
        Access cached = ACCESS.get(type);
        if (cached != null) return cached;
        Access found = NONE;
        try {
            Method get = type.getMethod("getEnchantments");
            Method set = type.getMethod("setEnchantment", ListTag.class);
            if (List.class.isAssignableFrom(get.getReturnType()))
                found = new Access(get, set);
        } catch (NoSuchMethodException ignored) {
            found = NONE;
        }
        ACCESS.put(type, found);
        return found;
    }

    private static final class State {
        private int work;
        private boolean synced;
        private @Nullable EnchantmentProgress progress;
    }

    private record Access(@Nullable Method get, @Nullable Method set) {}
}
