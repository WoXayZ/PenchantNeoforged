package archives.tater.penchant.mixin.client.bookshelf;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.OptionalInt;

@Mixin(ChiseledBookShelfBlock.class)
public interface ChiseledBookShelfInvoker {
    @Invoker("getHitSlot")
    OptionalInt penchant$hitSlot(BlockHitResult hit, BlockState state);
}
