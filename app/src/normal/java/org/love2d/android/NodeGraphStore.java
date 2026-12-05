package org.love2d.android;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Portable diagram text codec. The existing SAF editor storage owns all file I/O. */
final class NodeGraphStore {
    static final String DIRECTORY = ".codelove";
    private static final String HEADER = "CLNODE1\n";
    private static final String DATA_HEADER = "CLNODE2\n";
    private static final int MAX_BYTES = 512 * 1024;

    private NodeGraphStore() {}

    static String encode(NodeGraph graph) throws IOException {
        List<NodeGraph.Node> nodes = graph.nodes();
        boolean data = false;
        for (NodeGraph.Node node : nodes) if (node.kind.isValue() || node.dataSource() != null) {
            data = true;
            break;
        }
        StringBuilder out = new StringBuilder(data ? DATA_HEADER : HEADER);
        out.append(nodes.size()).append('\n');
        for (NodeGraph.Node node : nodes) {
            // Escape NUL (rejected by the text editor) and backslash. Other characters
            // including newlines are length-prefixed and retained verbatim.
            String value = node.text().replace("\\", "\\\\").replace("\0", "\\0");
            out.append(node.kind.name()).append(' ').append(node.x).append(' ')
                    .append(node.y).append(' ')
                    .append(node.next == null ? -1 : nodes.indexOf(node.next)).append(' ');
            if (data) out.append(node.dataSource() == null ? -1 : nodes.indexOf(node.dataSource())).append(' ');
            out.append(value.length()).append('\n').append(value).append('\n');
        }
        String text = out.toString();
        if (text.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES)
            throw new IOException("Diagram exceeds editor size limit");
        return text;
    }

    static NodeGraph decode(String text) throws IOException {
        if (text == null || (!text.startsWith(HEADER) && !text.startsWith(DATA_HEADER))
                || text.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES)
            throw new IOException("Unknown or oversized diagram");
        boolean data = text.startsWith(DATA_HEADER);
        NodeGraph graph = new NodeGraph();
        int pos = data ? DATA_HEADER.length() : HEADER.length();
        try {
            int end = text.indexOf('\n', pos);
            if (end < 0) throw new IOException("Missing node count");
            int count = Integer.parseInt(text.substring(pos, end));
            if (count < 0 || count > NodeGraph.MAX_NODES) throw new IOException("Invalid node count");
            pos = end + 1;
            int[] edges = new int[count];
            int[] sources = new int[count];
            for (int i = 0; i < count; i++) {
                end = text.indexOf('\n', pos);
                if (end < 0) throw new IOException("Missing node header");
                String[] parts = text.substring(pos, end).split(" ", -1);
                if (parts.length != (data ? 6 : 5)) throw new IOException("Invalid node header");
                NodeGraph.Kind kind = NodeGraph.Kind.valueOf(parts[0]);
                if (!data && kind.isValue()) throw new IOException("Value node in legacy diagram");
                NodeGraph.Node node = graph.add(kind, Float.parseFloat(parts[1]), Float.parseFloat(parts[2]));
                edges[i] = Integer.parseInt(parts[3]);
                sources[i] = data ? Integer.parseInt(parts[4]) : -1;
                int length = Integer.parseInt(parts[data ? 5 : 4]);
                pos = end + 1;
                if (node == null || edges[i] < -1 || edges[i] >= count
                        || sources[i] < -1 || sources[i] >= count
                        || length < 0 || length > NodeGraph.MAX_TEXT_LENGTH * 2
                        || length >= text.length() - pos || text.charAt(pos + length) != '\n')
                    throw new IOException("Invalid diagram record");
                StringBuilder value = new StringBuilder();
                for (int j = pos; j < pos + length; j++) {
                    char ch = text.charAt(j);
                    if (ch == '\\') {
                        if (++j >= pos + length) throw new IOException("Incomplete escape");
                        char escaped = text.charAt(j);
                        if (escaped == '0') ch = 0;
                        else if (escaped == '\\') ch = '\\';
                        else throw new IOException("Invalid escape");
                    }
                    value.append(ch);
                }
                if (kind.parameterType != null ? !graph.setText(node, value.toString()) : value.length() != 0)
                    throw new IOException("Invalid parameter");
                pos += length + 1;
            }
            if (pos != text.length()) throw new IOException("Trailing diagram data");
            List<NodeGraph.Node> nodes = graph.nodes();
            for (int i = 0; i < count; i++)
                if (edges[i] >= 0 && !graph.connect(nodes.get(i), nodes.get(edges[i])))
                    throw new IOException("Invalid connection");
            for (int i = 0; i < count; i++)
                if (sources[i] >= 0 && !graph.connectData(nodes.get(sources[i]), nodes.get(i)))
                    throw new IOException("Invalid data connection");
            graph.markSaved();
            return graph;
        } catch (IllegalArgumentException | IndexOutOfBoundsException error) {
            throw new IOException("Invalid diagram", error);
        }
    }
}
