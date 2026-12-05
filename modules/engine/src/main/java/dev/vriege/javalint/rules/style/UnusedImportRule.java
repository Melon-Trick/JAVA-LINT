/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.style;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import com.sun.source.doctree.DocCommentTree;
import com.sun.source.doctree.ReferenceTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.DocTreeScanner;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.rules.SourceRule;

public final class UnusedImportRule extends SourceRule {

    public static final String RULE_ID = "unused-import";

    private static final String MESSAGE = "No reference uses this import: ";

    private static final String REFERENCE_SEPARATOR = "[^\\p{javaJavaIdentifierPart}]+";

    private static final String WILDCARD = "*";

    public UnusedImportRule() {
        super(RULE_ID, Severity.VIOLATION);
    }

    @Override
    protected void evaluate(RuleContext context, SourceFile source) {
        Set<String> names = new HashSet<>();
        new TreePathScanner<Void, Void>() {
            @Override
            public Void scan(Tree tree, Void unused) {
                if (tree != null && getCurrentPath() != null) {
                    collectDocumentation(source, new TreePath(getCurrentPath(), tree), names);
                }
                return super.scan(tree, unused);
            }

            @Override
            public Void visitImport(ImportTree node, Void unused) {
                return null;
            }

            @Override
            public Void visitIdentifier(IdentifierTree node, Void unused) {
                names.add(node.getName().toString());
                return super.visitIdentifier(node, unused);
            }
        }.scan(source.tree(), null);
        checkImports(context, source, names);
    }

    private void checkImports(RuleContext context, SourceFile source, Set<String> names) {
        for (ImportTree node : source.tree().getImports()) {
            if (node.getQualifiedIdentifier() instanceof MemberSelectTree select) {
                String name = select.getIdentifier().toString();
                if (!name.equals(WILDCARD) && !names.contains(name)) {
                    report(context, source, node, MESSAGE + select);
                }
            }
        }
    }

    private static void collectDocumentation(SourceFile source, TreePath path, Set<String> names) {
        DocCommentTree doc = source.documentation().getDocCommentTree(path);
        if (doc == null) {
            return;
        }
        new DocTreeScanner<Void, Void>() {
            @Override
            public Void visitReference(ReferenceTree reference, Void unused) {
                Collections.addAll(names, reference.getSignature().split(REFERENCE_SEPARATOR));
                return super.visitReference(reference, unused);
            }
        }.scan(doc, null);
    }

}
