/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.gradle;

import java.io.File;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;

import org.gradle.api.file.FileCollection;
import org.gradle.api.file.RegularFile;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.Classpath;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Optional;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;

import dev.vriege.javalint.engine.SourceClassPath;

public record SourceSetClassPath(FileCollection sources, FileCollection entries, Provider<RegularFile> snapshot) {

    public SourceSetClassPath(FileCollection sources, FileCollection entries) {
        this(sources, entries, null);
    }

    @Optional
    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public Provider<RegularFile> getSnapshot() {
        return this.snapshot;
    }

    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    public FileCollection getSources() {
        return this.sources;
    }

    @Classpath
    public FileCollection getEntries() {
        return this.entries;
    }

    SourceClassPath inputs() {
        Set<Path> paths = this.sources.getFiles().stream().map(File::toPath).collect(Collectors.toUnmodifiableSet());
        return new SourceClassPath(paths, this.entries.getFiles().stream().map(File::toPath).toList());
    }

}
