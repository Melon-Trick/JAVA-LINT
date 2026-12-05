/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.gradle;

import java.io.File;
import java.util.Set;
import java.util.stream.Collectors;

import name.remal.gradle_plugins.sonarlint.SonarLintExtension;
import org.gradle.api.Project;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.testing.Test;

final class TestSourceSets {

    private static final String FIXTURES = "testFixtures";

    private TestSourceSets() {
    }

    static Provider<Set<SourceSet>> register(Project project, SourceSetContainer sourceSets) {
        SonarLintExtension analyzer = project.getExtensions().getByType(SonarLintExtension.class);
        analyzer.getTestSourceSets().addAll(project.provider(() -> ownedByTestTask(project, sourceSets)));
        return analyzer.getTestSourceSets();
    }

    private static Set<SourceSet> ownedByTestTask(Project project, SourceSetContainer sourceSets) {
        Set<File> testOutputs = project.getTasks().withType(Test.class).stream()
            .flatMap(task -> task.getTestClassesDirs().getFiles().stream())
            .collect(Collectors.toSet());
        return sourceSets.stream()
            .filter(sourceSet -> !sourceSet.getName().equals(SourceSet.MAIN_SOURCE_SET_NAME))
            .filter(sourceSet -> sourceSet.getName().equals(FIXTURES)
                    || sourceSet.getOutput().getClassesDirs().getFiles().stream().anyMatch(testOutputs::contains))
            .collect(Collectors.toUnmodifiableSet());
    }

}
