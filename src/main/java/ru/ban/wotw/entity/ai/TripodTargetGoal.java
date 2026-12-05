package ru.ban.wotw.entity.ai;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.phys.AABB;
import ru.ban.wotw.entity.TripodEntity;

/**
 * Поиск ближайшей цели с большим охватом по высоте: штатный ищет ±4 блока
 * от хитбокса, а хитбокс триножника маленький и стоит у земли между ногами.
 */
public class TripodTargetGoal<T extends LivingEntity> extends NearestAttackableTargetGoal<T> {
    private static final double VERTICAL_FRACTION = 0.5;

    public TripodTargetGoal(TripodEntity tripod, Class<T> type) {
        // Пленники в клетке — уже не цели; ночью видно только то, что в луче фонаря
        super(tripod, type, 10, true, false, e -> !(e.getVehicle() instanceof TripodEntity) && tripod.canSpot(e));
    }

    @Override
    protected AABB getTargetSearchArea(double distance) {
        return mob.getBoundingBox().inflate(distance, distance * VERTICAL_FRACTION, distance);
    }
}
