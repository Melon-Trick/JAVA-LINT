/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.gradle;

import java.io.IOException;

import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.Nested;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.TaskAction;

import dev.vriege.javalint.engine.JavaProjectAudit;

@CacheableTask
public abstract class JavaLintFactsTask extends DefaultTask {

    @Input
    public final String getCompilerIdentity() {
        return JavaLintTask.compilerIdentity();
    }

    @Internal
    public abstract DirectoryProperty getRoot();

    @Nested
    public abstract Property<SourceSetClassPath> getInput();

    @OutputFile
    public abstract RegularFileProperty getSnapshot();

    @TaskAction
    public void collect() throws IOException {
        JavaProjectAudit.writeSourceFacts(getRoot().get().getAsFile().toPath(), getInput().get().inputs(),
                getSnapshot().get().getAsFile().toPath());
    }

}
