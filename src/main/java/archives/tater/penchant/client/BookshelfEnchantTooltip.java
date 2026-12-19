package archives.tater.penchant.client;

import archives.tater.penchant.mixin.client.bookshelf.ChiseledBookShelfInvoker;
import archives.tater.penchant.util.PenchantmentHelper;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import net.neoforged.neoforge.client.event.RenderGuiEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * While looking at one slot of a chiseled bookshelf, shows a tooltip for that book.
 * The level is included only once it is past 1. The progress bar stays on the item tooltip.
 */
public final class BookshelfEnchantTooltip {
    private BookshelfEnchantTooltip() {}

    public static void render(RenderGuiEvent.Post event) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.screen != null) return;
        if (!(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        var pos = hit.getBlockPos();
        var state = minecraft.level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChiseledBookShelfBlock shelfBlock)) return;
        if (!(minecraft.level.getBlockEntity(pos) instanceof ChiseledBookShelfBlockEntity shelf)) return;
        var slot = ((ChiseledBookShelfInvoker) shelfBlock).penchant$hitSlot(hit, state);
        if (slot.isEmpty()) return;
        var book = shelf.getItem(slot.getAsInt());
        if (book.isEmpty()) return;
        var stored = book.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
        if (stored.isEmpty()) stored = PenchantmentHelper.getEnchantments(book);
        if (stored.isEmpty()) return;

        var lines = new ArrayList<Component>();
        for (var enchantment : stored.keySet()) {
            int level = stored.getLevel(enchantment);
            var name = PenchantmentHelper.getName(enchantment);
            lines.add(level > 1 ? name.copy().append(" ").append(Integer.toString(level)) : name);
        }

        var window = minecraft.getWindow();
        var graphics = event.getGuiGraphics();
        graphics.renderTooltip(
                minecraft.font,
                lines,
                Optional.empty(),
                window.getGuiScaledWidth() / 2,
                window.getGuiScaledHeight() / 2
        );
        graphics.flush();
    }
}
