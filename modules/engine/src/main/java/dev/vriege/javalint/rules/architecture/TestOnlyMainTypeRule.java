/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.architecture;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.JavaRule;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.TopLevelTypes;

public final class TestOnlyMainTypeRule extends JavaRule {

    public static final String RULE_ID = "test-only-main-type";

    private static final String MESSAGE = "Only tests reference this internal type. Check runtime registration before moving it.";

    public TestOnlyMainTypeRule() {
        super(RULE_ID, Severity.REVIEW);
    }

    @Override
    public void evaluate(RuleContext context) {
        TopLevelTypes types = context.typeUsage();
        for (TopLevelTypes.Declaration type : types.declarations()) {
            if (!type.test() && type.packagePrivate() && types.references(type) == TopLevelTypes.Usage.TEST_ONLY) {
                report(context, type.source(), type.node(), MESSAGE);
            }
        }
    }

}
