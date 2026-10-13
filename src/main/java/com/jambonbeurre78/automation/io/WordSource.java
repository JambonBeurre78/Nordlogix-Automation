package com.jambonbeurre78.automation.io;

/** A block entity on the field bus that publishes numeric words to the cabinet (written to %MW each scan). */
public interface WordSource {
    /** First memory word written. */
    int FIRST_WORD = 8;

    /** First word this source writes. */
    default int base() {
        return FIRST_WORD;
    }

    /** The values, written from {@link #base()} in order. */
    float[] words();
}
