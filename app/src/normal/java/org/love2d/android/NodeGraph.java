package org.love2d.android;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** In-memory execution graph. Does not read or modify project files. */
final class NodeGraph {
    enum Category { EVENTS, VALUES, VARIABLES, MATH, DEBUG }

    enum ValueType { TEXT, NUMBER, BOOLEAN, ANY;
        boolean accepts(ValueType output) {
            return output != null && (this == ANY || this == output);
        }
    }

    static final class Input {
        final String name;
        final ValueType type;
        final String fallback;
        Input(String name, ValueType type, String fallback) {
            this.name = name; this.type = type; this.fallback = fallback;
        }
    }

    enum Kind {
        LOAD("love.load", ""), UPDATE("love.update", "dt"),
        DRAW("love.draw", ""),
        KEY_PRESSED("love.keypressed", "key, scancode, isrepeat"),
        KEY_RELEASED("love.keyreleased", "key, scancode"),
        MOUSE_PRESSED("love.mousepressed", "x, y, button, istouch, presses"),
        MOUSE_RELEASED("love.mousereleased", "x, y, button, istouch, presses"),
        TOUCH_PRESSED("love.touchpressed", "id, x, y, dx, dy, pressure"),
        TOUCH_MOVED("love.touchmoved", "id, x, y, dx, dy, pressure"),
        TOUCH_RELEASED("love.touchreleased", "id, x, y, dx, dy, pressure"),
        FOCUS("love.focus", "focus"),
        RESIZE("love.resize", "w, h"),
        TEXT("string", ValueType.TEXT), NUMBER("number", ValueType.NUMBER),
        BOOLEAN("boolean", ValueType.BOOLEAN),

        GET_NUMBER("get_number", ValueType.NUMBER, false),
        SET_NUMBER("set_number", ValueType.NUMBER, true),
        GET_TEXT("get_text", ValueType.TEXT, false),
        SET_TEXT("set_text", ValueType.TEXT, true),
        GET_BOOLEAN("get_boolean", ValueType.BOOLEAN, false),
        SET_BOOLEAN("set_boolean", ValueType.BOOLEAN, true),
        ADD("add", "+", "0"), SUBTRACT("subtract", "-", "0"),
        MULTIPLY("multiply", "*", "0"), DIVIDE("divide", "/", "1"),
        MODULO("modulo", "%", "1"), POWER("power", "^", "1"),
        PRINT("print", null, Category.DEBUG, ValueType.TEXT, null, null,
                new Input("value", ValueType.ANY, ""));
        final String title;
        final boolean input;
        final String callbackParameters;
        final Category category;
        final ValueType parameterType, dataOutputType;
        final String operator;
        private final Input[] inputs;

        Kind(String title, String callbackParameters) {
            this(title, callbackParameters, Category.EVENTS, null, null, null);
        }
        Kind(String title, ValueType type) {
            this(title, null, Category.VALUES, type, type, null);
        }
        Kind(String title, ValueType variableType, boolean write) {
            this(title, null, Category.VARIABLES, ValueType.TEXT,
                    write ? null : variableType, null,
                    write ? new Input[]{new Input("value", variableType, defaultValue(variableType))}
                            : new Input[0]);
        }
        Kind(String title, String operator, String rightDefault) {
            this(title, null, Category.MATH, null, ValueType.NUMBER, operator,
                    new Input("A", ValueType.NUMBER, "0"),
                    new Input("B", ValueType.NUMBER, rightDefault));
        }
        Kind(String title, String callbackParameters, Category category,
                ValueType parameterType, ValueType dataOutputType, String operator, Input... inputs) {
            this.title = title;
            this.callbackParameters = callbackParameters;
            this.input = callbackParameters == null && dataOutputType == null;
            this.category = category;
            this.parameterType = parameterType;
            this.dataOutputType = dataOutputType;
            this.operator = operator;
            this.inputs = inputs;
        }
        int inputCount() { return inputs.length; }
        Input inputAt(int index) { return inputs[index]; }

