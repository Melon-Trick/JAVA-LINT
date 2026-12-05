/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.gradle;

import org.gradle.api.GradleException;
import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.api.tasks.VerificationTask;

final class SonarLintWiringRule {

    private static final String TASK_PREFIX = "sonarlint";

    private static final String MESSAGE = "SonarLint is mandatory and must fail on findings for %s.";

    private SonarLintWiringRule() {
    }

    static void attach(Project project, Project root, String gate, SourceSet sourceSet) {
        String name = sourceSet.getName();
        String capitalized = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        TaskProvider<Task> analyzer = project.getTasks().named(TASK_PREFIX + capitalized);
        root.getTasks().named(gate).configure(check -> {
            check.dependsOn(analyzer);
            check.doFirst(ignored -> verify(analyzer.get()));
        });
    }

    private static void verify(Task analyzer) {
        if (!analyzer.getEnabled()
                || analyzer instanceof VerificationTask verification && verification.getIgnoreFailures()) {
            throw new GradleException(MESSAGE.formatted(analyzer.getPath()));
        }
    }

}
