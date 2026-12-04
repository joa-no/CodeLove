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
        System.out.println("Node graph and Lua preview checks passed");
    }
}
