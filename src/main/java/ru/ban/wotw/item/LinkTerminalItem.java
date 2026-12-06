package ru.ban.wotw.item;

import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import ru.ban.wotw.entity.TripodEntity;

/** Терминал связи: ПКМ — стать владельцем ближайшей свободной машины и сесть в колпак. */
public class LinkTerminalItem extends Item {
    public static final String KEY_LINKED = "message.wotw.link.established";
    public static final String KEY_NONE = "message.wotw.link.none";

    private static final double RANGE = 112.0;

    public LinkTerminalItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isPassenger()) {
            return InteractionResultHolder.pass(stack);
        }
        if (!level.isClientSide) {
            TripodEntity tripod = nearestFree(level, player);
            if (tripod != null && tripod.linkPilot(player)) {
                level.playSound(null, player.getX(), player.getEyeY(), player.getZ(),
                        SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.6f);
                player.displayClientMessage(Component.translatable(KEY_LINKED), true);
            } else {
                player.displayClientMessage(Component.translatable(KEY_NONE), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    private static TripodEntity nearestFree(Level level, Player player) {
        TripodEntity nearest = null;
        double best = RANGE;
        for (TripodEntity tripod : level.getEntitiesOfClass(TripodEntity.class,
                player.getBoundingBox().inflate(RANGE, 2 * RANGE, RANGE))) {
            double distance = Math.hypot(tripod.getX() - player.getX(), tripod.getZ() - player.getZ());
            if (distance < best && tripod.canLink(player)) {
                best = distance;
                nearest = tripod;
            }
        }
        return nearest;
    }
}
