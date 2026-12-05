/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.cli;

import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import dev.vriege.javalint.engine.AuditReport;
import dev.vriege.javalint.engine.AuditReportWriter;
import dev.vriege.javalint.engine.JavaProjectAudit;
import dev.vriege.javalint.rules.ProjectRules;

public final class JavaLintMain {

    private static final Logger LOG = System.getLogger(JavaLintMain.class.getName());

    private static final String USAGE = "Usage: java-lint <project-directory> <json-report> [minecraft-adapter-root ...]";

    private static final String RESULT = "Java Lint checked %d files with %d rules. %d violations, %d findings.%n%s%n";

    private static final int REQUIRED_ARGUMENTS = 2;

    private static final int INVALID_ARGUMENTS_EXIT = 2;

    private JavaLintMain() {
    }

    public static void main(String[] args) throws IOException {
        int result = run(args);
        if (result != 0) {
            System.exit(result);
        }
    }

    static int run(String[] args) throws IOException {
        if (args.length < REQUIRED_ARGUMENTS) {
            LOG.log(Level.ERROR, USAGE);
            return INVALID_ARGUMENTS_EXIT;
        }
        Path report = Path.of(args[1]);
        List<Path> adapterRoots = Arrays.stream(args, REQUIRED_ARGUMENTS, args.length).map(Path::of).toList();
        AuditReport result = new JavaProjectAudit(ProjectRules.standard(adapterRoots)).audit(Path.of(args[0]));
        AuditReportWriter.write(result, report);
        LOG.log(Level.INFO, RESULT.formatted(result.sourceFiles(), result.rules(), result.violations(), result.findings().size(), report));
        return result.violations() == 0 ? 0 : 1;
    }

}
