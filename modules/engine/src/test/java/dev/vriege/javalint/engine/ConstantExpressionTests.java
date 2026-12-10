/* Copyright (c) 2026 riege (Melon-Trick). Licensed under MIT. */

package dev.vriege.javalint.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import dev.vriege.javalint.api.Finding;
import dev.vriege.javalint.rules.ProjectRules;
import dev.vriege.javalint.rules.duplication.DuplicateConstantRule;

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConstantExpressionTests {

    private static final String ORIGINAL_FILE = "EntryValue.java";

    private static final String CANDIDATE_FILE = "RemoteValue.java";

    private static final String ORIGINAL = """
            class EntryValue {
                static final %s PAYLOAD = %s;
            }
            """;

    private static final String CANDIDATE = """
            interface RemoteValue {
                %s PAYLOAD = %s;
            }
            """;

    @TempDir
    Path project;

    @ParameterizedTest
    @CsvSource(delimiter = ';', quoteCharacter = '`', textBlock = """
            int; 60; 3 * (25 - 5)
            int; 2; 7 / 3
            int; -1; -7 % 3
            int; -2_147_483_648; -2_147_483_648 / -1
            int; -2; 2_147_483_647 * 2
            int; 16; 1 << 36L
            int; 2_147_483_647; -1 >>> 1L
            int; -2; -8 >> 2
            int; 35; 33 | 2
            int; 32; 35 & 60
            int; -9; ~((byte) 9 ^ 1)
            long; 8_589_934_592L; 1L << 97L
            long; 9_223_372_036_854_775_807L; -1L >>> 65
            long; 2_147_483_648L; 2L * 1_073_741_824
            long; -2L; 9_223_372_036_854_775_807L * 2
            long; -5L; ~4L
            String; "127 octets"; (byte) 383 + " octets"
            String; "2 small steps"; (short) 65_538 + " small steps"
            String; "B glyph"; ((char) (0x1_0000 + 'B')) + " glyph"
            String; "-2147483648 clamped"; (int) (-1d / 0d) + " clamped"
            String; "Infinity quotient"; 1d / 0d + " quotient"
            String; "NaN remainder"; 1f % 0f + " remainder"
            String; "-0.0 product"; -0f * 8 + " product"
            String; "0.33333334 single"; 1f / 3 + " single"
            String; "0.3333333333333333 double"; 1d / 3f + " double"
            String; "-128 promoted"; +(byte) 128 + " promoted"
            String; "128 negated"; -(byte) 128 + " negated"
            String; "true flag"; (boolean) true + " flag"
            """)
    void matchesJavaArithmeticAndPromotions(String type, String reference, String expression) throws IOException {
        List<Finding> findings = duplicates(type, reference, expression);
        assertEquals(List.of(CANDIDATE_FILE), findings.stream().map(Finding::file).toList());
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', quoteCharacter = '`', textBlock = """
            int; 1; 7 / 0
            int; 1; 7 % 0
            int; 16; Integer.parseInt("4") * 4
            int; 16; WIDTH * 4
            int; 16; (true ? 4 : 6) * 4
            long; 16L; 2L << 34
            String; "7 untouched"; 3 + (4 + " untouched")
            String; "0.0 zero sign"; (-0f * 4) + " zero sign"
            String; "3 untyped"; (Integer) 3 + " untyped"
            String; "null suffix"; null + " suffix"
            """)
    void preservesDifferentValuesAndLeavesUnresolvedExpressionsAlone(String type, String reference, String expression)
            throws IOException {
        assertEquals(List.of(), duplicates(type, reference, expression));
    }

    private List<Finding> duplicates(String type, String reference, String expression) throws IOException {
        Files.writeString(this.project.resolve(ORIGINAL_FILE), ORIGINAL.formatted(type, reference));
        Files.writeString(this.project.resolve(CANDIDATE_FILE), CANDIDATE.formatted(type, expression));
        return new JavaProjectAudit(ProjectRules.standard()).audit(this.project).findings().stream()
            .filter(finding -> DuplicateConstantRule.RULE_ID.equals(finding.rule()))
            .toList();
    }

}
