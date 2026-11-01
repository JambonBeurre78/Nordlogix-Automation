package com.jambonbeurre78.automation.sensor;

/**
 * The field sensors and encoders. digital = gives an input bit (I0..I31 by its channel), analog = gives an analog word (%IW0..7 by its
 * channel, when it is below 8), counter = a high speed counter channel on the network card / HSC card (device number 1-8).
 * Ideas by Ratrix1234 (see docs/ideas/RATRIX_ADDITIONS.md).
 */
public enum SensorKind {
    INDUCTIVE("inductive_sensor", true, false, false, 3),
    CAPACITIVE("capacitive_sensor", true, false, false, 3),
    PHOTO("photo_sensor", true, false, false, 8),
    HALL("hall_sensor", true, false, true, 2),
    LIMIT("limit_switch", true, false, false, 1),
    LEVEL("level_sensor", true, true, false, 1),
    TEMPERATURE("temperature_sensor", true, true, false, 1),
    ANGLE("angle_sensor", false, true, false, 1),
    ROTARY("rotary_encoder", true, false, true, 1),
    LINEAR("linear_encoder", true, false, true, 1);

    public final String id;
    public final boolean digital, analog, counter;
    /** The largest detection range in blocks (1 = the block in front). */
    public final int maxRange;

    SensorKind(String id, boolean digital, boolean analog, boolean counter, int maxRange) {
        this.id = id;
        this.digital = digital;
        this.analog = analog;
        this.counter = counter;
        this.maxRange = maxRange;
    }

    /** Whether a shaft (Create kinetic block, MDG motor) in front is what it measures. */
    public boolean shaft() { return this == ANGLE || this == ROTARY || this == LINEAR || this == HALL; }

    /** An encoder always takes a slot on the cards; the Hall sensor only when a device number is set. */
    public boolean alwaysCounts() { return this == ROTARY || this == LINEAR; }
}
