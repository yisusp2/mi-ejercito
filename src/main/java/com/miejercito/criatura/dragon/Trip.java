package com.miejercito.criatura.dragon;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Ir de un sitio a otro. Andando si esta cerca y hay camino; si esta lejos, no lo hay o se ha quedado atascado, volando: despega, sube por
 * encima de lo que haya en medio, busca donde caben las patas y se posa.
 */
final class Trip {
    private final DragonSombrio d;
    private int replan, stuck, grounded, hopeless;
    private Vec3 last = Vec3.ZERO;
    @Nullable
    private Vec3 pad, padFor;
    private int padAge, hung, tries, dodge;
    private Vec3 aside = Vec3.ZERO;
    private Vec3 before = Vec3.ZERO;

    Trip(DragonSombrio d) { this.d = d; }

    void reset() {
        replan = stuck = hopeless = dodge = 0;
        pad = null;
        last = d.position();
    }

    /** Hay que llamarlo cada tick. Dice si ya ha llegado (con las patas en el suelo). */
    boolean go(Vec3 to, double pace, double near) { return go(to, pace, near, 30); }

    /** @param walk hasta esa distancia prefiere ir andando */
    boolean go(Vec3 to, double pace, double near, double walk) {
        if (grounded > 0) grounded--;
        double flat = to.subtract(d.position()).horizontalDistance();
        if (d.isFlying()) {
            fly(to, pace);
            return false;
        }
        if (d.getAct() == DragonAct.CROUCH || d.getAct() == DragonAct.TAKEOFF) return false;
        if (flat < near + d.getBbWidth() * 0.5 && Math.abs(to.y - d.getY()) < 3 + 2 * d.bulk()) {
            d.getNavigation().stop();
            reset();
            return true;
        }
        boolean wings = d.getStage().flies() && grounded == 0;
        if (wings && (flat > walk || stuck > 50 || hopeless > 2) && d.takeOff()) {
            stuck = hopeless = 0;
            return false;
        }
        if (dodge > 0) {
            dodge--;
            d.getMoveControl().setWantedPosition(aside.x, aside.y, aside.z, pace);
            return false;
        }
        if (--replan <= 0) {
            replan = 12 + d.getRandom().nextInt(8);
            Path path = d.getNavigation().createPath(to.x, to.y, to.z, 1);
            if (path == null || !path.canReach() && path.getEndNode() != null && Vec3.atBottomCenterOf(path.getEndNode().asBlockPos()).distanceTo(to) > near + 4) hopeless++;
            else hopeless = 0;
            if (path != null) d.getNavigation().moveTo(path, pace);
        }
        if (d.tickCount % 10 == 0) {
            if (d.getAct().planted()) stuck = 0;
            else stuck = d.position().distanceToSqr(last) < 0.25 + d.bulk() * 0.3 ? stuck + 10 : Math.max(0, stuck - 20);
            last = d.position();
            // Ni andando ni volando: un salto para zafarse
            if (stuck > 60 && stuck % 40 == 0 && d.onGround()) {
                d.getNavigation().stop();
                d.getJumpControl().jump();
                double a = d.getRandom().nextDouble() * Math.PI * 2;
                aside = d.position().add(Math.cos(a) * 7, 0, Math.sin(a) * 7);
                dodge = 30;
            }
        }
        return false;
    }

    /** Si lleva un buen rato sin poder avanzar. */
    boolean lost() { return stuck > 200 || hopeless > 12; }

