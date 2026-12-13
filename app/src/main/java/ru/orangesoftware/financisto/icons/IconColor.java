package ru.orangesoftware.financisto.icons;

import ru.orangesoftware.financisto.R;

public enum IconColor {
    OLIVE("olive", R.color.entity_olive, R.string.entity_color_olive),
    TEAL("teal", R.color.entity_teal, R.string.entity_color_teal),
    AQUA("aqua", R.color.entity_aqua, R.string.entity_color_aqua),
    BLUE("blue", R.color.entity_blue, R.string.entity_color_blue),
    VIOLET("violet", R.color.entity_violet, R.string.entity_color_violet),
    LILAC("lilac", R.color.entity_lilac, R.string.entity_color_lilac),
    ROSE("rose", R.color.entity_rose, R.string.entity_color_rose),
    PEACH("peach", R.color.entity_peach, R.string.entity_color_peach),
    GOLD("gold", R.color.entity_gold, R.string.entity_color_gold),
    MINT("mint", R.color.entity_mint, R.string.entity_color_mint),
    RED("red", R.color.entity_red, R.string.entity_color_red),
    SLATE("slate", R.color.entity_slate, R.string.entity_color_slate);

    final String key;
    public final int color;
    public final int label;

    IconColor(String key, int color, int label) {
        this.key = key;
        this.color = color;
        this.label = label;
    }
}
