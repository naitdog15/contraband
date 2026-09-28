// Ported from Supplementaries 3.9.9 common/block/cannon/ShootingMode.java (Supplementaries Team License 1.5;
// redistribution permitted by the owner, see README credits). Constant order kept identical to
// Supplementaries-1.20.1-3.1.43 client/cannon/ShootingMode.java: the HUD indexes its icons by ordinal().
package com.temog.contraband.core.cannon.ballistics;

public enum ShootingMode {
    DOWN,
    UP,
    STRAIGHT;

    public ShootingMode cycle() {
        return switch (this) {
            case DOWN -> UP;
            case UP -> STRAIGHT;
            case STRAIGHT -> DOWN;
        };
    }
}
