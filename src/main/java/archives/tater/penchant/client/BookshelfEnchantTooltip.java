package archives.tater.penchant.client;

import archives.tater.penchant.util.PenchantmentHelper;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderGuiEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * While looking at one slot of a chiseled bookshelf, shows a tooltip for that book.
 * The level is included only once it is past 1. The progress bar stays on the item tooltip.
 *
 * <p>1.20.1 {@code ChiseledBookShelfBlock.getHitSlot} takes a {@link Vec2}, not a hit result,
 * so the vanilla hit-slot math is repeated here.
 */
public final class BookshelfEnchantTooltip {
    private BookshelfEnchantTooltip() {}

    public static void render(RenderGuiEvent.Post event) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.screen != null) return;
        if (!(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        var pos = hit.getBlockPos();
        var state = minecraft.level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChiseledBookShelfBlock)) return;
        if (!(minecraft.level.getBlockEntity(pos) instanceof ChiseledBookShelfBlockEntity shelf)) return;
        var slot = hitSlot(hit, state);
        if (slot.isEmpty()) return;
        var book = shelf.getItem(slot.getAsInt());
        if (book.isEmpty()) return;
        var stored = PenchantmentHelper.getEnchantments(book);
        if (stored.isEmpty()) return;

        var lines = new ArrayList<Component>();
        for (var entry : stored.entrySet()) {
            int level = entry.getValue();
            var name = PenchantmentHelper.getName(entry.getKey());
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

    private static java.util.OptionalInt hitSlot(BlockHitResult hit, BlockState state) {
        return relativeHit(hit, state.getValue(HorizontalDirectionalBlock.FACING)).map(coords -> {
            int row = coords.y >= 0.5F ? 0 : 1;
            int column = coords.x < 0.375F ? 0 : coords.x < 0.6875F ? 1 : 2;
            return java.util.OptionalInt.of(column + row * 3);
        }).orElseGet(java.util.OptionalInt::empty);
    }

    private static Optional<Vec2> relativeHit(BlockHitResult hit, Direction facing) {
        Direction direction = hit.getDirection();
        if (facing != direction) return Optional.empty();
        BlockPos blockpos = hit.getBlockPos().relative(direction);
        Vec3 vec3 = hit.getLocation().subtract(blockpos.getX(), blockpos.getY(), blockpos.getZ());
        return switch (direction) {
            case NORTH -> Optional.of(new Vec2((float) (1.0D - vec3.x()), (float) vec3.y()));
            case SOUTH -> Optional.of(new Vec2((float) vec3.x(), (float) vec3.y()));
            case WEST -> Optional.of(new Vec2((float) vec3.z(), (float) vec3.y()));
            case EAST -> Optional.of(new Vec2((float) (1.0D - vec3.z()), (float) vec3.y()));
            case DOWN, UP -> Optional.empty();
        };
    }
}
