package com.example.addon.mixin;

import com.example.addon.Tim;
import com.example.addon.utils.RegistrySettingState;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.Settings;
import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Module.class, remap = false)
public abstract class RegistryModuleMixin {
    @Shadow @Final public Category category;
    @Shadow @Final public Settings settings;
    @Shadow public abstract boolean isActive();
    @Shadow public abstract void error(String message, Object... args);

    @Inject(method = "toggle", at = @At("HEAD"), cancellable = true)
    private void tim$blockUnavailableSingle(CallbackInfo ci) {
        if (category != Tim.CATEGORY || isActive()) return;
        for (SettingGroup group : settings) {
            for (Setting<?> setting : group) {
                if (setting instanceof RegistrySettingState state && state.tim$hasMissingSingle()) {
                    error("Select an available replacement for %s before enabling this module.", setting.title);
                    Tim.LOG.warn("Cannot enable module with unavailable selection: {}", setting.name);
                    ci.cancel();
                    return;
                }
            }
        }
    }
}
