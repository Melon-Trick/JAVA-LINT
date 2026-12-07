/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.gradle;

import org.gradle.api.Project;
import org.gradle.api.Task;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.TaskProvider;

final class SonarLintWiringRule {

    private static final String TASK_PREFIX = "sonarlint";

    private SonarLintWiringRule() {
    }

    static void attach(Project project, Project root, String gate, SourceSet sourceSet) {
        String name = sourceSet.getName();
        String capitalized = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        TaskProvider<Task> analyzer = project.getTasks().named(TASK_PREFIX + capitalized);
        RequiredAnalysis.attach(root.getTasks().named(gate), analyzer);
    }

}
