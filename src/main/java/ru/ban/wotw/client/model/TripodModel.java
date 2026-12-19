package ru.ban.wotw.client.model;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.client.TripodClientEffects;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodFall;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import ru.ban.wotw.weapon.HeatRay;
import ru.ban.wotw.weapon.TentacleGrab;
import software.bernie.geckolib.core.animation.AnimationState;
import software.bernie.geckolib.core.state.BoneSnapshot;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/** Ноги ставятся IK по стопам с сервера, корпус кренится к переставляемой ноге. */
public class TripodModel extends DefaultedEntityGeoModel<TripodEntity> {
    private static final float PIXELS = 16.0f;
    /** Крен «валящейся» походки, как у табурета, катящегося на ножках. */
    private static final float SWAY_RAD = 4.0f * Mth.DEG_TO_RAD;
    private static final double LEG_SPACING_RAD = Math.toRadians(120.0);
    private static final int TENTACLE_SEGMENTS = 8;
    private static final int HEAT_RAY_SEGMENTS = 8;
    private static final int ARM_SEGMENTS = 10;
    private static final float LIMP_SAG = 0.06f;
    /** Наклон лежащей ноги от горизонтали (доля длины): чуть вверх, чтобы не уходила в землю. */
    private static final float LEG_DIP = -0.07f;
    /** Длина щупальца в блоках модели: 8 сегментов по 8 px. */
    private static final float TENTACLE_LENGTH_MODEL = 64.0f / PIXELS;

    private static final float BRACE_TICKS = 6.0f;
    private static final float BRACE_RELEASE_TICKS = 12.0f;
    private static final List<String> HEAT_RAY_ARM = heatRayArm();
    /** Цепочка костей от корня до запястья, на котором держится генератор. */
    private static final List<String> AIM_CHAIN = aimChain();

    private final Vector3f hipRot = new Vector3f();
    private final Vector3f kneeRot = new Vector3f();
    private final Vector3f footRot = new Vector3f();

    public TripodModel() {
        super(WotwMod.id("tripod"), false);
    }

    @Override
    public void setCustomAnimations(TripodEntity tripod, long instanceId, AnimationState<TripodEntity> state) {
        super.setCustomAnimations(tripod, instanceId, state);
        GeoBone root = bone("root");
        GeoBone body = bone("body");
        if (root == null || body == null) {
            return;
        }
        float partialTick = state.getPartialTick();
        applySway(tripod, body, partialTick);

        float yaw = Mth.rotLerp(partialTick, tripod.yBodyRotO, tripod.yBodyRot);
        GeoBone hood = bone("hood");
        if (hood != null) {
            // Рост yaw сущности в пространстве модели — поворот в обратную сторону
            float headYaw = Mth.rotLerp(partialTick, tripod.yHeadRotO, tripod.yHeadRot);
            hood.setRotY(-Mth.wrapDegrees(headYaw - yaw) * Mth.DEG_TO_RAD);
        }
        Vec3 base = tripod.getPosition(partialTick);
        Matrix4f bodyFrame = local(root).mul(local(body));

        for (int leg = 0; leg < TripodGeometry.LEGS && !tripod.isDowned(); leg++) {
            GeoBone legBone = bone("leg_" + leg);
            GeoBone hip = bone("leg_" + leg + "_hip");
            GeoBone knee = bone("leg_" + leg + "_knee");
            GeoBone foot = bone("leg_" + leg + "_foot");
            if (legBone == null || hip == null || knee == null || foot == null) {
                continue;
            }
            Vec3 ankle = tripod.footPosition(leg, partialTick).add(0.0, TripodGeometry.ANKLE, 0.0).subtract(base);
            Vec3 local = TripodGeometry.worldToModel(ankle.x, ankle.y, ankle.z, yaw).scale(1.0 / TripodGeometry.MODEL_SCALE);
            Vector3f target = new Vector3f((float) local.x, (float) local.y, (float) local.z);

            Matrix4f legFrame = new Matrix4f(bodyFrame).mul(local(legBone));
            LegIk.solve(legFrame, pivot(hip), pivot(knee), pivot(foot), target, hipRot, kneeRot, footRot);
            setRotation(hip, hipRot);
            setRotation(knee, kneeRot);
            setRotation(foot, footRot);
        }
        for (int i = 0; i < TripodGeometry.TENTACLE_ROOTS_PX.size(); i++) {
            GeoBone tentacleRoot = bone("tentacle_" + i);
            if (tentacleRoot != null) {
                tentacleRoot.updateScale(1.0f, 1.0f, 1.0f);
            }
        }
        if (tripod.grabPhase() != TentacleGrab.Phase.IDLE) {
            reachTentacle(tripod, bodyFrame, base, yaw);
        }
        if (tripod.isDowned() || tripod.isLifeless()) {
            hangLimp(tripod, partialTick, bodyFrame, yaw);
        } else {
            braceHeatRayArm(tripod, partialTick);
        }
        GeoBone muzzle = bone("muzzle");
        if (muzzle != null) {
            muzzle.setTrackingMatrices(true);
        }
    }

