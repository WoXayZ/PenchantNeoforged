package archives.tater.penchant.mixin.compat.mekanismmachines;

import archives.tater.penchant.compat.MekanismMachinesProgress;

import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Explosion.class)
public class ExplosionMixin {
    @Shadow private Level level;
    @Shadow private double x;
    @Shadow private double y;
    @Shadow private double z;
    @Shadow private float radius;

    @Inject(method = "explode", at = @At("RETURN"))
    private void penchant$blastProgress(CallbackInfo ci) {
        MekanismMachinesProgress.onExplosionFinished((Explosion) (Object) this, level, x, y, z, radius);
    }
}
