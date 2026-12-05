// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Maps the parser's reported location to a UTF-16 editor range. */
final class LuaDiagnostic {
    private static final Pattern LOCATION = Pattern.compile("^codelove-source:(\\d+):\\s*(.*)$", Pattern.DOTALL);
    private static final Pattern NEAR = Pattern.compile(" near '([^'\\r\\n]+)'$");
    private static final Pattern BARE_IDENTIFIER = Pattern.compile("[a-zA-Z_][a-zA-Z_0-9]*");
    final int line, hintLine, start, end;
    final String message;

    private LuaDiagnostic(int line, int hintLine, int start, int end, String message) {
        this.line = line;
        this.hintLine = hintLine;
        this.start = start;
        this.end = end;
        this.message = message;
    }

    static LuaDiagnostic parse(String source, String error) {
        Matcher matcher = LOCATION.matcher(error);
        if (!matcher.matches()) return new LuaDiagnostic(-1, -1, -1, -1, error);
        final int wanted;
        try {
            wanted = Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException e) {
            return new LuaDiagnostic(-1, -1, -1, -1, error);
        }
        String message = matcher.group(2);
        if (wanted < 1) return new LuaDiagnostic(-1, -1, -1, -1, message);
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
        if (line != wanted) return new LuaDiagnostic(wanted, -1, -1, -1, message);
        int end = start;
        while (end < source.length() && source.charAt(end) != '\r' && source.charAt(end) != '\n') end++;

        // A lone identifier immediately before a new local statement is a common
        // incomplete statement. Flag it as a possible cause, not a parser location.
        if ("'=' expected near 'local'".equals(message)
                && source.substring(start, end).trim().matches("local\\b.*")) {
            int previousStart = start;
            int previousLine = wanted;
            while (previousStart > 0 && previousLine > 1) {
                int previousEnd = previousStart - 1;
                char separator = source.charAt(previousEnd);
                if (previousEnd > 0 && (separator == '\r' || separator == '\n')) {
                    char before = source.charAt(previousEnd - 1);
                    if ((before == '\r' || before == '\n') && before != separator) previousEnd--;
                }
                previousStart = previousEnd;
                while (previousStart > 0 && source.charAt(previousStart - 1) != '\r'
                        && source.charAt(previousStart - 1) != '\n') previousStart--;
                previousLine--;
                String candidate = source.substring(previousStart, previousEnd);
                if (candidate.trim().isEmpty()) continue;
                if (BARE_IDENTIFIER.matcher(candidate.trim()).matches()) {
                    int offset = previousStart + candidate.indexOf(candidate.trim());
                    return new LuaDiagnostic(wanted, previousLine, offset,
                            offset + candidate.trim().length(), message);
                }
                break;
            }
        }

        // Prefer an unambiguous reported token over highlighting a whole line.
        // LuaJIT reports a line but not a column; ambiguous tokens keep the line.
        Matcher near = NEAR.matcher(message);
        if (near.find()) {
            String token = near.group(1);
            if (BARE_IDENTIFIER.matcher(token).matches() || token.matches("[()\\[\\]{}=,;:.+*/%#<>~-]+")) {
                int match = -1;
                int cursor = start;
                while (cursor < end) {
                    int found = source.indexOf(token, cursor);
                    if (found < 0 || found + token.length() > end) break;
                    cursor = found + 1;
                    boolean identifier = BARE_IDENTIFIER.matcher(token).matches();
                    if (identifier && ((found > start && identifierChar(source.charAt(found - 1)))
                            || (found + token.length() < end && identifierChar(source.charAt(found + token.length())))))
                        continue;
                    if (match >= 0) { match = -1; break; }
                    match = found;
                }
                if (match >= 0) return new LuaDiagnostic(wanted, -1, match, match + token.length(), message);
            }
        }
        // An empty final line cannot be underlined without marking another line.
        return new LuaDiagnostic(wanted, -1, start, end, message);
    }

    private static boolean identifierChar(char value) {
        return value == '_' || Character.isLetterOrDigit(value);
    }

    boolean hasRegion() { return start >= 0 && end > start; }
}
