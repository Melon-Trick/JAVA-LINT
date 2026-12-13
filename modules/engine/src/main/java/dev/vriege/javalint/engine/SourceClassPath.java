/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

/** Compile-time dependencies visible to a group of audit inputs. */
public record SourceClassPath(Set<Path> sources, List<Path> entries) {

    public SourceClassPath {
        sources = Set.copyOf(sources);
        entries = List.copyOf(entries);
    }

}
