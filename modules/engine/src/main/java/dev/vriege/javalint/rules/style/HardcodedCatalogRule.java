/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.style;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.sun.source.tree.AnnotatedTypeTree;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.CaseTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.ConstantCaseLabelTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.SwitchExpressionTree;
import com.sun.source.tree.SwitchTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreeScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceConstants.Field;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.api.SourceSwitches.Site;
import dev.vriege.javalint.rules.ConstantExpression;
import dev.vriege.javalint.rules.SourceRule;

public final class HardcodedCatalogRule extends SourceRule {

    public static final String RULE_ID = "hardcoded-version-catalog";

    private static final String MESSAGE =
            "Multiple versioned identifiers share a family. Verify whether their owning service can enumerate them.";

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z][A-Za-z0-9]*+(?:[._/:-][A-Za-z0-9]++)*+");

    private static final Pattern VERSION_START = Pattern.compile("-v?\\d");

    // A numeric suffix in a field can be an index, a viewport size or a fixture ID.
    private static final Pattern FIELD_VERSION_START = Pattern.compile("-v\\d|-\\d++(?:\\.\\d|[a-zA-Z]++-|-[a-zA-Z])");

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
        List<FieldCatalog> catalogs = new ArrayList<>();
        List<ExecutableCatalog> executable = new ArrayList<>();
        Set<Field> fields = new HashSet<>();
        boolean importsDigest = importsDigest(source);
        scan(context, source, catalogs, fields, executable, importsDigest);
        Map<Field, String> resolved = context.sourceConstants().stringValues(fields);
        for (FieldCatalog catalog : catalogs) {
            checkConstantFields(context, catalog, resolved);
        }
        checkAttributedSwitches(context, source, executable, importsDigest);
    }

    private static boolean importsDigest(SourceFile source) {
        return source.tree().getImports().stream()
            .anyMatch(node -> !node.isStatic() && DIGEST_TYPE.equals(node.getQualifiedIdentifier().toString()));
    }

    private void scan(RuleContext context, SourceFile source, List<FieldCatalog> catalogs, Set<Field> requested,
            List<ExecutableCatalog> executable, boolean importsDigest) {
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitClass(ClassTree node, Void unused) {
                List<CatalogField> fields = constantFields(source, node);
                if (fields.size() > 1) {
                    catalogs.add(new FieldCatalog(source, fields));
                    for (CatalogField field : fields) {
                        if (field.literal() == null) {
                            requested.add(field.site());
                        }
                    }
                }
                return super.visitClass(node, unused);
            }

            @Override
            public Void visitMethod(MethodTree node, Void unused) {
                checkSyntax(context, source, node.getBody(), executable, importsDigest);
                return super.visitMethod(node, unused);
            }

            @Override
            public Void visitVariable(VariableTree node, Void unused) {
                checkSyntax(context, source, node.getInitializer(), executable, importsDigest);
                return super.visitVariable(node, unused);
            }
        }.scan(source.tree(), null);
    }

    private static List<CatalogField> constantFields(SourceFile source, ClassTree owner) {
        List<CatalogField> fields = new ArrayList<>();
        for (Tree member : owner.getMembers()) {
            if (member instanceof VariableTree field && ConstantExpression.isConstantField(field, owner.getKind())) {
                if (ConstantExpression.value(field.getInitializer()) instanceof String value) {
                    if (CatalogVersions.fieldCandidate(value)) {
                        fields.add(new CatalogField(field, value, null));
                    }
                }
                else if (potentialStringConstant(field)) {
                    long offset = source.positions().getStartPosition(source.tree(), field);
                    Field site = new Field(source.path(), offset, field.getName().toString());
                    fields.add(new CatalogField(field, null, site));
                }
            }
        }
        return List.copyOf(fields);
    }

    private static boolean potentialStringConstant(VariableTree field) {
        Tree type = field.getType();
        if (type instanceof AnnotatedTypeTree annotated) {
            type = annotated.getUnderlyingType();
        }
        String spelling = type.toString();
        ExpressionTree initializer = field.getInitializer();
        if (initializer == null || !(String.class.getSimpleName().equals(spelling)
                || String.class.getName().equals(spelling))) {
            return false;
        }
        return switch (initializer.getKind()) {
            case IDENTIFIER, MEMBER_SELECT, PLUS, PARENTHESIZED, CONDITIONAL_EXPRESSION, TYPE_CAST -> true;
            default -> false;
        };
    }

    private void checkConstantFields(RuleContext context, FieldCatalog catalog, Map<Field, String> resolved) {
        CatalogVersions versions = new CatalogVersions(FIELD_VERSION_START);
        for (CatalogField field : catalog.fields()) {
            String value = (field.literal() != null) ? field.literal() : resolved.get(field.site());
            if (value != null && !isDigestAlgorithm(value) && versions.observe(value)) {
                report(context, catalog.source(), field.tree(), MESSAGE);
            }
        }
    }

    private void checkSyntax(RuleContext context, SourceFile source, Tree subtree,
            List<ExecutableCatalog> executable, boolean importsDigest) {
        CatalogScanner scanner = new CatalogScanner(source, importsDigest, Map.of());
        if (Boolean.TRUE.equals(scanner.scan(subtree, null))) {
            report(context, source, subtree, MESSAGE);
        }
        else if (!scanner.unresolved.isEmpty()) {
            executable.add(new ExecutableCatalog(subtree, Set.copyOf(scanner.unresolved)));
        }
    }

    private void checkAttributedSwitches(RuleContext context, SourceFile source, List<ExecutableCatalog> executable,
            boolean importsDigest) {
        Set<Site> requested = executable.stream().flatMap(catalog -> catalog.switches().stream())
            .collect(Collectors.toSet());
        Map<Site, List<String>> values = context.sourceSwitches().stringCaseValues(requested);
        for (ExecutableCatalog catalog : executable) {
            if (catalog.switches().stream().anyMatch(values::containsKey)
                    && Boolean.TRUE.equals(new CatalogScanner(source, importsDigest, values).scan(catalog.tree(), null))) {
                report(context, source, catalog.tree(), MESSAGE);
            }
        }
    }

    private static boolean isDigestAlgorithm(String value) {
        return DIGEST_ALGORITHM.matcher(value).matches();
    }

    private record CatalogField(VariableTree tree, String literal, Field site) {
    }

    private record FieldCatalog(SourceFile source, List<CatalogField> fields) {
    }

    private record ExecutableCatalog(Tree tree, Set<Site> switches) {
    }

    private static final class CatalogVersions {

        private final Pattern versionStart;

        private final Map<String, String> firstVersion = new HashMap<>();

        private final Set<String> reportedFamilies = new HashSet<>();

        CatalogVersions(Pattern versionStart) {
            this.versionStart = versionStart;
        }

        static boolean fieldCandidate(String value) {
            return !isDigestAlgorithm(value) && IDENTIFIER.matcher(value).matches()
                    && FIELD_VERSION_START.matcher(value).find();
        }

        boolean observe(String value) {
            if (!IDENTIFIER.matcher(value).matches()) {
                return false;
            }
            Matcher version = this.versionStart.matcher(value);
            if (!version.find()) {
                return false;
            }
            String family = value.substring(0, version.start());
            String existing = this.firstVersion.putIfAbsent(family, value);
            return existing != null && !existing.equals(value) && this.reportedFamilies.add(family);
        }

    }

    private static final class CatalogScanner extends TreeScanner<Boolean, Void> {

        private final CatalogVersions versions = new CatalogVersions(VERSION_START);
        private final Set<Site> unresolved = new HashSet<>();

        private final SourceFile source;
        private final boolean importsDigest;
        private final Map<Site, List<String>> values;

        private CatalogScanner(SourceFile source, boolean importsDigest, Map<Site, List<String>> values) {
            this.source = source;
            this.importsDigest = importsDigest;
            this.values = values;
        }

        @Override
        public Boolean visitClass(ClassTree node, Void unused) {
            return false;
        }

        @Override
        public Boolean visitSwitch(SwitchTree node, Void unused) {
            return reduce(super.visitSwitch(node, unused), observeSwitch(node, node.getCases()));
        }

        @Override
        public Boolean visitSwitchExpression(SwitchExpressionTree node, Void unused) {
            return reduce(super.visitSwitchExpression(node, unused), observeSwitch(node, node.getCases()));
        }

        private boolean observeSwitch(Tree node, List<? extends CaseTree> cases) {
            long start = this.source.positions().getStartPosition(this.source.tree(), node);
            Site site = new Site(this.source.path(), start);
            List<String> attributed = this.values.get(site);
            if (attributed != null) {
                return attributed.stream().anyMatch(this.versions::observe);
            }
            if (cases.stream().flatMap(branch -> branch.getLabels().stream()).anyMatch(label ->
                    label instanceof ConstantCaseLabelTree constant && needsAttribution(constant.getConstantExpression()))) {
                this.unresolved.add(site);
            }
            return false;
        }

        private static boolean needsAttribution(ExpressionTree expression) {
            return switch (expression.getKind()) {
                case IDENTIFIER, MEMBER_SELECT -> true;
                case PLUS, PARENTHESIZED, TYPE_CAST, CONDITIONAL_EXPRESSION ->
                    ConstantExpression.value(expression) == null;
                default -> false;
            };
        }

        @Override
        public Boolean visitLiteral(LiteralTree literal, Void unused) {
            return literal.getValue() instanceof String value && this.versions.observe(value);
        }

        @Override
        public Boolean visitBinary(BinaryTree node, Void unused) {
            if (node.getKind() == Tree.Kind.PLUS && ConstantExpression.value(node) instanceof String value) {
                return this.versions.observe(value);
            }
            return super.visitBinary(node, unused);
        }

        @Override
        public Boolean visitMethodInvocation(MethodInvocationTree node, Void unused) {
            if (node.getArguments().isEmpty() || !isDigestFactory(node.getMethodSelect())) {
                return super.visitMethodInvocation(node, unused);
            }
            Boolean algorithm = scanDigestArgument(node.getArguments().getFirst());
            return reduce(super.scan(node.getArguments().subList(1, node.getArguments().size()), unused), algorithm);
        }

        private boolean isDigestFactory(Tree selector) {
            if (!(selector instanceof MemberSelectTree member) || !INSTANCE_FACTORY.contentEquals(member.getIdentifier())) {
                return false;
            }
            String owner = member.getExpression().toString();
            return DIGEST_TYPE.equals(owner) || this.importsDigest && DIGEST_SIMPLE_NAME.equals(owner);
        }

        private Boolean scanDigestArgument(ExpressionTree algorithm) {
            // SHA names select a JCA primitive. Any predicates or computed values still
            // need to be inspected for a service catalog at their own call sites.
            if (ConstantExpression.value(algorithm) instanceof String value
                    && isDigestAlgorithm(value)) {
                return false;
            }
            return switch (algorithm) {
                case ParenthesizedTree parenthesized -> scanDigestArgument(parenthesized.getExpression());
                case ConditionalExpressionTree choice -> reduce(super.scan(choice.getCondition(), null),
                        reduce(scanDigestArgument(choice.getTrueExpression()),
                                scanDigestArgument(choice.getFalseExpression())));
                default -> super.scan(algorithm, null);
            };
        }

        @Override
        public Boolean reduce(Boolean next, Boolean previous) {
            return Boolean.TRUE.equals(next) || Boolean.TRUE.equals(previous);
        }

    }

}
