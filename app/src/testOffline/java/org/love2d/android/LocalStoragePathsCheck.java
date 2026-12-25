// Copyright (c) 2026 joa-no (original CodeLove contributions)
// SPDX-License-Identifier: GPL-3.0-only

package org.love2d.android;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;

public final class LocalStoragePathsCheck {
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        Path temp = Files.createTempDirectory("local-storage-check");
        try {
            File volume = Files.createDirectory(temp.resolve("volume")).toFile().getCanonicalFile();
            File sibling = Files.createDirectory(temp.resolve("volume-else")).toFile().getCanonicalFile();
            File project = Files.createDirectory(new File(volume, "Projects").toPath()).toFile();
            File deep = new File(project, "Área 1/Projects");
            require(LocalStoragePaths.breadcrumbs(volume, deep).equals(
                    java.util.Arrays.asList(project, deep.getParentFile(), deep)), "ordered breadcrumb targets");
            require(LocalStoragePaths.breadcrumbs(volume, volume).isEmpty(), "root has no folder crumbs");
            require(LocalStoragePaths.breadcrumbs(volume, sibling).isEmpty(), "exclude sibling volume");
            File android = Files.createDirectory(new File(volume, "Android").toPath()).toFile();
            File data = Files.createDirectory(new File(android, "data").toPath()).toFile();
            File obb = Files.createDirectory(new File(android, "obb").toPath()).toFile();
            File media = Files.createDirectory(new File(android, "media").toPath()).toFile();
            require(LocalStoragePaths.allowed(volume, volume), "volume is browsable");
            require(!LocalStoragePaths.selectable(volume, volume), "volume is not a project");
            require(!LocalStoragePaths.selectable(volume, android), "Android parent is not a project");
            require(LocalStoragePaths.selectable(volume, project), "ordinary project");
            require(LocalStoragePaths.selectable(volume, media), "shared Android media");
            require(!LocalStoragePaths.allowed(volume, data), "protected Android data");
            require(!LocalStoragePaths.allowed(volume, new File(obb, "game")), "protected Android OBB");
            require(!LocalStoragePaths.allowed(volume, sibling), "prefix is not membership");
            require(!LocalStoragePaths.canonicalInside(project, new File(project, "../Projects/code.lua")), "reject traversal");
            require(LocalStoragePaths.canonicalInside(project, new File(project, "new.lua")), "allow new file");
            Path link = new File(project, "link").toPath();
            Files.createSymbolicLink(link, sibling.toPath());
            require(!LocalStoragePaths.canonicalInside(project, link.toFile()), "reject symbolic link");
            require(!LocalStoragePaths.canonicalInside(project, link.resolve("file").toFile()), "reject symlink traversal");
            Files.createDirectory(project.toPath().resolve(".codelove"));
            require(LocalStoragePaths.pickerEntries(volume, project).isEmpty(), "hide metadata and links");
            Files.createFile(project.toPath().resolve("main.lua"));
            var files = LocalStoragePaths.pickerEntries(volume, project);
            require(files.size() == 1 && !files.get(0).directory, "file-only folder is not empty");
            Files.createFile(project.toPath().resolve("Bugs.txt"));
            Files.createDirectory(project.toPath().resolve("topdown"));
            Files.createDirectory(project.toPath().resolve("Plataforma"));
            var entries = LocalStoragePaths.pickerEntries(volume, project);
            require(entries.size() == 4 && entries.get(0).directory && entries.get(1).directory
                    && !entries.get(2).directory && !entries.get(3).directory, "folders before files");
            require(entries.get(0).file.getName().equals("Plataforma")
                    && entries.get(2).file.getName().equals("Bugs.txt"), "alphabetical groups");
            var androidEntries = LocalStoragePaths.pickerEntries(volume, android);
            require(androidEntries.size() == 1 && androidEntries.get(0).file.equals(media),
                    "hide protected directories");
            require(LocalStoragePaths.relativeDocumentPath("Games/My game"), "relative provider path");
            for (String bad : new String[]{"", "/Games", "Games/../Other", "Games/.", "Games//x", "Games\\x", "Games/"})
                require(!LocalStoragePaths.relativeDocumentPath(bad), "invalid provider path: " + bad);
            require(LocalStoragePaths.canRestoreRegistration("1:22", "1:22", null, "primary", -1, 10),
                    "Migrate a valid old registration");
            require(LocalStoragePaths.canRestoreRegistration("1:22", "4:77", "primary", "primary", 10, 11),
                    "Restore same path and volume after a reboot");
            require(!LocalStoragePaths.canRestoreRegistration("1:22", "4:77", "primary", "primary", 10, 10),
                    "Same-boot replacement requires reselection");
            require(!LocalStoragePaths.canRestoreRegistration("1:22", "1:22", "uuid:A", "uuid:B", 10, 11),
                    "Do not restore a different storage volume");
            require(!LocalStoragePaths.canRestoreRegistration("1:22", "4:77", null, "primary", -1, 11),
                    "Unknown old volume or boot requires reselection");
            require(!LocalStoragePaths.canRestoreRegistration("1:22", "4:77", "primary", "primary", 10, -1),
                    "Unknown current boot requires reselection");
            System.out.println("Local storage path checks passed");
        } finally {
            try (Stream<Path> paths = Files.walk(temp)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new)) Files.delete(path);
            }
        }
    }
}
