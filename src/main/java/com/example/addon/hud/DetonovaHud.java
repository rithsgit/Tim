package com.example.addon.hud;

import com.example.addon.Tim;
import com.example.addon.modules.utility.Detonova;
import com.example.addon.modules.utility.Detonova.SupplySnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.ColorSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.systems.hud.HudElement;
import meteordevelopment.meteorclient.systems.hud.HudElementInfo;
import meteordevelopment.meteorclient.systems.hud.HudRenderer;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

public class DetonovaHud extends HudElement {
    public static final HudElementInfo<DetonovaHud> INFO = new HudElementInfo<>(
        Tim.HUD_GROUP, "detonova", "Displays Detonova's usable TNT and ignition supplies.", DetonovaHud::new
    );

    public enum Layout { Inline, Stacked }
    public enum LabelMode { Text, Icon, Both }

    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final Setting<Double> textScale = HudAppearance.addTextScale(sgGeneral);
    private final Setting<Double> paddingScale = HudAppearance.addPaddingScale(sgGeneral);
    private final Setting<Layout> layout = sgGeneral.add(new EnumSetting.Builder<Layout>()
        .name("layout").description("Arrange the supply rows inline or stacked.")
        .defaultValue(Layout.Stacked).build());
    private final Setting<LabelMode> labelMode = sgGeneral.add(new EnumSetting.Builder<LabelMode>()
        .name("label-mode").description("Show labels, item icons, or both.")
        .defaultValue(LabelMode.Both).build());
    private final Setting<Double> scale = sgGeneral.add(new DoubleSetting.Builder()
        .name("scale").defaultValue(1.0).min(0.25).sliderRange(0.25, 4.0).build());
    private final Setting<Double> iconScale = sgGeneral.add(new DoubleSetting.Builder()
        .name("icon-scale").defaultValue(1.5).min(0.5).sliderRange(0.5, 4.0)
        .visible(() -> labelMode.get() != LabelMode.Text).build());
    private final Setting<Boolean> shadow = sgGeneral.add(new BoolSetting.Builder()
        .name("text-shadow").defaultValue(true).build());
    private final Setting<Boolean> background = sgGeneral.add(new BoolSetting.Builder()
        .name("background").defaultValue(false).build());
    private final Setting<SettingColor> backgroundColor = sgGeneral.add(new ColorSetting.Builder()
        .name("background-color").defaultValue(new SettingColor(0, 0, 0, 80))
        .visible(background::get).build());
    private final Setting<SettingColor> labelColor = sgGeneral.add(new ColorSetting.Builder()
        .name("label-color").defaultValue(new SettingColor(170, 170, 170, 255)).build());
    private final Setting<SettingColor> valueColor = sgGeneral.add(new ColorSetting.Builder()
        .name("value-color").defaultValue(new SettingColor(255, 255, 255, 255)).build());
    private final Setting<SettingColor> warningColor = sgGeneral.add(new ColorSetting.Builder()
        .name("warning-color").defaultValue(new SettingColor(255, 165, 0, 255)).build());
    private final Setting<SettingColor> emptyColor = sgGeneral.add(new ColorSetting.Builder()
        .name("empty-color").defaultValue(new SettingColor(255, 40, 40, 255)).build());
    private final Setting<Boolean> showTnt = sgGeneral.add(new BoolSetting.Builder()
        .name("show-tnt").defaultValue(true).build());
    private final Setting<Boolean> showFlint = sgGeneral.add(new BoolSetting.Builder()
        .name("show-flint-and-steel").defaultValue(true).build());
    private final Setting<Boolean> showCharges = sgGeneral.add(new BoolSetting.Builder()
        .name("show-fire-charges").defaultValue(true).build());

    private record Row(String label, String value, ItemStack icon, SettingColor color) {}

    public DetonovaHud() {
        super(INFO);
    }

