/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.nio.file.Path;
import java.util.Set;

/** Resource files selected by the build and the subset that belong to test source sets. */
public record RegistrationInputs(Set<Path> resources, Set<Path> testResources, Set<Path> resourceRoots) {

    public RegistrationInputs {
        resources = Set.copyOf(resources);
        testResources = Set.copyOf(testResources);
        resourceRoots = Set.copyOf(resourceRoots);
    }

}
