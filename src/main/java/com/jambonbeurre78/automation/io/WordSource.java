package com.jambonbeurre78.automation.io;

/** A block entity on the field bus that publishes numeric words to the cabinet (written to %MW8.. each scan). */
public interface WordSource {
    /** First memory word written. */
    int FIRST_WORD = 8;

    /** At most 8 values, in order; missing ones are left alone. */
    float[] words();
}
