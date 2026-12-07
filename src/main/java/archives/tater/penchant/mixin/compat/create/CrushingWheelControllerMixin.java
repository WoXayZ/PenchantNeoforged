package archives.tater.penchant.mixin.compat.create;

import archives.tater.penchant.compat.CreateMachineryProgress;

import io.github.cotrin8672.cem.content.block.crusher.EnchantableCrushingWheelControllerBlockEntity;

import net.minecraft.world.level.block.entity.BlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EnchantableCrushingWheelControllerBlockEntity.class, remap = false)
public class CrushingWheelControllerMixin {
    @Inject(method = "applyRecipe", at = @At("HEAD"))
    private void penchant$crushed(CallbackInfo ci) {
        CreateMachineryProgress.onCrushed((BlockEntity) (Object) this);
    }
}
