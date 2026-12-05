package ru.ban.wotw.client.renderer;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.entity.TripodEntity;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Модель собрана в масштабе 1:3, рендерер доводит её до ~30 блоков. */
public class TripodRenderer extends GeoEntityRenderer<TripodEntity> {
    private static final float MODEL_SCALE = 3.0f;
    private static final float SHADOW_RADIUS = 4.0f;

    public TripodRenderer(EntityRendererProvider.Context context) {
        super(context, new DefaultedEntityGeoModel<>(WotwMod.id("tripod")));
        withScale(MODEL_SCALE);
        this.shadowRadius = SHADOW_RADIUS;
    }
}
