/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.api;

import java.nio.file.Path;
import java.util.Map;
import java.util.Set;

/** Finds the string case labels that the Java compiler can resolve at selected switches. */
@FunctionalInterface
public interface SourceSwitches {

    SourceSwitches EMPTY = sites -> Map.of();

    Map<Site, Integer> stringCaseCounts(Set<Site> sites);

    /** A switch identified by the UTF-16 offset of its first token. */
    record Site(Path source, long offset) {
    }

}
