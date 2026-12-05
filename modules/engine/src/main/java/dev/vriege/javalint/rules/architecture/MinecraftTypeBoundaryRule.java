/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.architecture;

import java.util.List;

import com.sun.source.tree.ImportTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreeScanner;

import dev.vriege.javalint.api.Finding.Severity;
import dev.vriege.javalint.api.RuleContext;
import dev.vriege.javalint.api.SourceFile;
import dev.vriege.javalint.rules.SourceRule;

public final class MinecraftTypeBoundaryRule extends SourceRule {

    public static final String RULE_ID = "minecraft-type-boundary";

    private static final List<String> GAME_NAMESPACES = List.of("net.minecraft.", "com.mojang.blaze3d.");

    private static final String MESSAGE = "Keep Minecraft types inside an authorized integration package.";

    private final List<String> allowedPackages;

    public MinecraftTypeBoundaryRule(List<String> allowedPackages) {
        super(RULE_ID, Severity.VIOLATION);
        this.allowedPackages = List.copyOf(allowedPackages);
    }

    @Override
    protected void evaluate(RuleContext context, SourceFile source) {
        Tree declaration = source.tree().getPackageName();
        if (declaration != null && this.allowedPackages.stream().anyMatch(declaration.toString()::startsWith)) {
            return;
        }
        new TreeScanner<Void, Void>() {
            @Override
            public Void visitImport(ImportTree node, Void unused) {
                check(node.getQualifiedIdentifier());
                return null;
            }

            @Override
            public Void visitMemberSelect(MemberSelectTree node, Void unused) {
                if (check(node)) {
                    return null;
                }
                return super.visitMemberSelect(node, unused);
            }

            private boolean check(Tree node) {
                String reference = node.toString();
                if (GAME_NAMESPACES.stream().noneMatch(reference::startsWith)) {
                    return false;
                }
                report(context, source, node, MESSAGE);
                return true;
            }
        }.scan(source.tree(), null);
    }

}
