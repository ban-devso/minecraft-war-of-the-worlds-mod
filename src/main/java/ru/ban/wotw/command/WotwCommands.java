package ru.ban.wotw.command;

import java.util.List;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.Vec2Argument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.event.RegisterCommandsEvent;
import ru.ban.wotw.WotwEntities;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.world.InvasionManager;
import ru.ban.wotw.entity.CylinderEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import ru.ban.wotw.item.RepairPartItem;
import net.minecraft.world.entity.player.Player;
import ru.ban.wotw.entity.FieldGunEntity;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import ru.ban.wotw.entity.tripod.TripodTerrain;
import ru.ban.wotw.weapon.BlackSmokeCloud;
import ru.ban.wotw.weapon.BlackSmokeManager;

/** Команды /wotw. Ветка debug нужна для проверки без клиента: вывод идёт и в лог сервера. */
@EventBusSubscriber(modid = WotwMod.MODID)
public final class WotwCommands {
    private static final int OP_LEVEL = 2;
    private static final int DEFAULT_FIRE_TICKS = 100;
    private static final int MAX_FIRE_TICKS = 2400;

    private WotwCommands() {
    }

    @SubscribeEvent
    static void onRegister(RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(WotwMod.MODID)
                .requires(source -> source.hasPermission(OP_LEVEL))
                .then(Commands.literal("invade")
                        .requires(source -> source.hasPermission(2))
                        .executes(WotwCommands::invadeRandom)
                        .then(Commands.argument("pos", BlockPosArgument.blockPos()).executes(WotwCommands::invadeAt)))
                .then(Commands.literal("debug")
                        .then(Commands.literal("tripods").executes(WotwCommands::listTripods))
                        .then(Commands.literal("fire")
                                .then(Commands.argument("target", Vec3Argument.vec3())
                                        .executes(ctx -> fireTripods(ctx, DEFAULT_FIRE_TICKS))
                                        .then(Commands.argument("ticks", IntegerArgumentType.integer(1, MAX_FIRE_TICKS))
                                                .executes(ctx -> fireTripods(ctx,
                                                        IntegerArgumentType.getInteger(ctx, "ticks"))))))
                        .then(Commands.literal("smoke")
                                .then(Commands.argument("target", Vec3Argument.vec3())
                                        .executes(WotwCommands::smokeTripods)))
                        .then(Commands.literal("clouds").executes(WotwCommands::listClouds))
                        .then(Commands.literal("hittentacle").executes(WotwCommands::hitTentacles))
                        .then(Commands.literal("grab")
                                .then(Commands.argument("victim", EntityArgument.entity())
                                        .executes(WotwCommands::grabWithTripods)))
                        .then(Commands.literal("down").executes(WotwCommands::downTripods))
                        .then(Commands.literal("cylinders").executes(WotwCommands::listCylinders))
                        .then(Commands.literal("microbes").executes(WotwCommands::microbes))
                        .then(Commands.literal("skipcylinder").executes(WotwCommands::skipCylinders))
                        .then(Commands.literal("pilot").executes(WotwCommands::boardTripod))
                        .then(Commands.literal("repair")
                                .then(Commands.literal("leg").executes(ctx -> repair(ctx, RepairPartItem.Subsystem.LEG)))
                                .then(Commands.literal("hull").executes(ctx -> repair(ctx, RepairPartItem.Subsystem.HULL)))
                                .then(Commands.literal("ray")
                                        .executes(ctx -> repair(ctx, RepairPartItem.Subsystem.HEAT_RAY))))
                        .then(Commands.literal("gunfire")
                                .then(Commands.argument("target", Vec3Argument.vec3())
                                        .executes(WotwCommands::gunFire)))
                        .then(Commands.literal("probe")
                                .then(Commands.argument("at", Vec3Argument.vec3())
                                        .executes(WotwCommands::placeProbe)))
                        .then(Commands.literal("breakleg")
                                .then(Commands.argument("leg", IntegerArgumentType.integer(0, 2))
                                        .executes(WotwCommands::breakLeg)))
                        .then(Commands.literal("walk")
                                .then(Commands.argument("target", Vec2Argument.vec2())
                                        .executes(WotwCommands::walkTripods)))));
    }

    private static int listTripods(CommandContext<CommandSourceStack> ctx) {
        List<? extends TripodEntity> tripods = tripods(ctx.getSource().getLevel());
        report(ctx.getSource(), "tripods: " + tripods.size());
        for (TripodEntity t : tripods) {
            Vec3 wp = t.stride().finalWaypoint();
            TripodTerrain.Surface ground = TripodTerrain.sample(t.level(), t.getX(), t.getZ());
            report(ctx.getSource(), String.format(
                    "tripod #%d target=%s grab=%s cage=%d beam=%s end=%s pos=%.1f %.1f %.1f yaw=%.0f walked=%.1f navDone=%s goal=%s step=%d hp=%.0f legs=%s downed=%s lifeless=%s"
                            + " ground=%s water=%s clear=%s stretch=%.2f speed=%.2f wp=%s fall=%.2f %.2f",
                    t.getId(), t.getTarget() == null ? "-"
                            : t.getTarget().getType().toShortString() + "#" + t.getTarget().getId(),
                    t.grab().phase(), t.getPassengers().size(),
                    t.heatRay().state(), fmt(t.heatRay().beamEnd()), t.getX(), t.getY(), t.getZ(), t.getYRot(), t.walked(), t.stride().isDone(),
                    wp == null ? "-" : String.format("%.0f %.0f %.0f", wp.x, wp.y, wp.z),
                    t.steppingLeg(), t.getHealth(), t.legHealthSummary(), t.isDowned(), t.isLifeless(),
                    ground == null ? "?" : ground.ground(), ground == null ? "?" : ground.fluidDepth(),
                    ground == null ? "?" : String.format("%.1f", t.getY() + TripodGeometry.BODY_BOTTOM - ground.ground()),
                    t.legStretch(), t.legSpeedFactor(),
                    t.stride().nextWaypoint() == null ? "-" : String.format("%.0f %.0f",
                            t.stride().nextWaypoint().x, t.stride().nextWaypoint().z),
                    t.fallDirection().x, t.fallDirection().z));
            report(ctx.getSource(), String.format("  probe=%s at=%s look=%.0f/%.0f lamp=%s lights=%d pilot=%s",
                    t.probe().state(), fmt(t.probe().position()), t.probe().yaw(), t.probe().pitch(),
                    t.probe().lamp(), t.probe().lightCount(), t.pilot() == null ? "-" : t.pilot().getName().getString()));
            report(ctx.getSource(), String.format("  feet=%s | %s | %s", fmt(t.footPosition(0, 1.0f)),
                    fmt(t.footPosition(1, 1.0f)), fmt(t.footPosition(2, 1.0f))));
            report(ctx.getSource(), String.format("  arm=%s at=%s held=%s break=%.2f cage=%d",
                    t.arm().state(), fmt(t.arm().position()),
                    t.arm().held() == null ? "-" : t.arm().held().getName().getString(), t.arm().breakProgress(),
                    t.cageCount()));
        }
        return tripods.size();
    }

    private static int invadeRandom(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        CylinderEntity cylinder = InvasionManager.launchNear(level, BlockPos.containing(ctx.getSource().getPosition()),
                level.random);
        report(ctx.getSource(), "cylinder launched: " + (cylinder != null));
        return cylinder != null ? 1 : 0;
    }

    private static int invadeAt(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos at = BlockPosArgument.getLoadedBlockPos(ctx, "pos");
        CylinderEntity cylinder = InvasionManager.launch(ctx.getSource().getLevel(), at);
        report(ctx.getSource(), "cylinder launched: " + (cylinder != null));
        return cylinder != null ? 1 : 0;
    }

    /** Состарить всё марсианское на microbeDays дней: машины и марсиане гибнут, трава белеет. */
    private static int microbes(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        long ticks = WotwConfig.MICROBE_DAYS.get() * 24000L;
        tripods(level).forEach(t -> t.age(ticks + 12000L));
        level.getEntities(WotwEntities.MARTIAN.get(), e -> true).forEach(m -> m.age(ticks));
        InvasionManager.ageLanding(level, ticks);
        report(ctx.getSource(), "aged by " + ticks + " ticks");
        return 1;
    }

    private static int listCylinders(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        List<? extends CylinderEntity> all = level.getEntities(WotwEntities.CYLINDER.get(), e -> true);
        report(ctx.getSource(), "cylinders: " + all.size());
        for (CylinderEntity c : all) {
            report(ctx.getSource(), String.format("cylinder #%d state=%s progress=%.2f pos=%.1f %.1f %.1f",
                    c.getId(), c.state(), c.progress(), c.getX(), c.getY(), c.getZ()));
        }
        return all.size();
    }

    private static int skipCylinders(CommandContext<CommandSourceStack> ctx) {
        List<? extends CylinderEntity> all = ctx.getSource().getLevel().getEntities(WotwEntities.CYLINDER.get(),
                e -> true);
        all.forEach(CylinderEntity::skipState);
        return all.size();
    }

    private static int boardTripod(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = ctx.getSource().getLevel();
        if (level.players().isEmpty()) {
            return 0;
        }
        Player player = level.players().get(0);
        TripodEntity nearest = null;
        for (TripodEntity t : tripods(level)) {
            if (!t.isDowned() && (nearest == null || t.distanceToSqr(player) < nearest.distanceToSqr(player))) {
                nearest = t;
            }
        }
        boolean boarded = nearest != null && nearest.linkPilot(player);
        report(ctx.getSource(), "pilot boarded: " + boarded);
        return boarded ? 1 : 0;
    }

    private static int repair(CommandContext<CommandSourceStack> ctx, RepairPartItem.Subsystem subsystem) {
        ServerLevel level = ctx.getSource().getLevel();
        if (level.players().isEmpty()) {
            return 0;
        }
        Player player = level.players().get(0);
        int applied = 0;
        for (TripodEntity t : tripods(level)) {
            applied += t.applyPart(player, subsystem) ? 1 : 0;
        }
        final int count = applied;
        report(ctx.getSource(), "parts applied: " + count + " owner=" + tripods(level).stream()
                .map(t -> String.valueOf(t.owner())).toList());
        return count;
    }

    private static int gunFire(CommandContext<CommandSourceStack> ctx) {
        Vec3 target = Vec3Argument.getVec3(ctx, "target");
        ServerLevel level = ctx.getSource().getLevel();
        Player shooter = level.players().isEmpty() ? null : level.players().get(0);
        int fired = 0;
        for (FieldGunEntity gun : level.getEntities(WotwEntities.FIELD_GUN.get(), e -> true)) {
            if (shooter != null && gun.debugFire(shooter, target)) {
                fired++;
            }
        }
        final int count = fired;
        report(ctx.getSource(), "guns fired: " + count);
        return count;
    }

    private static int downTripods(CommandContext<CommandSourceStack> ctx) {
        List<? extends TripodEntity> tripods = tripods(ctx.getSource().getLevel());
        tripods.forEach(t -> t.knockDown(ctx.getSource().getLevel().damageSources().generic()));
        return tripods.size();
    }

    /** Камера машины в точку без пилота: посмотреть её со стороны (повторный вызов с той же точкой не нужен). */
    private static int placeProbe(CommandContext<CommandSourceStack> ctx) {
        Vec3 at = Vec3Argument.getVec3(ctx, "at");
        List<? extends TripodEntity> tripods = tripods(ctx.getSource().getLevel());
        tripods.forEach(t -> t.probe().debugPlace(at));
        return tripods.size();
    }

    private static int breakLeg(CommandContext<CommandSourceStack> ctx) {
        int leg = IntegerArgumentType.getInteger(ctx, "leg");
        List<? extends TripodEntity> tripods = tripods(ctx.getSource().getLevel());
        tripods.forEach(t -> t.breakLeg(leg, ctx.getSource().getLevel().damageSources().generic()));
        return tripods.size();
    }

    private static int fireTripods(CommandContext<CommandSourceStack> ctx, int ticks) {
        Vec3 target = Vec3Argument.getVec3(ctx, "target");
        List<? extends TripodEntity> tripods = tripods(ctx.getSource().getLevel());
        for (TripodEntity t : tripods) {
            t.stride().stop();
            t.heatRay().aimAt(target, ticks);
        }
        report(ctx.getSource(), "heat ray: " + tripods.size() + " tripods aim at " + target + " for " + ticks + " ticks");
        return tripods.size();
    }

    private static int smokeTripods(CommandContext<CommandSourceStack> ctx) {
        Vec3 target = Vec3Argument.getVec3(ctx, "target");
        List<? extends TripodEntity> tripods = tripods(ctx.getSource().getLevel());
        tripods.forEach(t -> t.launchSmoke(target));
        report(ctx.getSource(), "black smoke: " + tripods.size() + " canisters at " + target);
        return tripods.size();
    }

    private static int grabWithTripods(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Entity victim = EntityArgument.getEntity(ctx, "victim");
        if (!(victim instanceof LivingEntity living)) {
            report(ctx.getSource(), "grab: not a living entity");
            return 0;
        }
        int started = 0;
        for (TripodEntity t : tripods(ctx.getSource().getLevel())) {
            if (t.grab().canGrab(living)) {
                t.stride().stop();
                t.grab().start(living);
                started++;
            }
        }
        report(ctx.getSource(), "grab: " + started + " tripods reach for " + victim.getName().getString());
        return started;
    }

    private static int hitTentacles(CommandContext<CommandSourceStack> ctx) {
        int hit = 0;
        for (TripodEntity t : tripods(ctx.getSource().getLevel())) {
            if (t.tentaclePart().isPickable()
                    && t.tentaclePart().hurt(ctx.getSource().getLevel().damageSources().generic(), 1.0f)) {
                hit++;
            }
        }
        report(ctx.getSource(), "tentacles hit: " + hit);
        return hit;
    }

    private static int listClouds(CommandContext<CommandSourceStack> ctx) {
        List<BlackSmokeCloud> clouds = BlackSmokeManager.clouds(ctx.getSource().getLevel());
        report(ctx.getSource(), "clouds: " + clouds.size());
        for (BlackSmokeCloud cloud : clouds) {
            report(ctx.getSource(), "cloud cells=" + cloud.cells() + " bounds=" + cloud.describe());
        }
        return clouds.size();
    }

    private static int walkTripods(CommandContext<CommandSourceStack> ctx) {
        Vec2 target = Vec2Argument.getVec2(ctx, "target");
        List<? extends TripodEntity> tripods = tripods(ctx.getSource().getLevel());
        for (TripodEntity t : tripods) {
            boolean planned = t.stride().moveTo(t.position(), new Vec3(target.x, t.getY(), target.y), 1.0);
            report(ctx.getSource(), "tripod #" + t.getId() + " planned=" + planned
                    + " waypoints→" + t.stride().finalWaypoint());
        }
        return tripods.size();
    }

    private static List<? extends TripodEntity> tripods(ServerLevel level) {
        return level.getEntities(WotwEntities.TRIPOD.get(), Entity::isAlive);
    }

    private static String fmt(Vec3 v) {
        return String.format("%.1f/%.1f/%.1f", v.x, v.y, v.z);
    }

    private static void report(CommandSourceStack source, String text) {
        WotwMod.LOGGER.info("[wotw] {}", text);
        source.sendSuccess(() -> Component.literal(text), false);
    }
}
