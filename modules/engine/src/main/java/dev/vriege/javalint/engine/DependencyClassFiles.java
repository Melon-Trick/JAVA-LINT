/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.io.InputStream;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.StandardLocation;

import dev.vriege.javalint.api.CompiledTypes;

final class DependencyClassFiles implements CompiledTypes {

    private final Map<Path, List<Path>> entriesBySource = new HashMap<>();
    private final Map<Lookup, Optional<ClassModel>> results = new HashMap<>();
    private final StandardJavaFileManager files;
    private List<Path> activeEntries;

    DependencyClassFiles(StandardJavaFileManager files, List<SourceClassPath> scopes) throws IOException {
        this.files = files;
        Set<Path> ambiguous = new HashSet<>();
        for (SourceClassPath scope : scopes) {
            for (Path source : scope.sources()) {
                Path path = source.toRealPath();
                List<Path> existing = this.entriesBySource.putIfAbsent(path, scope.entries());
                if (existing != null && !existing.equals(scope.entries())) {
                    ambiguous.add(path);
                }
            }
        }
        this.entriesBySource.keySet().removeAll(ambiguous);
    }

    @Override
    public Optional<ClassModel> find(Path source, String binaryName) {
        List<Path> entries = this.entriesBySource.get(source);
        if (entries == null || entries.isEmpty()) {
            return Optional.empty();
        }
        return this.results.computeIfAbsent(new Lookup(entries, binaryName), this::read);
    }

    private Optional<ClassModel> read(Lookup lookup) {
        try {
            if (!lookup.entries().equals(this.activeEntries)) {
                this.files.setLocationFromPaths(StandardLocation.CLASS_PATH, lookup.entries());
                this.activeEntries = lookup.entries();
            }
            JavaFileObject file = this.files.getJavaFileForInput(StandardLocation.CLASS_PATH, lookup.name(),
                    JavaFileObject.Kind.CLASS);
            if (file != null) {
                try (InputStream input = file.openInputStream()) {
                    return Optional.of(ClassFile.of().parse(input.readAllBytes()));
                }
            }
        }
        catch (IOException | IllegalArgumentException _) {
            // A missing or unreadable contract does not establish that a lookup is assembly.
        }
        return Optional.empty();
    }

    private record Lookup(List<Path> entries, String name) {
    }

}
