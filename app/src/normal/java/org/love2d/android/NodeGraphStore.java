package org.love2d.android;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Portable diagram text codec. The existing SAF editor storage owns all file I/O. */
final class NodeGraphStore {
    static final String DIRECTORY = ".codelove";
    private static final String HEADER = "CLNODE1\n";
    private static final String DATA_HEADER = "CLNODE2\n";
    private static final String PORT_HEADER = "CLNODE3\n";
    private static final int MAX_BYTES = 512 * 1024;

    private NodeGraphStore() {}

    static final class OpenDiagram {
        final NodeGraph graph;
        final NodeGraph.SourceBinding binding;
        OpenDiagram(NodeGraph graph, NodeGraph.SourceBinding binding) {
            this.graph = graph;
            this.binding = binding;
        }
    }

    /** Never activate a saved diagram whose generated source differs from the current Lua. */
    static OpenDiagram openForSource(String metadata, String current) throws IOException {
        if (metadata == null)
            return new OpenDiagram(new NodeGraph(), new NodeGraph.SourceBinding(current, null));
        NodeGraph saved = decode(metadata);
        String source = saved.preview().code;
        boolean detached = current != null && !source.equals(current);
        return new OpenDiagram(detached ? new NodeGraph() : saved,
                new NodeGraph.SourceBinding(source, metadata, detached));
    }

    static String encode(NodeGraph graph) throws IOException {
        List<NodeGraph.Node> nodes = graph.nodes();
        int version = 1;
        for (NodeGraph.Node node : nodes) {
            if (node.kind.inputCount() > 1 || node.kind.isVariable()) { version = 3; break; }
            if (node.kind.isValue() || node.dataSource() != null) version = 2;
        }
        StringBuilder out = new StringBuilder(version == 3 ? PORT_HEADER : version == 2 ? DATA_HEADER : HEADER);
        out.append(nodes.size()).append('\n');
        for (NodeGraph.Node node : nodes) {
            out.append(node.kind.name()).append(' ').append(node.x).append(' ')
                    .append(node.y).append(' ').append(index(nodes, node.next)).append(' ');
            if (version == 2) out.append(index(nodes, node.dataSource())).append(' ');
            if (version == 3) {
                out.append(node.kind.inputCount()).append(' ');
                writeValue(out, node.kind.inputCount() == 0 || node.kind.isVariable() ? node.text() : "");
                for (int i = 0; i < node.kind.inputCount(); i++) {
                    out.append(index(nodes, node.dataSource(i))).append(' ');
                    writeValue(out, node.inputText(i));
                }
            } else writeValue(out, node.text());
        }
        String text = out.toString();
        if (text.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES)
            throw new IOException("Diagram exceeds editor size limit");
        return text;
    }

    private static int index(List<NodeGraph.Node> nodes, NodeGraph.Node node) {
        return node == null ? -1 : nodes.indexOf(node);
    }

    private static void writeValue(StringBuilder out, String value) {
        String escaped = value.replace("\\", "\\\\").replace("\0", "\\0");
        out.append(escaped.length()).append('\n').append(escaped).append('\n');
    }

    private static final class Reader {
        final String text;
        int pos;
        Reader(String text, int pos) { this.text = text; this.pos = pos; }

        String line() throws IOException {
            int end = text.indexOf('\n', pos);
            if (end < 0) throw new IOException("Missing record");
            String result = text.substring(pos, end);
            pos = end + 1;
            return result;
        }

        String value(int length) throws IOException {
            if (length < 0 || length > NodeGraph.MAX_TEXT_LENGTH * 2
                    || length >= text.length() - pos || text.charAt(pos + length) != '\n')
                throw new IOException("Invalid parameter length");
            StringBuilder value = new StringBuilder();
            int end = pos + length;
            while (pos < end) {
                char ch = text.charAt(pos++);
                if (ch == '\\') {
                    if (pos >= end) throw new IOException("Incomplete escape");
                    char escaped = text.charAt(pos++);
                    if (escaped == '0') ch = 0;
                    else if (escaped == '\\') ch = '\\';
                    else throw new IOException("Invalid escape");
                }
                value.append(ch);
            }
            pos++;
            return value.toString();
        }
    }

