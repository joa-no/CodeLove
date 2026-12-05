package org.love2d.android;

public final class NodeGraphCheck {
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node load = g.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node a = g.add(NodeGraph.Kind.PRINT, 100, 0);
        NodeGraph.Node b = g.add(NodeGraph.Kind.PRINT, 200, 0);
        require(g.add(NodeGraph.Kind.LOAD, 0, 0) == null, "Duplicate event");
        require(g.connect(load, a), "Event connection");
        require(!g.connect(load, b), "Occupied output");
        require(!g.connect(b, a), "Occupied input");
        require(g.connect(a, b), "Action chain");
        require(!g.connect(b, load), "Event input");
        require(!g.connect(a, a), "Self connection");
        g.disconnect(load);
        require(!g.connect(b, a), "Cycle");
        require(g.connect(load, a), "Reconnect");
        g.remove(a);
        require(load.next == null && a.next == null, "Delete clears edges");
        require(!g.connect(load, a), "Deleted node");
        require(!g.connect(load, new NodeGraph().add(NodeGraph.Kind.PRINT, 0, 0)), "Foreign node");
        while (g.nodes().size() < NodeGraph.MAX_NODES) g.add(NodeGraph.Kind.PRINT, 0, 0);
        require(g.add(NodeGraph.Kind.PRINT, 0, 0) == null, "Node limit");
        NodeGraph sample = new NodeGraph();
        NodeGraph.Node update = sample.add(NodeGraph.Kind.UPDATE, 0, 0);
        NodeGraph.Node event = sample.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node print = sample.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node orphan = sample.add(NodeGraph.Kind.PRINT, 0, 0);
        require(sample.connect(event, print), "Preview execution edge");
        require(sample.setText(print, "Olá \"Lua\"\\\n\t\0" + "7"), "Literal parameter");
        require(!sample.setText(event, "no"), "Event has no text parameter");
        require(!sample.setText(orphan, "x".repeat(NodeGraph.MAX_TEXT_LENGTH + 1)), "Oversized parameter");
        require(!sample.setText(print, "\uD800"), "Malformed surrogate");
        NodeGraph.Preview preview = sample.preview();
        require(preview.disconnectedActions == 1, "Disconnected action warning");
        require(!preview.isRunnable(), "Detached actions must not run");
        require(preview.code.equals("function love.load()\n    print(\"Olá \\\"Lua\\\"\\\\\\n\\t\\0007\")\nend\n\nfunction love.update(dt)\nend\n"),
                "Generated Lua: " + preview.code);
        require(new NodeGraph().preview().code.isEmpty(), "Empty preview");
        require(!new NodeGraph().preview().isRunnable(), "Empty diagram must not run");
        sample.remove(orphan);
        require(sample.preview().isRunnable(), "Complete graph can run");
        orphan = sample.add(NodeGraph.Kind.PRINT, 0, 0);
        sample.remove(event);
        require(sample.preview().disconnectedActions == 2, "Detached action count");
        // Verify exact callback signatures, ordering, unique roots and action chaining.
        NodeGraph inputs = new NodeGraph();
        NodeGraph.Kind[] callbacks = {
            NodeGraph.Kind.KEY_PRESSED,
            NodeGraph.Kind.KEY_RELEASED,
            NodeGraph.Kind.MOUSE_PRESSED,
            NodeGraph.Kind.MOUSE_RELEASED,
            NodeGraph.Kind.TOUCH_PRESSED,
            NodeGraph.Kind.TOUCH_MOVED,
            NodeGraph.Kind.TOUCH_RELEASED,
            NodeGraph.Kind.FOCUS,
            NodeGraph.Kind.RESIZE,
        };
        String[] signatures = {
            "love.keypressed(key, scancode, isrepeat)",
            "love.keyreleased(key, scancode)",
            "love.mousepressed(x, y, button, istouch, presses)",
            "love.mousereleased(x, y, button, istouch, presses)",
            "love.touchpressed(id, x, y, dx, dy, pressure)",
            "love.touchmoved(id, x, y, dx, dy, pressure)",
            "love.touchreleased(id, x, y, dx, dy, pressure)",
            "love.focus(focus)",
            "love.resize(w, h)",
        };
        StringBuilder expected = new StringBuilder();
        for (int i = 0; i < callbacks.length; i++) {
            NodeGraph.Node root = inputs.add(callbacks[i], i * 20, 0);
            require(root != null && !root.kind.input, "New event root");
            require(inputs.add(callbacks[i], 0, 0) == null, "Duplicate callback");
            require(!inputs.setText(root, "invalid"), "Event parameter is not editable");
            NodeGraph.Node action = inputs.add(NodeGraph.Kind.PRINT, i * 20, 100);
            require(inputs.setText(action, "event"), "Event action parameter");
            require(inputs.connect(root, action), "New callback connection");
            if (i > 0) expected.append('\n');
            expected.append("function ").append(signatures[i]).append("\n    print(\"event\")\nend\n");
        }
        require(inputs.preview().isRunnable(), "New callback graph can run");
        require(inputs.preview().code.equals(expected.toString()), "New callback Lua signatures/order");
        NodeGraph data = new NodeGraph();
        NodeGraph.Node start = data.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node first = data.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node second = data.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node numeric = data.add(NodeGraph.Kind.NUMBER, 0, 0);
        NodeGraph.Node logical = data.add(NodeGraph.Kind.BOOLEAN, 0, 0);
        NodeGraph.Node literal = data.add(NodeGraph.Kind.TEXT, 0, 0);
        require(data.add(NodeGraph.Kind.NUMBER, 0, 0) != null, "Multiple literal nodes");
        require(numeric.text().equals("0") && logical.text().equals("false"), "Typed defaults");
        require(data.setText(numeric, "12.5e-2"), "Number parameter");
        require(!data.setText(numeric, "1; print(2)") && !data.setText(numeric, "1e999")
                && !data.setText(numeric, "NaN") && !data.setText(numeric, "+1"), "Invalid numbers");
        require(data.setText(logical, "true") && !data.setText(logical, "yes"), "Boolean parameter");
        require(data.setText(literal, "a\"b") && data.setText(first, "fallback"), "Text parameter");
        require(data.connect(start, first) && data.connect(first, second), "Execution chain");
        require(!data.connect(start, numeric) && !data.connect(numeric, first), "Separate execution ports");
        require(!data.connectData(start, first) && !data.connectData(numeric, logical)
                && !data.connectData(numeric, numeric), "Invalid data ports");
        require(data.connectData(numeric, first) && data.connectData(numeric, second), "Data fanout");
        require(!data.connectData(logical, first), "Occupied data input");
        data.markSaved();
        require(data.connectData(numeric, first) && !data.isDirty(), "Repeated connection is unchanged");
        require(data.preview().isRunnable() && data.preview().disconnectedActions == 0, "Unused values are not actions");
        require(data.preview().code.equals("function love.load()\n    print(12.5e-2)\n    print(12.5e-2)\nend\n"), "Numeric Lua");
        data.disconnectDataInput(first);
        require(first.dataSource() == null && second.dataSource() == numeric, "Independent data inputs");
        require(data.preview().code.contains("print(\"fallback\")"), "Fallback restored");
        require(data.connectData(logical, first) && data.preview().code.contains("print(true)"), "Boolean Lua");
        data.remove(numeric);
        require(second.dataSource() == null && first.next == second, "Delete clears only relevant data links");
        data.disconnectDataOutput(logical);
        require(data.connectData(literal, first) && data.preview().code.contains("print(\"a\\\"b\")"), "Escaped linked text");
        require(!data.connectData(new NodeGraph().add(NodeGraph.Kind.NUMBER, 0, 0), second), "Foreign data source");
        System.out.println("Node graph and Lua preview checks passed");
    }
}
