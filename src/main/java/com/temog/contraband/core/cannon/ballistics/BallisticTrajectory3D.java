// Ported from Supplementaries 3.9.9 common/block/cannon/BallisticTrajectory3D.java (Supplementaries Team License 1.5;
// redistribution permitted by the owner, see README credits).
package com.temog.contraband.core.cannon.ballistics;

/** yaw: radians, Minecraft yRot convention (0 = +Z). */
public record BallisticTrajectory3D(BallisticTrajectory trajectory, float yaw) {}
