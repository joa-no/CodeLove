package org.love2d.android;

public final class LuaDiagnosticCheck {
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        String source = "-- ação\r\nlocal a =\r\nend";
        LuaDiagnostic d = LuaDiagnostic.parse(source, "codelove-source:2: unexpected symbol near '='");
        require(d.line == 2 && d.hasRegion(), "Lua line mapping");
        require(source.substring(d.start, d.end).equals("local a ="), "UTF-16 range");
        LuaDiagnostic eof = LuaDiagnostic.parse("if true then\n", "codelove-source:2: 'end' expected near '<eof>'");
        require(eof.line == 2 && !eof.hasRegion(), "Empty final line must not mark previous line");
        require(!LuaDiagnostic.parse("x", "parser error").hasRegion(), "Unknown location must not be marked");
        require(!LuaDiagnostic.parse("x", "codelove-source:999: error").hasRegion(), "Out-of-range line");
        LuaDiagnostic unicode = LuaDiagnostic.parse("-- \uD83D\uDE00\nreturn )", "codelove-source:2: unexpected symbol near ')'");
        require(unicode.start == 6 && unicode.end == 14, "Supplementary character offset");
        System.out.println("Lua diagnostic range checks passed");
    }
}
