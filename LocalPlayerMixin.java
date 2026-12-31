package pl.serca.mixin;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pl.serca.SercaHud;

// Sciany i bloki nie wypychaja gracza
@Mixin(LocalPlayer.class)
public class LocalPlayerMixin {
    @Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
    private void serca$bezScian(double x, double z, CallbackInfo ci) {
        if (SercaHud.bezPchaniaAktywne()) ci.cancel();
    }
}