        boolean isVariable() { return category == Category.VARIABLES; }
        ValueType variableType() { return input ? inputAt(0).type : dataOutputType; }
        boolean isEvent() { return callbackParameters != null; }
        boolean isValue() { return dataOutputType != null; }
        boolean hasExecutionOutput() { return isEvent() || input; }
    }
    static final int MAX_NODES = 200;
    static final class Node {
        final Kind kind;
        float x, y;
        Node next;

        private final Node[] sources;
        private final String[] fallbacks;
        private String text;
        Node dataSource() { return sources.length == 0 ? null : sources[0]; }
        Node dataSource(int port) { return sources[port]; }
        String text() { return text; }
        String inputText(int port) { return kind == Kind.PRINT ? text : fallbacks[port]; }
        Node(Kind kind, float x, float y) {
            this.kind = kind; this.x = x; this.y = y;
            sources = new Node[kind.inputCount()];
            fallbacks = new String[kind.inputCount()];
            for (int i = 0; i < fallbacks.length; i++) fallbacks[i] = kind.inputAt(i).fallback;
            text = kind.isVariable() ? "value" : defaultValue(kind.parameterType);
        }
    }
    private static String defaultValue(ValueType type) {
        return type == ValueType.NUMBER ? "0" : type == ValueType.BOOLEAN ? "false" : "";
    }

    private final ArrayList<Node> nodes = new ArrayList<>();
    private final List<Node> readOnly = Collections.unmodifiableList(nodes);
    List<Node> nodes() { return readOnly; }
    private boolean dirty;
    boolean isDirty() { return dirty; }
    void markSaved() { dirty = false; }
    /** The persisted association is independent of in-memory diagram edits. */
    static final class SourceBinding {
        final String source, metadata;
        final boolean detached;
        SourceBinding(String source, String metadata) {
            this(source, metadata, false);
        }
        SourceBinding(String source, String metadata, boolean detached) {
            this.source = source;
            this.metadata = metadata;
            this.detached = detached;
        }

        boolean matchesSource(String current) {
            return source != null && source.equals(current);
        }

        boolean matchesMetadata(String current) {
            return java.util.Objects.equals(metadata, current);
        }
    }

    private static boolean validPosition(float value) {
        return !Float.isNaN(value) && !Float.isInfinite(value) && Math.abs(value) <= 1000000f;
    }

    boolean move(Node node, float x, float y) {
        if (!nodes.contains(node) || !validPosition(x) || !validPosition(y)) return false;
        if (node.x != x || node.y != y) {
            node.x = x;
            node.y = y;
            dirty = true;
        }
        return true;
    }

    Node add(Kind kind, float x, float y) {
        if (kind == null || nodes.size() >= MAX_NODES || !validPosition(x) || !validPosition(y)) return null;
        if (kind.isEvent()) for (Node n : nodes) if (n.kind == kind) return null;
        Node node = new Node(kind, x, y);
        nodes.add(node);
        dirty = true;
        return node;
    }

    boolean connect(Node from, Node to) {
        if (from == null || to == null || from == to || !nodes.contains(from)
                || !nodes.contains(to) || !from.kind.hasExecutionOutput() || !to.kind.input) return false;
        if (from.next == to) return true;
        if (from.next != null) return false;
        for (Node n : nodes) if (n.next == to) return false;
        for (Node n = to; n != null; n = n.next) if (n == from) return false;
        from.next = to;
        dirty = true;
        return true;
    }


    // Data links form an acyclic graph independent of the execution chain.
    boolean connectData(Node from, Node to) { return connectData(from, to, 0); }

    boolean connectData(Node from, Node to, int port) {
        if (from == null || to == null || from == to || !nodes.contains(from)
                || !nodes.contains(to) || port < 0 || port >= to.kind.inputCount()
                || !to.kind.inputAt(port).type.accepts(from.kind.dataOutputType)) return false;
        if (to.sources[port] == from) return true;
        if (to.sources[port] != null || dependsOn(from, to, new java.util.HashSet<>())) return false;
        to.sources[port] = from;
        dirty = true;
        return true;
    }