    private static int edge(String value, int count) throws IOException {
        int index = Integer.parseInt(value);
        if (index < -1 || index >= count) throw new IOException("Invalid connection index");
        return index;
    }

    static NodeGraph decode(String text) throws IOException {
        if (text == null || text.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES)
            throw new IOException("Unknown or oversized diagram");
        int version = text.startsWith(HEADER) ? 1 : text.startsWith(DATA_HEADER) ? 2
                : text.startsWith(PORT_HEADER) ? 3 : 0;
        if (version == 0) throw new IOException("Unknown diagram version");
        NodeGraph graph = new NodeGraph();
        Reader reader = new Reader(text, HEADER.length());
        try {
            int count = Integer.parseInt(reader.line());
            if (count < 0 || count > NodeGraph.MAX_NODES) throw new IOException("Invalid node count");
            int[] edges = new int[count];
            int[][] sources = new int[count][];
            for (int i = 0; i < count; i++) {
                String[] parts = reader.line().split(" ", -1);
                if (parts.length != (version == 1 ? 5 : 6)) throw new IOException("Invalid node header");
                NodeGraph.Kind kind = NodeGraph.Kind.valueOf(parts[0]);
                if ((version == 1 && kind.isValue()) || (version < 3 && (kind.inputCount() > 1 || kind.isVariable())))
                    throw new IOException("Node incompatible with diagram version");
                NodeGraph.Node node = graph.add(kind, Float.parseFloat(parts[1]), Float.parseFloat(parts[2]));
                if (node == null) throw new IOException("Invalid node");
                edges[i] = edge(parts[3], count);
                sources[i] = new int[kind.inputCount()];
                java.util.Arrays.fill(sources[i], -1);
                String value = reader.value(Integer.parseInt(parts[version == 1 ? 4 : 5]));
                if (version == 3) {
                    if (Integer.parseInt(parts[4]) != kind.inputCount())
                        throw new IOException("Invalid port count");
                    if (kind.inputCount() > 0 && !kind.isVariable()) {
                        if (!value.isEmpty()) throw new IOException("Unexpected literal");
                    } else if (kind.parameterType != null ? !graph.setText(node, value) : !value.isEmpty())
                        throw new IOException("Invalid literal parameter");
                    for (int port = 0; port < kind.inputCount(); port++) {
                        String[] record = reader.line().split(" ", -1);
                        if (record.length != 2) throw new IOException("Invalid port record");
                        sources[i][port] = edge(record[0], count);
                        if (!graph.setInputText(node, port, reader.value(Integer.parseInt(record[1]))))
                            throw new IOException("Invalid port fallback");
                    }
                } else {
                    if (kind.parameterType != null ? !graph.setText(node, value) : !value.isEmpty())
                        throw new IOException("Invalid parameter");
                    if (version == 2) {
                        int source = edge(parts[4], count);
                        if (kind.inputCount() == 0 && source != -1) throw new IOException("Unexpected data input");
                        if (kind.inputCount() == 1) sources[i][0] = source;
                    }
                }
            }
            if (reader.pos != text.length()) throw new IOException("Trailing diagram data");
            List<NodeGraph.Node> nodes = graph.nodes();
            for (int i = 0; i < count; i++) {
                if (edges[i] >= 0 && !graph.connect(nodes.get(i), nodes.get(edges[i])))
                    throw new IOException("Invalid connection");
                for (int port = 0; port < sources[i].length; port++)
                    if (sources[i][port] >= 0 && !graph.connectData(nodes.get(sources[i][port]), nodes.get(i), port))
                        throw new IOException("Invalid data connection");
            }
            graph.markSaved();
            return graph;
        } catch (IllegalArgumentException | IndexOutOfBoundsException error) {
            throw new IOException("Invalid diagram", error);
        }
    }
}