    /**
     * Сбитая машина: щупальца и руки обмякают и висят вниз по гравитации мира,
     * как бы ни лёг корпус. Цепочка выпрямляется, первый сегмент поворачивается вниз.
     */
    private void hangLimp(TripodEntity tripod, float partialTick, Matrix4f bodyFrame, float yaw) {
        float fall = tripod.isDowned() ? tripod.fallProgress(partialTick) : 0.0f;
        // У сбитой обмякание нарастает с падением, у мёртвой от микробов — сразу
        float weight = tripod.isDowned() ? fall : 1.0f;
        Vec3 down = TripodFall.unrotate(new Vec3(0.0, -1.0, 0.0), tripod.fallDirection(), fall);
        Vec3 downModel = TripodGeometry.worldToModel(down.x, down.y, down.z, yaw);
        Vector3f downDir = new Vector3f((float) downModel.x, (float) downModel.y, (float) downModel.z).normalize();
        for (int i = 0; i < TripodGeometry.TENTACLE_ROOTS_PX.size(); i++) {
            GeoBone root = bone("tentacle_" + i);
            if (root != null) {
                hangChain(new Matrix4f(bodyFrame).mul(local(root)), "tentacle_" + i + "_seg_", TENTACLE_SEGMENTS,
                        downDir, weight);
            }
        }
        if (tripod.isDowned()) {
            layLegs(tripod, fall, bodyFrame);
        }
        GeoBone hood = bone("hood");
        if (hood == null) {
            return;
        }
        Matrix4f hoodFrame = new Matrix4f(bodyFrame).mul(local(hood));
        GeoBone armRoot = bone("arm_l");
        if (armRoot != null) {
            hangChain(new Matrix4f(hoodFrame).mul(local(armRoot)), "arm_l_seg_", ARM_SEGMENTS, downDir, weight);
        }
        GeoBone shoulder = bone("heatray_shoulder");
        if (shoulder != null) {
            hangChain(new Matrix4f(hoodFrame).mul(local(shoulder)), "heatray_seg_", HEAT_RAY_SEGMENTS, downDir, weight);
        }
    }

