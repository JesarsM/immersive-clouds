package clouds.smoke.mixin;
import clouds.smoke.SmokeSky;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.ParticlesRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ParticleEngine.class)
abstract class ParticlePass {
    @Inject(method="tick", at=@At("HEAD"))
    private void smoke$tick(CallbackInfo ci) { SmokeSky.INSTANCE.tick(); }
    @Inject(method="extract", at=@At("TAIL"))
    private void smoke$draw(ParticlesRenderState state, Frustum frustum, Camera camera, float partial, CallbackInfo ci) {
        SmokeSky.INSTANCE.draw(state,frustum,camera,partial);
    }
}
