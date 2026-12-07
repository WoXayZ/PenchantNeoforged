package archives.tater.penchant.mixin.compat.create;

import archives.tater.penchant.compat.CreateMachineryProgress;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.level.block.entity.BlockEntity;

@Mixin(targets = "io.github.cotrin8672.cem.content.block.crusher.EnchantableCrushingWheelControllerBlockEntity")
public class CrushingWheelControllerMixin {
    @Inject(method = "applyRecipe", at = @At("HEAD"))
    private void penchant$crushed(CallbackInfo ci) {
        CreateMachineryProgress.onCrushed((BlockEntity) (Object) this);
    }
}