    private void fly(Vec3 to, double pace) {
        Vec3 at = d.position();
        // Enganchado en algo mientras baja: se posa ahi mismo si puede y, si no, busca otro claro
        hung = at.distanceToSqr(before) < 0.0012 ? hung + 1 : 0;
        before = at;
        if (hung > 30) {
            hung = 0;
            d.squeeze = Math.max(d.squeeze, 80);
            if (d.level().noCollision(d, d.getBoundingBox().deflate(0.1)) && (d.verticalCollisionBelow || d.onGround() || d.clearance(5) < 5 && tries++ % 2 == 0)) {
                d.settleDown();
                return;
            }
            pad = pad(at.add((d.getRandom().nextDouble() - 0.5) * 24, 0, (d.getRandom().nextDouble() - 0.5) * 24), 14);
            padFor = to;
            padAge = 0;
            d.setDeltaMovement(d.getDeltaMovement().add((d.getRandom().nextDouble() - 0.5) * 0.5, 0.45, (d.getRandom().nextDouble() - 0.5) * 0.5));
        }
        double speed = (0.50 + 0.22 * pace) * (0.6 + 0.4 * d.bulk());
        if (pad == null || padFor == null || padFor.distanceToSqr(to) > 36 || ++padAge > 200) {
            pad = pad(to, 4 + d.bulk() * 12);
            padFor = to;
            padAge = 0;
        }
        Vec3 goal = pad != null ? pad : to.add(0, 10, 0);
        double flat = goal.subtract(at).horizontalDistance();
        if (flat < 2.6 + d.motion.pace * 3) {
            touch(goal);
            return;
        }
        double top = DragonMotion.ridge(d.level(), at, at.lerp(goal, Math.min(1, 40 / Math.max(flat, 1)))), cruise = Math.max(goal.y, top) + 7 + 7 * d.bulk();
        // Empieza a bajar con tiempo: una senda de planeo
        double height = Math.min(cruise, goal.y + 2 + flat * 0.62);
        if (flat < 24) height = Math.max(goal.y + 2.5, Math.min(height, goal.y + 1.5 + flat * 0.5));
        d.motion.fly(new Vec3(goal.x, height + d.centre().y - at.y, goal.z), flat < 16 ? Math.min(speed, 0.14 + flat * 0.026) : speed);
    }

    private void touch(Vec3 goal) {
        double high = d.getY() - goal.y;
        if (pad != null && high < 2.6 + d.bulk() && d.clearance(6) < 3.2) {
            if (d.settleDown()) grounded = 60;
        } else d.motion.hold(new Vec3(goal.x, Math.max(goal.y + 1, d.getY() - 2.6) + d.centre().y - d.getY(), goal.z));
    }

    /** Posarse donde este, o en el hueco mas cercano. */
    void land() {
        if (d.getAct() == DragonAct.LAND) return;
        Vec3 here = d.position();
        if (pad == null || ++padAge > 120) {
            padAge = 0;
            for (double r : new double[] {6, 16, 34}) if ((pad = pad(here, r)) != null) break;
            padFor = here;
        }
        if (pad == null) {
            d.motion.fly(Vec3.atCenterOf(d.home()).add(0, 20, 0), 0.5);
            return;
        }
        padFor = pad;
        fly(pad, 1);
    }

    /** Un claro bastante llano donde quepa, lo mas cerca posible de ese punto. */
    @Nullable
    Vec3 pad(Vec3 near, double within) {
        Level level = d.level();
        double best = 1e9;
        Vec3 found = null;
        int half = Mth.ceil(d.getBbWidth() * 0.5);
        for (int i = 0; i < 26; i++) {
            double r = within * Math.sqrt(i / 25.0), a = i * 2.39996;
            int x = Mth.floor(near.x + Math.cos(a) * r), z = Mth.floor(near.z + Math.sin(a) * r);
            BlockPos at = new BlockPos(x, 0, z);
            if (!level.hasChunkAt(at)) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), low = y, high = y;
            for (int s = 0; s < 4; s++) {
                int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + (s < 2 ? half : -half), z + (s % 2 == 0 ? half : -half));
                low = Math.min(low, h);
                high = Math.max(high, h);
            }
            if (high - low > 2) continue;
            // Un charco vale; una laguna, no
            int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
            if (y - floor > 1 + d.bulk()) continue;
            double cost = Math.hypot(x + 0.5 - near.x, z + 0.5 - near.z) + (high - low) * 1.5 + Math.abs(high - near.y) * 0.4 + (y - floor) * 2;
            if (cost >= best) continue;
            Vec3 p = new Vec3(x + 0.5, high, z + 0.5);
            AABB box = d.getDimensions(d.getPose()).makeBoundingBox(p.add(0, 0.05, 0)).deflate(0.1);
            if (!level.noCollision(d, box)) continue;
            best = cost;
            found = p;
        }
        return found;
    }
}
