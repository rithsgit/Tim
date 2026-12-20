package com.example.addon.mixin;

import java.util.List;

import com.example.addon.Tim;
import com.example.addon.utils.RegistrySettingCompat;
import com.example.addon.utils.RegistrySettingState;
import com.example.addon.utils.SavedRegistryValues;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import net.minecraft.nbt.NbtCompound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Setting.class, remap = false)
public abstract class RegistrySettingMixin<T> implements RegistrySettingState {
    @Shadow public Module module;
    @Shadow protected abstract T parseImpl(String value);
    @Shadow protected abstract boolean isValueValid(T value);

    @Unique private final SavedRegistryValues tim$registryValues = new SavedRegistryValues();
    @Unique private boolean tim$loading;

    @Unique
    private Setting<?> tim$setting() {
        return (Setting<?>) (Object) this;
    }

    @ModifyVariable(method = "fromTag", at = @At("HEAD"), argsOnly = true)
    private NbtCompound tim$hideUnavailable(NbtCompound tag) {
        Setting<?> setting = tim$setting();
        if (module == null || module.category != Tim.CATEGORY || !RegistrySettingCompat.supported(setting)) return tag;

        tim$loading = true;
        boolean single = RegistrySettingCompat.single(setting);
        List<String> values = RegistrySettingCompat.read(tag, single);
        List<String> available = tim$registryValues.capture(values, single, id -> RegistrySettingCompat.available(setting, id));
        if (!tim$registryValues.hasMissing()) return tag;

        Tim.LOG.warn("Preserving unavailable entries in {}.{} for another Minecraft version.", module.name, setting.name);
        if (single) {
            if (module.isActive()) module.toggle();
            available = List.of(RegistrySettingCompat.defaultId(setting));
        }
        NbtCompound copy = tag.copy();
        RegistrySettingCompat.write(copy, single, available);
        return copy;
    }

    @Inject(method = "fromTag", at = @At("RETURN"))
    private void tim$finishLoading(NbtCompound tag, CallbackInfoReturnable<T> cir) {
        tim$loading = false;
    }

    @Inject(method = "toTag", at = @At("RETURN"))
    private void tim$restoreUnavailable(CallbackInfoReturnable<NbtCompound> cir) {
        if (!tim$registryValues.hasMissing()) return;
        Setting<?> setting = tim$setting();
        boolean single = RegistrySettingCompat.single(setting);
        NbtCompound tag = cir.getReturnValue();
        List<String> current = single ? List.of() : RegistrySettingCompat.read(tag, false);
        RegistrySettingCompat.write(tag, single, tim$registryValues.restore(current));
    }

    @Inject(method = "wasChanged", at = @At("HEAD"), cancellable = true)
    private void tim$saveUnavailable(CallbackInfoReturnable<Boolean> cir) {
        if (tim$registryValues.hasMissing()) cir.setReturnValue(true);
    }

    @Inject(method = "reset", at = @At("HEAD"))
    private void tim$resetUnavailable(CallbackInfo ci) {
        tim$registryValues.clear();
    }

    @Inject(method = "set", at = @At("RETURN"))
    private void tim$replaceSingle(T value, CallbackInfoReturnable<Boolean> cir) {
        if (!tim$loading && cir.getReturnValue() && tim$registryValues.hasMissingSingle()) tim$registryValues.clear();
    }

    @Inject(method = "parse", at = @At("RETURN"))
    private void tim$parseReplacement(String value, CallbackInfoReturnable<Boolean> cir) {
        if (tim$loading || !cir.getReturnValue() || !tim$registryValues.hasMissingSingle()) return;
        T parsed = parseImpl(value);
        if (parsed != null && isValueValid(parsed)) tim$registryValues.clear();
    }

    @Override
    public boolean tim$hasMissing() {
        return tim$registryValues.hasMissing();
    }

    @Override
    public boolean tim$hasMissingSingle() {
        return tim$registryValues.hasMissingSingle();
    }
}
