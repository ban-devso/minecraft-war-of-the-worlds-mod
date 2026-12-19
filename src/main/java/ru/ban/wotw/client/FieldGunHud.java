package ru.ban.wotw.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.entity.FieldGunEntity;
import ru.ban.wotw.item.ShellItem;

/** Наводчику под прицелом: снаряд, перезарядка, возвышение ствола и подсказка клавиш. */
public final class FieldGunHud {
    public static final String KEY_HE = "hud.wotw.gun.he";
    public static final String KEY_SHRAPNEL = "hud.wotw.gun.shrapnel";
    public static final String KEY_EMPTY = "hud.wotw.gun.empty";
    public static final String KEY_RELOADING = "hud.wotw.gun.reloading";
    public static final String KEY_READY = "hud.wotw.gun.ready";
    public static final String KEY_HINT = "hud.wotw.gun.hint";

    private static final int BAR_WIDTH = 60;
    private static final int OFFSET = 14;
    private static final float SCALE = 0.75f;
    private static final int TEXT = 0xFFD8DCE0;
    private static final int DIM = 0xFF9AA0A8;
    private static final int READY = 0xFF9FE08A;
    private static final int WARN = 0xFFE0A040;
    private static final int TRACK = 0x80303338;
    private static final int OUTLINE = 0xC0000000;
    private static final int FILL = 0xFFE0C070;

    private FieldGunHud() {
    }

    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerAbove(VanillaGuiOverlay.CROSSHAIR.id(), "field_gun",
                (gui, graphics, partialTick, width, height) -> render(graphics, partialTick));
    }

    private static void render(GuiGraphics graphics, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !(mc.player.getVehicle() instanceof FieldGunEntity gun)) {
            return;
        }
        Font font = mc.font;
        int cx = graphics.guiWidth() / 2;
        int top = graphics.guiHeight() / 2 + OFFSET;
        ShellItem.Kind kind = gun.loaded();
        Component shell = Component.translatable(kind == null ? KEY_EMPTY
                : kind == ShellItem.Kind.SHRAPNEL ? KEY_SHRAPNEL : KEY_HE);
        Component state = Component.translatable(gun.isReloading() ? KEY_RELOADING : kind != null ? KEY_READY : "");
        int stateColour = kind != null && !gun.isReloading() ? READY : WARN;
        String elevation = String.format("%+.0f°", gun.aimPitch(1.0f));

        small(graphics, font, shell.getString() + "  " + elevation, cx, top, TEXT);
        if (gun.isReloading()) {
            int left = cx - BAR_WIDTH / 2;
            int y = top + 8;
            graphics.fill(left - 1, y - 1, left + BAR_WIDTH + 1, y + 3, OUTLINE);
            graphics.fill(left, y, left + BAR_WIDTH, y + 2, TRACK);
            graphics.fill(left, y, left + Math.round(BAR_WIDTH * gun.reloadProgress()), y + 2, FILL);
        } else {
            small(graphics, font, state.getString(), cx, top + 8, stateColour);
        }
        small(graphics, font, Component.translatable(KEY_HINT).getString(), cx, top + 17, DIM);
    }

    private static void small(GuiGraphics graphics, Font font, String text, int cx, int y, int colour) {
        if (text.isEmpty()) {
            return;
        }
        graphics.pose().pushPose();
        graphics.pose().translate(cx, y, 0.0f);
        graphics.pose().scale(SCALE, SCALE, 1.0f);
        graphics.drawString(font, text, -font.width(text) / 2, 0, colour, true);
        graphics.pose().popPose();
    }
}
