package com.sondplay.tweaks;

import javax.script.ScriptException;

/**
 * The slice of JavaScript that a mod using javax.script for arithmetic actually needs.
 *
 * WHY THIS EXISTS. Several 1.7.10 mods evaluate their config expressions by asking the JDK for a
 * script engine:
 *
 *     new ScriptEngineManager(null).getEngineByName("JavaScript")
 *
 * On Java 8 that handed back Nashorn, which shipped inside the JDK. Nashorn was deprecated in
 * Java 11 and REMOVED in Java 15, so on the Java 17 these packs now run the call returns null and
 * every evaluation NPEs. The mods catch Exception around it, so nothing crashes at boot — the
 * expression simply reports itself as invalid, and a plain "200" is rejected as hard as garbage
 * would be. That failure is silent, total, and looks like a corrupt config file.
 *
 * Putting a standalone Nashorn back is not the fix it appears to be: ScriptEngineManager(null)
 * resolves providers through ServiceLoader.loadInstalled, which searches the PLATFORM class loader.
 * A jar dropped in mods/ is on the application class loader and would never be seen.
 *
 * WHAT THIS ACCEPTS. Numbers, the five arithmetic operators, parentheses, unary sign, the two
 * boolean literals, and quoted strings with the usual escapes. `+` concatenates when either side is
 * a string, as in JavaScript. Nothing else — no variables, no calls, no property access.
 *
 * WHY REFUSING THE REST IS THE POINT, not a limitation. These mods route ordinary text through the
 * same evaluator: an item id like `iron_block` is handed to eval, Nashorn threw ReferenceError on
 * it, and the caller's catch block returned the raw text. That catch IS the string path. An
 * evaluator that tried to be helpful and returned "iron_block" unchanged would work by accident;
 * one that guesses at unknown syntax would corrupt it. Throwing on anything not listed above keeps
 * the caller's fallback doing exactly what it did under Nashorn.
 *
 * WHY INTEGER AND NOT ALWAYS DOUBLE. Callers typically test `instanceof Integer` before
 * `instanceof Double`, and some test only one. Nashorn returned Integer for a whole-numbered
 * result and Double otherwise, so this does too — `10/2` is an Integer 5, `10/4` a Double 2.5.
 *
 * Self-contained on purpose: java.* only, no mod and no Minecraft class. See MixinLuckyScriptEngine
 * for the one place it is currently wired in.
 */
public final class TinyJs {

    private TinyJs() {}

    /**
     * Evaluates a complete expression.
     *
     * @throws ScriptException if the text is not one of the accepted forms. The type matches what
     *         ScriptEngine.eval declares, so a caller's existing catch clause needs no widening.
     */
    public static Object eval(String src) throws ScriptException {
        if (src == null) throw fail("null");
        Parser p = new Parser(src);
        p.skipSpace();
        // An empty string is refused rather than evaluated to null. Nashorn returned null here and
        // callers that stringify the result would print the word "null" into the game; letting the
        // caller keep its raw text is both closer to the intent and impossible to notice.
        if (p.done()) throw fail(src);
        Object value = p.sum();
        p.skipSpace();
        if (!p.done()) throw fail(src);
        return value;
    }

    private static ScriptException fail(String src) {
        return new ScriptException("TinyJs cannot evaluate: " + src);
    }

    /** Recursive descent, one pass, no tokeniser — the grammar is small enough to read inline. */
    private static final class Parser {

        private final String s;
        private int i;

        Parser(String s) { this.s = s; }

        boolean done()      { return i >= s.length(); }
        char    here()      { return s.charAt(i); }
        void    skipSpace() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }

        /** sum := product (('+' | '-') product)* */
        Object sum() throws ScriptException {
            Object left = product();
            while (true) {
                skipSpace();
                if (done()) return left;
                char op = here();
                if (op == '+') {
                    i++;
                    Object right = product();
                    // JavaScript's one overloaded operator: text on either side makes it a join.
                    if (left instanceof String || right instanceof String) {
                        left = text(left) + text(right);
                    } else {
                        left = number(toDouble(left) + toDouble(right));
                    }
                } else if (op == '-') {
                    i++;
                    left = number(toDouble(left) - toDouble(product()));
                } else {
                    return left;
                }
            }
        }

