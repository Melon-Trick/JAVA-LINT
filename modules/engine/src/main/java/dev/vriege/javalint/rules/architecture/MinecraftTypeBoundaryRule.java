/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.rules.architecture;

import java.nio.file.Path;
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

    private static final String MESSAGE = "Keep Minecraft types inside a declared Minecraft adapter source root.";

    private static final String PARENT = "..";
    private static final String INVALID_ROOT = "Expected a project-relative Minecraft adapter root: ";

    private final List<Path> adapterRoots;

    public MinecraftTypeBoundaryRule(List<Path> adapterRoots) {
        super(RULE_ID, Severity.VIOLATION);
        this.adapterRoots = adapterRoots.stream().map(MinecraftTypeBoundaryRule::adapterRoot).distinct().toList();
    }

    private static Path adapterRoot(Path path) {
        Path normalized = path.normalize();
        if (normalized.isAbsolute() || normalized.toString().isBlank() || normalized.startsWith(PARENT)) {
            throw new IllegalArgumentException(INVALID_ROOT + path);
        }
        return normalized;
    }

    @Override
    protected void evaluate(RuleContext context, SourceFile source) {
        Path file = context.root().relativize(source.path());
        if (this.adapterRoots.stream().anyMatch(file::startsWith)) {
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
