package archives.tater.penchant.mixin.bookshelf;

import archives.tater.penchant.bookshelf.BookshelfChime;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

@Mixin(ChiseledBookShelfBlock.class)
public class ChiseledBookShelfBlockMixin {
    @Inject(method = "useItemOn", at = @At("HEAD"))
    private void penchant$captureUnlocks(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<ItemInteractionResult> cir) {
        BookshelfChime.capture(level, pos);
    }

    @Inject(method = "useItemOn", at = @At("RETURN"))
    private void penchant$chimeIfLinked(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<ItemInteractionResult> cir) {
        BookshelfChime.afterPlace(level, pos, cir.getReturnValue().consumesAction());
    }
}
