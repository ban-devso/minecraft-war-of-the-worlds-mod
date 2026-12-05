package ru.ban.wotw.item;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.weapon.HeatRay;

/**
 * Ручной тепловой луч — трофей из разобранной машины. Пока держишь ПКМ, бьёт на
 * handHeatRayRange блоков: поджигает и плавит по правилам луча машины. Энергии нет,
 * ограничен только прочностью.
 */
public class HandHeatRayItem extends Item {
    private static final float DAMAGE = 3.0f;
    private static final int DAMAGE_INTERVAL = 4;
    private static final int SOUND_INTERVAL = 10;
    private static final DustParticleOptions BEAM = new DustParticleOptions(new Vector3f(1.0f, 0.75f, 0.35f), 0.8f);

    public HandHeatRayItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remaining) {
        Vec3 from = user.getEyePosition().add(user.getViewVector(1.0f).scale(0.6)).add(0.0, -0.2, 0.0);
        Vec3 dir = user.getViewVector(1.0f);
        if (level instanceof ServerLevel server) {
            int used = getUseDuration(stack, user) - remaining;
            float damage = used % DAMAGE_INTERVAL == 0 ? DAMAGE : 0.0f;
            Vec3 end = HeatRay.shoot(server, user, from, dir, WotwConfig.HAND_HEAT_RAY_RANGE.get(), damage);
            server.sendParticles(ParticleTypes.FLAME, end.x, end.y, end.z, 2, 0.1, 0.1, 0.1, 0.01);
            if (used % SOUND_INTERVAL == 0) {
                level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.FIRECHARGE_USE,
                        SoundSource.PLAYERS, 0.6f, 1.6f);
            }
            stack.hurtAndBreak(1, user, user.getUsedItemHand() == InteractionHand.MAIN_HAND
                    ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
        } else {
            // Тонкий светящийся след луча на клиенте
            double range = WotwConfig.HAND_HEAT_RAY_RANGE.get();
            for (double d = 1.0; d < range; d += 1.5) {
                Vec3 p = from.add(dir.scale(d));
                level.addParticle(BEAM, p.x, p.y, p.z, 0.0, 0.0, 0.0);
            }
        }
    }
}
