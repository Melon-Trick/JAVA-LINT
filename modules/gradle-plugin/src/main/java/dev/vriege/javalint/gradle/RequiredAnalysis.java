/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.gradle;

import org.gradle.api.GradleException;
import org.gradle.api.Task;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.api.tasks.TaskState;
import org.gradle.api.tasks.VerificationTask;

final class RequiredAnalysis {

    private static final String SKIPPED = "Required analysis did not run: %s";

    private static final String IGNORED = "Required analysis must fail on findings: %s";

    private RequiredAnalysis() {
    }

    static void attach(TaskProvider<? extends Task> gate, Provider<? extends Task> analysis) {
        gate.configure(check -> {
            check.dependsOn(analysis);
            check.doFirst(ignored -> verify(analysis.get()));
        });
    }

    private static void verify(Task analysis) {
        TaskState state = analysis.getState();
        if (!state.getExecuted() || (state.getSkipped() && !state.getNoSource() && !state.getUpToDate())) {
            throw new GradleException(SKIPPED.formatted(analysis.getPath()));
        }
        if (analysis instanceof VerificationTask verification && verification.getIgnoreFailures()) {
            throw new GradleException(IGNORED.formatted(analysis.getPath()));
        }
    }

}
