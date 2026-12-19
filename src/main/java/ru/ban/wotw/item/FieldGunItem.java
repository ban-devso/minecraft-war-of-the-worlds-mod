package ru.ban.wotw.item;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.WotwEntities;
import ru.ban.wotw.entity.FieldGunEntity;

/** Ставит полевую пушку на блок стволом туда, куда смотрит игрок. */
public class FieldGunItem extends Item {
    public FieldGunItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }
        FieldGunEntity gun = WotwEntities.FIELD_GUN.get().create(server);
        if (gun == null) {
            return InteractionResult.FAIL;
        }
        float yaw = context.getPlayer() != null ? context.getPlayer().getYRot() : 0.0f;
        gun.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0.0f);
        gun.setAim(yaw, 0.0f);
        if (!level.noCollision(gun, gun.getBoundingBox())) {
            return InteractionResult.FAIL;
        }
        server.addFreshEntity(gun);
        level.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.6f, 0.6f);
        if (context.getPlayer() == null || !context.getPlayer().getAbilities().instabuild) {
            context.getItemInHand().shrink(1);
        }
        return InteractionResult.CONSUME;
    }
}