    /**
     * Ноги сбитой машины ложатся на землю: колено выпрямляется, нога идёт от бедра
     * вниз к земле — с верхнего бока упавшего корпуса она больше не торчит аркой.
     */
    private void layLegs(TripodEntity tripod, float fall, Matrix4f bodyFrame) {
        float yaw = tripod.yBodyRot;
        Vec3 dir = tripod.fallDirection();
        Vec3 pivotRel = tripod.fallPivot(Vec3.ZERO);
        double legLength = TripodGeometry.THIGH + TripodGeometry.SHIN;
        for (int leg = 0; leg < TripodGeometry.LEGS; leg++) {
            GeoBone legBone = bone("leg_" + leg);
            GeoBone hip = bone("leg_" + leg + "_hip");
            GeoBone knee = bone("leg_" + leg + "_knee");
            GeoBone foot = bone("leg_" + leg + "_foot");
            if (legBone == null || hip == null || knee == null || foot == null) {
                continue;
            }
            Matrix4f legFrame = new Matrix4f(bodyFrame).mul(local(legBone));
            Vector3f thighLocal = pivot(knee).sub(pivot(hip));
            Vector3f shinLocal = pivot(foot).sub(pivot(knee));
            // Высота бедра над землёй у лежащей машины
            Vector3f hipModel = legFrame.transformPosition(pivot(hip), new Vector3f());
            Vec3 hipRel = TripodGeometry.modelToWorld(hipModel.x, hipModel.y, hipModel.z, yaw)
                    .scale(TripodGeometry.MODEL_SCALE);
            double height = TripodFall.apply(hipRel, pivotRel, dir, fall).y - pivotRel.y;
            double drop = Mth.clamp(height / legLength, 0.0, 0.95);

            Vector3f rest = legFrame.transformDirection(new Vector3f(thighLocal).add(shinLocal));
            Vec3 restWorld = TripodFall.apply(TripodGeometry.modelToWorld(rest.x, rest.y, rest.z, yaw), Vec3.ZERO,
                    dir, fall);
            Vec3 horizontal = new Vec3(restWorld.x, 0.0, restWorld.z);
            horizontal = horizontal.lengthSqr() < 1.0e-6 ? new Vec3(1.0, 0.0, 0.0) : horizontal.normalize();
            double dip = Math.max(drop, -LEG_DIP);
            Vec3 flat = horizontal.scale(Math.sqrt(1.0 - dip * dip)).add(0.0, -dip, 0.0);
            Vec3 unrotated = TripodFall.unrotate(flat, dir, fall);
            Vec3 back = TripodGeometry.worldToModel(unrotated.x, unrotated.y, unrotated.z, yaw);
            Vector3f wanted = new Matrix4f(legFrame).invert().transformDirection(
                    new Vector3f((float) back.x, (float) back.y, (float) back.z));
            Quaternionf lay = new Quaternionf().rotationTo(new Vector3f(thighLocal).normalize(), wanted.normalize());
            Quaternionf straighten = new Quaternionf().rotationTo(new Vector3f(shinLocal).normalize(),
                    new Vector3f(thighLocal).normalize());
            setRotation(hip, LegIk.toEulerZyx(new Quaternionf().slerp(lay, fall), new Vector3f()));
            setRotation(knee, LegIk.toEulerZyx(new Quaternionf().slerp(straighten, fall), new Vector3f()));
            foot.setRotX(0.0f);
            foot.setRotY(0.0f);
            foot.setRotZ(0.0f);
        }
    }

    private void hangChain(Matrix4f parentFrame, String prefix, int count, Vector3f downModel, float weight) {
        GeoBone first = bone(prefix + 0);
        GeoBone last = bone(prefix + (count - 1));
        if (first == null || last == null) {
            return;
        }
        Vector3f rest = pivot(last).sub(pivot(first));
        if (rest.lengthSquared() < 1.0e-6f) {
            // Вертикальная цепочка: сегменты висят вниз по своей оси
            rest.set(0.0f, -1.0f, 0.0f);
        }
        Vector3f wanted = new Matrix4f(parentFrame).invert().transformDirection(new Vector3f(downModel));
        Quaternionf hang = new Quaternionf().rotationTo(rest.normalize(), wanted.normalize());
        setRotation(first, LegIk.toEulerZyx(new Quaternionf().slerp(hang, weight), new Vector3f()));
        for (int s = 1; s < count; s++) {
            GeoBone segment = bone(prefix + s);
            if (segment != null) {
                // Лёгкий провис, чтобы цепь не торчала палкой
                segment.setRotX(LIMP_SAG * weight);
                segment.setRotY(0.0f);
                segment.setRotZ(0.0f);
            }
        }
    }

