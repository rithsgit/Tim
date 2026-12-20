package com.example.addon.utils;

import java.util.Collection;

import meteordevelopment.meteorclient.settings.Setting;

public interface RegistrySettingState {
    boolean tim$hasMissing();
    boolean tim$hasMissingSingle();

    static boolean isTrulyEmpty(Setting<? extends Collection<?>> setting) {
        return SavedRegistryValues.isTrulyEmpty(setting.get(),
            setting instanceof RegistrySettingState state && state.tim$hasMissing());
    }
}
