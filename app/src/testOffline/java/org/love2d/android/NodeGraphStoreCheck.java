// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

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
    private static void checkMultipleResults() throws Exception {
        NodeGraph g = new NodeGraph();
        var def = g.add(NodeGraph.Kind.DEFINE_FUNCTION, 0, 0);
        var ret = g.add(NodeGraph.Kind.RETURN, 1, 0);
        var x = g.add(NodeGraph.Kind.NUMBER, 0, 1);
        var y = g.add(NodeGraph.Kind.NUMBER, 1, 1);
        require(g.setText(def, "position()") && g.connect(def, ret)
                && g.setVariantParameters(ret, NodeGraph.Kind.RETURN_2, null, new String[]{"", ""})
                && g.setText(x, "12") && g.setText(y, "34")
                && g.connectData(x, ret) && g.connectData(y, ret, 1)
                && !g.canChangeVariant(ret, NodeGraph.Kind.RETURN), "Return two ordered values");
        var call = g.add(NodeGraph.Kind.CALL_FUNCTION, 0, 2);
        var first = g.add(NodeGraph.Kind.PRINT, 1, 2);
        var second = g.add(NodeGraph.Kind.PRINT, 2, 2);
        require(g.connect(g.add(NodeGraph.Kind.LOAD, 0, 3), call) && g.connect(call, first)
                && g.connect(first, second) && g.setText(call, "position")
                && !g.setResultCount(first, 2) && !g.setResultCount(call, 0) && !g.setResultCount(call, 9)
                && g.setResultCount(call, 2) && call.outputCount() == 3 && call.isDataOutput(2)
                && !call.isDataOutput(3) && g.connectData(call, first)
                && g.connectData(call, second, 0, 1), "Independent output connections");
        g.markSaved();
        require(!g.setResultCount(call, 1) && !g.isDirty() && second.sourceOutput(0) == 2
                && !g.connectData(call, second, 0, 0), "Protect a connected result");
        String raw = NodeGraphStore.encode(g);
        NodeGraph restored = NodeGraphStore.decode(raw);
        String lua = restored.preview().code;
        require(raw.startsWith("CLNODE8\n") && raw.equals(NodeGraphStore.encode(restored))
                && lua.equals(g.preview().code) && restored.preview().isRunnable()
                && lua.contains("return (12), (34)") && lua.contains("print(_cl_results[205])"),
                "Save and reload result indices");
        reject(raw.replace("CLNODE8", "CLNODE7"));
        reject(raw.replace("\n4 1 ", "\n4 2 "));
        reject(raw.replace("\n4 1 ", "\n4 -1 "));
        require(g.duplicate(call, 10, 10).resultCount() == 2, "Copy output count");
        var consumer = g.addConnected(call, 2, NodeGraph.Kind.ADD, 0, 3, 3);
        require(consumer != null && consumer.sourceResult(0) == 1
                && g.setVariantParameters(consumer, NodeGraph.Kind.SUBTRACT, null, new String[]{"0", "0"})
                && consumer.sourceResult(0) == 1, "Keep result when switching operations");
        g.disconnectDataInput(second);
        g.disconnectDataInput(consumer);
        require(g.setResultCount(call, 1) && g.usesResult(call, 0) && !g.usesResult(call, 1)
                && second.sourceResult(0) == 0, "Disconnect only the second result");
        require(g.setResultCount(call, 8) && g.connectData(call, second, 0, 7)
                && NodeGraphStore.decode(NodeGraphStore.encode(g)).nodes().get(6).sourceResult(0) == 7,
                "Eighth output survives reload");
    }

    private static void checkFunctions() throws Exception {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node def = g.add(NodeGraph.Kind.DEFINE_FUNCTION, 0, 0);
        NodeGraph.Node a = g.add(NodeGraph.Kind.PARAMETER, 0, 1);
        NodeGraph.Node b = g.add(NodeGraph.Kind.PARAMETER, 0, 2);
        NodeGraph.Node sum = g.add(NodeGraph.Kind.ADD, 1, 1);
        NodeGraph.Node ret = g.add(NodeGraph.Kind.RETURN, 2, 1);
        require(!g.setText(def, "sum(a, a)") && !g.setText(def, "sum(x);print()")
                && !g.setText(def, "sum(a,b,c,d,e,f,g,h,i)"), "Reject invalid signatures");
        require(g.setInputText(ret, 0, "fallback") && "fallback".equals(NodeGraphStore.decode(
                NodeGraphStore.encode(g)).nodes().get(4).inputText(0)), "Detached return literal");
        require(g.setText(def, "sum(a,b)") && g.setText(a, "a") && g.setText(b, "b")
                && g.connect(def, ret) && g.connectData(a, sum, 0) && g.connectData(b, sum, 1)
                && g.connectData(sum, ret), "Two-parameter function");
        NodeGraph.Node load = g.add(NodeGraph.Kind.LOAD, 0, 3);
        NodeGraph.Node call = g.add(NodeGraph.Kind.CALL_FUNCTION, 1, 3);
        NodeGraph.Node number = g.add(NodeGraph.Kind.NUMBER, 1, 4);
        NodeGraph.Node first = g.add(NodeGraph.Kind.PRINT, 2, 3);
        NodeGraph.Node second = g.add(NodeGraph.Kind.PRINT, 3, 3);
        require(g.setText(call, "sum") && g.preview().functionIssue == NodeGraph.FunctionIssue.ARITY,
                "Wrong argument count");
        require(g.setVariantParameters(call, NodeGraph.Kind.CALL_2, "sum", new String[]{"", ""})
                && g.setText(number, "5") && g.connectData(number, call, 0) && g.connectData(number, call, 1)
                && !g.canChangeVariant(call, NodeGraph.Kind.CALL_FUNCTION_ARG), "Preserve linked arguments");
        require(g.connect(load, call) && g.connect(call, first) && g.connect(first, second)
                && g.connectData(call, first) && g.connectData(call, second), "Share a result");
        String lua = g.preview().code;
        require(g.preview().isRunnable() && lua.contains("_cl_results[")
                && lua.equals(NodeGraphStore.decode(NodeGraphStore.encode(g)).preview().code), "Function round trip");
        NodeGraph.Node other = g.add(NodeGraph.Kind.DEFINE_FUNCTION, 5, 0);
        require(!g.editFunction(def, other.functionName() + "(a,b)") && g.editFunction(def, "total(a,b)")
                && call.text().equals("total") && g.preview().isRunnable(), "Rename linked calls atomically");
        require(g.setText(b, "missing") && g.preview().functionIssue == NodeGraph.FunctionIssue.PARAMETER,
                "Unknown parameter");
        require(g.setText(b, "b") && g.connect(second, g.add(NodeGraph.Kind.RETURN, 4, 3))
                && g.preview().functionIssue == NodeGraph.FunctionIssue.RETURN, "Return outside function");

        NodeGraph h = new NodeGraph();
        NodeGraph.Node start = h.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node print = h.add(NodeGraph.Kind.PRINT, 1, 0);
        NodeGraph.Node late = h.add(NodeGraph.Kind.CALL_8, 2, 0);
        require(h.connect(start, print) && h.connect(print, late) && h.connectData(late, print)
                && h.preview().functionIssue == NodeGraph.FunctionIssue.RESULT, "Use before call");
    }

    private static void checkBranchResults() throws Exception {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node root = g.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node branch = g.add(NodeGraph.Kind.IF, 1, 0);
        NodeGraph.Node call = g.add(NodeGraph.Kind.CALL_8, 2, 1);
        NodeGraph.Node log = g.add(NodeGraph.Kind.PRINT, 3, 1);
        require(g.connect(root, branch) && g.connect(branch, call, 1) && g.connect(call, log)
                && g.setText(call, "player:calculate") && g.setInputText(call, 7, "last")
                && g.connectData(call, log) && g.preview().isRunnable(), "Use result in branch");
        String lua = g.preview().code;
        require(lua.contains("last") && lua.equals(NodeGraphStore.decode(NodeGraphStore.encode(g)).preview().code),
                "Eight argument call survives reload");
        NodeGraph.Node after = g.add(NodeGraph.Kind.PRINT, 4, 0);
        require(g.connect(branch, after) && g.connectData(call, after)
                && g.preview().functionIssue == NodeGraph.FunctionIssue.RESULT, "Branch may not have executed");
    }

    private static void checkLazyCompatibility() throws Exception {
        NodeGraph graph = new NodeGraph();
        NodeGraph.Node root = graph.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node print = graph.add(NodeGraph.Kind.PRINT, 1, 0);
        NodeGraph.Node and = graph.add(NodeGraph.Kind.AND, 2, 0);
        NodeGraph.Node comparison = graph.add(NodeGraph.Kind.GREATER, 3, 0);
        NodeGraph.Node external = graph.add(NodeGraph.Kind.EXTERNAL_GET_NUMBER, 4, 0);
        require(graph.setText(external, "missing.value"), "External reference");
        require(graph.connect(root, print) && graph.connectData(and, print)
                && graph.connectData(comparison, and, 1) && graph.connectData(external, comparison, 0),
                "Conditional right-side fixture");
        String fixed = graph.preview().code;
        require(fixed.contains("_cl_calc[4] = function()") && fixed.contains("(false) and (_cl_calc[4]())")
                && fixed.contains("print(_cl_calc[3]())"), "Right calculation is invoked through Lua AND");
        String modern = NodeGraphStore.encode(graph);
        require(modern.startsWith("CLNODE6\n") && modern.equals(NodeGraphStore.encode(NodeGraphStore.decode(modern)))
                && !NodeGraphStore.obsoleteForSource(modern, fixed), "Version 6 round trip");
        NodeGraph annotatedModern = NodeGraphStore.decode(modern);
        require(annotatedModern.addAnnotation(10, 10, 300, 200, "Group") != null, "Modern annotation");
        String modernGroup = NodeGraphStore.encode(annotatedModern);
        require(modernGroup.startsWith("CLNODE6\n")
                && NodeGraphStore.encode(NodeGraphStore.decode(modernGroup)).equals(modernGroup)
                && NodeGraphStore.decode(modernGroup).preview().code.equals(fixed), "Modern layout round trip");
        reject("CLNODE6\n0\n0\n");
        graph.retainLegacyEvaluation();
        graph.markSaved();
        String legacy = graph.preview().code;
        require(legacy.equals("function love.load()\n    local _cl_values = {}\n"
                + "    _cl_values[4] = (_G[\"missing\"][\"value\"]) > (0)\n"
                + "    _cl_values[3] = (false) and (_cl_values[4])\n    print(_cl_values[3])\nend\n"),
                "Historical Lua fixture: " + legacy);
        String old = NodeGraphStore.encode(graph);
        NodeGraph reopened = NodeGraphStore.decode(old);
        require(old.startsWith("CLNODE3\n") && reopened.preview().code.equals(legacy)
                && !NodeGraphStore.obsoleteForSource(old, legacy), "Old Lua retains ownership");
        require(reopened.move(reopened.nodes().get(2), 40, 50) && reopened.preview().code.equals(legacy)
                && NodeGraphStore.encode(reopened).startsWith("CLNODE3\n"), "Layout-only changes never migrate Lua");
        require(reopened.setInputText(reopened.nodes().get(2), 0, "true")
                && NodeGraphStore.encode(reopened).startsWith("CLNODE6\n"), "Programming edit upgrades generation");
        NodeGraph orGraph = new NodeGraph();
        NodeGraph.Node orRoot = orGraph.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node output = orGraph.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node or = orGraph.add(NodeGraph.Kind.OR, 0, 0);
        NodeGraph.Node not = orGraph.add(NodeGraph.Kind.NOT, 0, 0);
        require(orGraph.setInputText(or, 0, "true") && orGraph.connect(orRoot, output)
                && orGraph.connectData(or, output) && orGraph.connectData(not, or, 1), "OR fixture");
        require(orGraph.preview().code.contains("(true) or (_cl_calc[4]())"), "OR also short-circuits");
        NodeGraph.Node write = orGraph.add(NodeGraph.Kind.SET_BOOLEAN, 0, 0);
        NodeGraph.Node again = orGraph.add(NodeGraph.Kind.PRINT, 0, 0);
        require(orGraph.connect(output, write) && orGraph.connect(write, again)
                && orGraph.connectData(or, again), "Cache invalidation fixture");
        String regenerated = orGraph.preview().code;
        require(regenerated.contains("_cl_calc.values, _cl_calc.ready = {}, {}")
                && regenerated.indexOf("_cl_calc[3] = function()") == regenerated.lastIndexOf("_cl_calc[3] = function()"),
                "Invalidate cached values without redeclaring evaluators");
    }

    private static void checkLazyFlowScopes() throws Exception {
        NodeGraph graph = new NodeGraph();
        NodeGraph.Node root = graph.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node branch = graph.add(NodeGraph.Kind.IF_ELSE, 0, 0);
        NodeGraph.Node loop = graph.add(NodeGraph.Kind.FOR, 0, 0);
        NodeGraph.Node inside = graph.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node otherwise = graph.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node after = graph.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node and = graph.add(NodeGraph.Kind.AND, 0, 0);
        NodeGraph.Node not = graph.add(NodeGraph.Kind.NOT, 0, 0);
        NodeGraph.Node get = graph.add(NodeGraph.Kind.GET_BOOLEAN, 0, 0);
        NodeGraph.Node write = graph.add(NodeGraph.Kind.SET_BOOLEAN, 0, 0);
        NodeGraph.Node afterWrite = graph.add(NodeGraph.Kind.PRINT, 0, 0);
        require(graph.setText(get, "flag") && graph.setText(write, "flag")
                && graph.setInputText(write, 0, "true") && graph.setInputText(and, 0, "true")
                && graph.setInputText(loop, 0, "2"), "Lazy flow parameters");
        require(graph.connect(root, branch) && graph.connect(branch, loop, 1)
                && graph.connect(branch, otherwise, 2) && graph.connect(branch, after)
                && graph.connect(loop, inside, 1) && graph.connect(inside, write)
                && graph.connect(write, afterWrite), "Lazy flow execution forest");
        require(graph.connectData(get, not, 0) && graph.connectData(not, and, 1)
                && graph.connectData(and, branch, 0) && graph.connectData(and, inside)
                && graph.connectData(and, otherwise) && graph.connectData(and, after)
                && graph.connectData(and, afterWrite), "Shared conditions in three scopes");
        String lua = graph.preview().code;
        require(graph.preview().isRunnable() && lua.contains("    if _cl_calc[7]() then\n")
                && lua.contains("        for _cl_i = 1, (2) do\n            local _cl_calc = { values = {}, ready = {} }\n")
                && lua.contains("            _cl_variables[\"boolean:flag\"] = true\n"
                        + "            _cl_calc.values, _cl_calc.ready = {}, {}\n"
                        + "            print(_cl_calc[7]())\n")
                && lua.contains("    else\n        local _cl_calc = { values = {}, ready = {} }\n")
                && lua.endsWith("    end\n    _cl_calc.values, _cl_calc.ready = {}, {}\n"
                        + "    print(_cl_calc[7]())\nend\n"), "Nested lazy scopes and invalidation: " + lua);
        String declaration = "_cl_calc[7] = function()";
        require(lua.split(java.util.regex.Pattern.quote(declaration), -1).length == 4,
                "One shared evaluator declaration per scope");
        String modern = NodeGraphStore.encode(graph);
        require(modern.startsWith("CLNODE6\n") && NodeGraphStore.decode(modern).preview().code.equals(lua),
                "Nested version 6 round trip");

        graph.retainLegacyEvaluation();
        graph.markSaved();
        String historical = graph.preview().code;
        String v4 = NodeGraphStore.encode(graph);
        require(v4.startsWith("CLNODE4\n") && historical.contains("_cl_values[7]")
                && NodeGraphStore.decode(v4).preview().code.equals(historical), "Legacy structured logic");
        require(graph.addAnnotation(0, 0, 200, 200, "Legacy group") != null, "Legacy annotation");
        String v5 = NodeGraphStore.encode(graph);
        NodeGraph reopened = NodeGraphStore.decode(v5);
        require(v5.startsWith("CLNODE5\n") && reopened.preview().code.equals(historical)
                && !NodeGraphStore.obsoleteForSource(v5, historical), "Legacy grouped flow ownership");
        reopened.removeAnnotation(reopened.annotations().get(0));
        require(NodeGraphStore.encode(reopened).equals(v4) && reopened.preview().code.equals(historical),
                "Removing a legacy group does not migrate evaluation");
    }

    private static void checkGeneratedSourceLimit() throws Exception {
        NodeGraph graph = new NodeGraph();
        NodeGraph.Node previous = graph.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node literal = graph.add(NodeGraph.Kind.TEXT, 0, 0);
        require(graph.setText(literal, "\u0001".repeat(NodeGraph.MAX_TEXT_LENGTH)), "Escaped text fixture");
        while (graph.nodes().size() < NodeGraph.MAX_NODES) {
            NodeGraph.Node print = graph.add(NodeGraph.Kind.PRINT, 0, 0);
            require(graph.connect(previous, print) && graph.connectData(literal, print), "Shared literal fan-out");
            previous = print;
        }
        require(graph.preview().tooLarge && !graph.preview().isRunnable(), "Early escaped source limit");
        require(graph.setText(literal, "界".repeat(NodeGraph.MAX_TEXT_LENGTH)), "UTF-8 fixture");
        NodeGraph.Preview oversized = graph.preview();
        require(oversized.tooLarge && oversized.code.isEmpty() && !oversized.isRunnable(),
                "Exact UTF-8 limit even below UTF-16 character limit");
        String metadata = NodeGraphStore.encode(graph);
        NodeGraph restored = NodeGraphStore.decode(metadata);
        require(restored.preview().tooLarge && !restored.isDirty(), "Oversized graph remains readable");
        try {
            NodeGraphStore.obsoleteForSource(metadata, "");
            throw new AssertionError("Oversized diagram classified as obsolete or empty");
        } catch (IOException expected) {}
        require(graph.setText(literal, "small") && graph.preview().isRunnable()
                && !graph.preview().tooLarge, "Reduce source size without changing connections");
        require(!NodeGraphStore.obsoleteForSource(NodeGraphStore.encode(graph), graph.preview().code),
                "Normal graph ownership unchanged");
    }

    private static void checkUpdateDeltaRoundTrip() throws Exception {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node update = g.add(NodeGraph.Kind.UPDATE, 0, 0);
        require(NodeGraphStore.encode(g).startsWith("CLNODE1\n"), "Unconnected update retains old format");
        String original = g.preview().code;
        require(original.equals("function love.update(dt)\nend\n"), "Existing update Lua unchanged");
        NodeGraph.Node print = g.add(NodeGraph.Kind.PRINT, 1, 0);
        require(g.connect(update, print) && g.connectData(update, print), "Both edges from one update node");
        String encoded = NodeGraphStore.encode(g);
        NodeGraph reopened = NodeGraphStore.decode(encoded);
        require(encoded.startsWith("CLNODE2\n") && encoded.equals(NodeGraphStore.encode(reopened))
                && reopened.nodes().get(0).next == reopened.nodes().get(1)
                && reopened.nodes().get(1).dataSource() == reopened.nodes().get(0)
                && reopened.preview().isRunnable() && reopened.preview().code.equals(g.preview().code)
                && !NodeGraphStore.obsoleteForSource(encoded, g.preview().code), "dt round trip with existing encoding");
        NodeGraph.Node draw = g.add(NodeGraph.Kind.DRAW, 0, 0);
        g.disconnect(update);
        require(g.connect(draw, print) && g.preview().invalidDeltaScope, "Wrong scope fixture");
        try {
            NodeGraphStore.obsoleteForSource(NodeGraphStore.encode(g), "external source");
            throw new AssertionError("Invalid scope must not authorize metadata deletion");
        } catch (IOException expected) {}
    }

    private static void checkTableVariables() throws Exception {
        NodeGraph graph = new NodeGraph();
        var load = graph.add(NodeGraph.Kind.LOAD, 0, 0);
        var table = graph.add(NodeGraph.Kind.SET_NUMBER, 0, 0);
        var update = graph.add(NodeGraph.Kind.UPDATE, 0, 0);
        var increment = graph.add(NodeGraph.Kind.INCREASE_VARIABLE, 0, 0);
        var toggle = graph.add(NodeGraph.Kind.TOGGLE_VARIABLE, 0, 0);
        var write = graph.add(NodeGraph.Kind.SET_TEXT, 0, 0);
        require(graph.connect(load, table) && graph.connect(update, increment)
                && graph.connect(increment, toggle) && graph.connect(toggle, write), "Property flow");
        var fields = java.util.List.of(
                new NodeGraph.Property("x", NodeGraph.ValueType.NUMBER, "100"),
                new NodeGraph.Property("name", NodeGraph.ValueType.TEXT, "João\n\"Lua\""),
                new NodeGraph.Property("onGround", NodeGraph.ValueType.BOOLEAN, "false"));
        require(graph.setVariantParameters(table, NodeGraph.Kind.SET_TABLE, "player", new String[0], fields)
                && load.next == table && table.kind.inputCount() == 0, "Compact property initialization");
        require(graph.setText(increment, "player.x") && graph.setInputText(increment, 0, "2")
                && graph.setText(toggle, "player.onGround") && graph.setText(write, "player.name")
                && graph.setInputText(write, 0, "updated"), "Property writes");
        NodeGraph.Node previous = write;
        NodeGraph.Kind[] reads = {NodeGraph.Kind.GET_NUMBER, NodeGraph.Kind.GET_TEXT, NodeGraph.Kind.GET_BOOLEAN};
        for (int i = 0; i < reads.length; i++) {
            var read = graph.add(reads[i], 0, 0);
            var print = graph.add(NodeGraph.Kind.PRINT, 0, 0);
            require(graph.setText(read, "player." + fields.get(i).name())
                    && graph.connectData(read, print) && graph.connect(previous, print), "Read typed property");
            previous = print;
        }
        graph.markSaved();
        require(!graph.setText(table, "player.x") && !graph.setText(toggle, "p.x.y")
                && !graph.setText(write, "p.") && !graph.setText(increment, "x[1]"), "Reject invalid paths");
        require(!graph.setVariantParameters(table, NodeGraph.Kind.SET_TABLE, "other", new String[0],
                java.util.List.of(fields.get(0), fields.get(0))) && !graph.isDirty()
                && table.properties().equals(fields) && table.text().equals("player"), "Atomic duplicate rejection");
        require(graph.setVariantParameters(table, NodeGraph.Kind.SET_TABLE, "player", new String[0], fields)
                && !graph.isDirty(), "Unchanged property edit");
        String lua = graph.preview().code;
        require(graph.preview().isRunnable() && lua.contains("[\"table:player\"] = {")
                && lua.contains("[\"x\"] = 100") && lua.contains("[\"onGround\"] = false")
                && lua.contains("_cl_record(\"player\", \"name\", \"string\")"), "Typed Lua fields");
        String raw = NodeGraphStore.encode(graph);
        NodeGraph restored = NodeGraphStore.decode(raw);
        require(raw.startsWith("CLNODE7\n") && raw.equals(NodeGraphStore.encode(restored))
                && restored.preview().code.equals(lua) && !restored.isDirty(), "Property round trip");
        reject(raw.replace("CLNODE7", "CLNODE6"));
        reject(raw.replace("name TEXT ", "x TEXT "));
        reject(raw.replace("x NUMBER ", "x BOOLEAN "));
        reject(raw.replace("onGround BOOLEAN ", "onGround TABLE "));
        reject(raw.replace("player\n3\n", "player\n65\n"));
        var copy = graph.duplicate(table, 200, 0);
        var reader = graph.add(NodeGraph.Kind.GET_NUMBER, 0, 0);
        graph.markSaved();
        var choices = graph.propertyChoices(reader, reader.kind);
        require(choices.size() == 2 && copy.text().equals("player_2")
                && choices.get("player").equals(choices.get("player_2"))
                && choices.get("player").equals(java.util.Set.of(
                new NodeGraph.FieldChoice("x", NodeGraph.Kind.GET_NUMBER),
                new NodeGraph.FieldChoice("name", NodeGraph.Kind.GET_TEXT),
                new NodeGraph.FieldChoice("onGround", NodeGraph.Kind.GET_BOOLEAN)))
                && !graph.isDirty(), "Group fields by independent table names without edits");
        require(graph.propertyChoices(write, write.kind).get("player").contains(
                new NodeGraph.FieldChoice("onGround", NodeGraph.Kind.SET_BOOLEAN))
                && graph.propertyChoices(table, table.kind).isEmpty(), "Choose scalar writes, preserve table creation");
        require(graph.propertyChoices(increment, NodeGraph.Kind.DECREASE_VARIABLE).get("player").equals(
                java.util.Set.of(new NodeGraph.FieldChoice("x", NodeGraph.Kind.DECREASE_VARIABLE)))
                && graph.propertyChoices(toggle, toggle.kind).get("player").equals(
                java.util.Set.of(new NodeGraph.FieldChoice("onGround", NodeGraph.Kind.TOGGLE_VARIABLE))),
                "Do not change the requested operation");
        require(graph.setVariantParameters(reader, NodeGraph.Kind.GET_TEXT, "player.name", new String[0])
                && graph.connectData(reader, graph.add(NodeGraph.Kind.SET_TEXT, 0, 0))
                && graph.propertyChoices(reader, reader.kind).get("player").equals(
                java.util.Set.of(new NodeGraph.FieldChoice("name", NodeGraph.Kind.GET_TEXT))),
                "Connected consumer restricts the field type");
        require(copy.properties().equals(fields) && graph.setVariantParameters(copy, NodeGraph.Kind.SET_BOOLEAN,
                "alive", new String[]{"true"}) && copy.properties().isEmpty()
                && table.properties().equals(fields), "Independent duplicate and scalar conversion");
        var scalar = graph.add(NodeGraph.Kind.NUMBER, 0, 0);
        var target = graph.add(NodeGraph.Kind.SET_NUMBER, 0, 0);
        require(graph.connectData(scalar, target, 0)
                && !graph.canChangeVariant(target, NodeGraph.Kind.SET_TABLE)
                && target.dataSource(0) == scalar
                && graph.propertyChoices(target, target.kind).get("player").equals(
                java.util.Set.of(new NodeGraph.FieldChoice("x", NodeGraph.Kind.SET_NUMBER))),
                "Connected scalar cannot lose its input");
    }

    private static void checkEventArguments() throws Exception {
        NodeGraph graph = new NodeGraph();
        for (NodeGraph.Kind kind : NodeGraph.Kind.values()) {
            if (!kind.isEvent()) continue;
            var event = graph.add(kind, 0, 0);
            var previous = event;
            String[] names = kind.callbackParameters.isEmpty() ? new String[0] : kind.callbackParameters.split(", ");
            require(event.outputCount() == names.length + 1 && !event.isDataOutput(0), "Execution first " + kind);
            for (int i = 0; i < names.length; i++) {
                var log = graph.add(NodeGraph.Kind.PRINT, i, 1);
                require(event.isDataOutput(i + 1) && graph.connect(previous, log)
                        && graph.connectData(event, log, 0, i) && log.sourceOutput(0) == i + 1,
                        "Connect " + kind + " " + names[i]);
                previous = log;
            }
        }
        String raw = NodeGraphStore.encode(graph);
        var restored = NodeGraphStore.decode(raw);
        String lua = restored.preview().code;
        require(raw.startsWith("CLNODE8\n") && raw.equals(NodeGraphStore.encode(restored))
                && restored.preview().isRunnable() && lua.equals(graph.preview().code), "Event argument round trip");
        require(lua.contains("print(id)\n    print(x)\n    print(y)\n    print(dx)\n    print(dy)\n    print(pressure)")
                && lua.contains("print(key)\n    print(scancode)\n    print(isrepeat)")
                && lua.contains("print(button)\n    print(istouch)\n    print(presses)")
                && lua.contains("print(focus)") && lua.contains("print(w)\n    print(h)"), "Ordered event values");

        NodeGraph g = new NodeGraph();
        var touch = g.add(NodeGraph.Kind.TOUCH_PRESSED, 0, 0);
        var moved = g.add(NodeGraph.Kind.TOUCH_MOVED, 0, 1);
        var branch = g.add(NodeGraph.Kind.IF, 0, 2);
        var log = g.add(NodeGraph.Kind.PRINT, 0, 3);
        var expr = g.addConnected(touch, 2, NodeGraph.Kind.ADD, 1, 0, 4);
        require(expr != null && g.connect(touch, branch) && g.connect(branch, log, 1)
                && g.connectData(expr, log) && g.preview().isRunnable(), "Nested event expression");
        var other = g.add(NodeGraph.Kind.PRINT, 1, 3);
        require(g.connect(moved, other) && g.connectData(expr, other)
                && g.preview().invalidDeltaScope && g.preview().code.isEmpty(), "Same name, different event");
        g.disconnectDataInput(other);
        require(g.preview().isRunnable() && !g.connectData(touch, other, 0, 6), "Reject missing output");
        var mouse = g.add(NodeGraph.Kind.MOUSE_PRESSED, 0, 5);
        require(g.newConnectionInput(mouse, 4, NodeGraph.Kind.ADD) == -2
                && g.newConnectionInput(mouse, 4, NodeGraph.Kind.IF) == 0
                && !g.connectData(mouse, expr, 0, 3) && !g.connectData(mouse, branch, 0, 0), "Type by output");
        require(g.remove(touch) && expr.dataSource(1) == null && expr.sourceResult(1) == 0, "Unlink event values");
    }

    private static void checkFunctionEdits() throws Exception {
        NodeGraph g = new NodeGraph();
        var external = g.add(NodeGraph.Kind.CALL_FUNCTION, 0, 1);
        require(g.setText(external, "func1"), "Set global call");
        var def = g.add(NodeGraph.Kind.DEFINE_FUNCTION, 0, 0);
        require(!def.functionName().equals("func1") && g.remove(external), "Do not capture an existing global call");
        var arg = g.add(NodeGraph.Kind.PARAMETER, 1, 0);
        var sum = g.add(NodeGraph.Kind.ADD, 2, 0);
        var ret = g.add(NodeGraph.Kind.RETURN, 3, 0);
        var call = g.add(NodeGraph.Kind.CALL_FUNCTION_ARG, 4, 0);
        require(g.editFunction(def, "echo(x)") && g.setText(arg, "x") && g.setText(call, "echo")
                && g.connect(def, ret) && g.connectData(arg, sum) && g.connectData(sum, ret)
                && g.connect(g.add(NodeGraph.Kind.LOAD, 5, 0), call), "Function fixture");
        g.markSaved();
        require(!g.remove(def) && !g.isDirty() && g.definition("echo") == def, "Keep referenced definition");
        require(g.editFunction(def, "copy(y)") && arg.text().equals("y") && call.text().equals("copy")
                && g.preview().isRunnable() && g.preview().code.equals(NodeGraphStore.decode(
                        NodeGraphStore.encode(g)).preview().code), "Rename nested reader and call");
        var second = g.add(NodeGraph.Kind.DEFINE_FUNCTION, 0, 1);
        var ret2 = g.add(NodeGraph.Kind.RETURN, 3, 1);
        require(g.editFunction(second, "second(y)") && g.connect(second, ret2) && g.connectData(arg, ret2),
                "Shared parameter reader");
        g.markSaved();
        require(!g.editFunction(def, "third(z)") && !g.isDirty() && arg.text().equals("y")
                && call.text().equals("copy") && g.preview().isRunnable(), "Reject ambiguous rename atomically");
        require(g.remove(call) && g.remove(def), "Unreferenced definition can be removed");
    }

    private static void checkTouchIdType() throws Exception {
        for (var kind : new NodeGraph.Kind[]{NodeGraph.Kind.TOUCH_PRESSED, NodeGraph.Kind.TOUCH_MOVED,
                NodeGraph.Kind.TOUCH_RELEASED}) {
            var g = new NodeGraph();
            var event = g.add(kind, 0, 0);
            var sum = g.add(NodeGraph.Kind.ADD, 0, 1);
            var log = g.add(NodeGraph.Kind.PRINT, 0, 2);
            g.markSaved();
            require(!g.connectData(event, sum) && g.newConnectionInput(event, 1, NodeGraph.Kind.ADD) == -2
                    && g.addConnected(event, 1, NodeGraph.Kind.IF, 0, 0, 0) == null && !g.isDirty(),
                    "Reject touch identity on typed inputs");
            for (int i = 1; i <= 5; i++) {
                require(g.connectData(event, sum, 0, i), "Numeric touch output " + i);
                g.disconnectDataInput(sum);
            }
            var equal = g.addConnected(event, 1, NodeGraph.Kind.EQUAL, 0, 1, 0);
            require(equal != null && g.connectData(event, equal, 1) && g.connectData(equal, log)
                    && g.connect(event, log) && !g.canChangeVariant(equal, NodeGraph.Kind.EQUAL_NUMBER),
                    "Keep untyped ID comparisons");
            var restored = NodeGraphStore.decode(NodeGraphStore.encode(g));
            require(restored.preview().isRunnable() && restored.preview().code.contains("(id) == (id)"),
                    "ID comparison survives reload");
        }

        // Fixture saved before ID became opaque.
        String raw = "CLNODE3\n3\nTOUCH_PRESSED 0.0 0.0 2 0 0\n\nADD 0.0 1.0 -1 2 0\n\n"
                + "0 1\n0\n-1 1\n0\nPRINT 0.0 2.0 -1 1 0\n\n1 0\n\n";
        String source = "function love.touchpressed(id, x, y, dx, dy, pressure)\n"
                + "    local _cl_values = {}\n    _cl_values[2] = (id) + (0)\n    print(_cl_values[2])\nend\n";
        var old = NodeGraphStore.decode(raw);
        require(!NodeGraphStore.obsoleteForSource(raw, source) && old.sourceForBinding().equals(source)
                && old.preview().functionIssue == NodeGraph.FunctionIssue.TOUCH_ID
                && !old.preview().isRunnable() && old.preview().code.isEmpty(), "Repair legacy ID links safely");
        try {
            NodeGraphStore.obsoleteForSource(raw, "unrelated");
            throw new AssertionError("Mismatched source cannot authorize cleanup of invalid graph");
        } catch (IOException expected) {}
        var add = old.nodes().get(1);
        require(old.variantDraft(add, add.kind) == null && !old.isDirty()
                && add.dataSource(0) == old.nodes().get(0) && add.inputText(0).equals("0"),
                "An incompatible legacy edge prevents a parameter draft without altering the graph");
        old.disconnectDataInput(add);
        require(old.variantDraft(add, add.kind) != null && old.preview().isRunnable()
                && add.inputText(0).equals("0"), "Parameters become available after disconnecting the legacy edge");
        require(old.connectData(old.nodes().get(0), add, 0, 1) && old.preview().isRunnable()
                && NodeGraphStore.decode(NodeGraphStore.encode(old)).preview().code.contains("(x) + (0)"),
                "Rewire to X after reopening");
    }

    private static void checkParameterScope() {
        var g = new NodeGraph();
        var first = g.add(NodeGraph.Kind.DEFINE_FUNCTION, 0, 0);
        var second = g.add(NodeGraph.Kind.DEFINE_FUNCTION, 0, 1);
        var reader = g.add(NodeGraph.Kind.PARAMETER, 1, 0);
        var sum = g.add(NodeGraph.Kind.ADD, 2, 0);
        var branch = g.add(NodeGraph.Kind.IF, 3, 0);
        var ret = g.add(NodeGraph.Kind.RETURN, 4, 0);
        var other = g.add(NodeGraph.Kind.RETURN, 4, 1);
        require(g.editFunction(first, "first(x, common)") && g.editFunction(second, "second(y, common)")
                && g.parameterScope(reader) == null && g.connectData(reader, sum) && g.connect(first, branch)
                && g.connect(branch, ret, 1) && g.connectData(sum, ret), "Nested parameter fixture");
        require(g.parameterScope(reader).size() == 2 && !g.parameterScope(reader).contains("y")
                && g.setParameters(reader, "x", new String[0]), "Only the enclosing function");
        g.markSaved();
        require(!g.setParameters(reader, "y", new String[0]) && !g.isDirty() && reader.text().equals("x"),
                "Reject manual out-of-scope name without changing the graph");
        require(g.connect(second, other) && g.connectData(reader, other)
                && g.parameterScope(reader).equals(java.util.Collections.singleton("common"))
                && g.setParameters(reader, "common", new String[0]) && g.preview().isRunnable(),
                "Shared readers require the intersection of names");
        var eventLog = g.add(NodeGraph.Kind.PRINT, 0, 2);
        require(g.connect(g.add(NodeGraph.Kind.LOAD, 0, 3), eventLog) && g.connectData(reader, eventLog)
                && g.parameterScope(reader).isEmpty(), "No function parameters in event actions");
    }

    private static void checkRandomBounds() throws Exception {
        var g = new NodeGraph();
        var random = g.add(NodeGraph.Kind.MATH_RANDOM, 0, 0);
        var number = g.add(NodeGraph.Kind.NUMBER, 0, 0);
        var log = g.add(NodeGraph.Kind.PRINT, 0, 0);
        require(g.connect(g.add(NodeGraph.Kind.LOAD, 0, 0), log) && g.connectData(random, log)
                && g.setText(number, "1.5"), "Random fixture");
        g.markSaved();
        require(!g.connectData(number, random, 1) && g.newConnectionInput(number, 0, random.kind) == -2
                && !g.isDirty(), "Decimal bounds rejected before linking");
        require(g.setText(number, "10") && !g.connectData(number, random, 0) && g.connectData(number, random, 1)
                && g.setParameters(random, null, new String[]{"9", "6"}), "Use effective upper bound");
        var copy = g.duplicate(random, 1, 1);
        require(copy.inputText(1).equals("9") && g.preview().isRunnable(), "Repair duplicated interval");
        require(g.setText(number, "2.5") && g.preview().functionIssue == NodeGraph.FunctionIssue.RANDOM_BOUNDS
                && !NodeGraphStore.obsoleteForSource(NodeGraphStore.encode(g), g.sourceForBinding()),
                "Edited invalid bound blocks execution without losing the diagram");
        g.disconnectDataInput(random, 1);
        require(random.inputText(1).equals("9") && g.preview().isRunnable(), "Repair disconnected interval");
        var add = g.add(NodeGraph.Kind.ADD, 1, 0);
        require(g.connectData(number, add) && g.connectData(add, random, 1), "Computed upper bound");
        String raw = NodeGraphStore.encode(g);
        String lua = g.preview().code;
        require(raw.startsWith("CLNODE9\n") && lua.contains("_cl_random(9, ")
                && NodeGraphStore.decode(raw).preview().code.equals(lua), "Dynamic interval guard");
        g.retainLegacyRandom();
        String legacy = NodeGraphStore.encode(g);
        var old = NodeGraphStore.decode(legacy);
        require(!old.preview().code.contains("_cl_random") && !NodeGraphStore.obsoleteForSource(legacy, old.preview().code)
                && old.setText(old.nodes().get(1), "3") && old.preview().code.contains("_cl_random"),
                "Keep legacy Lua until the first programming edit");
    }

    private static void checkPropertyRename() throws Exception {
        var g = new NodeGraph();
        var table = g.add(NodeGraph.Kind.SET_TABLE, 0, 0);
        var read = g.add(NodeGraph.Kind.GET_NUMBER, 0, 1);
        var change = g.add(NodeGraph.Kind.INCREASE_VARIABLE, 0, 2);
        var log = g.add(NodeGraph.Kind.PRINT, 0, 3);
        var x = new NodeGraph.Property("x", NodeGraph.ValueType.NUMBER, "5");
        var y = new NodeGraph.Property("y", NodeGraph.ValueType.NUMBER, "5");
        require(g.connect(g.add(NodeGraph.Kind.LOAD, 0, 4), table) && g.connect(table, change)
                && g.connect(change, log) && g.connectData(read, log)
                && g.setVariantParameters(table, table.kind, "player", new String[0], java.util.List.of(x))
                && g.setText(read, "player.x") && g.setText(change, "player.x"), "Property fixture");
        g.markSaved();
        require(!g.setVariantParameters(table, table.kind, "player", new String[0], java.util.List.of())
                && !g.isDirty(), "Cannot remove a property in use");
        require(g.setVariantParameters(table, table.kind, "player", new String[0], java.util.List.of(y))
                && read.text().equals("player.y") && change.text().equals("player.y")
                && NodeGraphStore.decode(NodeGraphStore.encode(g)).preview().code.equals(g.preview().code),
                "Rename readers and writers together");
        var copy = g.duplicate(table, 1, 1);
        require(g.setVariantParameters(copy, copy.kind, "other", new String[0], java.util.List.of(x))
                && read.text().equals("player.y"), "Renaming a duplicate preserves original references");
    }

    private static void checkTableConversionAndCopy() throws Exception {
        var g = new NodeGraph();
        var table = g.add(NodeGraph.Kind.SET_TABLE, 0, 0);
        var reader = g.add(NodeGraph.Kind.GET_NUMBER, 0, 1);
        var writer = g.add(NodeGraph.Kind.SET_NUMBER, 0, 2);
        var fields = java.util.List.of(new NodeGraph.Property("x", NodeGraph.ValueType.NUMBER, "5"));
        require(g.setVariantParameters(table, table.kind, "player", new String[0], fields)
                && g.setText(reader, "player.x") && g.setText(writer, "player.x"), "Named references");
        g.markSaved();
        for (var kind : new NodeGraph.Kind[]{NodeGraph.Kind.SET_NUMBER, NodeGraph.Kind.SET_TEXT, NodeGraph.Kind.SET_BOOLEAN})
            require(!g.canChangeVariant(table, kind) && g.variantDraft(table, kind) == null,
                    "A referenced table cannot lose its type: " + kind);
        require(!g.setVariantParameters(table, NodeGraph.Kind.SET_NUMBER, "player", new String[]{"0"})
                && table.kind == NodeGraph.Kind.SET_TABLE && table.properties().equals(fields)
                && !g.isDirty(), "Conversion rejection is atomic");
        var copy = g.duplicate(table, 1, 1);
        var second = g.duplicate(table, 2, 2);
        require(copy.text().equals("player_2") && second.text().equals("player_3")
                && copy.properties().equals(fields) && !g.hasConnections(copy), "Independent names and copied fields");
        var changed = java.util.List.of(new NodeGraph.Property("x", NodeGraph.ValueType.NUMBER, "25"));
        require(g.setVariantParameters(copy, copy.kind, copy.text(), new String[0], changed)
                && table.properties().equals(fields) && second.properties().equals(fields)
                && reader.text().equals("player.x") && writer.text().equals("player.x"), "Independent field edit");
        require(g.setText(reader, "other.x") && g.setText(writer, "other.x")
                && g.setVariantParameters(table, NodeGraph.Kind.SET_NUMBER, "player", new String[]{"9"}),
                "Unreferenced table may become a scalar");
        var longest = g.add(NodeGraph.Kind.SET_TABLE, 3, 3);
        require(g.setText(longest, "a".repeat(NodeGraph.MAX_VARIABLE_NAME_LENGTH)), "Long valid table name");
        var longCopy = g.duplicate(longest, 4, 4);
        require(longCopy.text().length() == NodeGraph.MAX_VARIABLE_NAME_LENGTH
                && longCopy.text().endsWith("_2")
                && NodeGraph.validatedParameter(longCopy.kind, -1, longCopy.text()) != null, "Valid long copy name");
        String raw = NodeGraphStore.encode(g);
        require(raw.equals(NodeGraphStore.encode(NodeGraphStore.decode(raw))), "Independent copies persist");
    }

    private static void checkNumericDomains() throws Exception {
        var g = new NodeGraph();
        var load = g.add(NodeGraph.Kind.LOAD, 0, 0);
        var log = g.add(NodeGraph.Kind.PRINT, 0, 0);
        var sqrt = g.add(NodeGraph.Kind.MATH_SQRT, 0, 0);
        var literal = g.add(NodeGraph.Kind.NUMBER, 0, 0);
        require(g.connect(load, log) && g.connectData(sqrt, log) && g.setText(literal, "-4")
                && !g.connectData(literal, sqrt)
                && g.newConnectionInput(literal, 0, sqrt.kind) == -2
                && g.addConnected(literal, 0, sqrt.kind, 0, 0, 0) == null, "Reject negative connected literal");
        require(g.setText(literal, "4") && g.connectData(literal, sqrt)
                && g.preview().isRunnable() && g.preview().code.contains("math.sqrt(4)"), "Valid root");
        require(g.setText(literal, "-4") && g.preview().functionIssue == NodeGraph.FunctionIssue.SQRT_DOMAIN,
                "Revalidate edited Number");
        String oldInvalid = NodeGraphStore.encode(g);
        String oldSource = g.sourceForBinding();
        require(!NodeGraphStore.obsoleteForSource(oldInvalid, oldSource)
                && NodeGraphStore.decode(oldInvalid).preview().functionIssue == NodeGraph.FunctionIssue.SQRT_DOMAIN,
                "Preserve legacy invalid root graph for repair");
        g.disconnectDataInput(sqrt, 0);
        var operation = g.add(NodeGraph.Kind.SUBTRACT, 0, 0);
        require(g.setInputText(operation, 0, "1") && g.setInputText(operation, 1, "5")
                && g.connectData(operation, sqrt), "Dynamic negative root");
        var create = g.add(NodeGraph.Kind.TABLE_CREATE, 0, 0);
        var append = g.add(NodeGraph.Kind.TABLE_APPEND_NUMBER, 0, 0);
        var read = g.add(NodeGraph.Kind.TABLE_GET_NUMBER, 0, 0);
        var logList = g.add(NodeGraph.Kind.PRINT, 0, 0);
        var set = g.add(NodeGraph.Kind.TABLE_SET_NUMBER, 0, 0);
        var remove = g.add(NodeGraph.Kind.TABLE_REMOVE, 0, 0);
        var index = g.add(NodeGraph.Kind.ADD, 0, 0);
        require(g.setText(literal, "1.5") && !g.connectData(literal, read)
                && !g.connectData(literal, set, 0) && !g.connectData(literal, remove)
                && g.connectData(literal, set, 1), "Fractions are rejected only for index ports");
        require(g.setText(literal, "1") && g.connectData(literal, read)
                && g.setText(literal, "1.5") && g.preview().functionIssue == NodeGraph.FunctionIssue.LIST_INDEX,
                "Edited index literal invalidates preview");
        g.disconnectDataInput(read, 0);
        require(g.setInputText(index, 0, "1.5") && g.connectData(index, read)
                && g.connectData(index, set, 0) && g.connectData(index, remove)
                && g.connect(log, create) && g.connect(create, append) && g.connect(append, set)
                && g.connect(set, logList) && g.connect(logList, remove) && g.connectData(read, logList),
                "Dynamic index used by read, write and remove");
        String source = g.preview().code;
        String raw = NodeGraphStore.encode(g);
        require(g.preview().isRunnable() && source.contains("math.sqrt(math.max(0, ")
                && source.contains("index = math.floor(index)") && source.contains("index <= #list")
                && raw.startsWith("CLNODE10\n"), "Runtime numeric guards");
        var restored = NodeGraphStore.decode(raw);
        require(raw.equals(NodeGraphStore.encode(restored)) && source.equals(restored.preview().code)
                && !NodeGraphStore.obsoleteForSource(raw, source), "Guarded Lua and metadata round trip");
        g.retainLegacyNumericDomains();
        String legacy = NodeGraphStore.encode(g);
        String legacyLua = g.preview().code;
        var old = NodeGraphStore.decode(legacy);
        require(!legacy.startsWith("CLNODE10") && !legacyLua.contains("index = math.floor(index)")
                && !legacyLua.contains("math.sqrt(math.max(0, ")
                && !NodeGraphStore.obsoleteForSource(legacy, legacyLua)
                && old.move(old.nodes().get(0), 17, 18) && old.preview().code.equals(legacyLua),
                "Older diagrams preserve exact source on open and layout-only edit");
        require(old.setInputText(old.nodes().get(4), 0, "2")
                && old.preview().code.contains("math.sqrt(math.max(0, ")
                && old.preview().code.contains("index = math.floor(index)")
                && NodeGraphStore.encode(old).startsWith("CLNODE10\n"), "Programming edit upgrades numeric guards");
    }

    private static void checkTableReferenceProtection() throws Exception {
        var g = new NodeGraph();
        var load = g.add(NodeGraph.Kind.LOAD, 0, 0);
        var update = g.add(NodeGraph.Kind.UPDATE, 0, 0);
        var table = g.add(NodeGraph.Kind.SET_TABLE, 0, 0);
        var reader = g.add(NodeGraph.Kind.GET_NUMBER, 0, 0);
        var writer = g.add(NodeGraph.Kind.SET_NUMBER, 0, 0);
        var log = g.add(NodeGraph.Kind.PRINT, 0, 0);
        var fields = java.util.List.of(new NodeGraph.Property("hp", NodeGraph.ValueType.NUMBER, "100"),
                new NodeGraph.Property("name", NodeGraph.ValueType.TEXT, "player"));
        require(g.setVariantParameters(table, table.kind, "player", new String[0], fields)
                && g.setText(reader, "player.hp") && g.setText(writer, "player.hp")
                && g.connect(load, table) && g.connect(update, writer) && g.connect(writer, log)
                && g.connectData(reader, log), "Table reference fixture");
        g.markSaved();
        require(!g.remove(table) && g.nodes().contains(table) && load.next == table && !g.isDirty(),
                "Cannot remove a referenced table or alter execution links");
        require(!g.setVariantParameters(reader, NodeGraph.Kind.GET_TEXT, "player.hp", new String[0])
                && !g.setVariantParameters(writer, NodeGraph.Kind.SET_BOOLEAN, "player.hp", new String[]{"true"})
                && !g.setText(reader, "player.name")
                && !g.setParameters(reader, "player.name", new String[0])
                && reader.kind == NodeGraph.Kind.GET_NUMBER && writer.kind == NodeGraph.Kind.SET_NUMBER
                && !g.isDirty(), "Known type conflicts reject the entire edit");
        require(g.setVariantParameters(reader, NodeGraph.Kind.GET_TEXT, "player.name", new String[0])
                && g.setVariantParameters(writer, NodeGraph.Kind.SET_TEXT, "player.name", new String[]{"new"}),
                "Changing type and field together remains possible");
        require(g.restoreText(reader, "player.hp")
                && g.preview().functionIssue == NodeGraph.FunctionIssue.PROPERTY_TYPE, "Detect older invalid reference");
        String raw = NodeGraphStore.encode(g);
        var old = NodeGraphStore.decode(raw);
        require(!NodeGraphStore.obsoleteForSource(raw, g.sourceForBinding())
                && old.preview().functionIssue == NodeGraph.FunctionIssue.PROPERTY_TYPE && !old.isDirty(),
                "Legacy mismatched reference remains editable");
        require(g.setText(reader, "future.hp") && g.setText(writer, "future.name")
                && g.remove(table), "Unknown manual paths allowed; remove unreferenced declaration");
    }

    private static void checkArithmeticGuards() throws Exception {
        var g = new NodeGraph();
        var load = g.add(NodeGraph.Kind.LOAD, 0, 0);
        var divide = g.add(NodeGraph.Kind.DIVIDE, 0, 0);
        var modulo = g.add(NodeGraph.Kind.MODULO, 0, 0);
        var power = g.add(NodeGraph.Kind.POWER, 0, 0);
        var literal = g.add(NodeGraph.Kind.NUMBER, 0, 0);
        var log = g.add(NodeGraph.Kind.PRINT, 0, 0);
        g.markSaved();
        require(!g.setInputText(divide, 1, "0")
                && !g.setParameters(divide, null, new String[]{"1", "-0"})
                && !g.setVariantParameters(divide, NodeGraph.Kind.MODULO, null, new String[]{"1", "0"})
                && !g.setInputText(modulo, 1, "0")
                && !g.setParameters(power, null, new String[]{"-2", "0.5"})
                && !g.setVariantParameters(power, NodeGraph.Kind.POWER, null, new String[]{"1e308", "2"})
                && !g.isDirty(), "Reject nonfinite fixed arithmetic without editing");
        require(g.setParameters(power, null, new String[]{"4", "0.5"})
                && !g.setInputText(power, 0, "-4")
                && g.setParameters(power, null, new String[]{"-4", "2"})
                && power.inputText(0).equals("-4") && power.inputText(1).equals("2"),
                "Atomic two-operand edits can correct both values together");
        require(g.setText(literal, "0") && !g.connectData(literal, divide, 1)
                && !g.connectData(literal, modulo, 1)
                && g.setText(literal, "0.5") && !g.connectData(literal, power, 1)
                && g.setText(literal, "2") && g.connectData(literal, divide, 1)
                && g.setText(literal, "0") && g.preview().functionIssue == NodeGraph.FunctionIssue.DIVISION_DOMAIN,
                "Validate connected Number when linking and after editing it");
        require(g.connect(load, log) && g.connectData(divide, log), "Legacy invalid source fixture");
        String invalid = NodeGraphStore.encode(g);
        require(!NodeGraphStore.obsoleteForSource(invalid, g.sourceForBinding())
                && NodeGraphStore.decode(invalid).preview().functionIssue == NodeGraph.FunctionIssue.DIVISION_DOMAIN,
                "Preserve invalid saved diagram for correction");
        g.disconnectDataInput(divide, 1);
        require(g.restoreInputText(power, 1, "0.5") && g.preview().functionIssue == NodeGraph.FunctionIssue.POWER_DOMAIN,
                "Previously saved invalid power can be decoded and diagnosed");
        String invalidPower = NodeGraphStore.encode(g);
        require(!NodeGraphStore.obsoleteForSource(invalidPower, g.sourceForBinding())
                && NodeGraphStore.decode(invalidPower).preview().functionIssue == NodeGraph.FunctionIssue.POWER_DOMAIN
                && g.setInputText(power, 1, "2"), "Repair old invalid power");

        var dynamic = g.add(NodeGraph.Kind.GET_NUMBER, 0, 0);
        require(g.connectData(dynamic, divide, 1) && g.connectData(dynamic, modulo, 1)
                && g.connectData(dynamic, power, 1), "Dynamic operands remain connectable");
        var logModulo = g.add(NodeGraph.Kind.PRINT, 0, 0);
        var logPower = g.add(NodeGraph.Kind.PRINT, 0, 0);
        require(g.connect(log, logModulo) && g.connect(logModulo, logPower)
                && g.connectData(modulo, logModulo) && g.connectData(power, logPower), "Guard all three operators");
        String guarded = g.preview().code;
        String guardedRaw = NodeGraphStore.encode(g);
        require(guardedRaw.startsWith("CLNODE11\n") && guarded.contains("_cl_divide(")
                && guarded.contains("_cl_modulo(") && guarded.contains("_cl_power(")
                && guarded.contains("Division by zero") && guarded.contains("value > -math.huge and value < math.huge")
                && NodeGraphStore.decode(guardedRaw).preview().code.equals(guarded),
                "Runtime guards survive reopening");
        g.retainLegacyArithmetic();
        String legacy = NodeGraphStore.encode(g), legacyLua = g.preview().code;
        var old = NodeGraphStore.decode(legacy);
        require(!legacyLua.contains("_cl_divide") && !NodeGraphStore.obsoleteForSource(legacy, legacyLua)
                && old.move(old.nodes().get(0), 2, 3) && old.preview().code.equals(legacyLua),
                "Legacy source survives layout-only edits");
        require(old.setText(old.nodes().get(4), "3") && old.preview().code.contains("_cl_divide")
                && NodeGraphStore.encode(old).startsWith("CLNODE11\n"), "Programming edit upgrades guards");
    }

    private static void checkExposedArithmeticDefaults() throws Exception {
        var g = new NodeGraph();
        var power = g.add(NodeGraph.Kind.POWER, 0, 0);
        var dynamic = g.add(NodeGraph.Kind.GET_NUMBER, 0, 0);
        var log = g.add(NodeGraph.Kind.PRINT, 0, 0);
        require(g.connect(g.add(NodeGraph.Kind.LOAD, 0, 0), log) && g.connectData(power, log)
                && g.setParameters(power, null, new String[]{"-4", "2"})
                && g.connectData(dynamic, power, 0) && g.setInputText(power, 1, "0.5"),
                "Power with an incompatible hidden base");
        g = NodeGraphStore.decode(NodeGraphStore.encode(g));
        power = g.nodes().get(0);
        dynamic = g.nodes().get(1);
        require(!g.isDirty() && power.inputText(0).equals("-4") && g.preview().isRunnable(),
                "Reopening preserves hidden fallback and connections");
        var copy = g.duplicate(power, 1, 1);
        require(copy.inputText(0).equals("1") && copy.inputText(1).equals("0.5")
                && copy.dataSource(0) == null && power.dataSource(0) == dynamic
                && power.inputText(0).equals("-4") && g.preview().isRunnable(),
                "Duplicating repairs only the exposed invalid base");
        g.disconnectDataInput(power, 0);
        require(power.inputText(0).equals("1") && power.inputText(1).equals("0.5")
                && g.preview().isRunnable(), "Disconnect repairs the exposed invalid base");
        require(NodeGraphStore.decode(NodeGraphStore.encode(g)).preview().code.equals(g.preview().code),
                "Repaired power survives reopening");

        require(g.setParameters(power, null, new String[]{"4", "0.5"})
                && g.connectData(dynamic, power, 1) && g.setInputText(power, 0, "-4"),
                "Power with an incompatible hidden exponent");
        require(g.remove(dynamic) && power.inputText(0).equals("-4") && power.inputText(1).equals("1")
                && g.preview().isRunnable(), "Deleting a source also repairs its exposed exponent");

        dynamic = g.add(NodeGraph.Kind.GET_NUMBER, 0, 0);
        require(g.setParameters(power, null, new String[]{"4", "2"}) && g.connectData(dynamic, power, 0),
                "Power with compatible hidden base");
        copy = g.duplicate(power, 1, 1);
        g.disconnectDataInput(power, 0);
        require(copy.inputText(0).equals("4") && copy.inputText(1).equals("2")
                && power.inputText(0).equals("4") && power.inputText(1).equals("2"),
                "Valid defaults remain unchanged");

        var divide = g.add(NodeGraph.Kind.DIVIDE, 0, 0);
        require(g.setParameters(divide, null, new String[]{"1e308", "2"})
                && g.connectData(dynamic, divide, 0) && g.setInputText(divide, 1, "1e-308"),
                "Division with overflowing hidden numerator");
        copy = g.duplicate(divide, 1, 1);
        g.disconnectDataInput(divide, 0);
        require(copy.inputText(0).equals("0") && copy.inputText(1).equals("1e-308")
                && divide.inputText(0).equals("0") && divide.inputText(1).equals("1e-308")
                && g.preview().isRunnable(), "Repair overflow by changing only the exposed numerator");
        require(g.setParameters(divide, null, new String[]{"1", "1e-308"})
                && g.connectData(dynamic, divide, 1) && g.setInputText(divide, 0, "1e308"),
                "Division with overflowing hidden divisor");
        g.disconnectDataInput(divide, 1);
        require(divide.inputText(0).equals("1e308") && divide.inputText(1).equals("1")
                && g.preview().isRunnable(), "Repair overflow by changing only the exposed divisor");
    }

    private static void checkForwardedId() throws Exception {
        var g = new NodeGraph();
        var def = g.add(NodeGraph.Kind.DEFINE_FUNCTION, 0, 0);
        var param = g.add(NodeGraph.Kind.PARAMETER, 0, 0);
        var ret = g.add(NodeGraph.Kind.RETURN_2, 0, 0);
        var num = g.add(NodeGraph.Kind.NUMBER, 0, 0);
        var touch = g.add(NodeGraph.Kind.TOUCH_PRESSED, 0, 0);
        var call = g.add(NodeGraph.Kind.CALL_FUNCTION_ARG, 0, 0);
        var sum = g.add(NodeGraph.Kind.ADD, 0, 0);
        var log = g.add(NodeGraph.Kind.PRINT, 0, 0);
        require(g.editFunction(def, "pair(a)") && g.setText(param, "a") && g.connect(def, ret)
                && g.connectData(num, ret) && g.connectData(param, ret, 1) && g.setText(call, "pair")
                && g.setResultCount(call, 2) && g.connect(touch, call) && g.connectData(touch, call)
                && g.connect(call, log) && g.connectData(sum, log) && g.connectData(call, sum, 0, 1),
                "Touch forwarding fixture");
        require(NodeGraphStore.decode(NodeGraphStore.encode(g)).preview().functionIssue == NodeGraph.FunctionIssue.TOUCH_ID,
                "Track ID through the second return value");
        g.disconnectDataInput(sum);
        require(g.connectData(call, sum) && g.preview().isRunnable(), "First return remains numeric");
        var second = g.add(NodeGraph.Kind.CALL_FUNCTION_ARG, 0, 0);
        require(g.setText(second, "pair") && g.setResultCount(second, 2) && g.connectData(num, second)
                && g.connect(g.add(NodeGraph.Kind.LOAD, 0, 0), second)
                && g.connect(second, g.add(NodeGraph.Kind.PRINT, 0, 0)), "Independent call");
        var calc = g.add(NodeGraph.Kind.ADD, 0, 0);
        require(g.connectData(second, calc, 0, 1) && g.connectData(calc, second.next)
                && g.preview().isRunnable(), "Distinct calls retain their own types");
        var wrapper = g.add(NodeGraph.Kind.DEFINE_FUNCTION, 1, 0);
        var nested = g.add(NodeGraph.Kind.CALL_FUNCTION_ARG, 1, 1);
        var inner = g.add(NodeGraph.Kind.ADD, 1, 2);
        var branch = g.add(NodeGraph.Kind.IF, 1, 3);
        var result = g.add(NodeGraph.Kind.RETURN, 1, 4);
        require(g.editFunction(wrapper, "wrapper(a)") && g.setText(nested, "pair")
                && g.setResultCount(nested, 2) && g.connect(wrapper, branch) && g.connect(branch, nested, 1)
                && g.connect(nested, result) && g.connectData(param, nested)
                && g.connectData(nested, inner, 0, 1) && g.connectData(inner, result)
                && g.setText(call, "wrapper") && g.preview().functionIssue == NodeGraph.FunctionIssue.TOUCH_ID,
                "Detect a typed operation inside a nested branch");
        g.disconnectDataInput(nested);
        require(g.connectData(num, nested) && g.preview().isRunnable(), "Unused ID is safe");
    }

    public static void main(String[] args) throws Exception {
        checkRandomBounds();
        checkPropertyRename();
        checkTableConversionAndCopy();
        checkNumericDomains();
        checkTableReferenceProtection();
        checkArithmeticGuards();
        checkExposedArithmeticDefaults();
        checkForwardedId();
        checkTouchIdType();
        checkParameterScope();
        checkFunctionEdits();
        checkEventArguments();
        checkUpdateDeltaRoundTrip();
        checkFunctions();
        checkMultipleResults();
        checkBranchResults();
        checkLazyCompatibility();
        checkTableVariables();
        checkLazyFlowScopes();
        checkGeneratedSourceLimit();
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
        require(expandedEncoded.startsWith("CLNODE1\n"), "Legacy diagrams keep the original format");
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
        // An empty but valid saved diagram identifies a new visual Lua file.
        String emptyVisual = NodeGraphStore.encode(new NodeGraph());
        require(emptyVisual.equals("CLNODE1\n0\n"), "New visual file companion");
        require(NodeGraphStore.decode(emptyVisual).nodes().isEmpty()
                && !NodeGraphStore.obsoleteForSource(emptyVisual, ""), "Empty Lua and empty diagram match");
        require(NodeGraphStore.obsoleteForSource(emptyVisual, "print(1)\n"),
                "An external edit of a new visual Lua invalidates the empty companion");
        NodeGraph.SourceBinding initial = new NodeGraph.SourceBinding("", emptyVisual);
        require(initial.matchesSource("") && initial.matchesMetadata(emptyVisual)
                && !initial.matchesSource("print(1)\n") && !initial.matchesMetadata(null),
                "Visual ownership requires both unchanged documents");
        require(!NodeGraphStore.obsoleteForSource(varRaw, vars.preview().code), "Matching graph stays");
        String unrelated = "function love.draw() end\n";
        require(NodeGraphStore.obsoleteForSource(varRaw, unrelated), "Changed Lua invalidates companion");
        require(NodeGraphStore.obsoleteForSource(varRaw, ""), "Empty replacement invalidates companion");
        require(!NodeGraphStore.obsoleteForSource(varRaw, null), "Unreadable Lua does not prove mismatch");
        require(!NodeGraphStore.obsoleteForSource(null, unrelated), "No companion needs no cleanup");
        require(NodeGraphStore.obsoleteForSource(varRaw, vars.preview().code.replace("player_name", "player_naam")),
                "Same-size changes invalidate companion");
        try {
            NodeGraphStore.obsoleteForSource("invalid diagram", unrelated);
            throw new AssertionError("Invalid metadata must not be treated as safe to delete");
        } catch (java.io.IOException expected) {}
        NodeGraph external = new NodeGraph();
        NodeGraph.Node loadExternal = external.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node requireModule = external.add(NodeGraph.Kind.REQUIRE_MODULE, 0, 0);
        NodeGraph.Node readExternal = external.add(NodeGraph.Kind.EXTERNAL_GET_NUMBER, 0, 0);
        NodeGraph.Node changeExternal = external.add(NodeGraph.Kind.EXTERNAL_SET_NUMBER, 0, 0);
        NodeGraph.Node sumExternal = external.add(NodeGraph.Kind.ADD, 0, 0);
        NodeGraph.Node callExternal = external.add(NodeGraph.Kind.CALL_FUNCTION, 0, 0);
        NodeGraph.Node callArg = external.add(NodeGraph.Kind.CALL_FUNCTION_ARG, 0, 0);
        NodeGraph.Node printExternal = external.add(NodeGraph.Kind.PRINT, 0, 0);
        require(external.setText(requireModule, "modules.player")
                && external.setText(readExternal, "modules.player:health")
                && external.setText(changeExternal, "score")
                && external.setText(callExternal, "modules.player:reset")
                && external.setText(callArg, "modules.player:award")
                && external.setInputText(sumExternal, 1, "5"), "External references");
        require(!external.setText(requireModule, "modules.player:health")
                && !external.setText(readExternal, "player:health; print(1)")
                && !external.setText(changeExternal, "../bad")
                && !external.setText(callExternal, "player:health()"), "Reject executable or invalid references");
        require(external.connect(loadExternal, requireModule)
                && external.connect(requireModule, changeExternal)
                && external.connect(changeExternal, callExternal)
                && external.connect(callExternal, callArg)
                && external.connect(callArg, printExternal)
                && external.connectData(readExternal, sumExternal, 0)
                && external.connectData(sumExternal, changeExternal)
                && external.connectData(sumExternal, callArg)
                && external.connectData(sumExternal, printExternal), "External execution and data flow");
        String externalLua = external.preview().code;
        require(external.preview().isRunnable()
                && externalLua.contains("require(\"modules.player\")")
                && externalLua.contains("require(\"modules.player\")[\"health\"]")
                && externalLua.contains("_G[\"score\"] = _cl_values[5]")
                && externalLua.contains("require(\"modules.player\")[\"reset\"]()")
                && externalLua.contains("require(\"modules.player\")[\"award\"](_cl_values[5])"),
                "Native Lua references and function calls");
        require(externalLua.split(java.util.regex.Pattern.quote("_cl_values[5] ="), -1).length == 4,
                "Recompute shared data after writes and calls");
        String externalRaw = NodeGraphStore.encode(external);
        NodeGraph externalRestored = NodeGraphStore.decode(externalRaw);
        require(externalRaw.startsWith("CLNODE3\n") && !externalRestored.isDirty()
                && externalLua.equals(externalRestored.preview().code)
                && NodeGraphStore.encode(externalRestored).equals(externalRaw),
                "Named external parameters and typed connections round trip");
        for (NodeGraph.Kind kind : NodeGraph.Kind.values()) {
            if (!kind.isExternal()) continue;
            NodeGraph sample = new NodeGraph();
            NodeGraph.Node node = sample.add(kind, 1, 2);
            require(node != null && sample.setText(node, kind == NodeGraph.Kind.REQUIRE_MODULE
                    ? "player" : "player:stats.health"), "Valid external parameter for " + kind);
            String saved = NodeGraphStore.encode(sample);
            require(saved.startsWith("CLNODE3\n")
                    && NodeGraphStore.encode(NodeGraphStore.decode(saved)).equals(saved),
                    "Round trip " + kind);
        }
        NodeGraph graphics = new NodeGraph();
        NodeGraph.Node draw = graphics.add(NodeGraph.Kind.DRAW, 0, 0);
        NodeGraph.Node color = graphics.add(NodeGraph.Kind.GRAPHICS_COLOR, 0, 0);
        NodeGraph.Node rectangle = graphics.add(NodeGraph.Kind.GRAPHICS_RECTANGLE, 0, 0);
        NodeGraph.Node circle = graphics.add(NodeGraph.Kind.GRAPHICS_CIRCLE, 0, 0);
        NodeGraph.Node line = graphics.add(NodeGraph.Kind.GRAPHICS_LINE, 0, 0);
        NodeGraph.Node screenText = graphics.add(NodeGraph.Kind.GRAPHICS_PRINT, 0, 0);
        NodeGraph.Node width = graphics.add(NodeGraph.Kind.GRAPHICS_WIDTH, 0, 0);
        NodeGraph.Node height = graphics.add(NodeGraph.Kind.GRAPHICS_HEIGHT, 0, 0);
        NodeGraph.Node half = graphics.add(NodeGraph.Kind.DIVIDE, 0, 0);
        NodeGraph.Node graphicsLoad = graphics.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node background = graphics.add(NodeGraph.Kind.GRAPHICS_BACKGROUND, 0, 0);
        require(graphics.connect(draw, color) && graphics.connect(color, rectangle)
                && graphics.connect(rectangle, circle) && graphics.connect(circle, line)
                && graphics.connect(line, screenText) && graphics.connect(graphicsLoad, background),
                "Graphics execution");
        require(graphics.setInputText(color, 1, "0.5")
                && graphics.setInputText(half, 1, "2")
                && graphics.connectData(width, half, 0)
                && graphics.connectData(half, rectangle, 0)
                && graphics.connectData(height, screenText, 0)
                && !graphics.setInputText(rectangle, 2, "not a number"), "Graphics parameters and data");
        String graphicsCode = graphics.preview().code;
        require(graphics.preview().isRunnable()
                && graphicsCode.contains("love.graphics.setBackgroundColor(0, 0, 0, 1)")
                && graphicsCode.contains("love.graphics.setColor(1, 0.5, 1, 1)")
                && graphicsCode.contains("_cl_values[9] = _cl_divide(love.graphics.getWidth(), 2)")
                && graphicsCode.contains("love.graphics.rectangle(\"fill\", _cl_values[9], 100, 80, 80)")
                && graphicsCode.contains("love.graphics.circle(\"fill\", 100, 100, 40)")
                && graphicsCode.contains("love.graphics.line(0, 0, 100, 100)")
                && graphicsCode.contains("love.graphics.print(tostring(love.graphics.getHeight()), 20, 20)"),
                "Graphics Lua generation");
        String graphicsRaw = NodeGraphStore.encode(graphics);
        NodeGraph restoredGraphics = NodeGraphStore.decode(graphicsRaw);
        require(graphicsRaw.startsWith("CLNODE11\n")
                && graphicsCode.equals(restoredGraphics.preview().code)
                && graphicsRaw.equals(NodeGraphStore.encode(restoredGraphics))
                && !restoredGraphics.isDirty(), "Graphics graph round trip");
        for (NodeGraph.Kind kind : NodeGraph.Kind.values()) {
            if (kind.category != NodeGraph.Category.GRAPHICS) continue;
            NodeGraph sample = new NodeGraph();
            require(sample.add(kind, 1, 2) != null, "Add graphics kind");
            String savedGraphics = NodeGraphStore.encode(sample);
            require(savedGraphics.equals(NodeGraphStore.encode(NodeGraphStore.decode(savedGraphics))),
                    "Graphics kind round trip " + kind);
        }
        for (NodeGraph.Kind kind : NodeGraph.Kind.values()) {
            if (!kind.hasBooleanPreview()) continue;
            NodeGraph sample = new NodeGraph();
            NodeGraph.Node op = sample.add(kind, 1, 2);
            NodeGraph.Node booleanEvent = sample.add(NodeGraph.Kind.LOAD, 0, 0);
            NodeGraph.Node output = sample.add(NodeGraph.Kind.PRINT, 4, 5);
            String fallback = kind.inputAt(0).type == NodeGraph.ValueType.BOOLEAN ? "true"
                    : kind.inputAt(0).type == NodeGraph.ValueType.NUMBER ? "42" : "key";
            require(sample.setInputText(op, 0, fallback) && sample.connect(booleanEvent, output)
                    && sample.connectData(op, output), "Boolean codec fixture");
            String rawBoolean = NodeGraphStore.encode(sample);
            NodeGraph roundTrip = NodeGraphStore.decode(rawBoolean);
            require(rawBoolean.startsWith("CLNODE3\n")
                    && roundTrip.nodes().get(0).inputText(0).equals(fallback)
                    && rawBoolean.equals(NodeGraphStore.encode(roundTrip))
                    && sample.preview().code.equals(roundTrip.preview().code),
                    "Boolean operator round trip " + kind);
        }
        reject("CLNODE2\n1\nNOT 0.0 0.0 -1 -1 0\n\n");
        NodeGraph flow = new NodeGraph();
        NodeGraph.Node flowRoot = flow.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node decision = flow.add(NodeGraph.Kind.IF_ELSE, 1, 2);
        NodeGraph.Node yes = flow.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node no = flow.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node loop = flow.add(NodeGraph.Kind.FOR, 0, 0);
        NodeGraph.Node loopBody = flow.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node afterLoop = flow.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node condition = flow.add(NodeGraph.Kind.BOOLEAN, 0, 0);
        require(flow.setText(condition, "true") && flow.connectData(condition, decision, 0)
                && flow.connect(flowRoot, decision) && flow.connect(decision, yes, 1)
                && flow.connect(decision, no, 2) && flow.connect(decision, loop)
                && flow.connect(loop, loopBody, 1) && flow.connect(loop, afterLoop), "Flow codec fixture");
        String flowRaw = NodeGraphStore.encode(flow);
        NodeGraph restoredFlow = NodeGraphStore.decode(flowRaw);
        require(flowRaw.startsWith("CLNODE4\n") && flowRaw.equals(NodeGraphStore.encode(restoredFlow))
                && restoredFlow.preview().code.equals(flow.preview().code)
                && !restoredFlow.isDirty(), "Flow round trip");
        require(restoredFlow.nodes().get(1).executionTarget(2) == restoredFlow.nodes().get(3)
                && restoredFlow.nodes().get(4).executionTarget(1) == restoredFlow.nodes().get(5),
                "Branch and loop body restored");
        reject("CLNODE3\n1\nIF 0.0 0.0 -1 1 0\n\n-1 5\nfalse\n");
        reject("CLNODE4\n1\nIF 0.0 0.0 -1 -1 0 1 0\n\n-1 5\nfalse\n");
        reject("CLNODE4\n1\nIF 0.0 0.0 -1 0 -1 1 0\n\n-1 5\nfalse\n");
        reject("CLNODE4\n2\nIF_ELSE 0.0 0.0 -1 1 1 1 0\n\n-1 5\nfalse\nPRINT 0.0 0.0 -1 -1 -1 1 0\n\n-1 0\n\n");
        String beforeAnnotations = NodeGraphStore.encode(flow);
        String beforeAnnotationLua = flow.preview().code;
        NodeGraph.Annotation group = flow.addAnnotation(10, 20, 400, 300, "Initial");
        require(group != null, "Group fixture");
        String annotated = NodeGraphStore.encode(flow);
        NodeGraph restoredAnnotated = NodeGraphStore.decode(annotated);
        require(annotated.startsWith("CLNODE5\n") && annotated.equals(NodeGraphStore.encode(restoredAnnotated))
                && restoredAnnotated.annotations().size() == 1
                && restoredAnnotated.annotations().get(0).text.equals(group.text)
                && restoredAnnotated.preview().code.equals(beforeAnnotationLua), "Group round trip");
        // A mixed development diagram must retain its groups and Lua, but drop NOTE records.
        int marker = annotated.lastIndexOf("\n1\nGROUP ");
        require(marker >= 0, "Group record fixture");
        String legacy = annotated.substring(0, marker) + "\n2\nNOTE 420.0 20.0 260.0 140.0 3\nold\n"
                + annotated.substring(marker + "\n1\n".length());
        NodeGraph migrated = NodeGraphStore.decode(legacy);
        require(!migrated.isDirty() && migrated.annotations().size() == 1
                && NodeGraphStore.encode(migrated).equals(annotated)
                && migrated.preview().code.equals(beforeAnnotationLua), "Discard notes, preserve groups");
        NodeGraph notesOnly = NodeGraphStore.decode("CLNODE5\n0\n1\nNOTE 0.0 0.0 100.0 100.0 3\nold\n");
        require(notesOnly.annotations().isEmpty() && !notesOnly.isDirty()
                && NodeGraphStore.encode(notesOnly).equals("CLNODE1\n0\n"), "Discard notes-only diagram");
        flow.removeAnnotation(group);
        require(beforeAnnotations.equals(NodeGraphStore.encode(flow)), "Older format restored without groups");
        reject("CLNODE5\n0\n1\nNOTE 0.0 0.0 -1.0 100.0 1\nx\n");
        reject("CLNODE5\n0\n101\n");
        System.out.println("Portable Node graph codec checks passed");
    }
}
