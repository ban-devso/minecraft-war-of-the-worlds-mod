package ru.ban.wotw.item;

import net.minecraft.world.item.Item;

/** Снаряд полевой пушки: фугас или шрапнель. */
public class ShellItem extends Item {
    public enum Kind {
        HIGH_EXPLOSIVE, SHRAPNEL
    }

    private final Kind kind;

    public ShellItem(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
