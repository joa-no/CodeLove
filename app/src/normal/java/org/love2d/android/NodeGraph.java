package org.love2d.android;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** In-memory execution graph. Does not read or modify project files. */
final class NodeGraph {
    enum Category { EVENTS, VALUES, DEBUG }

    enum ValueType { TEXT, NUMBER, BOOLEAN, ANY;
        boolean accepts(ValueType output) {
            return output != null && (this == ANY || this == output);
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
        PRINT("print", null, Category.DEBUG, ValueType.TEXT, ValueType.ANY, null);
        final String title;
        final boolean input;
        final String callbackParameters;
        final Category category;
        final ValueType parameterType, dataInputType, dataOutputType;

        Kind(String title, String callbackParameters) {
            this(title, callbackParameters, Category.EVENTS, null, null, null);
        }
        Kind(String title, ValueType type) {
            this(title, null, Category.VALUES, type, null, type);
        }
        Kind(String title, String callbackParameters, Category category,
                ValueType parameterType, ValueType dataInputType, ValueType dataOutputType) {
            this.title = title;
            this.callbackParameters = callbackParameters;
            this.input = callbackParameters == null && dataOutputType == null;
            this.category = category;
            this.parameterType = parameterType;
            this.dataInputType = dataInputType;
            this.dataOutputType = dataOutputType;
        }

        boolean isEvent() { return callbackParameters != null; }
        boolean isValue() { return dataOutputType != null; }
        boolean hasExecutionOutput() { return isEvent() || input; }
    }
    static final int MAX_NODES = 200;
    static final class Node {
        final Kind kind;
        float x, y;
        Node next;
        private Node dataSource;
        private String text;
        Node dataSource() { return dataSource; }
        String text() { return text; }
        Node(Kind kind, float x, float y) {
            this.kind = kind; this.x = x; this.y = y;
            text = kind.parameterType == ValueType.NUMBER ? "0"
                    : kind.parameterType == ValueType.BOOLEAN ? "false" : "";
        }
    }
    private final ArrayList<Node> nodes = new ArrayList<>();
    private final List<Node> readOnly = Collections.unmodifiableList(nodes);
    List<Node> nodes() { return readOnly; }
    private boolean dirty;
    boolean isDirty() { return dirty; }
    void markSaved() { dirty = false; }
    void markChanged() { dirty = true; }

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

    // A data output may feed multiple inputs; each input accepts one typed source.
    // The initial sources are literals, so no data cycle or execution ordering is possible.
    boolean connectData(Node from, Node to) {
        if (from == null || to == null || from == to || !nodes.contains(from)
                || !nodes.contains(to) || to.kind.dataInputType == null
                || !to.kind.dataInputType.accepts(from.kind.dataOutputType)) return false;
        if (to.dataSource == from) return true;
        if (to.dataSource != null) return false;
        to.dataSource = from;
        dirty = true;
        return true;
    }

    boolean hasDataConsumers(Node from) {
        for (Node n : nodes) if (n.dataSource == from) return true;
        return false;
    }

    void disconnectDataInput(Node node) {
        if (nodes.contains(node) && node.dataSource != null) {
            node.dataSource = null;
            dirty = true;
        }
    }

    void disconnectDataOutput(Node node) {
        if (!nodes.contains(node)) return;
        for (Node n : nodes) if (n.dataSource == node) {
            n.dataSource = null;
            dirty = true;
        }
    }

    static final int MAX_TEXT_LENGTH = 1024;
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
        if (!nodes.contains(node) || node.kind.parameterType == null || value == null
                || value.length() > MAX_TEXT_LENGTH) return false;
        if (node.kind.parameterType != ValueType.TEXT) {
            value = value.trim();
            if (node.kind.parameterType == ValueType.NUMBER && !validNumber(value)) return false;
            if (node.kind.parameterType == ValueType.BOOLEAN
                    && !"true".equals(value) && !"false".equals(value)) return false;
        }
        // Reject malformed UTF-16 rather than producing a corrupted Lua source file.
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (Character.isHighSurrogate(ch)) {
                if (++i == value.length() || !Character.isLowSurrogate(value.charAt(i))) return false;
            } else if (Character.isLowSurrogate(ch)) return false;
        }
        if (!node.text.equals(value)) {
            node.text = value;
            dirty = true;
        }
        return true;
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
        for (Node node : nodes) if (node.kind.input) disconnected++;
        for (Kind kind : Kind.values()) {
            if (!kind.isEvent()) continue;
            for (Node node : nodes) {
                if (node.kind != kind) continue;
                if (code.length() > 0) code.append('\n');
                code.append("function ").append(kind.title)
                        .append('(').append(kind.callbackParameters).append(")\n");
                for (Node action = node.next; action != null; action = action.next) {
                    Node source = action.dataSource == null ? action : action.dataSource;
                    code.append("    print(").append(literalLua(source)).append(")\n");
                    disconnected--;
                }
                code.append("end\n");
            }
        }
        return new Preview(code.toString(), disconnected);
    }

    private static String literalLua(Node node) {
        return node.kind.parameterType == ValueType.TEXT ? quoteLua(node.text) : node.text;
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
        if (!nodes.remove(node)) return;
        for (Node n : nodes) {
            if (n.next == node) n.next = null;
            if (n.dataSource == node) n.dataSource = null;
        }
        node.next = null;
        node.dataSource = null;
        dirty = true;
    }
}
