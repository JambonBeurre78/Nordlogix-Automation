package com.jambonbeurre78.automation.iec;

/**
 * A program error with its place in the source (line and column from 1; 0 when unknown). The message is a key and its
 * arguments: the English text is {@link StMsgs}'s (what plain tests and the server files show), the game translates the
 * key ("st.mcautomation.&lt;key&gt;" in the lang files, same %s arguments).
 */
public final class StError extends RuntimeException {
    /** A message inside a message (the hint of a type mismatch). */
    public record Msg(String key, Object... args) {}

    public final int line, col;
    public final String key;
    public final Object[] args;
    /** Run-time faults: the block (function, function block, program) that was running; null for compile errors. */
    public String where;

    public StError(int line, int col, String key, Object... args) {
        super(StMsgs.format(key, args));
        this.line = line;
        this.col = col;
        this.key = key;
        this.args = args;
    }

    @Override
    public String toString() {
        return (line > 0 ? "line " + line + ":" + col + (where != null && !where.isEmpty() ? " (" + where + ")" : "") + ": " : "") + getMessage();
    }
}
