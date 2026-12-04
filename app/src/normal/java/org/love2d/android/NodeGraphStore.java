package org.love2d.android;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/** Versioned private diagram files. No project or runtime file is written here. */
final class NodeGraphStore {
    private static final int MAGIC = 0x434C4E31; // CLN1
    private static final long MAX_BYTES = 1024L * 1024L;
    private final File directory;
    private boolean cleanedAbandonedWrites;

    NodeGraphStore(File directory) { this.directory = directory; }

    private File file(String key) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder name = new StringBuilder();
            for (byte b : hash) {
                name.append(Character.forDigit((b >> 4) & 15, 16));
                name.append(Character.forDigit(b & 15, 16));
            }
            return new File(directory, name + ".clnode");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private void cleanAbandonedWrites() {
        if (cleanedAbandonedWrites) return;
        cleanedAbandonedWrites = true;
        File[] pending = directory.listFiles();
        if (pending == null) return;
        for (File file : pending)
            if (file.isFile() && file.getName().startsWith("node-") && file.getName().endsWith(".tmp"))
                file.delete();
    }

    NodeGraph load(String key) throws IOException {
        cleanAbandonedWrites();
        File source = file(key);
        NodeGraph graph = new NodeGraph();
        if (!source.exists()) return graph;
        if (!source.isFile() || source.length() > MAX_BYTES) throw new IOException("Invalid diagram size");
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(source)))) {
            if (in.readInt() != MAGIC || !key.equals(in.readUTF()))
                throw new IOException("Unknown diagram format or identity");
            int count = in.readInt();
            if (count < 0 || count > NodeGraph.MAX_NODES) throw new IOException("Invalid node count");
            int[] edges = new int[count];
            for (int i = 0; i < count; i++) {
                NodeGraph.Kind kind;
                try { kind = NodeGraph.Kind.valueOf(in.readUTF()); }
                catch (IllegalArgumentException e) { throw new IOException("Unknown node kind", e); }
                NodeGraph.Node node = graph.add(kind, in.readFloat(), in.readFloat());
                String value = in.readUTF();
                if (node == null || (kind.input ? !graph.setText(node, value) : !value.isEmpty()))
                    throw new IOException("Invalid node");
                edges[i] = in.readInt();
                if (edges[i] < -1 || edges[i] >= count) throw new IOException("Invalid edge index");
            }
            List<NodeGraph.Node> nodes = graph.nodes();
            for (int i = 0; i < count; i++) {
                if (edges[i] >= 0 && !graph.connect(nodes.get(i), nodes.get(edges[i])))
                    throw new IOException("Invalid connection");
            }
            if (in.read() != -1) throw new IOException("Trailing diagram bytes");
            graph.markSaved();
            return graph;
        }
    }

    void save(String key, NodeGraph graph) throws IOException {
        // A failed/unsupported read is never silently replaced by a fresh graph.
        load(key);
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cannot create diagram directory");
        File destination = file(key);
        File temporary = File.createTempFile("node-", ".tmp", directory);
        try {
            try (FileOutputStream stream = new FileOutputStream(temporary);
                 DataOutputStream out = new DataOutputStream(new BufferedOutputStream(stream))) {
                out.writeInt(MAGIC);
                out.writeUTF(key);
                List<NodeGraph.Node> nodes = graph.nodes();
                out.writeInt(nodes.size());
                for (NodeGraph.Node node : nodes) {
                    out.writeUTF(node.kind.name());
                    out.writeFloat(node.x);
                    out.writeFloat(node.y);
                    out.writeUTF(node.text());
                    out.writeInt(node.next == null ? -1 : nodes.indexOf(node.next));
                }
                out.flush();
                stream.getFD().sync();
            }
            if (temporary.length() > MAX_BYTES || !temporary.renameTo(destination))
                throw new IOException("Cannot publish diagram");
            graph.markSaved();
        } finally {
            if (temporary.exists()) temporary.delete();
        }
    }
}