        /** product := unary (('*' | '/' | '%') unary)* */
        Object product() throws ScriptException {
            Object left = unary();
            while (true) {
                skipSpace();
                if (done()) return left;
                char op = here();
                if (op == '*')      { i++; left = number(toDouble(left) * toDouble(unary())); }
                else if (op == '/') { i++; left = number(toDouble(left) / toDouble(unary())); }
                else if (op == '%') { i++; left = number(toDouble(left) % toDouble(unary())); }
                else return left;
            }
        }

        /** unary := ('-' | '+')? atom */
        Object unary() throws ScriptException {
            skipSpace();
            if (done()) throw fail(s);
            char c = here();
            if (c == '-') { i++; return number(-toDouble(unary())); }
            if (c == '+') { i++; return number(toDouble(unary())); }
            return atom();
        }

        /** atom := number | string | 'true' | 'false' | '(' sum ')' */
        Object atom() throws ScriptException {
            skipSpace();
            if (done()) throw fail(s);
            char c = here();

            if (c == '(') {
                i++;
                Object inner = sum();
                skipSpace();
                if (done() || here() != ')') throw fail(s);
                i++;
                return inner;
            }
            if (c == '"' || c == '\'') return quoted(c);
            if (c == '.' || (c >= '0' && c <= '9')) return literalNumber();
            if (word("true"))  return Boolean.TRUE;
            if (word("false")) return Boolean.FALSE;

            // A bare word. Nashorn raised ReferenceError here and the caller kept its raw text;
            // this keeps that contract. See the class javadoc.
            throw fail(s);
        }

        /** Matches a keyword only when it is not the prefix of a longer word. */
        boolean word(String kw) {
            if (!s.startsWith(kw, i)) return false;
            int after = i + kw.length();
            if (after < s.length()) {
                char c = s.charAt(after);
                if (Character.isLetterOrDigit(c) || c == '_' || c == '$') return false;
            }
            i = after;
            return true;
        }

        Object literalNumber() throws ScriptException {
            int start = i;
            while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
            // Exponent form, so a config written as 1e3 is not silently cut to 1.
            if (i < s.length() && (s.charAt(i) == 'e' || s.charAt(i) == 'E')) {
                int mark = i;
                i++;
                if (i < s.length() && (s.charAt(i) == '+' || s.charAt(i) == '-')) i++;
                if (i < s.length() && Character.isDigit(s.charAt(i))) {
                    while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
                } else {
                    i = mark;
                }
            }
            try {
                return number(Double.parseDouble(s.substring(start, i)));
            } catch (NumberFormatException bad) {
                throw fail(s);
            }
        }

        String quoted(char quote) throws ScriptException {
            i++;
            StringBuilder out = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == quote) return out.toString();
                if (c != '\\') { out.append(c); continue; }
                if (i >= s.length()) throw fail(s);
                char esc = s.charAt(i++);
                switch (esc) {
                    case 'n':  out.append('\n'); break;
                    case 'r':  out.append('\r'); break;
                    case 't':  out.append('\t'); break;
                    case 'b':  out.append('\b'); break;
                    case 'f':  out.append('\f'); break;
                    case '0':  out.append('\0'); break;
                    case 'u':
                        if (i + 4 > s.length()) throw fail(s);
                        try {
                            out.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                        } catch (NumberFormatException bad) {
                            throw fail(s);
                        }
                        i += 4;
                        break;
                    default:   out.append(esc); break;   // \" \' \\ and anything else: the char itself
                }
            }
            throw fail(s);   // ran off the end with the quote still open
        }

        double toDouble(Object o) throws ScriptException {
            if (o instanceof Integer) return ((Integer) o).intValue();
            if (o instanceof Double)  return ((Double) o).doubleValue();
            // JavaScript would coerce "5" and true here. Refusing means the caller falls back to
            // its raw text instead of acting on a number nobody wrote.
            throw fail(s);
        }
    }

    /** Whole-numbered results come back as Integer, everything else as Double — as Nashorn did. */
    private static Object number(double d) {
        if (d == Math.rint(d) && !Double.isInfinite(d) && !Double.isNaN(d)
                && d >= Integer.MIN_VALUE && d <= Integer.MAX_VALUE) {
            return Integer.valueOf((int) d);
        }
        return Double.valueOf(d);
    }

    /** JavaScript's idea of printing a value: 1.0 prints as 1, not as "1.0". */
    private static String text(Object o) {
        if (o instanceof Double) {
            double d = ((Double) o).doubleValue();
            if (d == Math.rint(d) && !Double.isInfinite(d) && !Double.isNaN(d)) {
                return Long.toString((long) d);
            }
        }
        return String.valueOf(o);
    }
}