    @Override
    public void render(HudRenderer renderer) {
        if (MinecraftClient.getInstance().player == null) {
            setSize(0, 0);
            return;
        }
        Detonova module = Modules.get().get(Detonova.class);
        SupplySnapshot supplies = module.getSupplySnapshot();
        List<Row> rows = new ArrayList<>();
        if (showTnt.get()) {
            SettingColor color = supplies.tnt() == 0 ? emptyColor.get()
                : supplies.tnt() <= module.getLowTntThreshold() ? warningColor.get() : valueColor.get();
            rows.add(new Row("TNT: ", Integer.toString(supplies.tnt()), new ItemStack(Items.TNT), color));
        }
        if (showFlint.get()) {
            double durability = supplies.activeFlintPercent();
            String value = Integer.toString(supplies.flintAndSteel());
            if (durability >= 0) value += String.format(Locale.ROOT, " (%.1f%%)", durability);
            SettingColor color = supplies.flintAndSteel() == 0 && supplies.fireCharges() == 0 ? emptyColor.get()
                : durability >= 0 && durability <= module.getLowDurabilityThreshold() ? warningColor.get() : valueColor.get();
            rows.add(new Row("Flint and steel: ", value, new ItemStack(Items.FLINT_AND_STEEL), color));
        }
        if (showCharges.get()) {
            SettingColor color = supplies.fireCharges() == 0 && supplies.flintAndSteel() == 0 ? emptyColor.get()
                : supplies.fireCharges() > 0 && supplies.fireCharges() <= module.getLowChargeThreshold()
                    ? warningColor.get() : valueColor.get();
            rows.add(new Row("Fire charges: ", Integer.toString(supplies.fireCharges()), new ItemStack(Items.FIRE_CHARGE), color));
        }
        if (rows.isEmpty()) {
            setSize(0, 0);
            return;
        }
        drawRows(renderer, rows);
    }

    private void drawRows(HudRenderer renderer, List<Row> rows) {
        double s = scale.get();
        double textSize = HudAppearance.textScale(s, textScale.get());
        double padH = 4 * s * paddingScale.get(), padV = 2 * s * paddingScale.get();
        double gap = 4 * s, rowGap = 2 * s;
        boolean icons = labelMode.get() != LabelMode.Text;
        boolean labels = labelMode.get() != LabelMode.Icon;
        double iconSize = icons ? 16 * iconScale.get() * s : 0;
        double lineHeight = renderer.textHeight(shadow.get(), textSize);
        double rowHeight = Math.max(lineHeight, iconSize);
        double[] widths = new double[rows.size()];
        double contentWidth = 0;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            widths[i] = (icons ? iconSize + gap : 0)
                + (labels ? renderer.textWidth(row.label(), shadow.get(), textSize) : 0)
                + renderer.textWidth(row.value(), shadow.get(), textSize);
            if (layout.get() == Layout.Inline) contentWidth += widths[i] + (i == 0 ? 0 : gap * 2);
            else contentWidth = Math.max(contentWidth, widths[i]);
        }
        double contentHeight = layout.get() == Layout.Inline ? rowHeight : rowHeight * rows.size() + rowGap * (rows.size() - 1);
        setSize(contentWidth + padH * 2, contentHeight + padV * 2);
        if (background.get()) renderer.quad(x, y, getWidth(), getHeight(), backgroundColor.get());
        double rowX = x + padH, rowY = y + padV;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            double cursor = rowX;
            if (icons) {
                renderer.item(row.icon(), (int) cursor, (int) (rowY + (rowHeight - iconSize) / 2),
                    (float) (iconScale.get() * s), false);
                cursor += iconSize + gap;
            }
            double textY = rowY + (rowHeight - lineHeight) / 2;
            if (labels) {
                renderer.text(row.label(), cursor, textY, labelColor.get(), shadow.get(), textSize);
                cursor += renderer.textWidth(row.label(), shadow.get(), textSize);
            }
            renderer.text(row.value(), cursor, textY, row.color(), shadow.get(), textSize);
            if (layout.get() == Layout.Inline) rowX += widths[i] + gap * 2;
            else rowY += rowHeight + rowGap;
        }
    }
}
