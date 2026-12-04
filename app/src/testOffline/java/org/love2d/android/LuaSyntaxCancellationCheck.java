package org.love2d.android;

import java.util.Arrays;
import java.util.List;

/** Standalone lexer regression check; no Android SDK required. */
public final class LuaSyntaxCancellationCheck {
    public static void main(String[] args) {
        String text = "local x = 42 -- comment\nreturn [=[text]=]";
        List<int[]> original = LuaSyntax.scan(text);
        List<int[]> active = LuaSyntax.scan(text, () -> false);
        int[][] expected = {
            {0, 5, LuaSyntax.KEYWORD},
            {10, 12, LuaSyntax.NUMBER},
            {13, 23, LuaSyntax.COMMENT},
            {24, 30, LuaSyntax.KEYWORD},
            {31, 41, LuaSyntax.STRING}
        };
        if (!Arrays.deepEquals(expected, original.toArray(new int[0][]))
                || !Arrays.deepEquals(expected, active.toArray(new int[0][]))) {
            throw new AssertionError("Unexpected Lua tokens");
        }
        if (LuaSyntax.scan(text, () -> true) != null) {
            throw new AssertionError("Already cancelled analysis returned tokens");
        }

        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 4096; i++) longText.append("local x = 42\n");
        int[] checks = {0};
        if (LuaSyntax.scan(longText.toString(), () -> ++checks[0] >= 2) != null
                || checks[0] != 2) {
            throw new AssertionError("Obsolete analysis was not cancelled");
        }
        int[] finalChecks = {0};
        if (LuaSyntax.scan("local", () -> ++finalChecks[0] >= 2) != null) {
            throw new AssertionError("Cancellation at completion returned partial result");
        }
        if (LuaSyntax.scan("", () -> false).size() != 0) {
            throw new AssertionError("Empty document changed");
        }
        System.out.println("Lua lexer cancellation checks passed.");
    }
}
