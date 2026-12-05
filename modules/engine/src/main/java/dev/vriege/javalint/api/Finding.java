/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.api;

public record Finding(String rule, Severity severity, String file, long line, long column, String message) {

    public enum Severity {
        VIOLATION, REVIEW
    }

}