    /**
     * На зарядке и выстреле рука с генератором плавно замирает в позе покоя:
     * луч выходит из линзы, а не из качающейся по анимации точки.
     */
    private void braceHeatRayArm(TripodEntity tripod, float partialTick) {
        float age = TripodClientEffects.beamStateAge(tripod, partialTick);
        float brace = switch (tripod.beamState()) {
            case IDLE -> 1.0f - Mth.clamp(age / BRACE_RELEASE_TICKS, 0.0f, 1.0f);
            case CHARGING -> Mth.clamp(age / BRACE_TICKS, 0.0f, 1.0f);
            case FIRING -> 1.0f;
        };
        if (brace <= 0.0f) {
            return;
        }
        float eased = brace * brace * (3.0f - 2.0f * brace);
        for (String name : HEAT_RAY_ARM) {
            GeoBone arm = bone(name);
            if (arm != null) {
                BoneSnapshot rest = arm.getInitialSnapshot();
                arm.setRotX(Mth.lerp(eased, arm.getRotX(), rest.getRotX()));
                arm.setRotY(Mth.lerp(eased, arm.getRotY(), rest.getRotY()));
                arm.setRotZ(Mth.lerp(eased, arm.getRotZ(), rest.getRotZ()));
            }
        }
        aimHeatRay(tripod, partialTick, eased);
    }

    /**
     * Поворачивает генератор вокруг его оси так, чтобы линза легла на линию
     * ось — прицел (как считает сервер), по наклону и по курсу.
     */
    private void aimHeatRay(TripodEntity tripod, float partialTick, float weight) {
        GeoBone camera = bone("heatray_camera");
        GeoBone muzzle = bone("muzzle");
        if (camera == null || muzzle == null || tripod.beamState() == HeatRay.State.IDLE) {
            return;
        }
        Matrix4f parent = new Matrix4f();
        for (String name : AIM_CHAIN) {
            GeoBone link = bone(name);
            if (link == null) {
                return;
            }
            parent.mul(local(link));
        }
        Vec3 base = tripod.getPosition(partialTick);
        float yaw = Mth.rotLerp(partialTick, tripod.yBodyRotO, tripod.yBodyRot);
        Vec3 aim = tripod.beamEnd().subtract(base);
        Vec3 aimModel = TripodGeometry.worldToModel(aim.x, aim.y, aim.z, yaw).scale(1.0 / TripodGeometry.MODEL_SCALE);
        Matrix4f inverse = new Matrix4f(parent).invert();
        Vector3f target = inverse.transformPosition(
                new Vector3f((float) aimModel.x, (float) aimModel.y, (float) aimModel.z));
        Vector3f pivot = pivot(camera);
        Vector3f rest = pivot(muzzle).sub(pivot);
        Vector3f wanted = target.sub(pivot);
        if (wanted.lengthSquared() < 1.0e-6f) {
            return;
        }
        Quaternionf turn = new Quaternionf().rotationTo(rest.normalize(), wanted.normalize());
        Quaternionf blended = new Quaternionf().slerp(turn, weight);
        setRotation(camera, LegIk.toEulerZyx(blended, new Vector3f()));
    }

    /** Позиция дула в этом кадре относительно сущности (блоки мира), если уже отрисовано. */
    public Vec3 renderedMuzzle() {
        GeoBone muzzle = bone("muzzle");
        if (muzzle == null || !muzzle.isTrackingMatrices() || muzzle.getLocalSpaceMatrix() == null) {
            return null;
        }
        Vector3d p = muzzle.getLocalPosition();
        return new Vec3(p.x, p.y, p.z);
    }

    private void applySway(TripodEntity tripod, GeoBone body, float partialTick) {
        int leg = tripod.steppingLeg();
        if (leg < 0) {
            setRotation(body, new Vector3f());
            return;
        }
        double angle = Math.toRadians(TripodGeometry.LEG_OFFSET_DEG) + LEG_SPACING_RAD * leg;
        float dx = (float) Math.sin(angle);
        float dz = (float) -Math.cos(angle);
        // Корпус «валится» на поднятую ногу и выпрямляется, когда она встаёт на землю
        float t = tripod.stepProgress(partialTick);
        float amount = Mth.sin(t * Mth.PI) * (1.0f - 0.3f * t) * SWAY_RAD;
        Quaternionf tilt = new Quaternionf().rotationAxis(amount, dz, 0.0f, -dx);
        setRotation(body, LegIk.toEulerZyx(tilt, new Vector3f()));
    }

