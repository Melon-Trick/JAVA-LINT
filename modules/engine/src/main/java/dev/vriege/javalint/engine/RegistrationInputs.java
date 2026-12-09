/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.nio.file.Path;
import java.util.Set;

/** Runtime registration metadata supplied by the owning build. */
public record RegistrationInputs(Set<Path> resources, Set<Path> testResources, Set<Path> resourceRoots,
        Set<String> launchClasses) {

    public RegistrationInputs(Set<Path> resources, Set<Path> testResources, Set<Path> resourceRoots) {
        this(resources, testResources, resourceRoots, Set.of());
    }

    public RegistrationInputs {
        resources = Set.copyOf(resources);
        testResources = Set.copyOf(testResources);
        resourceRoots = Set.copyOf(resourceRoots);
        launchClasses = Set.copyOf(launchClasses);
    }

}
