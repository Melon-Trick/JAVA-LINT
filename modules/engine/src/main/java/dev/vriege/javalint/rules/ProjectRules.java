/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules;

import java.nio.file.Path;
import java.util.List;

import dev.vriege.javalint.api.JavaRuleRegistry;
import dev.vriege.javalint.rules.architecture.GenericServiceLocatorRule;
import dev.vriege.javalint.rules.architecture.MinecraftTypeBoundaryRule;
import dev.vriege.javalint.rules.architecture.TestOnlyMainTypeRule;
import dev.vriege.javalint.rules.architecture.UnusedPackagePrivateMainTypeRule;
import dev.vriege.javalint.rules.duplication.DuplicateLogicWindowRule;
import dev.vriege.javalint.rules.duplication.DuplicateTopLevelTypeNameRule;
import dev.vriege.javalint.rules.style.InlineQualifiedTypeRule;
import dev.vriege.javalint.rules.duplication.DuplicateConstantRule;
import dev.vriege.javalint.rules.duplication.DuplicateMethodRule;
import dev.vriege.javalint.rules.structure.DeepNestingRule;
import dev.vriege.javalint.rules.structure.LongMethodLogicRule;
import dev.vriege.javalint.rules.style.EnumCandidateRule;
import dev.vriege.javalint.rules.style.HardcodedCatalogRule;
import dev.vriege.javalint.rules.style.MagicNumberRule;
import dev.vriege.javalint.rules.style.StringInMethodRule;
import dev.vriege.javalint.rules.style.UnusedImportRule;

public final class ProjectRules {


    private static final int DUPLICATE_LOGIC_NODES = 64;

    private static final int MAX_NESTING = 8;

    private static final int MAX_METHOD_NODES = 160;

    private ProjectRules() {
    }

    public static JavaRuleRegistry standard() {
        return standard(List.of());
    }

    /** Allows references to host types only under the supplied project-relative adapter roots. */
    public static JavaRuleRegistry standard(List<Path> minecraftAdapterRoots) {
        return new JavaRuleRegistry(List.of(
                new StringInMethodRule(),
                new DuplicateConstantRule(),
                new DuplicateMethodRule(),
                new UnusedImportRule(),
                new EnumCandidateRule(),
                new HardcodedCatalogRule(),
                new MagicNumberRule(),
                new DeepNestingRule(MAX_NESTING),
                new LongMethodLogicRule(MAX_METHOD_NODES),
                new InlineQualifiedTypeRule(),
                new MinecraftTypeBoundaryRule(minecraftAdapterRoots),
                new GenericServiceLocatorRule(),
                new DuplicateTopLevelTypeNameRule(),
                new DuplicateLogicWindowRule(DUPLICATE_LOGIC_NODES),
                new TestOnlyMainTypeRule(),
                new UnusedPackagePrivateMainTypeRule()));
    }

}
