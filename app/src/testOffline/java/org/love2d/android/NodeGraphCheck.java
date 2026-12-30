// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

public final class NodeGraphCheck {
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
    private static void checkParameterDrafts() {
        // The generic panel applies a detached draft atomically, including the named parameter.
        NodeGraph parameters = new NodeGraph();
        NodeGraph.Node assignment = parameters.add(NodeGraph.Kind.SET_NUMBER, 0, 0);
        parameters.markSaved();
        require(!parameters.setParameters(assignment, "score", new String[]{"bad"})
                && assignment.text().equals("value") && !parameters.isDirty(), "Invalid input cannot change name");
        require(!parameters.setParameters(assignment, "bad name", new String[]{"10"})
                && assignment.inputText(0).equals("0") && !parameters.isDirty(), "Invalid name cannot change input");
        require(parameters.setParameters(assignment, "score", new String[]{" 10.5 "})
                && assignment.text().equals("score") && assignment.inputText(0).equals("10.5")
                && parameters.isDirty(), "Apply and normalize complete draft");
        parameters.markSaved();
        require(parameters.setParameters(assignment, "score", new String[]{"10.5"})
                && !parameters.isDirty(), "Unchanged draft stays clean");
        NodeGraph.Node number = parameters.add(NodeGraph.Kind.NUMBER, 0, 0);
        require(parameters.connectData(number, assignment, 0), "Connected draft fixture");
        parameters.markSaved();
        require(!parameters.setParameters(assignment, "other", new String[]{"12"})
                && assignment.text().equals("score") && !parameters.isDirty(), "Connected fallback is protected");
        require(parameters.setParameters(assignment, "other", new String[]{"10.5"})
                && assignment.dataSource(0) == number, "Name remains editable with connected input");
        NodeGraph.Node line = parameters.add(NodeGraph.Kind.GRAPHICS_LINE, 0, 0);
        parameters.markSaved();
        require(!parameters.setParameters(line, null, new String[]{"1", "2", "invalid", "4"})
                && line.inputText(0).equals("0") && !parameters.isDirty(), "No partial multi-port edits");
        require(parameters.setParameters(line, null, new String[]{"1", "2", "3", "4"})
                && line.inputText(3).equals("4"), "Apply numeric grid");
        NodeGraph.Node literal = parameters.add(NodeGraph.Kind.TEXT, 0, 0);
        require(parameters.setParameters(literal, "  a\nb  ", new String[0])
                && literal.text().equals("  a\nb  "), "Literal whitespace preserved");
        NodeGraph.Node printer = parameters.add(NodeGraph.Kind.PRINT, 0, 0);
        require(parameters.setParameters(printer, null, new String[]{" text "})
                && printer.text().equals(" text "), "Print uses its single aliased port");
        NodeGraph.Node bool = parameters.add(NodeGraph.Kind.SET_BOOLEAN, 0, 0);
        require(parameters.setParameters(bool, "alive", new String[]{"true"})
                && bool.inputText(0).equals("true"), "Boolean draft");
        NodeGraph.Node external = parameters.add(NodeGraph.Kind.CALL_FUNCTION_ARG, 0, 0);
        require(!parameters.setParameters(external, "not a path", new String[]{"argument"})
                && parameters.setParameters(external, "farm:draw", new String[]{"argument"}),
                "External reference validation");
    }

