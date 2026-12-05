/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.util.List;

import dev.vriege.javalint.api.Finding;

public record AuditReport(int sourceFiles, int rules, List<Finding> findings) {

    public AuditReport {
        findings = List.copyOf(findings);
    }

    public long violations() {
        return findings.stream().filter(finding -> finding.severity() == Finding.Severity.VIOLATION).count();
    }

}
