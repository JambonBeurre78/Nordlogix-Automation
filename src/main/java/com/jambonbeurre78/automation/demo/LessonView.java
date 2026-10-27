package com.jambonbeurre78.automation.demo;

/** Language of the lesson programs for the next /mca demo: "st" (Structured Text), "lad" or "fbd" (the <name>_lad / <name>_fbd project when the lesson has one). */
public final class LessonView {
    private LessonView() {}

    public static String view = "st";
    /** Whether the last program loaded was the version asked for. */
    public static boolean used;
}
