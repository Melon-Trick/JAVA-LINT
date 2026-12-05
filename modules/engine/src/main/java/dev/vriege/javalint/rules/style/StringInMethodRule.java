/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.style;

import dev.vriege.javalint.api.Finding.Severity;

public final class StringInMethodRule extends ExecutableLiteralRule {

    public static final String RULE_ID = "string-in-method";

    private static final String MESSAGE = "Declare this value at its owning boundary as a constant, localized text, or configuration.";

    public StringInMethodRule() {
        super(RULE_ID, Severity.VIOLATION, MESSAGE, false);
    }

    @Override
    protected boolean matches(Object value) {
        return value instanceof String;
    }

}
