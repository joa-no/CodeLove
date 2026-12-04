package org.love2d.android;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** In-memory execution graph. Does not read or modify project files. */
final class NodeGraph {
    enum Kind {
        LOAD("love.load", false), UPDATE("love.update", false),
        DRAW("love.draw", false), PRINT("print", true);
        final String title;
        final boolean input;
        Kind(String title, boolean input) { this.title = title; this.input = input; }
    }
    static final int MAX_NODES = 200;
    static final class Node {
        final Kind kind;
        float x, y;
        Node next;
        Node(Kind kind, float x, float y) { this.kind = kind; this.x = x; this.y = y; }
    }
    private final ArrayList<Node> nodes = new ArrayList<>();
    private final List<Node> readOnly = Collections.unmodifiableList(nodes);
    List<Node> nodes() { return readOnly; }

    Node add(Kind kind, float x, float y) {
        if (kind == null || nodes.size() >= MAX_NODES) return null;
        if (!kind.input) for (Node n : nodes) if (n.kind == kind) return null;
        Node node = new Node(kind, x, y);
        nodes.add(node);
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
        return true;
    }

    void disconnect(Node from) {
        if (nodes.contains(from)) from.next = null;
    }

    void remove(Node node) {
        if (!nodes.remove(node)) return;
        for (Node n : nodes) if (n.next == node) n.next = null;
        node.next = null;
    }
}
