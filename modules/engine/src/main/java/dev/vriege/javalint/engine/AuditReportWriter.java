/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.fasterxml.jackson.databind.ObjectMapper;

public final class AuditReportWriter {

    private AuditReportWriter() {
    }

    public static void write(AuditReport report, Path file) throws IOException {
        Path absolute = file.toAbsolutePath().normalize();
        Files.createDirectories(absolute.getParent());
        new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(absolute.toFile(), report);
    }

}
