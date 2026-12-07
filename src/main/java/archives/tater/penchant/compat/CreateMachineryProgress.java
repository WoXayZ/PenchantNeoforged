package archives.tater.penchant.compat;

import archives.tater.penchant.component.EnchantmentProgress;
import archives.tater.penchant.registry.PenchantComponents;

import com.mojang.serialization.DynamicOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import net.neoforged.neoforge.event.level.BlockDropsEvent;

import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Create: Enchantable Machinery keeps the enchantments on the placed block, which never takes durability.
 * A running kinetic machine gains one point of progress each second. Crushing a stack also grants a point per item,
 * on the wheels that hold the enchantment. The dropped item receives that progress: the machine loot only copies
 * the enchantment component.
 */
public final class CreateMachineryProgress {
    private static final String TAG = "penchant:progress";
    private static final Map<Class<?>, Access> ACCESS = new HashMap<>();
    private static final Map<Class<?>, Method> CONTROLLER_SYNC = new HashMap<>();
    private static final Map<BlockEntity, State> STATES = new WeakHashMap<>();
    private static final Access NONE = new Access(null, null);

    private CreateMachineryProgress() {}

    public static void onTick(BlockEntity be, float speed) {
        if (speed == 0) return;
        grant(be, 1, true);
    }

    /** One crushed item. Progress goes to the neighboring wheels, which are the items the player enchanted. */
    public static void onCrushed(BlockEntity controller) {
        var level = controller.getLevel();
        if (level == null || level.isClientSide()) return;
        var pos = controller.getBlockPos();
        for (var direction : Direction.values()) {
            var neighbor = level.getBlockEntity(pos.relative(direction));
            if (neighbor != null) grant(neighbor, 1, false);
        }
    }

    public static void capturePlaced(Level level, BlockPos pos, ItemStack stack) {
        if (level.isClientSide() || stack == null || stack.isEmpty()) return;
        var progress = stack.get(PenchantComponents.ENCHANTMENT_PROGRESS);
        if (progress == null) return;
        var be = level.getBlockEntity(pos);
        if (be == null || access(be.getClass()) == NONE) return;
        var state = STATES.computeIfAbsent(be, ignored -> new State());
        state.progress = progress;
    }

    public static void onBlockDrops(BlockDropsEvent event) {
        var be = event.getBlockEntity();
        if (be == null) return;
        var progress = progressOf(be);
        if (progress == null) return;
        for (var entity : event.getDrops()) {
            var stack = entity.getItem();
            if (stack.isEmpty() || stack.getEnchantments().isEmpty()) continue;
            stack = stack.copy();
            stack.set(PenchantComponents.ENCHANTMENT_PROGRESS, progress);
            entity.setItem(stack);
        }
    }

    public static void write(BlockEntity be, CompoundTag compound, HolderLookup.Provider registries) {
        var progress = progressOf(be);
        if (progress == null) return;
        EnchantmentProgress.CODEC.encodeStart(ops(registries), progress)
                .result()
                .ifPresent(tag -> compound.put(TAG, tag));
    }

    public static void read(BlockEntity be, CompoundTag compound, HolderLookup.Provider registries) {
        if (!compound.contains(TAG)) return;
        Tag tag = compound.get(TAG);
        if (tag == null) return;
        EnchantmentProgress.CODEC.parse(ops(registries), tag)
                .result()
                .ifPresent(progress -> {
                    var state = STATES.computeIfAbsent(be, ignored -> new State());
                    state.progress = progress;
                });
    }

    private static void grant(BlockEntity be, int amount, boolean paced) {
        var level = be.getLevel();
        if (level == null || level.isClientSide()) return;
        var access = access(be.getClass());
        if (access == NONE) return;

        ItemEnchantments enchantments;
        try {
            enchantments = (ItemEnchantments) access.get.invoke(be);
        } catch (ReflectiveOperationException e) {
            return;
        }
        if (enchantments == null || enchantments.isEmpty()) return;

        var state = STATES.computeIfAbsent(be, ignored -> new State());
        if (state.progress == null)
            state.progress = be.components().get(PenchantComponents.ENCHANTMENT_PROGRESS);
        if (paced) {
            if (++state.work < 20) return;
            state.work = 0;
        }

        var stack = new ItemStack(be.getBlockState().getBlock().asItem());
        if (stack.isEmpty()) return;
        stack.set(DataComponents.ENCHANTMENTS, enchantments);
        if (state.progress != null)
            stack.set(PenchantComponents.ENCHANTMENT_PROGRESS, state.progress);
        EnchantmentProgress.addToProgress(stack, amount, null);
        state.progress = stack.get(PenchantComponents.ENCHANTMENT_PROGRESS);

        var updated = stack.get(DataComponents.ENCHANTMENTS);
        var leveled = updated != null && updated != enchantments;
        if (leveled) {
            try {
                access.set.invoke(be, updated);
            } catch (ReflectiveOperationException ignored) {
                leveled = false;
                updated = enchantments;
            }
        }
        store(be, updated != null ? updated : enchantments, state.progress);
        if (!state.synced || leveled) {
            syncController(be);
            state.synced = true;
        }
        be.setChanged();
    }

    private static void store(BlockEntity be, ItemEnchantments enchantments, @Nullable EnchantmentProgress progress) {
        var builder = DataComponentMap.builder().addAll(be.components());
        builder.set(DataComponents.ENCHANTMENTS, enchantments);
        if (progress != null) builder.set(PenchantComponents.ENCHANTMENT_PROGRESS, progress);
        be.setComponents(builder.build());
    }

    /**
     * The crushing controller applies Efficiency from its own enchantments, which are copied from the wheels.
     * Placement copies the wheel enchantments after that copy, so the controller would otherwise stay at 0.
     */
    private static void syncController(BlockEntity be) {
        var block = be.getBlockState().getBlock();
        var method = controllerSync(block.getClass());
        if (method == null || be.getLevel() == null) return;
        var state = be.getBlockState();
        var side = state.hasProperty(BlockStateProperties.AXIS) && state.getValue(BlockStateProperties.AXIS) == Direction.Axis.Y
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
        var state = STATES.get(be);
        if (state != null && state.progress != null) return state.progress;
        return be.components().get(PenchantComponents.ENCHANTMENT_PROGRESS);
    }

    private static DynamicOps<Tag> ops(HolderLookup.Provider registries) {
        return registries.createSerializationContext(NbtOps.INSTANCE);
    }

    private static Access access(Class<?> type) {
        var cached = ACCESS.get(type);
        if (cached != null) return cached;
        Access found = NONE;
        try {
            var get = type.getMethod("getEnchantments");
            var set = type.getMethod("setEnchantment", ItemEnchantments.class);
            if (ItemEnchantments.class.isAssignableFrom(get.getReturnType()))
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