    private static void checkGraphicPreviews() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node rect = g.add(NodeGraph.Kind.GRAPHICS_RECTANGLE, 0, 0);
        g.markSaved();
        String[] draft = {"100", "100", "120", "80"};
        require(java.util.Arrays.equals(rect.previewGraphics(draft), draft)
                && rect.inputText(2).equals("80") && !g.isDirty(), "Preview does not edit graph");
        require(rect.previewGraphics(new String[]{"0", "0", "bad", "80"}) == null, "Invalid preview");
        NodeGraph.GraphicViewport bounds = new NodeGraph.GraphicViewport(rect.kind, draft);
        require(bounds.x == 0.125 && bounds.y == 0.125
                && Math.abs(bounds.endX - 0.275) < 1e-12
                && bounds.visibility() == NodeGraph.GraphicViewport.Visibility.INSIDE,
                "Rectangle uses fixed 800 by 600 reference");
        NodeGraph.GraphicViewport moved = new NodeGraph.GraphicViewport(rect.kind,
                new String[]{"700", "400", "120", "80"});
        require(Math.abs((moved.endX - moved.x) - (bounds.endX - bounds.x)) < 1e-12
                && moved.visibility() == NodeGraph.GraphicViewport.Visibility.PARTIAL,
                "Moving rectangle preserves scale and clips at reference edge");
        NodeGraph.GraphicViewport negative = new NodeGraph.GraphicViewport(rect.kind,
                new String[]{"20", "50", "-80", "20"});
        require(Math.abs(negative.minX + 0.075) < 1e-12
                && negative.visibility() == NodeGraph.GraphicViewport.Visibility.PARTIAL,
                "Negative dimensions are clipped at origin");
        NodeGraph.GraphicViewport portrait = new NodeGraph.GraphicViewport(rect.kind,
                new String[]{"255", "146", "300", "144"}, 411, 914);
        require(portrait.visibility() == NodeGraph.GraphicViewport.Visibility.PARTIAL,
                "Custom portrait reference clips rectangle at right");
        require(new NodeGraph.GraphicViewport(rect.kind, new String[]{"255", "146", "300", "144"}, 914, 411)
                .visibility() == NodeGraph.GraphicViewport.Visibility.INSIDE, "Landscape reference fits rectangle");
        require(new NodeGraph.GraphicViewport(rect.kind, new String[]{"0", "1000", "20", "20"}, 600, 1200)
                .visibility() == NodeGraph.GraphicViewport.Visibility.INSIDE, "Custom reference uses its own height");
        require(!NodeGraph.GraphicViewport.validDimension(0)
                && !NodeGraph.GraphicViewport.validDimension(32769)
                && NodeGraph.GraphicViewport.validDimension(32768), "Reference dimension bounds");
        require(new NodeGraph.GraphicViewport(rect.kind, new String[]{"800", "0", "80", "80"})
                .visibility() == NodeGraph.GraphicViewport.Visibility.OUTSIDE, "Right edge is outside");
        require(new NodeGraph.GraphicViewport(rect.kind, new String[]{"0", "600", "80", "80"})
                .visibility() == NodeGraph.GraphicViewport.Visibility.OUTSIDE, "Bottom edge is outside");
        NodeGraph.GraphicViewport circlePreview = new NodeGraph.GraphicViewport(NodeGraph.Kind.GRAPHICS_CIRCLE,
                new String[]{"-10", "20", "40"});
        require(circlePreview.visibility() == NodeGraph.GraphicViewport.Visibility.PARTIAL, "Circle clips at left");
        require(new NodeGraph.GraphicViewport(NodeGraph.Kind.GRAPHICS_CIRCLE,
                new String[]{"-30", "-30", "40"}).visibility() == NodeGraph.GraphicViewport.Visibility.OUTSIDE,
                "Circle outside corner is not partially visible");
        NodeGraph.GraphicViewport extreme = new NodeGraph.GraphicViewport(rect.kind,
                new String[]{"-1e308", "0", "1e308", "80"});
        require(Double.isFinite(extreme.endX) && extreme.endX == 0,
                "Normalized extreme rectangle endpoint remains finite");
        require(new NodeGraph.GraphicViewport(rect.kind, new String[]{"1e308", "0", "1e308", "80"})
                .visibility() == NodeGraph.GraphicViewport.Visibility.OUTSIDE, "Huge rectangle outside");
        require(new NodeGraph.GraphicViewport(NodeGraph.Kind.GRAPHICS_LINE,
                new String[]{"-100", "100", "900", "100"}).visibility()
                == NodeGraph.GraphicViewport.Visibility.PARTIAL, "Line crosses reference");
        require(new NodeGraph.GraphicViewport(NodeGraph.Kind.GRAPHICS_LINE,
                new String[]{"-100", "50", "50", "-100"}).visibility()
                == NodeGraph.GraphicViewport.Visibility.OUTSIDE, "Line misses corner");
        require(new NodeGraph.GraphicViewport(NodeGraph.Kind.GRAPHICS_LINE,
                new String[]{"-1e308", "0", "1e308", "5"}).visibility()
                == NodeGraph.GraphicViewport.Visibility.UNAVAILABLE, "Extreme line is not misrepresented");
        require(new NodeGraph.GraphicViewport(NodeGraph.Kind.GRAPHICS_PRINT, new String[]{"Hello", "40", "60"})
                .visibility() == NodeGraph.GraphicViewport.Visibility.INSIDE, "Text anchor inside");
        require(new NodeGraph.GraphicViewport(NodeGraph.Kind.GRAPHICS_PRINT, new String[]{"Hello", "1000", "1000"})
                .visibility() == NodeGraph.GraphicViewport.Visibility.OUTSIDE, "Text anchor outside");
        NodeGraph.Node literal = g.add(NodeGraph.Kind.NUMBER, 0, 0);
        require(g.setText(literal, "42") && g.connectData(literal, rect, 2)
                && rect.previewGraphics(draft)[2].equals("42"), "Connected literal preview");
        NodeGraph.Node dynamic = g.add(NodeGraph.Kind.GRAPHICS_WIDTH, 0, 0);
        require(g.connectData(dynamic, rect, 3) && rect.previewGraphics(draft) == null,
                "Runtime value is never guessed");
        NodeGraph.Node circle = g.add(NodeGraph.Kind.GRAPHICS_CIRCLE, 0, 0);
        require(circle.previewGraphics(new String[]{"0", "0", "-1"}) == null
                && circle.previewGraphics(new String[]{"0", "0", "10"}) != null, "Circle radius preview");
        NodeGraph.Node line = g.add(NodeGraph.Kind.GRAPHICS_LINE, 0, 0);
        require(line.previewGraphics(new String[]{"-1e308", "0", "1e308", "5"}) != null,
                "Finite extreme line coordinates");
        NodeGraph.Node print = g.add(NodeGraph.Kind.GRAPHICS_PRINT, 0, 0);
        require(print.previewGraphics(new String[]{"Hello", "0", "0"})[0].equals("Hello"), "Text sample");
        NodeGraph.Node bool = g.add(NodeGraph.Kind.BOOLEAN, 0, 0);
        require(g.setText(bool, "false") && g.connectData(bool, print, 0)
                && print.previewGraphics(new String[]{"Hello", "0", "0"})[0].equals("false"),
                "Literal boolean text sample");
    }

    private static void checkMathVariants() {
        NodeGraph graph = new NodeGraph();
        NodeGraph.Node fn = graph.add(NodeGraph.Kind.MATH_ABS, 1, 2);
        NodeGraph.Node value = graph.add(NodeGraph.Kind.NUMBER, 2, 2);
        NodeGraph.Node pair = graph.add(NodeGraph.Kind.MATH_MIN, 3, 2);
        require(graph.setInputText(fn, 0, "-4") && graph.setText(value, "9")
                && graph.connectData(fn, pair) && graph.setInputText(pair, 1, "7"), "Math operands");
        graph.markSaved();
        require(!graph.setVariantParameters(fn, NodeGraph.Kind.MATH_SQRT, null, new String[]{"-4"})
                && !graph.isDirty() && fn.kind == NodeGraph.Kind.MATH_ABS, "Invalid root stays atomic");
        require(!graph.canChangeVariant(fn, NodeGraph.Kind.MATH_MAX)
                && !graph.canChangeVariant(pair, NodeGraph.Kind.MATH_RANDOM)
                && !graph.canChangeVariant(pair, NodeGraph.Kind.ADD), "Different math families");
        require(graph.connectData(value, fn)
                && graph.setVariantParameters(fn, NodeGraph.Kind.MATH_SQRT, null, new String[]{"0"})
                && fn.dataSource() == value && "3".equals(fn.previewMath(new String[]{"0"})),
                "Square root keeps link and replaces invalid hidden fallback");
        require(graph.setVariantParameters(pair, NodeGraph.Kind.MATH_MAX, null, new String[]{"0", "7"})
                && pair.dataSource() == fn && pair.inputText(1).equals("7"), "Keep both maximum operands");
        try {
            String saved = NodeGraphStore.encode(graph);
            require(saved.equals(NodeGraphStore.encode(NodeGraphStore.decode(saved))), "Switched math reload");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private static void checkMathDiagrams() {
        NodeGraph graph = new NodeGraph();
        java.util.Locale pt = java.util.Locale.forLanguageTag("pt-BR");
        int count = 0;
        for (NodeGraph.Kind kind : NodeGraph.Kind.values()) {
            if (!kind.hasMathDiagram()) continue;
            count++;
            var node = graph.add(kind, 0, 0);
            String[] draft = new String[kind.inputCount()];
            java.util.Arrays.fill(draft, "0");
            require(node.mathSample(draft) != null, "Zero preview for " + kind);
            draft[0] = "-";
            require(node.mathSample(draft) == null, "No stale plot while editing " + kind);
        }
        require(count == 6, "Six visual math operations");
        for (var kind : new NodeGraph.Kind[]{NodeGraph.Kind.MATH_CLAMP, NodeGraph.Kind.MATH_LERP}) {
            require(!kind.hasMathDiagram() && kind.hasMathPreview(), "Numeric preview only for " + kind);
            var node = graph.add(kind, 0, 0);
            String input = kind == NodeGraph.Kind.MATH_LERP ? "1" : "150";
            require("100".equals(node.previewMath(new String[]{"0", "100", input})), "Live result for " + kind);
        }
        var degrees = graph.add(NodeGraph.Kind.MATH_DEG, 0, 0);
        var literal = graph.add(NodeGraph.Kind.NUMBER, 0, 0);
        var variable = graph.add(NodeGraph.Kind.GET_NUMBER, 0, 0);
        require(graph.setText(literal, "57") && graph.connectData(literal, degrees), "Connected angle");
        graph.markSaved();
        var sample = degrees.mathSample(new String[]{"0"});
        require(sample != null && sample.result() == Math.toDegrees(57)
                && sample.label(pt).equals("3265,86°") && sample.label(java.util.Locale.US).equals("3265.86°")
                && !graph.isDirty(), "Localized result without modifying the graph");
        graph.disconnectDataInput(degrees);
        require(graph.connectData(variable, degrees) && degrees.mathSample(new String[]{"57"}) == null,
                "Dynamic inputs never display their fallback");
        var radians = graph.add(NodeGraph.Kind.MATH_RAD, 0, 0);
        require("3,14 rad".equals(radians.mathSample(new String[]{"180"}).label(pt)), "Radian unit");
        require("1E-8".equals(NodeGraph.MathSample.format(1e-8, pt))
                && "0".equals(NodeGraph.MathSample.format(-0.0, pt)), "Tiny and negative zero display");
    }

    private static void checkGameMath() {
        NodeGraph.Kind[] operations = {NodeGraph.Kind.MATH_DISTANCE, NodeGraph.Kind.MATH_ANGLE,
                NodeGraph.Kind.MATH_CLAMP, NodeGraph.Kind.MATH_LERP, NodeGraph.Kind.MATH_RAD, NodeGraph.Kind.MATH_DEG};
        String[][] inputs = {{"1","2","4","6"}, {"1","2","1","6"}, {"0","100","120"},
                {"10","30","0.25"}, {"180"}, {"3.141592653589793"}};
        double[] expected = {5, 90, 100, 15, Math.PI, 180};
        for (int i = 0; i < operations.length; i++) {
            NodeGraph g = new NodeGraph();
            var kind = operations[i];
            var fn = g.add(kind, 0, 0);
            var print = g.add(NodeGraph.Kind.PRINT, 0, 0);
            require(g.setVariantParameters(fn, kind, null, inputs[i])
                    && g.connect(g.add(NodeGraph.Kind.LOAD, 0, 0), print)
                    && g.connectData(fn, print), "Game math fixture " + kind);
            require(Math.abs(Double.parseDouble(fn.previewMath(inputs[i])) - expected[i]) < 1e-10,
                    "Game math preview " + kind);
            String code = g.preview().code;
            String call = (kind.isGameMath() ? "_cl_" : "") + kind.title + "(" + String.join(", ", inputs[i]) + ")";
            require(code.contains(call), "Game math Lua " + kind);
            try {
                String raw = NodeGraphStore.encode(g);
                require(NodeGraphStore.decode(raw).preview().code.equals(code), "Game math reload " + kind);
            } catch (java.io.IOException e) { throw new AssertionError(e); }
        }
        NodeGraph g = new NodeGraph();
        var geometry = g.add(NodeGraph.Kind.MATH_DISTANCE, 0, 0);
        var adjust = g.add(NodeGraph.Kind.MATH_CLAMP, 0, 0);
        var num = g.add(NodeGraph.Kind.NUMBER, 0, 0);
        require("0".equals(geometry.previewMath(new String[]{"2","1","2","1"}))
                && "0".equals(adjust.previewMath(new String[]{"100","0","-1"})), "Coincident points and reversed bounds");
        require(g.setText(num, "3") && g.connectData(num, geometry, 3)
                && g.setVariantParameters(geometry, NodeGraph.Kind.MATH_ANGLE, null, new String[]{"0","0","0","0"})
                && geometry.dataSource(3) == num && "90".equals(geometry.previewMath(new String[]{"0","0","0","0"})),
                "Preserve Y2 when changing geometry");
        require(g.connectData(geometry, adjust, 2)
                && g.setVariantParameters(adjust, NodeGraph.Kind.MATH_LERP, null, new String[]{"0","1","0"})
                && adjust.dataSource(2) == geometry && !g.canChangeVariant(adjust, NodeGraph.Kind.MATH_DISTANCE),
                "Preserve third input and restrict family changes");
        var lerp = g.add(NodeGraph.Kind.MATH_LERP, 0, 0);
        var progress = NodeGraph.ScrubStep.forInput(lerp.kind, 2);
        require("111.06".equals(lerp.previewMath(new String[]{"107", "114", progress.adjust("0", 58)}))
                && "123.1".equals(lerp.previewMath(new String[]{"120", "151", progress.adjust("0", 10)})),
                "Drag interpolation by hundredths");
        require("1.01".equals(progress.adjust("1", 1)) && "-0.01".equals(progress.adjust("0", -1))
                && "0.135".equals(progress.adjust("0,125", 1)), "Keep extrapolation and typed precision");
        for (var kind : new NodeGraph.Kind[]{NodeGraph.Kind.MATH_SIN, NodeGraph.Kind.MATH_COS, NodeGraph.Kind.MATH_DEG})
            require("0.01".equals(NodeGraph.ScrubStep.forInput(kind, 0).adjust("0", 1)), "Radian drag " + kind);
        for (var kind : new NodeGraph.Kind[]{NodeGraph.Kind.IMAGE_DRAW, NodeGraph.Kind.ANIMATION_DRAW})
            require("0.99".equals(NodeGraph.ScrubStep.forInput(kind, 3).adjust("1", -1))
                    && "1".equals(NodeGraph.ScrubStep.forInput(kind, 2).adjust("0", 1)), "Scale and angle " + kind);
        require(NodeGraph.ScrubStep.forInput(lerp.kind, 1) == NodeGraph.ScrubStep.WHOLE
                && NodeGraph.ScrubStep.forInput(NodeGraph.Kind.MATH_RAD, 0) == NodeGraph.ScrubStep.WHOLE
                && NodeGraph.ScrubStep.forInput(NodeGraph.Kind.MATH_CLAMP, 2) == NodeGraph.ScrubStep.WHOLE
                && NodeGraph.ScrubStep.forInput(NodeGraph.Kind.AUDIO_VOLUME, 0) == NodeGraph.ScrubStep.VOLUME,
                "Preserve endpoint, degree, clamp and volume controls");
        require("1".equals(lerp.previewMath(new String[]{"1e20", "1", "1"}))
                && "0".equals(lerp.previewMath(new String[]{"-1e308", "1e308", "0.5"})),
                "Interpolation preserves the endpoint and avoids overflow across zero");
        var compare = g.add(NodeGraph.Kind.GREATER, 0, 0);
        var and = g.add(NodeGraph.Kind.AND, 0, 0);
        var print = g.add(NodeGraph.Kind.PRINT, 0, 0);
        require(g.connectData(adjust, compare) && g.connectData(compare, and, 1) && g.connectData(and, print)
                && g.connect(g.add(NodeGraph.Kind.LOAD, 0, 0), print), "Lazy game math chain");
        String code = g.preview().code;
        require(code.contains("_cl_lerp(0, 1, _cl_calc[1]())") && code.contains("_cl_angle(0, 0, 0, 3)")
                && !code.contains("_cl_distance") && !code.contains("_cl_clamp"), "Lazy operands and helper selection");
    }

    private static void checkMathFunctions() {
        int entries = 0;
        for (NodeGraph.Kind kind : NodeGraph.Kind.values())
            if (kind.category == NodeGraph.Category.MATH && kind.catalogKind() == kind) entries++;
        require(entries == 6, "Six math catalog entries");
        NodeGraph.Kind[] functions = {NodeGraph.Kind.MATH_FLOOR, NodeGraph.Kind.MATH_CEIL,
                NodeGraph.Kind.MATH_ABS, NodeGraph.Kind.MATH_SQRT, NodeGraph.Kind.MATH_SIN,
                NodeGraph.Kind.MATH_COS, NodeGraph.Kind.MATH_MIN, NodeGraph.Kind.MATH_MAX,
                NodeGraph.Kind.MATH_RANDOM};
        String[][] inputs = {{"-1.2"}, {"-1.2"}, {"-3"}, {"9"}, {"0"}, {"0"},
                {"-4", "7"}, {"-4", "7"}, {"2", "6"}};
        String[] expected = {"-2", "-1", "3", "3", "0", "1", "-4", "7", null};
        for (int i = 0; i < functions.length; i++) {
            NodeGraph g = new NodeGraph();
            NodeGraph.Kind kind = functions[i];
            NodeGraph.Node fn = g.add(kind, 0, 0);
            NodeGraph.Kind family = i < 6 ? NodeGraph.Kind.MATH_FLOOR
                    : i < 8 ? NodeGraph.Kind.MATH_MIN : NodeGraph.Kind.MATH_RANDOM;
            require(kind.catalogKind() == family && kind.isConfigurableVariant() == (i < 8), "Catalog " + kind);
            require(g.setParameters(fn, null, inputs[i]), "Inputs " + kind);
            require(java.util.Objects.equals(expected[i], fn.previewMath(inputs[i])), "Preview " + kind);
            NodeGraph.Node sum = g.add(NodeGraph.Kind.ADD, 0, 0);
            NodeGraph.Node print = g.add(NodeGraph.Kind.PRINT, 0, 0);
            require(g.connectData(fn, sum, 0) && g.connectData(fn, sum, 1)
                    && g.connectData(sum, print) && g.connect(g.add(NodeGraph.Kind.LOAD, 0, 0), print),
                    "Numeric result " + kind);
            String code = g.preview().code;
            String call = kind.title + "(" + String.join(", ", inputs[i]) + ")";
            require(code.contains(call) && code.indexOf(call) == code.lastIndexOf(call), "Shared call " + kind);
            try {
                String raw = NodeGraphStore.encode(g);
                require(NodeGraphStore.decode(raw).preview().code.equals(code), "Round trip " + kind);
            } catch (java.io.IOException e) { throw new AssertionError(e); }
        }

        NodeGraph g = new NodeGraph();
        NodeGraph.Node random = g.add(NodeGraph.Kind.MATH_RANDOM, 0, 0);
        g.markSaved();
        require(!g.setParameters(random, null, new String[]{"3", "2"})
                && !g.setParameters(random, null, new String[]{"1.5", "6"})
                && !g.isDirty(), "Invalid interval must not modify the graph");
        NodeGraph.Node sqrt = g.add(NodeGraph.Kind.MATH_SQRT, 0, 0);
        require(!g.setInputText(sqrt, 0, "-1"), "Reject negative square root literal");
        NodeGraph.Node and = g.add(NodeGraph.Kind.AND, 0, 0);
        NodeGraph.Node compare = g.add(NodeGraph.Kind.GREATER, 0, 0);
        NodeGraph.Node print = g.add(NodeGraph.Kind.PRINT, 0, 0);
        require(g.connectData(random, sqrt) && g.connectData(sqrt, compare, 0)
                && g.connectData(compare, and, 1) && g.connectData(and, print)
                && g.connect(g.add(NodeGraph.Kind.LOAD, 0, 0), print), "Lazy math chain");
        String lua = g.preview().code;
        require(lua.contains("math.random(1, 6)") && lua.contains("math.sqrt(math.max(0, _cl_calc[1]()))")
                && lua.contains("(false) and (_cl_calc[4]())"), "Guard random calls behind short circuit");
    }

    private static void checkMathPreviews() {
        NodeGraph graph = new NodeGraph();
        NodeGraph.Kind[] kinds = {NodeGraph.Kind.ADD, NodeGraph.Kind.SUBTRACT,
                NodeGraph.Kind.MULTIPLY, NodeGraph.Kind.DIVIDE, NodeGraph.Kind.MODULO,
                NodeGraph.Kind.POWER};
        String[] expected = {"13", "7", "30", "3.3333333333333335", "1", "1000"};
        for (int i = 0; i < kinds.length; i++) {
            NodeGraph.Node node = graph.add(kinds[i], 0, 0);
            graph.markSaved();
            require(expected[i].equals(node.previewMath(new String[]{"10", "3"})),
                    "Arithmetic preview " + kinds[i]);
            require(node.inputText(0).equals("0") && !graph.isDirty(), "Preview is read-only");
            require(node.previewMath(new String[]{"bad", "3"}) == null, "Invalid arithmetic draft");
        }
        NodeGraph.Node mod = graph.add(NodeGraph.Kind.MODULO, 0, 0);
        require("2".equals(mod.previewMath(new String[]{"-10", "3"})), "Lua negative dividend");
        require("-2".equals(mod.previewMath(new String[]{"10", "-3"})), "Lua negative divisor");
        require(mod.previewMath(new String[]{"10", "0"}) == null, "Modulo by zero");
        NodeGraph.Node div = graph.add(NodeGraph.Kind.DIVIDE, 0, 0);
        require(div.previewMath(new String[]{"10", "-0"}) == null, "Division by zero");
        NodeGraph.Node pow = graph.add(NodeGraph.Kind.POWER, 0, 0);
        require(pow.previewMath(new String[]{"-2", "0.5"}) == null, "Non-real power");
        require(pow.previewMath(new String[]{"1e308", "2"}) == null, "Overflowing power");
        NodeGraph.Node add = graph.add(NodeGraph.Kind.ADD, 0, 0);
        NodeGraph.Node literal = graph.add(NodeGraph.Kind.NUMBER, 0, 0);
        require(graph.setText(literal, "42") && graph.connectData(literal, add, 0), "Numeric literal connection");
        graph.markSaved();
        require("47".equals(add.previewMath(new String[]{"0", "5"})) && !graph.isDirty(),
                "Connected literal overrides fallback without editing");
        NodeGraph.Node dynamic = graph.add(NodeGraph.Kind.GET_NUMBER, 0, 0);
        require(graph.connectData(dynamic, add, 1) && add.previewMath(new String[]{"0", "5"}) == null,
                "Dynamic input has no static preview");
        require(literal.previewMath(new String[]{"1", "2"}) == null, "Non-arithmetic node");
    }

    private static void checkConnectionSelection() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node sum = g.add(NodeGraph.Kind.ADD, 0, 0);
        NodeGraph.Node rect = g.add(NodeGraph.Kind.GRAPHICS_RECTANGLE, 0, 0);
        for (int i = 0; i < 4; i++) require(g.connectData(sum, rect, i), "Fan-out fixture");
        require(g.connectionsOf(sum).size() == 4 && g.connectionsOf(rect).size() == 4,
                "Both sides enumerate individual edges");
        NodeGraph.Connection edge = g.connectionsOf(sum).get(1);
        g.markSaved();
        require(g.disconnectConnection(edge) && g.isDirty()
                && rect.dataSource(1) == null && rect.dataSource(0) == sum
                && rect.dataSource(2) == sum && rect.dataSource(3) == sum, "Only chosen edge disconnected");
        NodeGraph.Node replacement = g.add(NodeGraph.Kind.NUMBER, 0, 0);
        require(g.connectData(replacement, rect, 1), "Replacement edge");
        g.markSaved();
        require(!g.disconnectConnection(edge) && !g.isDirty() && rect.dataSource(1) == replacement,
                "Stale edge cannot remove replacement");
        NodeGraph.Node draw = g.add(NodeGraph.Kind.DRAW, 0, 0);
        require(g.connect(draw, rect) && g.connectionsOf(rect).size() == 5, "Incoming execution listed");
        NodeGraph.Connection execution = g.connectionsOf(draw).get(0);
        require(execution.port == -1 && g.disconnectConnection(execution) && draw.next == null
                && rect.dataSource(0) == sum, "Execution removal preserves data");
        NodeGraph.Node isolated = g.add(NodeGraph.Kind.GRAPHICS_CIRCLE, 0, 0);
        require(g.connect(draw, isolated) && g.hasConnections(isolated)
                && g.connectionsOf(isolated).size() == 1, "Incoming-only action enables disconnect");
        require(g.connectionsOf(null).isEmpty() && !g.hasConnections(null), "No selection");
    }

    private static void checkBooleanOperators() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Kind[] ordered = {NodeGraph.Kind.GREATER, NodeGraph.Kind.LESS,
                NodeGraph.Kind.GREATER_EQUAL, NodeGraph.Kind.LESS_EQUAL};
        String[] expected = {"true", "false", "true", "false"};
        for (int i = 0; i < ordered.length; i++) {
            NodeGraph.Node n = g.add(ordered[i], 0, 0);
            require(expected[i].equals(n.previewBoolean(new String[]{"80", "50"})), "Numeric comparison");
            require(n.previewBoolean(new String[]{"bad", "50"}) == null, "Invalid numeric comparison");
        }
        require("true".equals(g.add(NodeGraph.Kind.GREATER_EQUAL, 0, 0)
                .previewBoolean(new String[]{"5", "5"})), "Inclusive greater");
        require("true".equals(g.add(NodeGraph.Kind.LESS_EQUAL, 0, 0)
                .previewBoolean(new String[]{"5", "5"})), "Inclusive less");
        NodeGraph.Node eq = g.add(NodeGraph.Kind.EQUAL, 0, 0);
        NodeGraph.Node ne = g.add(NodeGraph.Kind.NOT_EQUAL, 0, 0);
        require("true".equals(eq.previewBoolean(new String[]{"door", "door"})), "Text equality");
        require("true".equals(ne.previewBoolean(new String[]{"door", "key"})), "Text inequality");
        NodeGraph.Node number = g.add(NodeGraph.Kind.NUMBER, 0, 0);
        require(g.setText(number, "5") && g.connectData(number, eq, 0), "Typed equality");
        require("false".equals(eq.previewBoolean(new String[]{"", "5"})), "Number is not text");
        NodeGraph.Node number2 = g.add(NodeGraph.Kind.NUMBER, 0, 0);
        require(g.setText(number2, "5.0") && g.connectData(number2, eq, 1), "Numeric equality input");
        require("true".equals(eq.previewBoolean(new String[]{"", ""})), "Numeric equality");
        NodeGraph.Node and = g.add(NodeGraph.Kind.AND, 0, 0);
        NodeGraph.Node or = g.add(NodeGraph.Kind.OR, 0, 0);
        NodeGraph.Node not = g.add(NodeGraph.Kind.NOT, 0, 0);
        for (String a : new String[]{"true", "false"}) for (String b : new String[]{"true", "false"}) {
            boolean av = Boolean.parseBoolean(a), bv = Boolean.parseBoolean(b);
            require(Boolean.toString(av && bv).equals(and.previewBoolean(new String[]{a, b})), "AND truth table");
            require(Boolean.toString(av || bv).equals(or.previewBoolean(new String[]{a, b})), "OR truth table");
            require(Boolean.toString(!av).equals(not.previewBoolean(new String[]{a})), "NOT truth table");
        }
        require(!g.connectData(number, and, 0) && !g.connectData(not, orderedNode(g), 0),
                "Reject incompatible data types");
        require(g.connectData(eq, and, 0) && g.connectData(and, not, 0)
                && !g.connectData(not, and, 1), "Boolean chain and cycle rejection");
        require(and.previewBoolean(new String[]{"false", "true"}) == null, "Computed input preview unavailable");
        NodeGraph.Node load = g.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node print = g.add(NodeGraph.Kind.PRINT, 0, 0);
        require(g.connect(load, print) && g.connectData(not, print), "Boolean output consumed by print");
        String lua = g.preview().code;
        require(g.preview().isRunnable() && lua.contains("(5) == (5.0)")
                && lua.contains(" and (false)") && lua.contains(" = not (")
                && lua.contains("print(_cl_values["), "Generated boolean Lua: " + lua);
        g.markSaved();
        not.previewBoolean(new String[]{"true"});
        require(!g.isDirty(), "Boolean previews never mutate graph");
    }

    private static NodeGraph.Node orderedNode(NodeGraph g) {
        return g.nodes().get(0);
    }

    private static void checkStructuredFlow() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node load = g.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node conditional = g.add(NodeGraph.Kind.IF_ELSE, 0, 0);
        NodeGraph.Node trueAction = g.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node falseAction = g.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node loop = g.add(NodeGraph.Kind.FOR, 0, 0);
        NodeGraph.Node body = g.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node after = g.add(NodeGraph.Kind.PRINT, 0, 0);
        require(g.setInputText(conditional, 0, "true")
                && g.setText(trueAction, "yes") && g.setText(falseAction, "no")
                && g.setInputText(loop, 0, "3") && g.setText(body, "repeat")
                && g.setText(after, "done"), "Flow parameters");
        require(g.connect(load, conditional) && g.connect(conditional, trueAction, 1)
                && g.connect(conditional, falseAction, 2) && g.connect(conditional, loop)
                && g.connect(loop, body, 1) && g.connect(loop, after), "Structured execution");
        require(!g.connect(conditional, after, 1) && !g.connect(body, conditional)
                && !g.connect(after, loop) && !g.connect(loop, falseAction, 2),
                "Reject occupied ports, shared actions and invalid flow output");
        NodeGraph.Node spare = g.add(NodeGraph.Kind.IF, 0, 0);
        NodeGraph.Node spareBody = g.add(NodeGraph.Kind.PRINT, 0, 0);
        require(g.connect(spare, spareBody, 1) && !g.connect(spareBody, spare),
                "Reject cycles across branch edges");
        require(g.preview().disconnectedActions == 2, "Detached branch counted");
        g.remove(spare);
        g.remove(spareBody);
        String code = g.preview().code;
        require(g.preview().isRunnable() && code.equals("function love.load()\n"
                + "    if true then\n        print(\"yes\")\n    else\n        print(\"no\")\n    end\n"
                + "    for _cl_i = 1, (3) do\n        print(\"repeat\")\n    end\n"
                + "    print(\"done\")\nend\n"), "Structured Lua: " + code);
        NodeGraph.Connection edge = null;
        for (NodeGraph.Connection connection : g.connectionsOf(conditional))
            if (connection.port == -3) edge = connection;
        require(edge != null && g.disconnectConnection(edge)
                && conditional.executionTarget(1) == trueAction && conditional.next == loop,
                "Disconnect only selected false branch");
        require(!g.disconnectConnection(edge), "Stale branch edge rejected");
        require(g.connect(conditional, falseAction, 2), "Reconnect branch");
        g.remove(falseAction);
        require(conditional.executionTarget(2) == null, "Delete clears branch edge");

        NodeGraph nested = new NodeGraph();
        NodeGraph.Node update = nested.add(NodeGraph.Kind.UPDATE, 0, 0);
        NodeGraph.Node check = nested.add(NodeGraph.Kind.IF, 0, 0);
        NodeGraph.Node repeat = nested.add(NodeGraph.Kind.FOR, 0, 0);
        NodeGraph.Node print = nested.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node done = nested.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node compare = nested.add(NodeGraph.Kind.GREATER, 0, 0);
        NodeGraph.Node add = nested.add(NodeGraph.Kind.ADD, 0, 0);
        require(nested.connect(update, check) && nested.connect(check, repeat, 1)
                && nested.connect(repeat, print, 1) && nested.connect(check, done)
                && nested.connectData(compare, check, 0) && nested.connectData(add, print, 0)
                && nested.connectData(add, done, 0), "Nested flow and expression scopes");
        String lua = nested.preview().code;
        require(nested.preview().isRunnable() && lua.contains("    if _cl_values[6] then\n")
                && lua.contains("        for _cl_i = 1, (10) do\n            local _cl_values = {}\n")
                && lua.contains("    end\n    _cl_values[7] = (0) + (0)\n    print(_cl_values[7])"),
                "Branch-local expressions and continuation recomputation: " + lua);
        nested.markSaved();
        require(!nested.connectData(add, check, 0) && !nested.isDirty(), "Condition requires boolean");
    }

    private static void checkIndependentNodesAndDuplication() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node add = g.add(NodeGraph.Kind.ADD, 10, 20);
        NodeGraph.Node number = g.add(NodeGraph.Kind.NUMBER, 0, 0);
        require(g.setInputText(add, 0, "25") && g.setInputText(add, 1, "10")
                && g.connectData(number, add, 0), "Duplicate fixture");
        NodeGraph.Node copy = g.duplicate(add, 160, 30);
        require(copy != null && copy.kind == add.kind && copy.dataSource(0) == null
                && copy.inputText(0).equals("25") && copy.inputText(1).equals("10"),
                "Duplicate copies fallbacks, not links");
        require(g.setInputText(copy, 1, "12") && add.inputText(1).equals("10"), "Independent copies");
        NodeGraph.Node multiply = g.add(NodeGraph.Kind.MULTIPLY, 320, 30);
        require(multiply != null && multiply.kind == NodeGraph.Kind.MULTIPLY
                && add.kind == NodeGraph.Kind.ADD && add.dataSource(0) == number
                && add.inputText(1).equals("10"), "Separate arithmetic nodes");
        NodeGraph.Node event = g.add(NodeGraph.Kind.LOAD, 0, 0);
        require(g.duplicate(event, 200, 0) == null, "Unique event not duplicated");
        NodeGraph.Node condition = g.add(NodeGraph.Kind.IF, 0, 0);
        NodeGraph.Node alternative = g.add(NodeGraph.Kind.IF_ELSE, 0, 0);
        require(condition != null && alternative != null && condition.kind == NodeGraph.Kind.IF
                && alternative.kind == NodeGraph.Kind.IF_ELSE, "Separate condition nodes");
    }

    private static void checkOrganization() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node event = g.add(NodeGraph.Kind.LOAD, 30, 60);
        NodeGraph.Node print = g.add(NodeGraph.Kind.PRINT, 180, 70);
        NodeGraph.Node number = g.add(NodeGraph.Kind.NUMBER, 40, 240);
        require(g.connect(event, print) && g.connectData(number, print), "Layout fixture");
        String lua = g.preview().code;
        NodeGraph.Annotation group = g.addAnnotation(10, 20, 360, 160, "Init");
        require(group != null && g.members(group).size() == 2, "Spatial membership");
        require(g.moveAnnotation(group, 110, 120, g.members(group))
                && event.x == 130 && event.y == 160 && print.x == 280 && number.x == 40,
                "Move group members only");
        require(g.updateAnnotation(group, 420, 180, "Initialization")
                && !g.updateAnnotation(group, -1, 180, "invalid"), "Annotation dimensions");
        require(g.arrange(132, n -> 80), "Arrange with group");
        require(event.x == 130 && print.x == 280 && number.x > group.x + group.width,
                "Auto arrangement respects manual groups");
        g.removeAnnotation(group);
        require(g.arrange(132, n -> 80), "Arrange without groups");
        require(event.x == number.x && print.x > event.x && number.y != event.y,
                "Dependency columns avoid overlap");
        require(g.preview().code.equals(lua) && g.preview().isRunnable(), "Organization never changes Lua");
    }

    private static void checkPlacementAndArrangementBounds() {
        NodeGraph g = new NodeGraph();
        g.add(NodeGraph.Kind.PRINT, 0, 0);
        g.add(NodeGraph.Kind.PRINT, 0, 200);
        g.markSaved();
        float y = g.freeNodeY(0, 0, 132, 100, n -> 180);
        require(y == 404 && !g.isDirty(), "Placement skips every overlapping node");
        require(g.freeNodeY(200, 0, 132, 100, n -> 180) == 0, "Free column is unchanged");
        g.add(NodeGraph.Kind.PRINT, 0, 999990);
        require(Float.isNaN(g.freeNodeY(0, 999990, 132, 100, n -> 180)),
                "Placement rejects out-of-range result");
        NodeGraph.Node first = g.nodes().get(0);
        g.addAnnotation(999990, 0, 100, 100, "Near limit");
        g.markSaved();
        require(!g.arrange(132, n -> 80) && first.x == 0 && first.y == 0
                && !g.isDirty(), "Impossible arrangement leaves all positions unchanged");
    }

    private static void checkConfigurableVariants() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node event = g.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node write = g.add(NodeGraph.Kind.SET_NUMBER, 10, 10);
        NodeGraph.Node read = g.add(NodeGraph.Kind.GET_NUMBER, 20, 20);
        NodeGraph.Node math = g.add(NodeGraph.Kind.ADD, 30, 30);
        NodeGraph.Node comparison = g.add(NodeGraph.Kind.EQUAL, 40, 40);
        require(g.connect(event, write) && g.connectData(read, math, 0)
                && g.connectData(math, write, 0) && g.connectData(math, comparison, 0), "Variant fixture");
        g.markSaved();
        require(g.variantDraft(math, NodeGraph.Kind.MULTIPLY) != null
                && math.kind == NodeGraph.Kind.ADD && !g.isDirty(), "Detached variant draft");
        require(!g.setVariantParameters(read, NodeGraph.Kind.GET_TEXT, "score", new String[0])
                && read.kind == NodeGraph.Kind.GET_NUMBER && !g.isDirty(), "Protect consumers");
        require(!g.setVariantParameters(write, NodeGraph.Kind.SET_TEXT, "score", new String[]{""})
                && !g.isDirty(), "Protect incoming links");
        require(g.setVariantParameters(math, NodeGraph.Kind.MULTIPLY, null, new String[]{"0", "2"})
                && math.kind == NodeGraph.Kind.MULTIPLY && math.dataSource(0) == read
                && write.dataSource(0) == math && comparison.dataSource(0) == math, "Preserve compatible links");
        require(g.setVariantParameters(comparison, NodeGraph.Kind.GREATER, null, new String[]{"0", "3"})
                && comparison.dataSource(0) == math, "Comparison switches numeric ports");
        require(g.preview().code.contains(" * "), "New operation emitted");
        NodeGraph.Node other = g.add(NodeGraph.Kind.SET_NUMBER, 50, 50);
        g.markSaved();
        require(!g.setVariantParameters(other, NodeGraph.Kind.SET_BOOLEAN, "bad name", new String[]{"true"})
                && other.kind == NodeGraph.Kind.SET_NUMBER && !g.isDirty(), "Atomic validation");
        require(g.setVariantParameters(other, NodeGraph.Kind.SET_BOOLEAN, "alive", new String[]{"true"})
                && other.kind == NodeGraph.Kind.SET_BOOLEAN, "Change variable type");
        try {
            String encoded = NodeGraphStore.encode(g);
            NodeGraph decoded = NodeGraphStore.decode(encoded);
            require(NodeGraphStore.encode(decoded).equals(encoded)
                    && decoded.preview().code.equals(g.preview().code), "Legacy kind serialization round trip");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        NodeGraph.Node equal = g.add(NodeGraph.Kind.EQUAL_NUMBER, 60, 60);
        require(g.setVariantParameters(equal, NodeGraph.Kind.EQUAL_NUMBER, null, new String[]{"10", "10.0"})
                && "true".equals(equal.previewBoolean(new String[]{"10", "10.0"})), "Numeric equality");
        require(g.setVariantParameters(equal, NodeGraph.Kind.NOT_EQUAL_BOOLEAN, null, new String[]{"true", "false"})
                && "true".equals(equal.previewBoolean(new String[]{"true", "false"})), "Boolean inequality");
        require(g.setVariantParameters(equal, NodeGraph.Kind.EQUAL, null, new String[]{"10", "10.0"})
                && "false".equals(equal.previewBoolean(new String[]{"10", "10.0"})), "Legacy text equality");
        int families = 0;
        for (NodeGraph.Kind kind : NodeGraph.Kind.values())
            if (kind.isConfigurableVariant() && kind.catalogKind() == kind) families++;
        require(families == 15, "Fifteen configurable families including game math");
    }

    private static void checkConnectedCreation() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node root = g.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node number = g.add(NodeGraph.Kind.NUMBER, 0, 0);
        g.markSaved();
        require(g.newConnectionInput(root, 0, NodeGraph.Kind.PRINT) == -1
                && g.newConnectionInput(number, 0, NodeGraph.Kind.ADD) == 0
                && g.newConnectionInput(number, 0, NodeGraph.Kind.SET_TEXT) == -2, "Compatible suggestions");
        require(g.addConnected(number, 0, NodeGraph.Kind.ADD, 2, 0, 0) == null
                && g.nodes().size() == 2 && !g.isDirty(), "Invalid suggestion stays atomic");
        NodeGraph.Node sum = g.addConnected(number, 0, NodeGraph.Kind.ADD, 1, 10, 10);
        require(sum != null && sum.dataSource(1) == number && sum.dataSource(0) == null, "Chosen data port");
        NodeGraph.Node print = g.addConnected(root, 0, NodeGraph.Kind.PRINT, -1, 20, 20);
        require(print != null && root.next == print, "Execution link");
        g.markSaved();
        require(g.addConnected(root, 0, NodeGraph.Kind.PRINT, -1, 30, 30) == null
                && !g.isDirty() && g.nodes().size() == 4, "Occupied execution output remains intact");
    }

    private static void checkVariableChanges() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node root = g.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node inc = g.add(NodeGraph.Kind.INCREASE_VARIABLE, 10, 10);
        NodeGraph.Node dec = g.add(NodeGraph.Kind.DECREASE_VARIABLE, 20, 20);
        NodeGraph.Node toggle = g.add(NodeGraph.Kind.TOGGLE_VARIABLE, 30, 30);
        NodeGraph.Node number = g.add(NodeGraph.Kind.NUMBER, 40, 40);
        require(inc.inputText(0).equals("1") && dec.inputText(0).equals("1")
                && toggle.kind.inputCount() == 0, "Useful defaults");
        require(g.setText(inc, "score") && g.setText(dec, "score") && g.setText(toggle, "visible")
                && g.setText(number, "2") && g.connect(root, inc)
                && g.connect(inc, dec) && g.connect(dec, toggle)
                && g.connectData(number, dec), "Variable change fixture");
        String lua = g.preview().code;
        require(lua.contains("_cl_variables[\"number:score\"] = (_cl_variables[\"number:score\"] or 0) + (1)")
                && lua.contains("_cl_variables[\"number:score\"] = (_cl_variables[\"number:score\"] or 0) - (2)")
                && lua.contains("_cl_variables[\"boolean:visible\"] = not (_cl_variables[\"boolean:visible\"] or false)")
                && g.preview().isRunnable(), "Update and toggle Lua");
        g.markSaved();
        require(!g.setVariantParameters(dec, NodeGraph.Kind.TOGGLE_VARIABLE, "score", new String[0])
                && dec.dataSource(0) == number && !g.isDirty(), "Never drop connected amount");
        require(g.setVariantParameters(inc, NodeGraph.Kind.TOGGLE_VARIABLE, "visible", new String[0])
                && root.next == inc && inc.next == dec && inc.kind.inputCount() == 0,
                "Switch to toggle without breaking execution");
        require(g.variantDraft(inc, NodeGraph.Kind.DECREASE_VARIABLE).inputText(0).equals("1"),
                "Restore default amount");
        require(g.setVariantParameters(inc, NodeGraph.Kind.DECREASE_VARIABLE, "score", new String[]{"3"})
                && inc.inputText(0).equals("3") && inc.next == dec, "Switch back to numeric");
        try {
            String encoded = NodeGraphStore.encode(g);
            NodeGraph restored = NodeGraphStore.decode(encoded);
            require(encoded.equals(NodeGraphStore.encode(restored))
                    && g.preview().code.equals(restored.preview().code), "Variable changes round trip");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private static void checkMedia() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node load = g.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node draw = g.add(NodeGraph.Kind.DRAW, 0, 0);
        NodeGraph.Node image = g.add(NodeGraph.Kind.IMAGE_LOAD, 0, 0);
        NodeGraph.Node render = g.add(NodeGraph.Kind.IMAGE_DRAW, 0, 0);
        NodeGraph.Node sound = g.add(NodeGraph.Kind.AUDIO_LOAD, 0, 0);
        NodeGraph.Node play = g.add(NodeGraph.Kind.AUDIO_PLAY, 0, 0);
        NodeGraph.Node loop = g.add(NodeGraph.Kind.AUDIO_LOOP, 0, 0);
        NodeGraph.Node volume = g.add(NodeGraph.Kind.AUDIO_VOLUME, 0, 0);
        require(g.setText(image, "player") && g.setText(render, "player")
                && g.setInputText(image, 0, "sprites/player.png")
                && g.setInputText(sound, 0, "music/theme.ogg") && g.setInputText(sound, 1, "true")
                && g.setInputText(render, 2, "90") && g.setInputText(volume, 0, "0.5")
                && g.connect(load, image) && g.connect(image, sound) && g.connect(sound, loop)
                && g.connect(loop, volume) && g.connect(volume, play) && g.connect(draw, render),
                "Media graph");
        String code = g.preview().code;
        require(g.preview().isRunnable() && code.contains("local _cl_media = {}")
                && code.contains("if not _cl_media[\"image:player\"] then")
                && code.contains("love.graphics.newImage(\"sprites/player.png\")")
                && code.contains("love.audio.newSource(\"music/theme.ogg\", (true) and \"stream\" or \"static\")")
                && code.contains("love.graphics.draw(assert(_cl_media[\"image:player\"]")
                && code.contains("math.rad(90), 1)") && code.contains(":setLooping(true)")
                && code.contains(":setVolume(math.max(0, math.min(1, 0.5)))")
                && code.contains(":play()"), "Media Lua: " + code);
        g.markSaved();
        require(!g.setInputText(image, 0, "../player.png")
                && !g.setInputText(image, 0, "/player.png")
                && !g.setInputText(volume, 0, "1.1") && !g.setText(sound, "bad name")
                && !g.isDirty(), "Media input checks");
        require(g.setVariantParameters(play, NodeGraph.Kind.AUDIO_PAUSE, "sound", new String[0])
                && volume.next == play && g.preview().code.contains(":pause()"), "Pause variant");
        require(g.setVariantParameters(play, NodeGraph.Kind.AUDIO_STOP, "sound", new String[0])
                && g.preview().code.contains(":stop()"), "Stop variant");
        try {
            String raw = NodeGraphStore.encode(g);
            NodeGraph restored = NodeGraphStore.decode(raw);
            require(raw.equals(NodeGraphStore.encode(restored))
                    && g.preview().code.equals(restored.preview().code), "Media round trip");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private static void checkListExpressionCache() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node load = g.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node create = g.add(NodeGraph.Kind.TABLE_CREATE, 0, 0);
        NodeGraph.Node append = g.add(NodeGraph.Kind.TABLE_APPEND_NUMBER, 0, 0);
        NodeGraph.Node read = g.add(NodeGraph.Kind.TABLE_GET_NUMBER, 0, 0);
        NodeGraph.Node set = g.add(NodeGraph.Kind.TABLE_SET_NUMBER, 0, 0);
        NodeGraph.Node first = g.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node second = g.add(NodeGraph.Kind.PRINT, 0, 0);
        require(g.connect(load, create) && g.connect(create, append) && g.connect(append, first)
                && g.connect(first, set) && g.connect(set, second)
                && g.connectData(read, first) && g.connectData(read, second), "List cache fixture");
        String lua = g.preview().code;
        require(lua.split(java.util.regex.Pattern.quote("_cl_item(_cl_list(\"items\"), 1, \"number\")"), -1).length == 3,
                "Re-evaluate item after changing list");
        g.markSaved();
        require(!g.setVariantParameters(read, NodeGraph.Kind.TABLE_GET_TEXT, "items", new String[]{"0"})
                && !g.isDirty(), "Reject invalid typed read draft");

        NodeGraph lazy = new NodeGraph();
        NodeGraph.Node root = lazy.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node and = lazy.add(NodeGraph.Kind.AND, 0, 0);
        NodeGraph.Node item = lazy.add(NodeGraph.Kind.TABLE_GET_BOOLEAN, 0, 0);
        NodeGraph.Node print = lazy.add(NodeGraph.Kind.PRINT, 0, 0);
        require(lazy.connect(root, print) && lazy.connectData(and, print)
                && lazy.connectData(item, and, 1) && lazy.usesLazyExpressions(), "Lazy list read");
        require(lazy.preview().code.contains("(false) and (_cl_calc[3]())"),
                "Boolean short circuit guards list lookup");
        try {
            String raw = NodeGraphStore.encode(lazy);
            require(raw.startsWith("CLNODE6\n") && NodeGraphStore.decode(raw).preview().code.equals(lazy.preview().code),
                    "Lazy list read round trip");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private static void checkLists() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node load = g.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node create = g.add(NodeGraph.Kind.TABLE_CREATE, 0, 0);
        NodeGraph.Node append = g.add(NodeGraph.Kind.TABLE_APPEND_BOOLEAN, 0, 0);
        NodeGraph.Node set = g.add(NodeGraph.Kind.TABLE_SET_BOOLEAN, 0, 0);
        NodeGraph.Node read = g.add(NodeGraph.Kind.TABLE_GET_BOOLEAN, 0, 0);
        NodeGraph.Node size = g.add(NodeGraph.Kind.TABLE_LENGTH, 0, 0);
        NodeGraph.Node print = g.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node printSize = g.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node remove = g.add(NodeGraph.Kind.TABLE_REMOVE, 0, 0);
        require(g.connect(load, create) && g.connect(create, append) && g.connect(append, set)
                && g.connect(set, print) && g.connect(print, remove) && g.connect(remove, printSize)
                && g.connectData(read, print) && g.connectData(size, printSize)
                && g.setInputText(set, 1, "true"), "List fixture");
        String code = g.preview().code;
        require(g.preview().isRunnable() && code.contains("_cl_lists[\"items\"] = {}")
                && code.contains("table.insert(_cl_list(\"items\"), false)")
                && code.contains("_cl_list(\"items\")[_cl_index(_cl_list(\"items\"), 1)] = true")
                && code.contains("_cl_item(_cl_list(\"items\"), 1, \"boolean\")")
                && code.contains("table.remove(_cl_list(\"items\"), _cl_index(_cl_list(\"items\"), 1))")
                && code.contains("print((#_cl_list(\"items\")))"), "List Lua: " + code);
        g.markSaved();
        require(!g.setInputText(read, 0, "0") && !g.setInputText(read, 0, "1.5")
                && !g.setText(create, "bad name") && !g.isDirty(), "Reject invalid list parameters");
        require(g.setVariantParameters(append, NodeGraph.Kind.TABLE_APPEND_TEXT, "items", new String[]{"item"})
                && append.next == set, "Switch append type");
        try {
            String raw = NodeGraphStore.encode(g);
            NodeGraph restored = NodeGraphStore.decode(raw);
            require(raw.equals(NodeGraphStore.encode(restored))
                    && restored.preview().code.equals(g.preview().code), "List round trip");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private static void checkPhysicsContact() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node update = g.add(NodeGraph.Kind.UPDATE, 0, 0);
        NodeGraph.Node step = g.add(NodeGraph.Kind.PHYSICS_STEP, 0, 0);
        NodeGraph.Node velocity = g.add(NodeGraph.Kind.PHYSICS_VELOCITY, 0, 0);
        NodeGraph.Node impulse = g.add(NodeGraph.Kind.PHYSICS_IMPULSE, 0, 0);
        NodeGraph.Node touching = g.add(NodeGraph.Kind.PHYSICS_TOUCHING, 0, 0);
        NodeGraph.Node and = g.add(NodeGraph.Kind.AND, 0, 0);
        NodeGraph.Node print = g.add(NodeGraph.Kind.PRINT, 0, 0);
        require(g.connect(update, step) && g.connect(step, velocity) && g.connect(velocity, impulse)
                && g.connect(impulse, print) && g.connectData(touching, and, 1)
                && g.connectData(and, print), "Contact fixture");
        String lua = g.preview().code;
        require(g.usesLazyExpressions() && lua.contains("_cl_body(\"body\"):setLinearVelocity(0, 0)")
                && lua.contains("_cl_body(\"body\"):applyLinearImpulse(0, -100)")
                && lua.contains("_cl_body(\"body\"):isTouching(_cl_body(\"ground\"))")
                && lua.contains("(false) and (_cl_calc[5]())"), "Lazy contact and movement Lua");
    }

    private static void checkFrameSequence() {
        NodeGraph graph = new NodeGraph();
        NodeGraph.Node load = graph.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node image = graph.add(NodeGraph.Kind.IMAGE_LOAD, 0, 0);
        NodeGraph.Node animation = graph.add(NodeGraph.Kind.ANIMATION_CREATE, 0, 0);
        require(graph.connect(load, image) && graph.connect(image, animation), "Sequence fixture");
        String legacy = graph.preview().code;
        require(!legacy.contains("_cl_create_animation_sequence"), "Legacy animation Lua unchanged");
        require(graph.setVariantParameters(animation, NodeGraph.Kind.ANIMATION_CREATE_SEQUENCE, "animation",
                new String[]{"image", "32", "32", "3, 1, 7", "8"}), "Select ordered frames");
        String generated = graph.preview().code;
        require(generated.contains("_cl_create_animation_sequence(\"animation\", \"image\", 32, 32, \"3,1,7\", 8)"),
                "Selected frame order emitted");
        require(NodeGraph.Kind.ANIMATION_CREATE_SEQUENCE.catalogKind() == NodeGraph.Kind.ANIMATION_CREATE,
                "Selection shares animation catalog entry");
        graph.markSaved();
        require(!graph.setInputText(animation, 3, "1,1") && !graph.setInputText(animation, 3, "0,2")
                && !graph.setInputText(animation, 3, "1,,2") && !graph.isDirty(), "Reject invalid frame sequences");
        try {
            String saved = NodeGraphStore.encode(graph);
            require(NodeGraphStore.decode(saved).preview().code.equals(generated), "Selected frames round trip");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
        require(graph.setVariantParameters(animation, NodeGraph.Kind.ANIMATION_CREATE, "animation",
                new String[]{"image", "32", "32", "4", "8"}) && graph.preview().code.equals(legacy),
                "Reset to original count-based Lua");
        NodeGraph.Node number = graph.add(NodeGraph.Kind.NUMBER, 0, 0);
        require(graph.connectData(number, animation, 3)
                && !graph.canChangeVariant(animation, NodeGraph.Kind.ANIMATION_CREATE_SEQUENCE),
                "Do not remove a connected count");
    }

    private static void checkPhysicsAndAnimation() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node load = g.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node update = g.add(NodeGraph.Kind.UPDATE, 0, 0);
        NodeGraph.Node draw = g.add(NodeGraph.Kind.DRAW, 0, 0);
        NodeGraph.Node world = g.add(NodeGraph.Kind.PHYSICS_WORLD, 0, 0);
        NodeGraph.Node body = g.add(NodeGraph.Kind.PHYSICS_BODY, 0, 0);
        NodeGraph.Node image = g.add(NodeGraph.Kind.IMAGE_LOAD, 0, 0);
        NodeGraph.Node anim = g.add(NodeGraph.Kind.ANIMATION_CREATE, 0, 0);
        NodeGraph.Node step = g.add(NodeGraph.Kind.PHYSICS_STEP, 0, 0);
        NodeGraph.Node advance = g.add(NodeGraph.Kind.ANIMATION_STEP, 0, 0);
        NodeGraph.Node render = g.add(NodeGraph.Kind.ANIMATION_DRAW, 0, 0);
        NodeGraph.Node x = g.add(NodeGraph.Kind.PHYSICS_X, 0, 0);
        NodeGraph.Node angle = g.add(NodeGraph.Kind.PHYSICS_ANGLE, 0, 0);
        require(g.connect(load, world) && g.connect(world, body) && g.connect(body, image)
                && g.connect(image, anim) && g.connect(update, step) && g.connect(step, advance)
                && g.connect(draw, render) && g.connectData(x, render, 0)
                && g.connectData(angle, render, 2), "Physics and animation fixture");
        String code = g.preview().code;
        require(g.preview().isRunnable() && code.contains("love.physics.newWorld(0, 500, true)")
                && code.contains("_cl_create_body(\"body\", 100, 100, 32, 32, true)")
                && code.contains(":update(love.timer.getDelta())")
                && code.contains("_cl_create_animation(\"animation\", \"image\", 32, 32, 4, 8)")
                && code.contains("_cl_step_animation(\"animation\")")
                && code.contains("_cl_draw_animation(\"animation\", _cl_body(\"body\"):getX(), 0, math.deg(_cl_body(\"body\"):getAngle()), 1)")
                && code.contains("love.graphics.newQuad("), "Physics and animation Lua: " + code);
        g.markSaved();
        require(!g.setInputText(body, 2, "0") && !g.setInputText(anim, 3, "1025")
                && !g.setInputText(anim, 1, "1.5") && !g.setInputText(anim, 4, "0")
                && !g.setInputText(anim, 4, "1001")
                && !g.isDirty(), "Invalid physics/animation parameters");
        try {
            String raw = NodeGraphStore.encode(g);
            require(raw.equals(NodeGraphStore.encode(NodeGraphStore.decode(raw)))
                    && NodeGraphStore.decode(raw).preview().code.equals(code), "Physics/animation round trip");
        } catch (java.io.IOException e) { throw new AssertionError(e); }
    }

    private static void checkUpdateDelta() {
        NodeGraph g = new NodeGraph();
        NodeGraph.Node update = g.add(NodeGraph.Kind.UPDATE, 0, 0);
        require(update.kind.isEvent() && !update.kind.isValue() && update.kind.executionOutputCount() == 1
                && update.kind.outputCount() == 2 && update.kind.dataOutputPort() == 1
                && update.kind.dataOutputType == NodeGraph.ValueType.NUMBER, "Independent dt and execution outputs");
        NodeGraph.Node math = g.addConnected(update, 1, NodeGraph.Kind.MULTIPLY, 1, 1, 0);
        NodeGraph.Node change = g.addConnected(update, 0, NodeGraph.Kind.INCREASE_VARIABLE, -1, 2, 0);
        require(math != null && change != null && g.setInputText(math, 0, "200")
                && g.connectData(math, change) && g.setText(change, "x"), "Speed times dt fixture");
        require(g.newConnectionInput(update, 1, NodeGraph.Kind.SET_BOOLEAN) == -2
                && g.newConnectionInput(update, 0, NodeGraph.Kind.ADD) == -2
                && g.newConnectionInput(update, 2, NodeGraph.Kind.ADD) == -2, "Reject incompatible outputs");
        require(g.preview().isRunnable() && g.preview().code.contains("function love.update(dt)")
                && g.preview().code.contains("(200) * (dt)"), "Use the callback parameter, not a timer approximation");
        NodeGraph.Node draw = g.add(NodeGraph.Kind.DRAW, 0, 0);
        NodeGraph.Node print = g.add(NodeGraph.Kind.PRINT, 0, 0);
        require(g.connect(draw, print) && g.connectData(math, print), "Shared expression fixture");
        require(g.preview().invalidDeltaScope && !g.preview().isRunnable() && g.preview().code.isEmpty(),
                "Reject dt through indirect dependency in another callback");
        g.disconnectDataInput(print);
        require(g.preview().isRunnable(), "Removing invalid dependency restores runnable graph");
        NodeGraph.Node loop = g.add(NodeGraph.Kind.FOR, 0, 0);
        NodeGraph.Node nested = g.add(NodeGraph.Kind.PRINT, 0, 0);
        require(g.connect(change, loop) && g.connect(loop, nested, 1)
                && g.connectData(update, nested), "Nested update data fixture");
        require(g.preview().isRunnable() && g.preview().code.contains("print(dt)"), "dt is in scope inside update branches");
        g.remove(update);
        require(math.dataSource(1) == null && nested.dataSource() == null, "Removing event removes all dt links");
    }

    private static void checkBodyViewport() {
        NodeGraph graph = new NodeGraph();
        NodeGraph.Node body = graph.add(NodeGraph.Kind.PHYSICS_BODY, 0, 0);
        String[] draft = {"200", "250", "100", "100", "true"};
        String[] values = body.previewGraphics(draft);
        require(values != null && !graph.setInputText(body, 2, "0"), "Body preview validates dimensions");
        NodeGraph.GraphicViewport first = new NodeGraph.GraphicViewport(body.kind, values, 400, 800);
        draft[3] = "600";
        NodeGraph.GraphicViewport taller = new NodeGraph.GraphicViewport(body.kind, body.previewGraphics(draft), 400, 800);
        require(first.minX == 0.375 && first.maxX == 0.625
                && taller.minX == first.minX && taller.maxX == first.maxX
                && first.y == taller.y && taller.visibility() == NodeGraph.GraphicViewport.Visibility.PARTIAL,
                "Height changes do not rescale width; center stays fixed");
        draft[0] = "100";
        draft[1] = "400";
        NodeGraph.GraphicViewport moved = new NodeGraph.GraphicViewport(body.kind, body.previewGraphics(draft), 400, 800);
        require(moved.minX == 0.125 && moved.maxX == 0.375
                && moved.visibility() == NodeGraph.GraphicViewport.Visibility.INSIDE, "Center position controls body bounds");
        draft[0] = "1000";
        require(new NodeGraph.GraphicViewport(body.kind, body.previewGraphics(draft), 800, 400)
                .visibility() == NodeGraph.GraphicViewport.Visibility.OUTSIDE, "Offscreen body");
        NodeGraph.Node runtime = graph.add(NodeGraph.Kind.GET_NUMBER, 0, 0);
        require(graph.connectData(runtime, body, 0) && body.previewGraphics(draft) == null,
                "Runtime-dependent body position cannot be previewed");
    }

    public static void main(String[] args) {
        checkBodyViewport();
        checkUpdateDelta();
        checkPhysicsAndAnimation();
        checkFrameSequence();
        checkPhysicsContact();
        checkLists();
        checkListExpressionCache();
        checkMedia();
        checkVariableChanges();
        checkConnectedCreation();
        checkConfigurableVariants();
        checkPlacementAndArrangementBounds();
        checkOrganization();
        checkIndependentNodesAndDuplication();
        checkStructuredFlow();
        checkBooleanOperators();
        checkConnectionSelection();
        checkGraphicPreviews();
        checkMathPreviews();
        checkMathFunctions();
        checkGameMath();
        checkMathDiagrams();
        checkMathVariants();
        for (int step = 0; step <= 10; step++) {
            String expected = step == 0 ? "0" : step == 10 ? "1" : "0." + step;
            require(expected.equals(NodeGraph.scrubUnit("0", step))
                    && expected.equals(NodeGraph.scrubUnit("1", step - 10)), "Tenths in both directions");
        }
        require("0.45".equals(NodeGraph.scrubUnit("0,35", 1))
                && "0.25".equals(NodeGraph.scrubUnit("0.35", -1))
                && "0,35".equals(NodeGraph.scrubUnit("0,35", 0)), "Preserve typed precision");
        require("0".equals(NodeGraph.scrubUnit("0.05", -1))
                && "1".equals(NodeGraph.scrubUnit("0.95", 1))
                && "1".equals(NodeGraph.scrubUnit("0", Long.MAX_VALUE)), "Clamp unit scrub");
        require(NodeGraph.scrubUnit(".", 1) == null && NodeGraph.inUnitInterval(".35")
                && NodeGraph.inUnitInterval("1e-1") && !NodeGraph.inUnitInterval("-0.01")
                && !NodeGraph.inUnitInterval("1.00000000000000001")
                && !NodeGraph.inUnitInterval("NaN"), "Unit interval validation");
        require("83".equals(NodeGraph.ScrubStep.WHOLE.adjust("80", 3)), "Scrub increases");
        require("-2.5".equals(NodeGraph.ScrubStep.WHOLE.adjust("0.5", -3)), "Scrub preserves fractions and sign");
        require("-0.3".equals(NodeGraph.ScrubStep.WHOLE.adjust("0.7", -1)), "Scrub avoids binary rounding artifacts");
        require("1,5".equals(NodeGraph.ScrubStep.WHOLE.adjust("1,5", 0)), "Zero motion preserves input");
        require("2.5".equals(NodeGraph.ScrubStep.WHOLE.adjust("1,5", 1)), "Decimal keyboard normalization");
        require(NodeGraph.ScrubStep.WHOLE.adjust("invalid", 1) == null, "Invalid text remains editable");
        require("1e308".equals(NodeGraph.ScrubStep.WHOLE.adjust("1e308", 20)), "Finite extreme remains intact");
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
        checkParameterDrafts();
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
        NodeGraph math = new NodeGraph();
        NodeGraph.Node root = math.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node result = math.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node sum = math.add(NodeGraph.Kind.ADD, 0, 0);
        NodeGraph.Node product = math.add(NodeGraph.Kind.MULTIPLY, 0, 0);
        NodeGraph.Node number = math.add(NodeGraph.Kind.NUMBER, 0, 0);
        NodeGraph.Node text = math.add(NodeGraph.Kind.TEXT, 0, 0);
        require(math.setText(number, "100") && math.setInputText(sum, 1, "50"), "Math parameters");
        require(!math.setInputText(sum, 1, "bad") && !math.setInputText(sum, -1, "0"), "Invalid fallback");
        require(!math.connectData(text, sum, 0) && !math.connectData(number, sum, 2), "Typed indexed ports");
        require(math.connectData(number, sum, 0) && math.connectData(sum, product, 0)
                && math.connectData(sum, product, 1), "Multi-input and shared source");
        require(!math.connectData(product, sum, 1), "Reject transitive data cycle");
        require(math.connect(root, result) && math.connectData(product, result), "Math output into print");
        require(math.preview().code.equals("function love.load()\n    local _cl_values = {}\n"
                + "    _cl_values[3] = (100) + (50)\n    _cl_values[4] = (_cl_values[3]) * (_cl_values[3])\n"
                + "    print(_cl_values[4])\nend\n"), "Dependency-ordered generated Lua");
        math.markSaved();
        require(math.connectData(sum, product, 1) && !math.isDirty(), "Unchanged data link");
        math.disconnectDataInput(product, 0);
        require(product.dataSource(0) == null && product.dataSource(1) == sum, "Independent ports");
        math.remove(sum);
        require(product.dataSource(1) == null && result.dataSource() == product, "Selective deletion cleanup");
        for (NodeGraph.Kind kind : new NodeGraph.Kind[]{NodeGraph.Kind.ADD, NodeGraph.Kind.SUBTRACT,
                NodeGraph.Kind.MULTIPLY, NodeGraph.Kind.DIVIDE, NodeGraph.Kind.MODULO, NodeGraph.Kind.POWER}) {
            NodeGraph graph = new NodeGraph();
            NodeGraph.Node eventRoot = graph.add(NodeGraph.Kind.LOAD, 0, 0);
            NodeGraph.Node op = graph.add(kind, 0, 0);
            NodeGraph.Node out = graph.add(NodeGraph.Kind.PRINT, 0, 0);
            require(graph.connect(eventRoot, out) && graph.connectData(op, out), "Operator connection");
            require(graph.setInputText(op, 0, "-2") && graph.setInputText(op, 1, "3"), "Operator operands");
            require(graph.preview().code.contains("(-2) " + kind.operator + " (3)"), "Operator precedence");
        }
        NodeGraph bounded = new NodeGraph();
        NodeGraph.Node entry = bounded.add(NodeGraph.Kind.UPDATE, 0, 0);
        NodeGraph.Node printResult = bounded.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node previous = bounded.add(NodeGraph.Kind.NUMBER, 0, 0);
        for (int i = 0; i < 180; i++) {
            NodeGraph.Node op = bounded.add(NodeGraph.Kind.ADD, 0, 0);
            require(bounded.connectData(previous, op, 0) && bounded.connectData(previous, op, 1), "Shared dependency");
            previous = op;
        }
        require(bounded.connect(entry, printResult) && bounded.connectData(previous, printResult), "Large DAG");
        require(bounded.preview().code.length() < 20000, "Bounded Lua output for repeated dependencies");
        NodeGraph variables = new NodeGraph();
        NodeGraph.Node init = variables.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node updateEvent = variables.add(NodeGraph.Kind.UPDATE, 0, 0);
        NodeGraph.Node initialize = variables.add(NodeGraph.Kind.SET_NUMBER, 0, 0);
        NodeGraph.Node getScore = variables.add(NodeGraph.Kind.GET_NUMBER, 0, 0);
        NodeGraph.Node increment = variables.add(NodeGraph.Kind.ADD, 0, 0);
        NodeGraph.Node before = variables.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node assign = variables.add(NodeGraph.Kind.SET_NUMBER, 0, 0);
        NodeGraph.Node after = variables.add(NodeGraph.Kind.PRINT, 0, 0);
        require(variables.setText(initialize, "score") && variables.setText(getScore, "score")
                && variables.setText(assign, "score"), "Named variable references");
        require(!variables.setText(getScore, "") && !variables.setText(getScore, "x; print(2)")
                && !variables.setText(getScore, "a".repeat(65)), "Reject invalid names");
        require(variables.setInputText(initialize, 0, "10")
                && variables.setInputText(increment, 1, "1"), "Numeric defaults");
        require(variables.connect(init, initialize) && variables.connect(updateEvent, before)
                && variables.connect(before, assign) && variables.connect(assign, after), "Variable execution");
        require(variables.connectData(getScore, increment, 0)
                && variables.connectData(increment, before)
                && variables.connectData(increment, assign)
                && variables.connectData(increment, after), "Read and update dependencies");
        require(!variables.connectData(variables.add(NodeGraph.Kind.GET_TEXT, 0, 0), assign),
                "Typed assignments");
        String variableCode = variables.preview().code;
        require(variables.preview().isRunnable(), "Runnable variable graph");
        require(variableCode.equals("local _cl_variables = {}\n\nfunction love.load()\n"
                + "    _cl_variables[\"number:score\"] = 10\nend\n\nfunction love.update(dt)\n"
                + "    local _cl_values = {}\n"
                + "    _cl_values[5] = ((_cl_variables[\"number:score\"] or 0)) + (1)\n"
                + "    print(_cl_values[5])\n    _cl_variables[\"number:score\"] = _cl_values[5]\n"
                + "    _cl_values[5] = ((_cl_variables[\"number:score\"] or 0)) + (1)\n"
                + "    print(_cl_values[5])\nend\n"), "Refresh dependent math after assignment: " + variableCode);
        NodeGraph typed = new NodeGraph();
        NodeGraph.Node eventRoot = typed.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node setText = typed.add(NodeGraph.Kind.SET_TEXT, 0, 0);
        NodeGraph.Node setBool = typed.add(NodeGraph.Kind.SET_BOOLEAN, 0, 0);
        NodeGraph.Node readText = typed.add(NodeGraph.Kind.GET_TEXT, 0, 0);
        NodeGraph.Node readBool = typed.add(NodeGraph.Kind.GET_BOOLEAN, 0, 0);
        NodeGraph.Node printText = typed.add(NodeGraph.Kind.PRINT, 0, 0);
        NodeGraph.Node printBool = typed.add(NodeGraph.Kind.PRINT, 0, 0);
        require(typed.setInputText(setText, 0, "a\"b") && typed.setInputText(setBool, 0, "true")
                && !typed.setInputText(setBool, 0, "yes"), "Typed assignments");
        require(typed.connect(eventRoot, setText) && typed.connect(setText, setBool)
                && typed.connect(setBool, printText) && typed.connect(printText, printBool), "Execution");
        require(typed.connectData(readText, printText) && typed.connectData(readBool, printBool), "Reads");
        require(typed.preview().code.contains("_cl_variables[\"text:value\"] = \"a\\\"b\"")
                && typed.preview().code.contains("_cl_variables[\"boolean:value\"] = true")
                && typed.preview().code.contains("(_cl_variables[\"boolean:value\"] or false)")
                && typed.preview().code.contains("(_cl_variables[\"text:value\"] or \"\")"), "Typed namespaces");
        NodeGraph noEvent = new NodeGraph();
        noEvent.add(NodeGraph.Kind.GET_NUMBER, 0, 0);
        require(noEvent.preview().code.isEmpty() && !noEvent.preview().isRunnable(), "No event remains non-runnable");
        NodeGraph saved = new NodeGraph();
        NodeGraph.Node savedEvent = saved.add(NodeGraph.Kind.LOAD, 0, 0);
        NodeGraph.Node savedPrint = saved.add(NodeGraph.Kind.PRINT, 0, 0);
        require(saved.connect(savedEvent, savedPrint) && saved.setText(savedPrint, "old"), "Saved example");
        saved.markSaved();
        NodeGraph.SourceBinding binding = new NodeGraph.SourceBinding(saved.preview().code, "old diagram");
        require(binding.matchesSource(saved.preview().code) && binding.matchesMetadata("old diagram"), "Synchronized");
        require(!binding.matchesSource("function love.draw() end") && !saved.isDirty(), "External Lua is not a diagram edit");
        require(!binding.matchesSource(null) && !binding.matchesMetadata("external diagram"), "Unavailable or replaced files");
        require(saved.setText(savedPrint, "new") && saved.isDirty(), "Real edit");
        require(!binding.matchesSource(saved.preview().code), "Generated draft differs from persisted source");
        require(binding.matchesSource("function love.load()\n    print(\"old\")\nend\n"), "Baseline is not the draft");
        NodeGraph.SourceBinding empty = new NodeGraph.SourceBinding("manual Lua", null);
        require(empty.matchesSource("manual Lua") && empty.matchesMetadata(null), "New diagram baseline");
        require(!empty.matchesSource("new Lua") && !empty.matchesMetadata("external metadata"), "New diagram conflict");
        NodeGraph swatches = new NodeGraph();
        NodeGraph.Node swatchColor = swatches.add(NodeGraph.Kind.GRAPHICS_COLOR, 0, 0);
        NodeGraph.Node swatchBackground = swatches.add(NodeGraph.Kind.GRAPHICS_BACKGROUND, 0, 0);
        NodeGraph.Node swatchLiteral = swatches.add(NodeGraph.Kind.NUMBER, 0, 0);
        NodeGraph.Node swatchDynamic = swatches.add(NodeGraph.Kind.GRAPHICS_WIDTH, 0, 0);
        require(swatchColor.previewColor() == 0xFFFFFFFF
                && swatchBackground.previewColor() == 0xFF000000, "Default color previews");
        require(swatches.setInputText(swatchColor, 0, "0.5")
                && swatches.setInputText(swatchColor, 1, "2")
                && swatches.setInputText(swatchColor, 2, "-1")
                && swatches.setInputText(swatchColor, 3, "0.5")
                && swatchColor.previewColor() == 0x8080FF00, "Preview clamps channels and preserves alpha");
        require(swatches.setText(swatchLiteral, "0.25")
                && swatches.connectData(swatchLiteral, swatchColor, 0)
                && swatchColor.previewColor() == 0x8040FF00, "Connected numeric literal");
        require(swatches.setText(swatchLiteral, "0.75")
                && swatchColor.previewColor() == 0x80BFFF00, "Preview follows literal edits");
        require(swatches.connectData(swatchDynamic, swatchColor, 1)
                && swatchColor.previewColor() == null, "Dynamic channel is not guessed");
        swatches.disconnectDataInput(swatchColor, 1);
        require(swatchColor.previewColor() == 0x80BFFF00
                && swatchLiteral.previewColor() == null, "Fallback resumes after disconnection");
        swatches.markSaved();
        swatchColor.previewColor();
        require(!swatches.isDirty(), "Color preview must not modify graph");
        String[] colorDraft = {"0.5", "0.2", "0.3", "0.4"};
        require(swatchColor.previewColor(colorDraft) == 0x66BF334D,
                "Draft uses connected literal, with unconnected values previewed");
        require(!swatches.isDirty() && swatchColor.inputText(1).equals("2"),
                "Preview does not mutate stored channels");
        require(!swatches.setColorInputs(swatchColor, new String[]{"0.9", "0.2", "0.3", "0.4"})
                && !swatches.isDirty(), "Connected fallback is protected");
        require(!swatches.setColorInputs(swatchColor, new String[]{"0.5", "0.2", "invalid", "0.4"})
                && swatchColor.inputText(1).equals("2") && !swatches.isDirty(),
                "Invalid draft does not partially apply");
        require(!swatches.setColorInputs(swatchColor, new String[]{"0.5", "1.01", "0.3", "0.4"})
                && !swatches.isDirty(), "New channels must be within normalized range");
        require(swatches.setColorInputs(swatchColor, new String[]{"0.5", "2", "-1", "0.5"})
                && !swatches.isDirty(), "Opening and applying preserves legacy values");
        require(swatches.setColorInputs(swatchColor, colorDraft)
                && swatches.isDirty() && swatchColor.previewColor() == 0x66BF334D
                && swatchColor.inputText(0).equals("0.5"), "Apply all editable channels together");
        swatches.markSaved();
        require(swatches.setColorInputs(swatchColor, colorDraft) && !swatches.isDirty(),
                "Unchanged color draft is a no-op");
        require(swatches.setColorInputs(swatchBackground, new String[]{"0.075", "0.125", "0.105", "1"})
                && swatchBackground.inputText(0).equals("0.075"), "Preserve precise channel values");
        System.out.println("Node graph and Lua preview checks passed");
    }
}
