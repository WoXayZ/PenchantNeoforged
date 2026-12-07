package archives.tater.penchant.compat;

import archives.tater.penchant.component.EnchantmentProgress;
import archives.tater.penchant.registry.PenchantEnchantmentTags;

import dev.toapuro.mekanism_enchantable_machines.capability.EnchantmentCapability;

import mekanism.common.tile.base.TileEntityMekanism;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Mekanism Enchantable Machines keeps the enchantments on the placed block. An active machine gains one point
 * of progress each second. Blast Protection also gains one point each time an explosion reaches the block.
 * The dropped item receives that progress: the machine loot only copies the enchantments.
 */
public final class MekanismMachinesProgress {
    private static final String TAG = "penchant:progress";
    private static final Map<BlockEntity, State> STATES = new WeakHashMap<>();
    private static final Map<Explosion, Set<BlockPos>> BLASTS = new WeakHashMap<>();

    private MekanismMachinesProgress() {}

    public static void onServerTick(TileEntityMekanism tile) {
        Level level = tile.getLevel();
        if (level == null || level.isClientSide() || !tile.getActive()) return;
        EnchantmentCapability capability = tile.getCapability(EnchantmentCapability.CAPABILITY).orElse(null);
        if (capability == null || !capability.isEnchanted()) return;

        State state = STATES.computeIfAbsent(tile, ignored -> new State());
        if (++state.work < 20) return;
        state.work = 0;
        grant(tile, capability, state, null);
    }

    /** One point of Blast Protection per explosion that reaches the machine, even when it is idle. */
    public static void onExplosionFinished(Explosion explosion, Level level, double x, double y, double z, float radius) {
        if (level.isClientSide() || radius <= 0) return;
        int reach = Mth.ceil(radius);
        BlockPos origin = BlockPos.containing(x, y, z);
        double limit = (double) radius * radius;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-reach, -reach, -reach), origin.offset(reach, reach, reach))) {
            if (pos.distToCenterSqr(x, y, z) > limit) continue;
            onExplosion(level, pos, explosion);
        }
    }

    private static void onExplosion(Level level, BlockPos pos, Explosion explosion) {
        if (explosion == null || level.isClientSide()) return;
        BlockPos key = pos.immutable();
        if (!BLASTS.computeIfAbsent(explosion, ignored -> new HashSet<>()).add(key)) return;
        BlockEntity be = level.getBlockEntity(key);
        if (!(be instanceof TileEntityMekanism)) return;
        EnchantmentCapability capability = be.getCapability(EnchantmentCapability.CAPABILITY).orElse(null);
        if (capability == null || !capability.hasEnchantment(Enchantments.BLAST_PROTECTION)) return;
        grant(be, capability, STATES.computeIfAbsent(be, ignored -> new State()), Enchantments.BLAST_PROTECTION);
    }

    public static void capturePlaced(Level level, BlockPos pos, ItemStack stack) {
        if (level.isClientSide() || stack == null || stack.isEmpty()) return;
        EnchantmentProgress progress = EnchantmentProgress.getProgress(stack);
        if (progress == EnchantmentProgress.EMPTY) return;
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null || !be.getCapability(EnchantmentCapability.CAPABILITY).isPresent()) return;
        STATES.computeIfAbsent(be, ignored -> new State()).progress = progress;
        be.setChanged();
    }

    public static void copyOntoDrops(@Nullable BlockEntity be, List<ItemStack> drops) {
        if (be == null || drops == null || drops.isEmpty()) return;
        Map<Enchantment, Integer> levels = new HashMap<>();
        EnchantmentCapability capability = be.getCapability(EnchantmentCapability.CAPABILITY).orElse(null);
        if (capability != null) {
            var entries = capability.getEnchantmentEntries();
            if (entries != null) {
                for (var entry : entries)
                    levels.put(entry.enchantment(), entry.level());
            }
        }
        State state = STATES.get(be);
        boolean hasProgress = state != null && state.progress != null && state.progress != EnchantmentProgress.EMPTY;
        if (levels.isEmpty() && !hasProgress) return;
        for (ItemStack stack : drops) {
            if (stack.isEmpty()) continue;
            // The machines mod copies levels with ItemStack.enchant, which Penchant caps at 1.
            if (!levels.isEmpty()) EnchantmentHelper.setEnchantments(new HashMap<>(levels), stack);
            if (hasProgress && !EnchantmentHelper.getEnchantments(stack).isEmpty())
                EnchantmentProgress.setProgress(stack, state.progress);
        }
    }

    public static void write(BlockEntity be, CompoundTag compound) {
        State state = STATES.get(be);
        if (state == null || state.progress == null || state.progress == EnchantmentProgress.EMPTY) return;
        ItemStack carrier = new ItemStack(Items.PAPER);
        EnchantmentProgress.setProgress(carrier, state.progress);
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

    private static void grant(BlockEntity be, EnchantmentCapability capability, State state, @Nullable Enchantment only) {
        Map<Enchantment, Integer> enchantments = new HashMap<>();
        var entries = capability.getEnchantmentEntries();
        if (entries == null || entries.isEmpty()) return;
        for (var entry : entries)
            enchantments.put(entry.enchantment(), entry.level());
        if (only != null && !enchantments.containsKey(only)) return;

        ItemStack stack = new ItemStack(be.getBlockState().getBlock().asItem());
        if (stack.isEmpty()) stack = new ItemStack(Items.PAPER);
        EnchantmentHelper.setEnchantments(new HashMap<>(enchantments), stack);
        if (state.progress != null) EnchantmentProgress.setProgress(stack, state.progress);
        if (only == null) {
            EnchantmentProgress.addToProgress(stack, 1, null);
        } else if (!PenchantEnchantmentTags.isNoLeveling(only)) {
            EnchantmentProgress.Mutable mutable = EnchantmentProgress.getProgress(stack).toMutable();
            mutable.addProgress(only, 1);
            Map<Enchantment, Integer> updated = new HashMap<>(enchantments);
            EnchantmentProgress.updateEnchantmentsForStack(mutable, updated, stack, null);
            EnchantmentProgress.setProgress(stack, mutable.toImmutable());
        }
        state.progress = EnchantmentProgress.getProgress(stack);

        if (!EnchantmentHelper.getEnchantments(stack).equals(enchantments))
            capability.loadFromList(stack.getEnchantmentTags());
        be.setChanged();
    }

    private static final class State {
        private int work;
        private @Nullable EnchantmentProgress progress;
    }
}
