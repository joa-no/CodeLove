// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;

public final class EditorRuntimeCheck {
    private static void config(String text, boolean expected) throws Exception {
        var input = new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
        if (RuntimeConfig.hasContent(input) != expected) throw new AssertionError("conf.lua");
    }

    public static void main(String[] args) throws Exception {
        config("", false);
        config("\ufeff \t\r\n", false);
        config(" \nfunction love.conf(t) t.window.resizable = false end", true);
        config(" ".repeat(4096) + "return", true);

        String code = """
                local jogador = {x = 100, info = {vida = 5}}
                local a, b
                pontos = 10
                jogador.x = 1
                local function correr() end
                function player:pular() end
                function love.draw() end
                -- falso = 1
                --[=[ local oculto ]=]
                print("local teste", [[function ignorar()]])
                if outro == jogador then pontos = 0 end
                joga
                """;
        Set<String> names = new LinkedHashSet<>();
        LuaSyntax.scan(code, names);
        if (!names.equals(Set.of("jogador", "a", "b", "pontos", "correr", "player:pular", "love.draw"))) {
            throw new AssertionError(names);
        }
    }
}
