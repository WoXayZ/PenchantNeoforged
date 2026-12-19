package archives.tater.penchant.compat;

import archives.tater.penchant.menu.PenchantmentMenu;
import archives.tater.penchant.registry.PenchantFlag;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.block.entity.BlockEntity;

import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Easy Magic replaces the enchanting table with its own block, so Penchant's table mixin never runs.
 * When the reworked table is on, that block opens Penchant's screen. The item and the lapis stay
 * in the block. The reroll slot is left untouched: Penchant does not roll enchantments.
 */
public final class EasyMagicCompat {
    private EasyMagicCompat() {}

    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!PenchantFlag.REWORKED_TABLE_MENU.isEnabled()) return;
        var level = event.getLevel();
        var pos = event.getPos();
        var id = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock());
        if (!id.getNamespace().equals("easymagic")) return;
        if (!(level.getBlockEntity(pos) instanceof Container container) || container.getContainerSize() < 2) return;
        if (!canOpen(level.getBlockEntity(pos), event.getEntity())) return;

        event.setCanceled(true);
        event.setCancellationResult(level.isClientSide() ? net.minecraft.world.InteractionResult.SUCCESS : net.minecraft.world.InteractionResult.SUCCESS_SERVER);
        if (!(event.getEntity() instanceof ServerPlayer player)) return;

        var access = ContainerLevelAccess.create(level, pos);
        player.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return level.getBlockState(pos).getBlock().getName();
            }

            @Override
            public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player opener) {
                return new PenchantmentMenu(syncId, inventory, access, container, false);
            }
        });
        if (player.containerMenu instanceof PenchantmentMenu menu)
            menu.sendEnchantments();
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
