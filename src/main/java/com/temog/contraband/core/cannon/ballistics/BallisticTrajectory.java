// Ported from Supplementaries 3.9.9 common/block/cannon/BallisticTrajectory.java (Supplementaries Team License 1.5;
// redistribution permitted by the owner, see README credits).
// B2s translation spec: _reference/contraband/docs/translation/B2s.md s3.1.
package com.temog.contraband.core.cannon.ballistics;

import com.mojang.datafixers.util.Pair;
import com.temog.contraband.Contraband;
import net.mehvahdjukaar.moonlight.api.util.math.MthUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.loading.FMLEnvironment;
import org.jetbrains.annotations.Nullable;

/**
 * pitch: radians, Minecraft xRot convention (negative = up). pointHit: (horizontal distance, height) from the
 * origin. Full verbatim port of {@code H:common/block/cannon/BallisticTrajectory.java} (B2s translation spec
 * s3.1); the four dead private methods present upstream ({@code findBestTrajectoryBruteForce},
 * {@code findBestTrajectorySecant}, {@code findLineIntersectionSecant}, {@code projectileEquation}) are
 * unreferenced and were dropped, not ported.
 */
public record BallisticTrajectory(Vec2 pointHit, float pitch, double finalTime, boolean miss,
                                   float gravity, float drag, float v0x, float v0y) {

    /**
     * Port of {@code H:common/block/cannon/BallisticTrajectory.java:17-81}, verbatim (B2s s3.1).
     */
    @Nullable
    public static BallisticTrajectory findBest(Vec2 targetPoint, float gravity, float drag, float initialPow,
                                                ShootingMode mode, float minPitch, float maxPitch) {
        if (initialPow == 0) return null;

        double targetAngle = Math.atan2(-targetPoint.y, targetPoint.x);

        if (gravity == 0 || mode == ShootingMode.STRAIGHT) {
            float v0x = Mth.cos((float) targetAngle) * initialPow;
            float v0y = Mth.sin(-(float) targetAngle) * initialPow;

            if (drag == 0 || drag == 1 || mode == ShootingMode.STRAIGHT) {
                return new BallisticTrajectory(targetPoint,
                        (float) targetAngle, 6,
                        true, gravity, 1, v0x, v0y);
            }

            // Simple line logic...
            float finalDist = targetPoint.length();
            double ld = Math.log(drag);
            double arg = 1 + finalDist * ld / initialPow;
            double t;
            boolean miss = false;
            if (arg < 0) {
                miss = true;
                t = Math.log(0.4 / initialPow) / Math.log(drag);
            } else t = Math.log(arg) / ld;

            float arcx = (float) arcX(t, gravity, drag, v0x);
            float arcy = (float) arcY(t, gravity, drag, v0y);

            Vec2 pointHit = new Vec2(arcx, arcy);
            return new BallisticTrajectory(pointHit, (float) targetAngle, t,
                    miss, gravity, drag, v0x, v0y);
        }

        float distanceTolerance = 0.001f;

        float straightUp = (float) -Math.PI / 2;

        // We search from Straight Up to the Target Angle to find the "Furthest" point
        // Note: numerically, straightUp (-1.57) is less than targetAngle (e.g., -0.78)
        BallisticTrajectory furthestTrajectory = findBestTrajectoryGoldenSection(targetPoint.scale(1000),
                gravity, drag, initialPow, 0.001f, distanceTolerance,
                straightUp, (float) targetAngle - 0.01f);

        float peakAngle = furthestTrajectory.pitch();

        BallisticTrajectory solution;

        if (mode == ShootingMode.DOWN) {
            // Low Arc: Between Peak and Target
            float lowStart = Math.max(peakAngle, minPitch);
            float lowEnd = Math.min((float) targetAngle, maxPitch);
            solution = findBestTrajectoryGoldenSection(targetPoint, gravity, drag, initialPow,
                    0.0001f, distanceTolerance, lowStart, lowEnd);
        } else {
            // High Arc: Between Straight Up and Peak
            float highStart = Math.max(straightUp, minPitch);
            float highEnd = Math.min(peakAngle, maxPitch);
            solution = findBestTrajectoryGoldenSection(targetPoint, gravity, drag, initialPow,
                    0.0001f, distanceTolerance, highStart, highEnd);
        }
        return solution;
    }

    /**
     * Calculate the best pitch such that the resulting trajectory is closest to the target point. Uses
     * golden-section search. Port of {@code H:common/block/cannon/BallisticTrajectory.java:242-347}, verbatim
     * (B2s s3.1; {@code Supplementaries.error()} calls become {@link #solverAnomaly()}).
     */
    private static BallisticTrajectory findBestTrajectoryGoldenSection(Vec2 targetPoint, float gravity, float drag,
            float initialPow, float angleTolerance, float targetTolerance, float start, float end) {
        float targetSlope;
        if (Math.abs(targetPoint.x) < 1e-8) {
            // vertical line, treat as an extremely steep slope
            targetSlope = targetPoint.y > 0 ? Float.POSITIVE_INFINITY : Float.NEGATIVE_INFINITY;
        } else {
            targetSlope = targetPoint.y / targetPoint.x;
        }

        // Define golden ratio
        final float goldenRatio = MthUtils.PHI - 1;

        // Initialize variables to store the best result
        Vec2 bestPoint = new Vec2(0, 0);
        float bestAngle = start;
        double bestPointTime = 0;
        float bestV0x = 0;
        float bestV0y = 0;


        boolean miss = true;

        // Define the search interval
        float startAngle = start;
        float endAngle = end;


        float midAngle1 = startAngle + goldenRatio * (endAngle - startAngle);
        float midAngle2 = endAngle - goldenRatio * (endAngle - startAngle);

        // Perform golden-section search iterations
        int iterNumber = 0;
        while (Math.abs(endAngle - startAngle) > angleTolerance) {

            iterNumber++;
            // Calculate the velocities for the two intermediate angles
            float v0x1 = (float) (Math.cos(midAngle1) * initialPow);
            float v0y1 = (float) (Math.sin(-midAngle1) * initialPow); // Use -midAngle here
            float v0x2 = (float) (Math.cos(midAngle2) * initialPow);
            float v0y2 = (float) (Math.sin(-midAngle2) * initialPow); // Use -midAngle here

            // Find the intersection points for the two intermediate angles
            var r1 = findLineIntersection(targetSlope, gravity, drag, v0x1, v0y1, targetTolerance);
            var r2 = findLineIntersection(targetSlope, gravity, drag, v0x2, v0y2, targetTolerance);

            // Calculate distances from the target for the intersection points
            float distance1 = r1 != null ? targetPoint.distanceToSqr(r1.getFirst()) : Float.MAX_VALUE;
            float distance2 = r2 != null ? targetPoint.distanceToSqr(r2.getFirst()) : Float.MAX_VALUE;

            if (midAngle1 < midAngle2) {
                solverAnomaly();
            }


            float lastBestDist = targetPoint.distanceToSqr(bestPoint);


            // Update the search interval based on the comparison of distances
            if (distance1 < distance2) {
                if (r1 == null) break;
                bestPoint = r1.getFirst();
                bestAngle = midAngle1;
                bestPointTime = r1.getSecond();
                bestV0x = v0x1;
                bestV0y = v0y1;

                if (distance1 > lastBestDist && iterNumber != 1) {
                    solverAnomaly();
                }
                startAngle = midAngle2;
                midAngle2 = midAngle1;
                midAngle1 = startAngle + goldenRatio * (endAngle - startAngle);
            } else {
                if (r2 == null) break;
                bestPoint = r2.getFirst();
                bestAngle = midAngle2;
                bestPointTime = r2.getSecond();
                bestV0x = v0x2;
                bestV0y = v0y2;

                if (distance2 > lastBestDist && iterNumber != 1) {
                    solverAnomaly();
                }

                endAngle = midAngle1;
                midAngle1 = midAngle2;
                midAngle2 = endAngle - goldenRatio * (endAngle - startAngle);
            }
            if (endAngle < startAngle) {
                solverAnomaly();
            }

            // Update the best result if a closer point is found
            // has to be bigger than line search tolerance otherwise we wont find a solution
            if (lastBestDist < (targetTolerance * 10)) {
                bestPoint = targetPoint;
                miss = false;
                break; // Stop iterating if the difference in distances is below the tolerance
            }
        }

        return new BallisticTrajectory(bestPoint, bestAngle, bestPointTime, miss, gravity,
                drag, bestV0x, bestV0y);
    }

    @Nullable
    private static Pair<Vec2, Double> findLineIntersection(float m, float g, float d, float v0x, float v0y, float precision) {
        return findLineIntersectionBisection(m, g, d, v0x, v0y, precision);
    }

    /**
     * Bisection (binary search) method. Slower but doesn't fail with steep functions due to double limit. Port of
     * {@code H:common/block/cannon/BallisticTrajectory.java:428-461}, verbatim (B2s s3.1; {@code
     * Supplementaries.error()} calls become {@link #solverAnomaly()}).
     */
    @Nullable
    private static Pair<Vec2, Double> findLineIntersectionBisection(float m, float g, float d, float v0x, float v0y,
                                                                     float precision) {
        float slopeAt0 = v0y / v0x;
        if (slopeAt0 < m) {
            solverAnomaly();
            return null;
        }
        double low = 0;//getPeakTime(g, d, v0y); // Initial lower bound for binary search
        double high = 1000; // Initial upper bound for binary search

        // Perform binary search
        int iter = 0;
        int maxIter = 50;
        while (iter++ < maxIter) {
            double midTime = (low + high) / 2.0; // Calculate midpoint

            double yNew = arcY(midTime, g, d, v0y); // Calculate y value of the curve at midpoint
            double xNew = arcX(midTime, g, d, v0x);
            double yLine = m * xNew; // Calculate y value of the line at midpoint

            // Check if we have found the intersection
            if (Math.abs(yNew - yLine) < precision) {
                //print iter number
                return Pair.of(new Vec2((float) xNew, (float) yNew), midTime); // Return the value of t at the intersection
            } else if (yNew > yLine) {
                low = midTime; // Adjust lower bound if y value of curve is less than y value of line
            } else {
                high = midTime; // Adjust upper bound if y value of curve is greater than y value of line
            }
        }

        solverAnomaly();
        return null;// (low + high) / 2.0f; // Return the approximate value of t at the intersection
    }

    /**
     * Height after t ticks. d == 1 is exact for the vanilla tick order (move, then drag, then gravity) — verified
     * numerically in B2s s1.1 (harness: session scratchpad {@code b2s/arc_check.py}, max error 7.4e-13).
     */
    public static double arcY(double t, float g, float d, float v0y) {
        if (d == 1) return (v0y + 0.5 * g) * t - 0.5 * g * t * t;
        float k = g / (d - 1);
        double inLog = 1 / Math.log(d);
        return ((v0y - k) * inLog * (Math.pow(d, t) - 1) + k * t);
    }

    /** Horizontal distance after t ticks (verbatim port, {@code H:...BallisticTrajectory.java:502-507}). */
    public static double arcX(double t, float g, float d, float v0x) {
        if (d == 1) return v0x * t;
        double inLog = 1 / Math.log(d);
        return (v0x * inLog * (Math.pow(d, t) - 1));
    }

    public double getX(double t) {
        return arcX(t, gravity, drag, v0x);
    }

    public double getY(double t) {
        return arcY(t, gravity, drag, v0y);
    }

    public BlockPos getHitPos(Vec3 origin, float yawRad) {
        float offsetDown = -1 / 16f; // pick the block below
        return BlockPos.containing(getHitLocation(origin, yawRad).add(0, offsetDown, 0));
    }

    public Vec3 getHitLocation(Vec3 origin, float yawRad) {
        return origin.add(Ballistics.point2dToVec3(this.pointHit, yawRad)); // was CannonUtils.point2dToVec3
    }

    private static boolean warned;

    /** Was {@code Supplementaries.error()}: never call Supplementaries internals from core maths (B2s s2). */
    private static void solverAnomaly() {
        if (!FMLEnvironment.production && !warned) {
            warned = true;
            Contraband.LOGGER.debug("[Contraband] ballistic solver reached a branch upstream marks as impossible");
        }
    }
}
