-- Copyright (c) 2026 joa-no (original CodeLove contributions)
-- SPDX-License-Identifier: GPL-3.0-only
-- CodeLove's isolated 3D viewport. No user Lua or user-controlled paths execute here.
function love.conf(t)
    t.window.title = "CodeLove"
    t.window.width, t.window.height = 960, 540
    t.window.resizable = true
    t.window.vsync = 1
    t.window.depth = love._version_major > 11 and true or 24
end
