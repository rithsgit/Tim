package com.example.addon.mixin;

import com.example.addon.modules.visual.Illumood;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WeatherEffectRenderer.class)
public class IllumoodWeatherMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void illumood$disableWeather(CallbackInfo ci) {
        Illumood module = Illumood.get();
        if (module != null && module.shouldDisableWeather()) ci.cancel();
    }
}