    private boolean dependsOn(Node node, Node target, java.util.Set<Node> visited) {
        if (node == target) return true;
        if (!visited.add(node)) return false;
        for (Node source : node.sources)
            if (source != null && dependsOn(source, target, visited)) return true;
        return false;
    }

    boolean hasDataConsumers(Node from) {
        for (Node n : nodes) for (Node source : n.sources) if (source == from) return true;
        return false;
    }

    boolean hasDataInputs(Node node) {
        for (Node source : node.sources) if (source != null) return true;
        return false;
    }

    void disconnectDataInput(Node node) { disconnectDataInput(node, 0); }
    void disconnectDataInput(Node node, int port) {
        if (nodes.contains(node) && port >= 0 && port < node.sources.length && node.sources[port] != null) {
            node.sources[port] = null;
            dirty = true;
        }
    }

    void disconnectDataOutput(Node node) {
        if (!nodes.contains(node)) return;
        for (Node n : nodes) for (int i = 0; i < n.sources.length; i++)
            if (n.sources[i] == node) disconnectDataInput(n, i);
    }

    static final int MAX_TEXT_LENGTH = 1024;
    static final int MAX_VARIABLE_NAME_LENGTH = 64;
    private static final java.util.regex.Pattern VARIABLE_NAME =
            java.util.regex.Pattern.compile("[A-Za-z_][A-Za-z0-9_]{0,63}");
    private static final java.util.regex.Pattern NUMBER_LITERAL = java.util.regex.Pattern.compile(
            "-?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");

    private static boolean validNumber(String value) {
        if (!NUMBER_LITERAL.matcher(value).matches()) return false;
        try {
            double number = Double.parseDouble(value);
            return !Double.isNaN(number) && !Double.isInfinite(number);
        } catch (NumberFormatException error) { return false; }
    }


    boolean setText(Node node, String value) {
        if (!nodes.contains(node)) return false;
        String valid = validatedText(node.kind.parameterType, value);
        if (valid == null) return false;
        if (node.kind.isVariable() && !VARIABLE_NAME.matcher(valid).matches()) return false;
        if (!node.text.equals(valid)) {
            node.text = valid;
            dirty = true;
        }
        return true;
    }

    boolean setInputText(Node node, int port, String value) {
        if (!nodes.contains(node) || port < 0 || port >= node.kind.inputCount()) return false;
        if (node.kind == Kind.PRINT) return setText(node, value);
        String valid = validatedText(node.kind.inputAt(port).type, value);
        if (valid == null) return false;
        if (!node.fallbacks[port].equals(valid)) {
            node.fallbacks[port] = valid;
            dirty = true;
        }
        return true;
    }

