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
        m("int_too_big", "integer too big (max 18446744073709551615)");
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
        m("div0", "division by zero - program stopped");
        m("mod0", "MOD by zero - program stopped");
        m("nan", "%s: result is not a number (bad argument) - program stopped");
        // checks
        m("declared_twice", "%s is declared twice");
        m("reserved_name", "%s is the name of a standard block or function");
        m("unknown_type", "unknown type %s (an elementary type such as BOOL, INT, DINT, REAL, TIME, STRING, a TYPE written in this controller, or a function block)");
        m("no_address", "address %%%s does not exist on this controller");
        m("addr_type", "%%%s is %s, not %s");
        m("addr_no_init", "a variable AT an address takes its value from there: no := value");
        m("init_const", "the start value must be a constant");
        m("mismatch", "cannot put a %s into a %s%s");
        m("hint_none", "");
        m("hint_real_int", " (use REAL_TO_INT, or a Real tag)");
        m("hint_bool_int", " (use BOOL_TO_INT)");
        m("hint_int_bool", " (compare it, e.g. x <> 0, or INT_TO_BOOL)");
        m("hint_time", " (write a time like T#5s)");
        m("prefixed", "%s: %s");
        m("fn_returns", "%s returns a value: assign it, e.g. x := %s(...);");
        m("for_counter", "a FOR counter must be an integer variable");
        m("case_sel", "CASE needs an integer, enumeration or CHAR selector");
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
        m("bad_string_literal", "a typed text literal looks like STRING#'text'");
        m("char_length", "a CHAR literal is one character: CHAR#'A'");
        m("string_open", "text never closed (missing ' before the end of the line)");
        m("bad_string_escape", "unknown escape %s in a text (use $$, $', $L, $N, $P, $R, $T or $ and two hex digits)");
        m("lit_range", "the literal does not fit the type %s");
        m("lit_real_for_int", "%s is an integer type: the literal cannot have decimals");
        m("bad_date", "bad date or time literal (D#2024-03-15, TOD#12:30:15, DT#2024-03-15-12:30:15)");
        m("pragma_open", "pragma { never closed");
        m("one_program", "only one PROGRAM per block");
        m("program_and_loose", "variables or statements outside the PROGRAM: put everything inside it");
        m("type_cycle", "type %s contains itself");
        m("recursive_block", "function block %s contains itself");
        m("function_as_type", "%s is a function, not a type");
        m("string_len", "a string length is 1 to 8192");
        m("array_bounds", "array bounds %s..%s: the first must not be above the last");
        m("array_too_big", "array too big (at most %s values)");
        m("struct_dup_field", "field %s is declared twice");
        m("enum_value", "enumeration value %s does not fit 16 bits");
        m("enum_dup", "enumeration value %s is declared twice");
        m("range_base", "%s cannot be the base of a subrange (use SINT, INT, DINT, LINT or an unsigned type)");
        m("range_bounds", "subrange %s..%s is empty or does not fit %s");
        m("need_const", "a constant is needed here");
        m("init_shape", "this start value does not fit the type %s (arrays take [1, 2, 3] and 3(0) repeats, structures take (a := 1, b := 2))");
        m("init_too_many", "too many start values (the array holds %s)");
        m("no_field", "%s has no field %s");
        m("at_not_here", "AT addresses belong to the variables of the program, not to a function or a function block");
        m("at_type", "AT %%%s holds a single number or bit, not a %s");
        m("const_init", "CONSTANT %s needs a simple start value");
        m("const_write", "%s is a CONSTANT: it cannot be changed");
        m("input_write", "%s is an input of this block: it cannot be changed inside it");
        m("fb_in_function", "%s: a function has no memory, it cannot hold a function block instance");
        m("inline_in_block", "%s(...) as an inline call is only allowed in the program: declare an instance variable instead");
        m("recursion", "%s calls itself (directly or through other functions): recursion is not allowed");
        m("lib_errors", "%s comes from another block that has errors: open that block to fix them");
        m("continue_outside", "CONTINUE outside a loop");
        m("case_range", "CASE range: the first value is above the last");
        m("enum_unknown", "%s is not an enumeration type");
        m("no_enum_value", "%s has no value %s");
        m("enum_ambiguous", "%s is in several enumerations: write Type#%s");
        m("index_dims", "%s has %s index(es), %s given");
        m("index_type", "an index must be an integer, not %s");
        m("index_const", "index %s is outside the array bounds %s..%s");
        m("index_range", "array index %s out of range %s..%s - program stopped");
        m("range_fault", "value %s outside the subrange %s..%s - program stopped");
        m("not_array", "%s is not an array");
        m("not_struct", "%s is neither a structure nor a function block");
        m("not_block", "%s is not a function block instance");
        m("arg_dup", "%s is given twice");
        m("arg_positional_after_named", "a value without a name cannot follow a named one (name := value)");
        m("inout_var", "%s is a VAR_IN_OUT: pass a variable");
        m("inout_type", "%s is a %s but a %s was passed");
        m("fn_bits", "%s works on bit strings and integers");
        m("fn_bound", "LOWER_BOUND / UPPER_BOUND need an array and a constant dimension (1, 2, ...)");
        m("fn_conv", "%s: this conversion does not exist");
        m("fn_dates", "%s needs a DATE or a DT");
        m("fn_ints", "%s needs integers");
        m("fn_no_outputs", "%s has no outputs: use :=");
        m("fn_scalar", "%s works on single values, not on arrays or structures");
        m("fn_strings", "%s needs texts (STRING)");
        m("op_unary", "cannot use %s on a %s");
        m("too_big", "program too big (more than %s values of memory)");
        m("too_deep", "calls nested too deeply - program stopped");
        m("const_range", "constant %s does not fit the type %s");
        m("hint_conv", " (use %s_TO_%s)");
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
