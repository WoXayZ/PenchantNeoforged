package archives.tater.penchant.compat;

import archives.tater.penchant.component.EnchantmentProgress;
import archives.tater.penchant.registry.PenchantComponents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Mekanism Enchantables stores machine enchantments on a block-entity attachment, so the placed machine
 * never takes durability. An active machine gains one point of progress each second. The enchantment
 * attachment is what the machine actually uses; the progress component is what the dropped item keeps.
 */
public final class MekanismMachinesProgress {
    private static final ResourceLocation ENCHANTMENTS_ID = ResourceLocation.fromNamespaceAndPath("mekanismenchantables", "enchantments");
    private static final Map<BlockEntity, Integer> WORK = new WeakHashMap<>();

    private static boolean attachmentResolved;
    private static @Nullable AttachmentType<ItemEnchantments> enchantments;
    private static boolean activeResolved;
    private static @Nullable Method active;

    private MekanismMachinesProgress() {}

    public static void capturePlaced(Level level, BlockPos pos, ItemStack stack) {
        if (level.isClientSide() || stack == null || stack.isEmpty()) return;
        var progress = stack.get(PenchantComponents.ENCHANTMENT_PROGRESS);
        if (progress == null) return;
        var be = level.getBlockEntity(pos);
        if (be != null) storeProgress(be, progress);
    }

    public static void onServerTick(BlockEntity be) {
        var level = be.getLevel();
        if (level == null || level.isClientSide() || !isActive(be)) return;
        var type = enchantments();
        if (type == null || !be.hasData(type)) return;
        var stored = be.getData(type);
        if (stored.isEmpty()) return;

        var work = WORK.getOrDefault(be, 0) + 1;
        if (work < 20) {
            WORK.put(be, work);
            return;
        }
        WORK.put(be, 0);

        var stack = new ItemStack(be.getBlockState().getBlock().asItem());
        if (stack.isEmpty()) return;
        stack.set(DataComponents.ENCHANTMENTS, stored);
        var progress = be.components().get(PenchantComponents.ENCHANTMENT_PROGRESS);
        if (progress != null) stack.set(PenchantComponents.ENCHANTMENT_PROGRESS, progress);
        EnchantmentProgress.addToProgress(stack, 1, null);
        storeProgress(be, stack.get(PenchantComponents.ENCHANTMENT_PROGRESS));

        var updated = stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (updated != stored) be.setData(type, updated);
        be.setChanged();
    }

    private static void storeProgress(BlockEntity be, @Nullable EnchantmentProgress progress) {
        var builder = DataComponentMap.builder().addAll(be.components());
        builder.set(PenchantComponents.ENCHANTMENT_PROGRESS, progress);
        be.setComponents(builder.build());
    }

    @SuppressWarnings("unchecked")
    private static @Nullable AttachmentType<ItemEnchantments> enchantments() {
        if (attachmentResolved) return enchantments;
        attachmentResolved = true;
        var found = NeoForgeRegistries.ATTACHMENT_TYPES.get(ENCHANTMENTS_ID);
        if (found != null) enchantments = (AttachmentType<ItemEnchantments>) found;
        return enchantments;
    }

    private static boolean isActive(BlockEntity be) {
        if (!activeResolved) {
            activeResolved = true;
            try {
                active = Class.forName("mekanism.common.tile.base.TileEntityMekanism").getMethod("getActive");
            } catch (ReflectiveOperationException ignored) {
                active = null;
            }
        }
        if (active == null) return false;
        try {
            return (boolean) active.invoke(be);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
