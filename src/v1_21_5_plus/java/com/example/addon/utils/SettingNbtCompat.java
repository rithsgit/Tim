package com.example.addon.utils;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;

final class SettingNbtCompat {
    private SettingNbtCompat() {}

    static String readString(NbtCompound tag) {
        return tag.getString("value", "");
    }

    static List<String> readList(NbtCompound tag) {
        List<String> values = new ArrayList<>();
        for (NbtElement element : tag.getListOrEmpty("value")) values.add(element.asString().orElseThrow());
        return values;
    }

    static void writeString(NbtCompound tag, String value) {
        tag.putString("value", value);
    }

    static void writeList(NbtCompound tag, List<String> values) {
        NbtList list = new NbtList();
        for (String value : values) list.add(NbtString.of(value));
        tag.put("value", list);
    }
}
