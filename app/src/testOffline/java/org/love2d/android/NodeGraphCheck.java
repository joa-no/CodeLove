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
        System.out.println("Node graph checks passed");
    }
}
