/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.api;

import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

/** Resolves compile-time string fields using the dependencies visible to their source set. */
@FunctionalInterface
public interface SourceConstants {

    SourceConstants EMPTY = fields -> Map.of();

    /** Returns values that resolve identically in every source set containing the field. */
    Map<Field, String> stringValues(Set<Field> fields);

    /** A field declarator identified by its name and the UTF-16 start of its declaration. */
    record Field(Path source, long offset, String name) {
    }

}
