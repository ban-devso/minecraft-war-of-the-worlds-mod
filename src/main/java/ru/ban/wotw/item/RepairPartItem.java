package ru.ban.wotw.item;

import net.minecraft.world.item.Item;

/** Деталь для ремонта сбитого триножника; применяется ПКМ по машине. */
public class RepairPartItem extends Item {
    public enum Subsystem {
        /** Суставной узел — ноги. */
        LEG,
        /** Бронеплита — колпак и корпус. */
        HULL,
        /** Генератор — тепловой луч. */
        HEAT_RAY
    }

    private final Subsystem subsystem;

    public RepairPartItem(Subsystem subsystem, Properties properties) {
        super(properties);
        this.subsystem = subsystem;
    }

    public Subsystem subsystem() {
        return subsystem;
    }
}
