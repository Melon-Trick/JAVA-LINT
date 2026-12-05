/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.style;

import dev.vriege.javalint.api.Finding.Severity;

public final class MagicNumberRule extends ExecutableLiteralRule {

    public static final String RULE_ID = "magic-number";

    private static final String MESSAGE = "Give this number a name or obtain it from the owning configuration.";

    public MagicNumberRule() {
        super(RULE_ID, Severity.REVIEW, MESSAGE, true);
    }

    @Override
    protected boolean matches(Object value) {
        return value instanceof Number number && number.doubleValue() != 0 && Math.abs(number.doubleValue()) != 1;
    }

}
