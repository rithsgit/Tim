package com.example.addon.utils;

import java.util.List;

import meteordevelopment.meteorclient.settings.BlockListSetting;
import meteordevelopment.meteorclient.settings.BlockSetting;
import meteordevelopment.meteorclient.settings.EntityTypeListSetting;
import meteordevelopment.meteorclient.settings.ItemListSetting;
import meteordevelopment.meteorclient.settings.ItemSetting;
import meteordevelopment.meteorclient.settings.Setting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;

public final class RegistrySettingCompat {
    private RegistrySettingCompat() {}

    public static boolean supported(Setting<?> setting) {
        return setting instanceof ItemListSetting || setting instanceof BlockListSetting
            || setting instanceof EntityTypeListSetting || single(setting);
    }

    public static boolean single(Setting<?> setting) {
        return setting instanceof ItemSetting || setting instanceof BlockSetting;
    }

    public static boolean available(Setting<?> setting, String value) {
        Identifier id = Identifier.tryParse(value);
        if (id == null) return false;
        if (setting instanceof ItemListSetting || setting instanceof ItemSetting) return BuiltInRegistries.ITEM.containsKey(id);
        if (setting instanceof BlockListSetting || setting instanceof BlockSetting) return BuiltInRegistries.BLOCK.containsKey(id);
        if (setting instanceof EntityTypeListSetting) return BuiltInRegistries.ENTITY_TYPE.containsKey(id);
        throw new IllegalArgumentException("Unsupported registry setting: " + setting.name);
    }

    public static String defaultId(Setting<?> setting) {
        if (setting instanceof ItemSetting item) return BuiltInRegistries.ITEM.getKey(item.getDefaultValue()).toString();
        if (setting instanceof BlockSetting block) return BuiltInRegistries.BLOCK.getKey(block.getDefaultValue()).toString();
        throw new IllegalArgumentException("Not a single registry setting: " + setting.name);
    }

    public static List<String> read(CompoundTag tag, boolean single) {
        return single ? List.of(SettingNbtCompat.readString(tag)) : SettingNbtCompat.readList(tag);
    }

    public static void write(CompoundTag tag, boolean single, List<String> values) {
        if (single) SettingNbtCompat.writeString(tag, values.get(0));
        else SettingNbtCompat.writeList(tag, values);
    }
}
