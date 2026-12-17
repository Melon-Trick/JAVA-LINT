/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class JavaSources {

    private static final Set<String> GENERATED = Set.of(".git", ".gradle", ".idea", "build", "target", "node_modules");

    private static final String JAVA_EXTENSION = ".java";

    private static final String RESOURCES_DIRECTORY = "resources";

    static final String MODULE_DESCRIPTOR = "module-info.java";

    private JavaSources() {
    }

    static boolean isModuleDescriptor(Path file) {
        return file.getFileName().toString().equals(MODULE_DESCRIPTOR);
    }

    static Inputs discover(Path root) throws IOException {
        List<Path> sources = new ArrayList<>();
        List<Path> resources = new ArrayList<>();
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) {
                if (!directory.equals(root) && GENERATED.contains(directory.getFileName().toString())) {
                    return FileVisitResult.SKIP_SUBTREE;
                }
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
                if (attributes.isRegularFile()) {
                    if (file.getFileName().toString().endsWith(JAVA_EXTENSION)) {
                        sources.add(file);
                    }
                    else if (isRegistrationResource(root.relativize(file))) {
                        resources.add(file);
                    }
                }
                return FileVisitResult.CONTINUE;
            }
        });
        return new Inputs(sources.stream().sorted().toList(), resources.stream().sorted().toList());
    }

    private static boolean isRegistrationResource(Path relative) {
        Path directory = resourceRoot(relative);
        return directory != null && RuntimeRegistrations.isServiceDescriptor(directory.relativize(relative));
    }

    static Path resourceRoot(Path file) {
        for (int index = 0; index + 1 < file.getNameCount(); index++) {
            if (file.getName(index).toString().equals(RESOURCES_DIRECTORY)) {
                return file.subpath(0, index + 1);
            }
        }
        return null;
    }

    record Inputs(List<Path> sources, List<Path> resources) {
    }

}
