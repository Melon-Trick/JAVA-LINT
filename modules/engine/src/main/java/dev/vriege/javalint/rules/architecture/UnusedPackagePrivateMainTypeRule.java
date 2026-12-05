/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.architecture;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.JavaRule;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.TopLevelTypes;

public final class UnusedPackagePrivateMainTypeRule extends JavaRule {

    public static final String RULE_ID = "unused-package-private-main-type";

    private static final String MESSAGE = "This internal type has no source references. Check service descriptors and reflection.";

    public UnusedPackagePrivateMainTypeRule() {
        super(RULE_ID, Severity.REVIEW);
    }

    @Override
    public void evaluate(RuleContext context) {
        TopLevelTypes types = context.typeUsage();
        for (TopLevelTypes.Declaration type : types.declarations()) {
            if (!type.test() && type.packagePrivate() && types.references(type) == TopLevelTypes.Usage.NONE) {
                report(context, type.source(), type.node(), MESSAGE);
            }
        }
    }

}
