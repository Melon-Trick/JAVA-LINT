/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.api;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public record JavaRuleRegistry(List<JavaRule> rules) {

    private static final String DUPLICATE_RULE = "Duplicate Java Lint rule: ";

    public JavaRuleRegistry {
        rules = List.copyOf(rules);
        Set<String> ids = new HashSet<>();
        for (JavaRule rule : rules) {
            if (!ids.add(rule.id())) {
                throw new IllegalArgumentException(DUPLICATE_RULE + rule.id());
            }
        }
    }

    public void evaluate(RuleContext context) {
        for (JavaRule rule : rules) {
            rule.evaluate(context);
        }
    }

}
