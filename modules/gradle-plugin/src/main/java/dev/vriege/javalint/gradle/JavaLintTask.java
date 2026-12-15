/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.gradle;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.provider.SetProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.Nested;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

import dev.vriege.javalint.engine.AuditReport;
import dev.vriege.javalint.engine.AuditReportWriter;
import dev.vriege.javalint.engine.JavaProjectAudit;
import dev.vriege.javalint.engine.RegistrationInputs;
import dev.vriege.javalint.engine.SourceClassPath;
import dev.vriege.javalint.rules.ProjectRules;

@CacheableTask
public abstract class JavaLintTask extends DefaultTask {

    private static final String SUMMARY = "Java Lint checked %d files. %d violations, %d findings. Report: %s";

    private static final String JAVA_VENDOR = "java.vendor";

    private static final String COMPILER_IDENTITY = "%s %s";

    private static final String FAILED = "The project violates its Java Lint rules.";

    @Input
    public final String getParserVersion() {
        return compilerIdentity();
    }

    static String compilerIdentity() {
        return COMPILER_IDENTITY.formatted(Runtime.version(), System.getProperty(JAVA_VENDOR));
    }

    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getSources();

    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getTestSources();

    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getRegistrationResources();

    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getTestRegistrationResources();

    @Input
    public abstract ListProperty<String> getRegistrationRoots();

    @Input
    public abstract SetProperty<String> getLaunchClasses();

    @Nested
    public abstract ListProperty<SourceSetClassPath> getSourceClassPaths();

    @Internal
    public abstract DirectoryProperty getRoot();

    @OutputFile
    public abstract RegularFileProperty getReport();

    @Input
    public abstract ListProperty<String> getMinecraftAdapterRoots();

    @TaskAction
    public void audit() throws IOException {
        JavaProjectAudit audit = new JavaProjectAudit(
                ProjectRules.standard(getMinecraftAdapterRoots().get().stream().map(Path::of).toList()));
        Path root = getRoot().get().getAsFile().toPath();
        Set<Path> roots = getRegistrationRoots().get().stream().map(root::resolve).collect(Collectors.toUnmodifiableSet());
        AuditReport result = audit(audit, root, new RegistrationInputs(paths(getRegistrationResources()),
                paths(getTestRegistrationResources()), roots, getLaunchClasses().get()));
        File report = getReport().get().getAsFile();
        AuditReportWriter.write(result, report.toPath());
        getLogger().lifecycle(SUMMARY.formatted(result.sourceFiles(), result.violations(), result.findings().size(), report));
        if (result.violations() > 0) {
            throw new GradleException(FAILED);
        }
    }

    private AuditReport audit(JavaProjectAudit audit, Path root, RegistrationInputs resources) throws IOException {
        List<SourceClassPath> classPaths = new ArrayList<>();
        Map<SourceClassPath, Path> snapshots = new HashMap<>();
        for (SourceSetClassPath scope : getSourceClassPaths().get()) {
            SourceClassPath inputs = scope.inputs();
            classPaths.add(inputs);
            if (scope.snapshot() != null && scope.snapshot().isPresent()) {
                snapshots.putIfAbsent(inputs, scope.snapshot().get().getAsFile().toPath());
            }
        }
        List<Path> sources = getSources().getFiles().stream().map(File::toPath).sorted().toList();
        return audit.audit(root, sources, paths(getTestSources()), resources, classPaths, snapshots);
    }

    private static Set<Path> paths(ConfigurableFileCollection files) {
        return files.getFiles().stream().map(File::toPath).collect(Collectors.toUnmodifiableSet());
    }

}
