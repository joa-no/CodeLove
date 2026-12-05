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
        NodeGraph math = new NodeGraph();
        NodeGraph.Node numberA = math.add(NodeGraph.Kind.NUMBER, 0, 0);
        NodeGraph.Node operation = math.add(NodeGraph.Kind.DIVIDE, 20, 30);
        NodeGraph.Node eventRoot = math.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node printResult = math.add(NodeGraph.Kind.PRINT, 0, 0);
        require(operation.inputText(1).equals("1"), "Safe divisor default");
        require(math.setInputText(operation, 1, "2.5") && math.setText(numberA, "10"), "Port fallback");
        require(math.setText(printResult, "old print text"), "Print fallback");
        require(math.connectData(numberA, operation, 0) && math.connectData(operation, printResult)
                && math.connect(eventRoot, printResult), "Indexed data and execution");
        String v3 = NodeGraphStore.encode(math);
        require(v3.startsWith("CLNODE3\n"), "Multi-port format");
        NodeGraph restoredMath = NodeGraphStore.decode(v3);
        require(restoredMath.nodes().get(1).dataSource(0) == restoredMath.nodes().get(0)
                && restoredMath.nodes().get(1).inputText(1).equals("2.5"), "Independent port state");
        require(restoredMath.nodes().get(3).text().equals("old print text"), "Print fallback preserved");
        require(!restoredMath.isDirty() && restoredMath.preview().code.equals(math.preview().code)
                && NodeGraphStore.encode(restoredMath).equals(v3), "Multi-port deterministic round trip");
        reject("CLNODE3\n1\nADD 0.0 0.0 -1 1 0\n\n-1 1\n0\n");
        reject("CLNODE3\n1\nADD 0.0 0.0 -1 2 0\n\n0 1\n0\n-1 1\n0\n");
        reject("CLNODE3\n1\nADD 0.0 0.0 -1 2 0\n\n-1 3\nbad\n-1 1\n0\n");
        reject("CLNODE3\n2\nADD 0.0 0.0 -1 2 0\n\n1 1\n0\n-1 1\n0\nADD 0.0 0.0 -1 2 0\n\n0 1\n0\n-1 1\n0\n");
        NodeGraph vars = new NodeGraph();
        NodeGraph.Node set = vars.add(NodeGraph.Kind.SET_TEXT, 0, 0);
        NodeGraph.Node get = vars.add(NodeGraph.Kind.GET_TEXT, 1, 2);
        NodeGraph.Node val = vars.add(NodeGraph.Kind.TEXT, 2, 3);
        NodeGraph.Node event = vars.add(NodeGraph.Kind.LOAD, 3, 4);
        NodeGraph.Node printVar = vars.add(NodeGraph.Kind.PRINT, 4, 5);
        require(vars.setText(set, "player_name") && vars.setText(get, "player_name")
                && vars.setInputText(set, 0, "fallback") && vars.setText(val, "João"), "Variable metadata");
        require(vars.connect(event, set) && vars.connect(set, printVar)
                && vars.connectData(val, set) && vars.connectData(get, printVar), "Variable connections");
        String varRaw = NodeGraphStore.encode(vars);
        require(varRaw.startsWith("CLNODE3\n"), "Existing multi-port version");
        NodeGraph varRestored = NodeGraphStore.decode(varRaw);
        require(varRestored.nodes().get(0).text().equals("player_name")
                && varRestored.nodes().get(0).inputText(0).equals("fallback")
                && varRestored.nodes().get(0).dataSource(0) == varRestored.nodes().get(2), "Name and input coexist");
        require(varRestored.preview().code.equals(vars.preview().code)
                && NodeGraphStore.encode(varRestored).equals(varRaw) && !varRestored.isDirty(), "Variable round trip");
        reject("CLNODE3\n1\nGET_NUMBER 0.0 0.0 -1 0 0\n\n");
        reject("CLNODE2\n1\nGET_NUMBER 0.0 0.0 -1 -1 5\nvalue\n");
        NodeGraphStore.OpenDiagram associated = NodeGraphStore.openForSource(varRaw, vars.preview().code);
        require(!associated.binding.detached && !associated.graph.isDirty()
                && associated.graph.preview().code.equals(vars.preview().code), "Matching saved graph opens normally");
        String unrelated = "function love.draw() end\n";
        NodeGraphStore.OpenDiagram replaced = NodeGraphStore.openForSource(varRaw, unrelated);
        require(replaced.binding.detached && replaced.graph.nodes().isEmpty()
                && !replaced.graph.isDirty() && !replaced.graph.preview().isRunnable(), "External replacement opens empty clean graph");
        require(replaced.binding.matchesMetadata(varRaw) && !replaced.binding.matchesSource(unrelated),
                "Original metadata and source baseline preserved");
        NodeGraphStore.OpenDiagram restored = NodeGraphStore.openForSource(replaced.binding.metadata, vars.preview().code);
        require(!restored.binding.detached && restored.graph.preview().code.equals(vars.preview().code),
                "Restore original Lua restores its matching saved diagram");
        NodeGraphStore.OpenDiagram fresh = NodeGraphStore.openForSource(null, unrelated);
        require(!fresh.binding.detached && fresh.graph.nodes().isEmpty()
                && fresh.binding.matchesSource(unrelated), "Unassociated manual Lua");
        require(NodeGraphStore.openForSource(varRaw, "").binding.detached, "Empty replacement is still a replacement");
        require(replaced.graph.add(NodeGraph.Kind.LOAD, 0, 0) != null && replaced.graph.isDirty()
                && replaced.binding.matchesMetadata(varRaw), "New local edits do not change saved metadata");
        System.out.println("Portable Node graph codec checks passed");
    }
}