    /** Щупальце тянется к кончику, синхронизированному сервером (CCD-IK). */
    private void reachTentacle(TripodEntity tripod, Matrix4f bodyFrame, Vec3 base, float yaw) {
        int index = tripod.grabTentacle();
        GeoBone root = bone("tentacle_" + index);
        GeoBone[] segments = new GeoBone[TENTACLE_SEGMENTS];
        Vector3f[] pivots = new Vector3f[TENTACLE_SEGMENTS];
        for (int s = 0; s < TENTACLE_SEGMENTS; s++) {
            segments[s] = bone("tentacle_" + index + "_seg_" + s);
            if (segments[s] == null || root == null) {
                return;
            }
            pivots[s] = pivot(segments[s]);
        }
        Vec3 tipWorld = tripod.grabTip().subtract(base);
        Vec3 tipModel = TripodGeometry.worldToModel(tipWorld.x, tipWorld.y, tipWorld.z, yaw)
                .scale(1.0 / TripodGeometry.MODEL_SCALE);
        Vector3f target = new Vector3f((float) tipModel.x, (float) tipModel.y, (float) tipModel.z);
        Vector3f endLocal = new Vector3f(pivots[0]).sub(0.0f, TENTACLE_LENGTH_MODEL, 0.0f);
        // Щупальце вытягивается целиком: корень масштабируется вокруг своей опоры
        Vector3f rootPos = new Matrix4f(bodyFrame).transformPosition(pivot(root), new Vector3f());
        float stretch = Mth.clamp(rootPos.distance(target) / TENTACLE_LENGTH_MODEL, 1.0f,
                (float) TripodGeometry.TENTACLE_MAX_STRETCH);
        root.updateScale(stretch, stretch, stretch);
        Matrix4f rootFrame = new Matrix4f(bodyFrame).mul(local(root));
        Quaternionf[] rotations = TentacleIk.solve(rootFrame, pivots, endLocal, target);
        for (int s = 0; s < TENTACLE_SEGMENTS; s++) {
            setRotation(segments[s], LegIk.toEulerZyx(rotations[s], new Vector3f()));
        }
    }

    private static List<String> heatRayArm() {
        List<String> names = new ArrayList<>(List.of("heatray_shoulder", "heatray_elbow", "heatray_camera"));
        for (int s = 0; s < HEAT_RAY_SEGMENTS; s++) {
            names.add("heatray_seg_" + s);
        }
        return List.copyOf(names);
    }

    private static List<String> aimChain() {
        List<String> names = new ArrayList<>(List.of("root", "body", "hood", "heatray_shoulder"));
        for (int s = 0; s < HEAT_RAY_SEGMENTS; s++) {
            names.add("heatray_seg_" + s);
        }
        names.add("heatray_elbow");
        return List.copyOf(names);
    }

    private GeoBone bone(String name) {
        return (GeoBone) getAnimationProcessor().getBone(name);
    }

    private static void setRotation(GeoBone bone, Vector3f rot) {
        bone.setRotX(rot.x);
        bone.setRotY(rot.y);
        bone.setRotZ(rot.z);
    }

    private static Vector3f pivot(GeoBone bone) {
        return new Vector3f(bone.getPivotX(), bone.getPivotY(), bone.getPivotZ()).div(PIXELS);
    }

    /** Локальное преобразование кости так же, как его строит RenderUtil GeckoLib. */
    static Matrix4f local(GeoBone bone) {
        Vector3f p = pivot(bone);
        return new Matrix4f()
                .translate(-bone.getPosX() / PIXELS, bone.getPosY() / PIXELS, bone.getPosZ() / PIXELS)
                .translate(p)
                .rotateZ(bone.getRotZ())
                .rotateY(bone.getRotY())
                .rotateX(bone.getRotX())
                .scale(bone.getScaleX(), bone.getScaleY(), bone.getScaleZ())
                .translate(-p.x, -p.y, -p.z);
    }
}