    private static String validatedText(ValueType type, String value) {
        if (type == null || value == null || value.length() > MAX_TEXT_LENGTH) return null;
        if (type == ValueType.NUMBER || type == ValueType.BOOLEAN) {
            value = value.trim();
            if (type == ValueType.NUMBER && !validNumber(value)) return null;
            if (type == ValueType.BOOLEAN && !"true".equals(value) && !"false".equals(value)) return null;
        }
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (Character.isHighSurrogate(ch)) {
                if (++i == value.length() || !Character.isLowSurrogate(value.charAt(i))) return null;
            } else if (Character.isLowSurrogate(ch)) return null;
        }
        return value;
    }

    static final class Preview {
        final String code;
        final int disconnectedActions;
        Preview(String code, int disconnectedActions) {
            this.code = code;
            this.disconnectedActions = disconnectedActions;
        }

        boolean isRunnable() {
            return !code.isEmpty() && disconnectedActions == 0;
        }
    }

    /** Generate deterministic Lua source from event-rooted execution chains only. */
    Preview preview() {
        StringBuilder code = new StringBuilder();
        int disconnected = 0;
        boolean variables = false;
        for (Node node : nodes) {
            if (node.kind.input) disconnected++;
            if (node.kind.isVariable()) variables = true;
        }
        for (Kind kind : Kind.values()) {
            if (!kind.isEvent()) continue;
            for (Node node : nodes) {
                if (node.kind != kind) continue;
                if (code.length() == 0 && variables) code.append("local _cl_variables = {}\n");
                if (code.length() > 0) code.append('\n');
                code.append("function ").append(kind.title)
                        .append('(').append(kind.callbackParameters).append(")\n");
                DataExpressions expressions = new DataExpressions(code);
                for (Node action = node.next; action != null; action = action.next) {
                    String value = expressions.input(action, 0);
                    if (action.kind.isVariable()) {
                        code.append("    ").append(variableAccess(action)).append(" = ").append(value).append('\n');
                        // A calculation may read a variable changed by this action.
                        expressions.invalidate();
                    } else {
                        code.append("    print(").append(value).append(")\n");
                    }
                    disconnected--;
                }
                code.append("end\n");
            }
        }
        return new Preview(code.toString(), disconnected);
    }


    private static String variableAccess(Node node) {
        // Separate type namespaces; names are data, never raw Lua identifiers.
        String key = node.kind.variableType().name().toLowerCase(java.util.Locale.ROOT) + ":" + node.text;
        return "_cl_variables[" + quoteLua(key) + "]";
    }

    // Emit reachable calculations in dependency order, reusing them until a variable write.
    // A single local table avoids exponential expression expansion and Lua's local limit.
    private final class DataExpressions {
        final StringBuilder code;
        final boolean[] emitted = new boolean[nodes.size()];
        boolean tableCreated;
        DataExpressions(StringBuilder code) { this.code = code; }

        String input(Node node, int port) {
            Node source = node.sources[port];
            if (source != null) return output(source);
            return literalLua(node.kind.inputAt(port).type, node.inputText(port));
        }

        void invalidate() { java.util.Arrays.fill(emitted, false); }

        String output(Node node) {
            if (node.kind.isVariable()) {
                ValueType type = node.kind.variableType();
                return "(" + variableAccess(node) + " or " + literalLua(type, defaultValue(type)) + ")";
            }
            if (node.kind.operator == null) return literalLua(node.kind.parameterType, node.text);
            int index = nodes.indexOf(node);
            String name = "_cl_values[" + (index + 1) + "]";
            if (!emitted[index]) {
                String left = input(node, 0), right = input(node, 1);
                if (!tableCreated) {
                    code.append("    local _cl_values = {}\n");
                    tableCreated = true;
                }
                code.append("    ").append(name).append(" = (").append(left).append(") ")
                        .append(node.kind.operator).append(" (").append(right).append(")\n");
                emitted[index] = true;
            }
            return name;
        }
    }

    private static String literalLua(ValueType type, String value) {
        return type == ValueType.TEXT || type == ValueType.ANY ? quoteLua(value) : value;
    }

    /** Lua 5.1/LuaJIT short-string literal; never interpret parameters as code. */
    private static String quoteLua(String value) {
        StringBuilder out = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (ch < 32 || ch == 127) {
                        out.append('\\').append((char) ('0' + ch / 100))
                                .append((char) ('0' + ch / 10 % 10)).append((char) ('0' + ch % 10));
                    } else out.append(ch);
            }
        }
        return out.append('"').toString();
    }

    void disconnect(Node from) {
        if (nodes.contains(from) && from.next != null) {
            from.next = null;
            dirty = true;
        }
    }

    void remove(Node node) {
        if (!nodes.contains(node)) return;
        disconnectDataOutput(node);
        nodes.remove(node);
        for (Node n : nodes) if (n.next == node) n.next = null;
        node.next = null;
        java.util.Arrays.fill(node.sources, null);
        dirty = true;
    }
}
