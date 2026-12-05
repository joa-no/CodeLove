package org.love2d.android;

import java.io.IOException;

public final class NodeGraphStoreCheck {
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    private static void reject(String text) throws Exception {
        try {
            NodeGraphStore.decode(text);
            throw new AssertionError("Invalid diagram accepted");
        } catch (IOException expected) {}
    }
    public static void main(String[] args) throws Exception {
        NodeGraph graph = new NodeGraph();
        NodeGraph.Node load = graph.add(NodeGraph.Kind.LOAD, 12.5f, -8);
        NodeGraph.Node print = graph.add(NodeGraph.Kind.PRINT, 40, 50);
        require(graph.connect(load, print), "Connection");
        require(graph.setText(print, "  Olá \"Lua\"\\0\n\0  "), "Literal text");
        require(graph.move(print, 125, 90), "Position");
        String encoded = NodeGraphStore.encode(graph);
        require(graph.isDirty(), "Encoding must not mark a diagram saved");
        require(encoded.indexOf('\0') < 0, "SAF text format must not contain NUL");
        NodeGraph restored = NodeGraphStore.decode(encoded);
        require(!restored.isDirty(), "Restored clean state");
        require(restored.nodes().size() == 2, "Node count");
        require(restored.nodes().get(0).next == restored.nodes().get(1), "Restored edge");
        require(restored.nodes().get(1).x == 125 && restored.nodes().get(1).y == 90, "Restored position");
        require(restored.nodes().get(1).text().equals(print.text()), "Preserved whitespace, escapes and UTF-8");
        require(restored.preview().code.equals(graph.preview().code), "Same generated source");
        require(NodeGraphStore.encode(restored).equals(encoded), "Deterministic portable format");
        require(NodeGraphStore.decode(NodeGraphStore.encode(new NodeGraph())).nodes().isEmpty(), "Empty graph");
        reject("");
        reject(encoded.substring(0, encoded.length() - 1));
        reject(encoded + "garbage");
        reject("CLNODE1\n1\nPRINT 0.0 0.0 0 0\n\n");
        reject("CLNODE1\n1\nLOAD NaN 0.0 -1 0\n\n");
        // Every event kind must survive the existing CLNODE1 format unchanged.
        NodeGraph expanded = new NodeGraph();
        for (NodeGraph.Kind kind : NodeGraph.Kind.values()) {
            if (!kind.isEvent()) continue;
            NodeGraph.Node event = expanded.add(kind, 12, 34);
            NodeGraph.Node action = expanded.add(NodeGraph.Kind.PRINT, 90, 34);
            require(expanded.setText(action, kind.title), "Expanded event parameter");
            require(expanded.connect(event, action), "Expanded event connection");
        }
        String expandedEncoded = NodeGraphStore.encode(expanded);
        NodeGraph expandedRestored = NodeGraphStore.decode(expandedEncoded);
        require(expandedRestored.preview().code.equals(expanded.preview().code), "Expanded callback source");
        require(expandedRestored.preview().isRunnable(), "Restored callbacks runnable");
        require(NodeGraphStore.encode(expandedRestored).equals(expandedEncoded), "Expanded event round trip");
        require(encoded.startsWith("CLNODE1\n"), "Legacy diagrams keep the original format");
        NodeGraph values = new NodeGraph();
        NodeGraph.Node number = values.add(NodeGraph.Kind.NUMBER, 1, 2);
        NodeGraph.Node action = values.add(NodeGraph.Kind.PRINT, 3, 4);
        NodeGraph.Node root = values.add(NodeGraph.Kind.LOAD, 5, 6);
        require(values.setText(number, "-0.25") && values.setText(action, "fallback"), "Typed values");
        require(values.connect(root, action) && values.connectData(number, action), "Both link kinds");
        String raw = NodeGraphStore.encode(values);
        require(raw.startsWith("CLNODE2\n"), "Data format");
        NodeGraph decoded = NodeGraphStore.decode(raw);
        require(decoded.nodes().get(1).dataSource() == decoded.nodes().get(0), "Restored source reference");
        require(decoded.nodes().get(1).text().equals("fallback"), "Preserved fallback");
        require(decoded.preview().code.equals(values.preview().code) && !decoded.isDirty(), "Same generated source");
        require(NodeGraphStore.encode(decoded).equals(raw), "Deterministic data round trip");
        reject("CLNODE1\n1\nNUMBER 0.0 0.0 -1 1\n0\n");
        reject("CLNODE2\n1\nPRINT 0.0 0.0 -1 0 0\n\n");
        reject("CLNODE2\n1\nNUMBER 0.0 0.0 -1 -1 3\nNaN\n");
        reject("CLNODE2\n1\nBOOLEAN 0.0 0.0 -1 -1 3\nyes\n");
        reject("CLNODE2\n1\nPRINT 0.0 0.0 -1 4 0\n\n");
        System.out.println("Portable Node graph codec checks passed");
    }
}
