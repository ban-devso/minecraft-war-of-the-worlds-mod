package ru.ban.wotw.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import ru.ban.wotw.entity.tripod.TripodDamage;

/** Хитбокс части триножника; урон уходит родителю с множителем зоны. */
public class TripodPart extends PartEntity<TripodEntity> {
    private final TripodDamage.Zone zone;
    private final int leg;
    private final EntityDimensions size;

    public TripodPart(TripodEntity parent, TripodDamage.Zone zone, int leg, float width, float height) {
        super(parent);
        this.zone = zone;
        this.leg = leg;
        this.size = EntityDimensions.scalable(width, height);
        refreshDimensions();
    }

    public TripodDamage.Zone zone() {
        return zone;
    }

    public int leg() {
        return leg;
    }

    /** Ставит центр хитбокса в точку, сохраняя прошлую позицию для интерполяции. */
    void moveCenterTo(Vec3 center) {
        xo = getX();
        yo = getY();
        zo = getZ();
        xOld = xo;
        yOld = yo;
        zOld = zo;
        setPos(center.x, center.y - size.height() * 0.5, center.z);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public boolean isPickable() {
        return zone != TripodDamage.Zone.TENTACLE || getParent().isGrabbing();
    }

    /** Ноги, корпус и колпак твёрдые: сквозь машину не пройти, на неё можно встать. */
    @Override
    public boolean canBeCollidedWith() {
        return zone != TripodDamage.Zone.TENTACLE;
    }

    @Override
    public ItemStack getPickResult() {
        return getParent().getPickResult();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !isInvulnerableTo(source) && getParent().hurtPart(this, source, amount);
    }

    /** ПКМ по любой части — по машине целиком (ремонт деталью). */
    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        return getParent().interact(player, hand);
    }

    @Override
    public boolean is(Entity entity) {
        return this == entity || getParent() == entity;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return size;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
