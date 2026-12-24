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

    private static void completions(Set<String> names, String prefix, String... expected) {
        Set<String> actual = new LinkedHashSet<>();
        for (String name : names) {
            if (LuaSyntax.matchesName(name, prefix)) actual.add(name);
        }
        if (!actual.equals(Set.of(expected))) throw new AssertionError(prefix + " -> " + actual);
    }

    private static void syntax(String code, String... expected) {
        var tokens = LuaSyntax.scan(code);
        var actual = new java.util.ArrayList<String>();
        int end = 0;
        for (int[] token : tokens) {
            if (token[0] < end || token[1] <= token[0] || token[1] > code.length()) {
                throw new AssertionError("Invalid syntax span");
            }
            actual.add(code.substring(token[0], token[1]) + ":" + token[2]);
            end = token[1];
        }
        if (!actual.equals(java.util.List.of(expected))) throw new AssertionError(actual);
    }

    public static void main(String[] args) throws Exception {
        syntax("local x = 10 -- Lua", "local:0", "x:4", "=:6", "10:1", "-- Lua:3");
        syntax("love.graphics.print(\"hello\", player.x + 1)",
                "love:7", ".:6", "graphics:7", ".:6", "print:7", "\"hello\":2",
                "player:4", ".:6", "x:4", "+:6", "1:1");
        syntax("function player:move() end", "function:0", "player:4", "::6", "move:5", "end:0");
        syntax("object.love.draw() .. name", "object:4", ".:6", "love:4", ".:6",
                "draw:5", ".:6", ".:6", "name:4");
        syntax("-- love.draw()\nprint([[love.draw()]])", "-- love.draw():3", "print:5",
                "[[love.draw()]]:2");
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
        if (!names.equals(Set.of("jogador", "jogador.x", "jogador.info", "jogador.info.vida",
                "a", "b", "pontos", "correr", "player:pular", "love.draw"))) {
            throw new AssertionError(names);
        }
        completions(names, "jog", "jogador");
        completions(names, "jogador.", "jogador.x", "jogador.info");
        completions(names, "jogador.info.", "jogador.info.vida");
        completions(names, "player:", "player:pular");

        names.clear();
        LuaSyntax.scan("""
                local player = -- constructor
                {
                    x = 10, y = 20; speed = 250,
                    -- hidden = 5
                    name = "}, phantom = 1",
                    stats = { hp = 10 }, { anonymous = 0 },
                }
                enemy = { speed = 30, damage = 5 }
                player.speed = 350
                player . onGround = true
                player.state = { active = true }
                if player.ghost == 1 then print([[player.fake = 2]]) end
                player.sp
                """, names);
        completions(names, "player.", "player.x", "player.y", "player.speed", "player.name",
                "player.stats", "player.onGround", "player.state");
        completions(names, "player.sp", "player.speed");
        completions(names, "player.speed");
        completions(names, "player.stats.", "player.stats.hp");
        completions(names, "player.state.", "player.state.active");
        completions(names, "enemy.", "enemy.speed", "enemy.damage");
        completions(names, "sp");
        names.clear();
        LuaSyntax.scan("local player = { speedY = 0, jump", names);
        completions(names, "player.", "player.speedY");
    }
}
