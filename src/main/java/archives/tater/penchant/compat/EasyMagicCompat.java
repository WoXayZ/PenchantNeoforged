package archives.tater.penchant.compat;

import archives.tater.penchant.menu.PenchantmentMenu;
import archives.tater.penchant.registry.PenchantFlag;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.block.EnchantmentTableBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.network.NetworkHooks;

/**
 * Easy Magic 1.20.1 keeps the vanilla enchanting table block and replaces its block entity with a
 * container. Penchant's table mixin would otherwise open a menu that drops those items. When the
 * reworked table is on, that table opens Penchant's screen. The item and the lapis stay in the
 * block. The reroll slot is left untouched: Penchant does not roll enchantments.
 */
public final class EasyMagicCompat {
    private EasyMagicCompat() {}

    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!PenchantFlag.REWORKED_TABLE_MENU.isEnabled()) return;
        var level = event.getLevel();
        var pos = event.getPos();
        if (!(level.getBlockState(pos).getBlock() instanceof EnchantmentTableBlock)) return;
        if (!(level.getBlockEntity(pos) instanceof Container container) || container.getContainerSize() < 2) return;
        if (!canOpen(level.getBlockEntity(pos), event.getEntity())) return;

        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide));
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        var access = ContainerLevelAccess.create(level, pos);
        NetworkHooks.openScreen(player, new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return level.getBlockState(pos).getBlock().getName();
            }

            @Override
            public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player opener) {
                return new PenchantmentMenu(syncId, inventory, access, container, false);
            }
        }, buf -> PenchantmentMenu.writeOpenData(buf, level, pos, player));
        if (player.containerMenu instanceof PenchantmentMenu menu)
            menu.sendEnchantments();
    }

    public static boolean isEasyMagicTable(BlockEntity blockEntity) {
        return blockEntity instanceof Container container && container.getContainerSize() >= 2;
    }

    private static boolean canOpen(BlockEntity blockEntity, Player player) {
        if (blockEntity == null) return false;
        try {
            var method = blockEntity.getClass().getMethod("canOpen", Player.class);
            return !(method.invoke(blockEntity, player) instanceof Boolean allowed) || allowed;
        } catch (ReflectiveOperationException ignored) {
            return true;
        }
    }
}
