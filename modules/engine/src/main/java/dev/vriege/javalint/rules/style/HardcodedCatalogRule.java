/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.style;

import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreeScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.rules.SourceRule;

public final class HardcodedCatalogRule extends SourceRule {

    public static final String RULE_ID = "hardcoded-version-catalog";

    private static final String MESSAGE =
            "Multiple versioned identifiers share a family. Verify whether their owning service can enumerate them.";

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z][A-Za-z0-9]*+(?:[._/:-][A-Za-z0-9]++)*+");

    private static final Pattern VERSION_START = Pattern.compile("-v?\\d");

    private static final Pattern DIGEST_ALGORITHM = Pattern.compile("SHA(?:3)?-\\d+(?:/\\d+)?",
            Pattern.CASE_INSENSITIVE);

    private static final String DIGEST_TYPE = MessageDigest.class.getCanonicalName();

    private static final String DIGEST_SIMPLE_NAME = MessageDigest.class.getSimpleName();

    private static final String INSTANCE_FACTORY = "getInstance";

    public HardcodedCatalogRule() {
        super(RULE_ID, Severity.REVIEW);
    }

    @Override
    protected void evaluate(RuleContext context, SourceFile source) {
        boolean importsDigest = source.tree().getImports().stream()
            .anyMatch(node -> !node.isStatic() && DIGEST_TYPE.equals(node.getQualifiedIdentifier().toString()));
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitMethod(MethodTree node, Void unused) {
                check(context, source, node.getBody(), importsDigest);
                return super.visitMethod(node, unused);
            }

            @Override
            public Void visitVariable(VariableTree node, Void unused) {
                check(context, source, node.getInitializer(), importsDigest);
                return super.visitVariable(node, unused);
            }
        }.scan(source.tree(), null);
    }

    private void check(RuleContext context, SourceFile source, Tree subtree, boolean importsDigest) {
        if (Boolean.TRUE.equals(new CatalogScanner(importsDigest).scan(subtree, null))) {
            report(context, source, subtree, MESSAGE);
        }
    }

    private static final class CatalogScanner extends TreeScanner<Boolean, Void> {

        private final Map<String, String> firstVersion = new HashMap<>();

        private final boolean importsDigest;

        private CatalogScanner(boolean importsDigest) {
            this.importsDigest = importsDigest;
        }

        @Override
        public Boolean visitLiteral(LiteralTree literal, Void unused) {
            if (literal.getValue() instanceof String value && IDENTIFIER.matcher(value).matches()) {
                Matcher version = VERSION_START.matcher(value);
                if (version.find()) {
                    String existing = this.firstVersion.putIfAbsent(value.substring(0, version.start()), value);
                    return existing != null && !existing.equals(value);
                }
            }
            return super.visitLiteral(literal, unused);
        }

        @Override
        public Boolean visitMethodInvocation(MethodInvocationTree node, Void unused) {
            if (node.getArguments().isEmpty() || !isDigestFactory(node.getMethodSelect())) {
                return super.visitMethodInvocation(node, unused);
            }
            Boolean algorithm = scanDigestArgument(node.getArguments().getFirst());
            return reduce(scan(node.getArguments().subList(1, node.getArguments().size()), unused), algorithm);
        }

        private boolean isDigestFactory(Tree selector) {
            if (!(selector instanceof MemberSelectTree member) || !INSTANCE_FACTORY.contentEquals(member.getIdentifier())) {
                return false;
            }
            String owner = member.getExpression().toString();
            return DIGEST_TYPE.equals(owner) || this.importsDigest && DIGEST_SIMPLE_NAME.equals(owner);
        }

        private Boolean scanDigestArgument(Tree algorithm) {
            // SHA names select a JCA primitive. Any predicates or computed values still
            // need to be inspected for a service catalog at their own call sites.
            return switch (algorithm) {
                case LiteralTree literal when literal.getValue() instanceof String name
                        && DIGEST_ALGORITHM.matcher(name).matches() -> false;
                case ParenthesizedTree parenthesized -> scanDigestArgument(parenthesized.getExpression());
                case ConditionalExpressionTree choice -> reduce(scan(choice.getCondition(), null),
                        reduce(scanDigestArgument(choice.getTrueExpression()),
                                scanDigestArgument(choice.getFalseExpression())));
                default -> scan(algorithm, null);
            };
        }

        @Override
        public Boolean reduce(Boolean next, Boolean previous) {
            return Boolean.TRUE.equals(next) || Boolean.TRUE.equals(previous);
        }

    }

}
