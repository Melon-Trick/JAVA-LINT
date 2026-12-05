/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.architecture;

import java.util.Set;

import com.sun.source.tree.ClassTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.rules.SourceRule;

public final class GenericServiceLocatorRule extends SourceRule {

    public static final String RULE_ID = "generic-service-locator";

    private static final String MESSAGE = "Review this service lookup. Prefer an explicit dependency outside assembly code.";

    private static final Set<String> LOOKUPS = Set.of("getService", "getBean", "getInstance", "require", "resolve");

    private static final Set<String> ASSEMBLY_SUFFIXES = Set.of("Bootstrap", "Services", "Assembly", "Factory");

    private static final String CLASS_LITERAL = "class";

    public GenericServiceLocatorRule() {
        super(RULE_ID, Severity.REVIEW);
    }

    @Override
    protected void evaluate(RuleContext context, SourceFile source) {
        new TreePathScanner<Void, Void>() {
            @Override
            public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
                if (node.getMethodSelect() instanceof MemberSelectTree select
                        && LOOKUPS.contains(select.getIdentifier().toString())
                        && node.getArguments().stream().anyMatch(GenericServiceLocatorRule::typeArgument)
                        && !assembly(getCurrentPath())) {
                    report(context, source, node, MESSAGE);
                }
                return super.visitMethodInvocation(node, unused);
            }
        }.scan(source.tree(), null);
    }

    private static boolean typeArgument(Tree argument) {
        return argument instanceof MemberSelectTree member && member.getIdentifier().contentEquals(CLASS_LITERAL);
    }

    private static boolean assembly(TreePath path) {
        for (Tree tree : path) {
            if (tree instanceof ClassTree type) {
                String name = type.getSimpleName().toString();
                return ASSEMBLY_SUFFIXES.stream().anyMatch(name::endsWith);
            }
        }
        return false;
    }

}
