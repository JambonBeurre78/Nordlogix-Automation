package com.jambonbeurre78.automation.iec;

/** A program error with its place in the source (line and column from 1; 0 when unknown). */
public final class StError extends RuntimeException {
    public final int line, col;

    public StError(int line, int col, String message) {
        super(message);
        this.line = line;
        this.col = col;
    }

    @Override
    public String toString() { return (line > 0 ? "line " + line + ":" + col + ": " : "") + getMessage(); }
}
