package com.jambonbeurre78.automation.iec;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * English texts of the ST error keys (%s = the arguments in order; %% = a percent sign). The lang files carry the same
 * keys as "st.mcautomation.&lt;key&gt;" (en_us must equal this table: a unit test checks it).
 */
public final class StMsgs {
    private StMsgs() {}

    public static final Map<String, String> EN = new LinkedHashMap<>();

    private static void m(String key, String text) { EN.put(key, text); }

    static {
        // lexer
        m("bad_address", "bad address");
        m("missing_quote", "missing closing \"");
        m("unknown_literal", "unknown literal type %s");
        m("unexpected_char", "unexpected character '%s'");
        m("comment_open", "comment never closed");
        m("base_range", "base must be 2, 8 or 16");
        m("bad_base_number", "bad base %s number");
        m("int_too_big", "integer too big (max 2147483647)");
        m("time_unit", "time unit must be d, h, m, s or ms");
        m("bad_time", "bad time literal (example: T#2s, T#1m30s, T#500ms)");
        // parser
        m("expected_found", "expected %s but found %s");
        m("expected_found_semi", "expected %s but found %s (missing ; at the end of the line before?)");
        m("expected_name", "expected a name but found %s");
        m("quoted_name", "a \"quoted\" name is a PLC tag: declare local variables without quotes");
        m("missing_end_var", "missing END_VAR");
        m("unexpected", "unexpected %s");
        m("expected_addr", "expected an address like %%I0.0 after AT");
        m("at_one", "AT gives one address: declare one variable per line");
        m("missing", "missing %s");
        m("missing_end_case", "missing END_CASE");
        m("use_assign", "use := to assign (= compares)");
        m("assign_var", "can only assign to a variable");
        m("expected_value", "expected a value but found %s");
        // run time
        m("internal", "internal error: %s");
        m("watchdog", "watchdog: the scan took too long (endless loop?) - program stopped");
        m("for_by0", "FOR ... BY 0 never ends");
        m("cannot_eval", "cannot evaluate");
        m("div0", "division by zero - program stopped");
        m("mod0", "MOD by zero - program stopped");
        m("unknown_op", "unknown operator %s");
        m("nan", "%s: result is not a number (bad argument) - program stopped");
        // checks
        m("declared_twice", "%s is declared twice");
        m("reserved_name", "%s is the name of a standard block or function");
        m("inst_no_init", "a %s instance takes no AT or := value");
        m("unknown_type", "unknown type %s (BOOL, INT, REAL, TIME or a block: TON, TOF, TP, CTU, CTD, CTUD, R_TRIG, F_TRIG, SR, RS)");
        m("no_address", "address %%%s does not exist on this controller");
        m("addr_type", "%%%s is %s, not %s");
        m("addr_no_init", "a variable AT an address takes its value from there: no := value");
        m("init_const", "the start value must be a constant");
        m("mismatch", "cannot put a %s into a %s%s");
        m("hint_none", "");
        m("hint_real_int", " (use REAL_TO_INT)");
        m("hint_bool_int", " (use BOOL_TO_INT)");
        m("hint_int_bool", " (compare it, e.g. x <> 0, or INT_TO_BOOL)");
        m("hint_time", " (write a time like T#5s)");
        m("prefixed", "%s: %s");
        m("fn_returns", "%s returns a value: assign it, e.g. x := %s(...);");
        m("for_counter", "a FOR counter must be an INT");
        m("for_bounds", "FOR bounds must be INT");
        m("case_sel", "CASE needs an INT selector");
        m("case_labels", "CASE labels must be constants");
        m("exit_outside", "EXIT outside a loop");
        m("needs_bool", "%s needs a BOOL condition, not %s");
        m("read_only", "%s is read-only (an input)");
        m("measure", "%s.%s is a measure: read it, do not write it");
        m("block_output", "%s.%s is an output of the block: read it, do not write it");
        m("block_use", "%s is a %s block: use %s.%s");
        m("no_tag", "no PLC tag \"%s\" (add it to the tag table)");
        m("unknown_var", "unknown variable %s (declare it between VAR and END_VAR, or name a PLC tag)");
        m("not_instance", "%s is not a block instance");
        m("not_instance_machine", "%s is not a block instance nor a named machine");
        m("no_pin", "%s has no pin %s (inputs %s; outputs %s)");
        m("negate_bool", "cannot negate a BOOL (use NOT)");
        m("not_type", "NOT works on BOOL (or INT bits)");
        m("op_between", "cannot use %s between %s and %s");
        m("var_not_block", "%s is a variable, not a block");
        m("unknown_fn", "unknown function or block %s");
        m("too_many_inputs", "too many inputs for %s (%s)");
        m("no_output", "%s has no output %s (%s)");
        m("no_input", "%s has no input %s (%s)");
        m("arrow_var", "=> needs a variable");
        m("fn_args", "%s takes %s argument(s): %s(%s)");
        m("fn_args_min", "%s takes at least %s argument(s): %s(%s, ...)");
        m("fn_needs", "%s needs %s");
        m("fn_mix", "%s: cannot mix %s and %s");
        m("fn_numbers", "%s needs numbers");
    }

    /** The English text of a key with its arguments (nested messages included). */
    public static String format(String key, Object... args) {
        String pattern = EN.get(key);
        if (pattern == null) return key;
        Object[] a = new Object[args.length];
        for (int i = 0; i < a.length; i++) a[i] = args[i] instanceof StError.Msg m ? format(m.key(), m.args()) : args[i];
        return String.format(Locale.ROOT, pattern, a);
    }
}
