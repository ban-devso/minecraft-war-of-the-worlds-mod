package ru.ban.wotw.client.renderer;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import ru.ban.wotw.client.model.TripodModel;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Модель собрана в масштабе 1:3, рендерер доводит её до ~30 блоков. */
public class TripodRenderer extends GeoEntityRenderer<TripodEntity> {
    private static final float SHADOW_RADIUS = 4.0f;

    public TripodRenderer(EntityRendererProvider.Context context) {
        super(context, new TripodModel());
        withScale(TripodGeometry.MODEL_SCALE);
        this.shadowRadius = SHADOW_RADIUS;
    }
}
