package org.love2d.android;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** In-memory execution graph. Does not read or modify project files. */
final class NodeGraph {
    enum Category { EVENTS, DEBUG }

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
        PRINT("print", null, Category.DEBUG);
        final String title;
        final boolean input;
        final String callbackParameters;
        final Category category;
        Kind(String title, String callbackParameters) {
            this(title, callbackParameters, Category.EVENTS);
        }
        Kind(String title, String callbackParameters, Category category) {
            this.title = title;
            this.callbackParameters = callbackParameters;
            this.input = callbackParameters == null;
            this.category = category;
        }
    }
    static final int MAX_NODES = 200;
    static final class Node {
        final Kind kind;
        float x, y;
        Node next;
        private String text = "";
        String text() { return text; }
        Node(Kind kind, float x, float y) { this.kind = kind; this.x = x; this.y = y; }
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
        if (!kind.input) for (Node n : nodes) if (n.kind == kind) return null;
        Node node = new Node(kind, x, y);
        nodes.add(node);
        dirty = true;
        return node;
    }

    boolean connect(Node from, Node to) {
        if (from == null || to == null || from == to || !nodes.contains(from)
                || !nodes.contains(to) || !to.kind.input) return false;
        if (from.next == to) return true;
        if (from.next != null) return false;
        for (Node n : nodes) if (n.next == to) return false;
        for (Node n = to; n != null; n = n.next) if (n == from) return false;
        from.next = to;
        dirty = true;
        return true;
    }

    static final int MAX_TEXT_LENGTH = 1024;

    boolean setText(Node node, String value) {
        if (!nodes.contains(node) || node.kind != Kind.PRINT || value == null
                || value.length() > MAX_TEXT_LENGTH) return false;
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
            if (kind.input) continue;
            for (Node node : nodes) {
                if (node.kind != kind) continue;
                if (code.length() > 0) code.append('\n');
                code.append("function ").append(kind.title)
                        .append('(').append(kind.callbackParameters).append(")\n");
                for (Node action = node.next; action != null; action = action.next) {
                    code.append("    print(").append(quoteLua(action.text)).append(")\n");
                    disconnected--;
                }
                code.append("end\n");
            }
        }
        return new Preview(code.toString(), disconnected);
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
        for (Node n : nodes) if (n.next == node) n.next = null;
        node.next = null;
        dirty = true;
    }
}
