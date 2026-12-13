package ru.orangesoftware.financisto.icons;

import ru.orangesoftware.financisto.R;

public enum IconColor {
    RED("red", R.color.entity_red, R.string.entity_color_red),
    PEACH("peach", R.color.entity_peach, R.string.entity_color_peach),
    ORANGE("orange", R.color.entity_orange, R.string.entity_color_orange),
    GOLD("gold", R.color.entity_gold, R.string.entity_color_gold),
    LIME("lime", R.color.entity_lime, R.string.entity_color_lime),
    OLIVE("olive", R.color.entity_olive, R.string.entity_color_olive),
    MINT("mint", R.color.entity_mint, R.string.entity_color_mint),
    TEAL("teal", R.color.entity_teal, R.string.entity_color_teal),
    AQUA("aqua", R.color.entity_aqua, R.string.entity_color_aqua),
    BLUE("blue", R.color.entity_blue, R.string.entity_color_blue),
    INDIGO("indigo", R.color.entity_indigo, R.string.entity_color_indigo),
    VIOLET("violet", R.color.entity_violet, R.string.entity_color_violet),
    LILAC("lilac", R.color.entity_lilac, R.string.entity_color_lilac),
    MAGENTA("magenta", R.color.entity_magenta, R.string.entity_color_magenta),
    ROSE("rose", R.color.entity_rose, R.string.entity_color_rose),
    BROWN("brown", R.color.entity_brown, R.string.entity_color_brown),
    SLATE("slate", R.color.entity_slate, R.string.entity_color_slate),
    MONOCHROME("monochrome", R.color.entity_monochrome, R.string.entity_color_monochrome);

    final String key;
    public final int color;
    public final int label;

    IconColor(String key, int color, int label) {
        this.key = key;
        this.color = color;
        this.label = label;
    }
}
