package org.love2d.android;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;

public final class NodeGraphStoreCheck {
    private static void require(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        File directory = Files.createTempDirectory("codelove-node-check").toFile();
        try {
            NodeGraphStore store = new NodeGraphStore(directory);
            String key = "saf:project\u0000document";
            NodeGraph graph = store.load(key);
            require(!graph.isDirty() && graph.nodes().isEmpty(), "New graph");
            NodeGraph.Node load = graph.add(NodeGraph.Kind.LOAD, 12.5f, -8);
            NodeGraph.Node print = graph.add(NodeGraph.Kind.PRINT, 40, 50);
            require(graph.connect(load, print), "Connection");
            require(graph.setText(print, "  Olá \"Lua\"\n  "), "Text parameter");
            require(graph.move(print, 125, 90), "Position");
            require(graph.isDirty(), "Changed graph");
            store.save(key, graph);
            require(!graph.isDirty(), "Saved graph");
            File abandoned = new File(directory, "node-abandoned.tmp");
            Files.write(abandoned.toPath(), new byte[]{1, 2});
            NodeGraph restored = new NodeGraphStore(directory).load(key);
            require(!abandoned.exists(), "Abandoned temporary write cleaned");
            require(!restored.isDirty(), "Restored clean state");
            require(restored.nodes().size() == 2, "Node count");
            require(restored.nodes().get(0).next == restored.nodes().get(1), "Restored edge");
            require(restored.nodes().get(1).x == 125 && restored.nodes().get(1).y == 90, "Restored position");
            require(restored.nodes().get(1).text().equals(print.text()), "Preserved whitespace and UTF-8");
            require(restored.preview().code.equals(graph.preview().code), "Same generated source");
            require(store.load("saf:other\u0000document").nodes().isEmpty(), "Project isolation");
            require(store.load("saf:project\u0000other").nodes().isEmpty(), "Document isolation");
            restored.disconnect(restored.nodes().get(0));
            require(restored.isDirty(), "Disconnect dirty");
            store.save(key, restored);
            require(store.load(key).nodes().get(0).next == null, "Second save replaces prior graph");
            File[] files = directory.listFiles();
            require(files != null && files.length == 1, "No temporary files");
            byte[] corrupt = {1, 2, 3};
            Files.write(files[0].toPath(), corrupt);
            boolean rejected = false;
            try { store.load(key); } catch (IOException expected) { rejected = true; }
            require(rejected, "Corrupt file rejected");
            rejected = false;
            try { store.save(key, graph); } catch (IOException expected) { rejected = true; }
            require(rejected && Arrays.equals(corrupt, Files.readAllBytes(files[0].toPath())), "Corrupt original preserved");
            System.out.println("Node graph persistence checks passed");
        } finally {
            File[] files = directory.listFiles();
            if (files != null) for (File file : files) file.delete();
            directory.delete();
        }
    }
}
