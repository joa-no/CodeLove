// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

public final class LuaDiagnosticCheck {
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        String source = "-- ação\r\nlocal a =\r\nend";
        LuaDiagnostic d = LuaDiagnostic.parse(source, "codelove-source:2: unexpected symbol near '='");
        require(d.line == 2 && d.hasRegion(), "Lua line mapping");
        require(source.substring(d.start, d.end).equals("="), "Precise token range");
        LuaDiagnostic eof = LuaDiagnostic.parse("if true then\n", "codelove-source:2: 'end' expected near '<eof>'");
        require(eof.line == 2 && !eof.hasRegion(), "Empty final line must not mark previous line");
        require(!LuaDiagnostic.parse("x", "parser error").hasRegion(), "Unknown location must not be marked");
        require(!LuaDiagnostic.parse("x", "codelove-source:999: error").hasRegion(), "Out-of-range line");
        LuaDiagnostic unicode = LuaDiagnostic.parse("-- \uD83D\uDE00\nreturn )", "codelove-source:2: unexpected symbol near ')'");
        require(unicode.start == 13 && unicode.end == 14, "Supplementary character offset");
        String incomplete = "-- comment\r\nlocg\r\n\r\nlocal R = {}";
        LuaDiagnostic hint = LuaDiagnostic.parse(incomplete, "codelove-source:4: '=' expected near 'local'");
        require(hint.line == 4 && hint.hintLine == 2
                && incomplete.substring(hint.start, hint.end).equals("locg"), "Possible earlier cause");
        LuaDiagnostic ambiguous = LuaDiagnostic.parse("local a = local b", "codelove-source:1: unexpected symbol near 'local'");
        require(ambiguous.start == 0 && ambiguous.end == 17, "Ambiguous token uses line");
        LuaDiagnostic noHint = LuaDiagnostic.parse("x =\nlocal a", "codelove-source:2: unexpected symbol near 'local'");
        require(noHint.hintLine == -1 && noHint.line == 2, "Do not infer arbitrary earlier cause");
        System.out.println("Lua diagnostic range checks passed");
    }
}
