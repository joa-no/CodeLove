package org.love2d.android;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Converts LuaJIT's one-based source lines to UTF-16 editor regions. */
final class LuaDiagnostic {
    private static final Pattern LOCATION = Pattern.compile("^codelove-source:(\\d+):\\s*(.*)$", Pattern.DOTALL);
    final int line, start, end;
    final String message;

    private LuaDiagnostic(int line, int start, int end, String message) {
        this.line = line;
        this.start = start;
        this.end = end;
        this.message = message;
    }

    static LuaDiagnostic parse(String source, String error) {
        Matcher matcher = LOCATION.matcher(error);
        if (!matcher.matches()) return new LuaDiagnostic(-1, -1, -1, error);
        final int wanted;
        try {
            wanted = Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException e) {
            return new LuaDiagnostic(-1, -1, -1, error);
        }
        String message = matcher.group(2);
        if (wanted < 1) return new LuaDiagnostic(-1, -1, -1, message);
        int line = 1, start = 0;
        while (line < wanted && start < source.length()) {
            char ch = source.charAt(start++);
            if (ch == '\r' || ch == '\n') {
                if (start < source.length()) {
                    char next = source.charAt(start);
                    if ((next == '\r' || next == '\n') && next != ch) start++;
                }
                line++;
            }
        }
        if (line != wanted) return new LuaDiagnostic(wanted, -1, -1, message);
        int end = start;
        while (end < source.length() && source.charAt(end) != '\r' && source.charAt(end) != '\n') end++;
        if (end == start && end < source.length()) end++;
        // An empty final line cannot be underlined without marking another line.
        return new LuaDiagnostic(wanted, start, end, message);
    }

    boolean hasRegion() { return start >= 0 && end > start; }
}
