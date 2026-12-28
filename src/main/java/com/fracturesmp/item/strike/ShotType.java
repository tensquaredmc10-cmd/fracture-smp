package com.fracturesmp.item.strike;

public enum ShotType {
    ARROW("arrow_shot", 30),
    THUNDER("thunder_shot", 20),
    TNT_STACK("tnt_cart_stack_shot", 3),
    TNT_NUKE("tnt_cart_nuke_shot", 30);

    public final String id;
    /** Radius of the target ring shown to the holder. */
    public final double radius;

    ShotType(String id, double radius) {
        this.id = id;
        this.radius = radius;
    }
}
