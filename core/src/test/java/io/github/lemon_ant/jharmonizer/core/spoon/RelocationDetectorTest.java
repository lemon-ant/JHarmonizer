// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.spoon;

import static io.github.lemon_ant.jharmonizer.core.files_handler.SrcFileCreator.createUnicodeTranslatedSrcFile;
import static io.github.lemon_ant.jharmonizer.core.spoon.RelocationDetector.findRelocations;
import static io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonTypeTreeTestUtils.collectTypesAndExplicitMembersInDeclarationOrder;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import io.github.lemon_ant.jharmonizer.core.translator.ParsingResult;
import io.github.lemon_ant.jharmonizer.core.translator.SrcAstTranslator;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.SpoonAstModel;
import java.nio.file.Path;
import java.util.List;
import lombok.NonNull;
import org.junit.jupiter.api.Test;
import spoon.reflect.declaration.CtMethod;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.CtTypeMember;

class RelocationDetectorTest {

    @Test
    void findRelocations_contiguousChunkMoved_reportsSingleRelocationWithMinimalMovedChunk() {
        // Given — sorted order is [a, b, c, d] but original was [c, d, a, b]
        // (chunk [a, b] moved to the front; equivalently [c, d] moved to the back)
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile = createUnicodeTranslatedSrcFile(
                Path.of("Sample.java"),
                "public class Sample {\n"
                        + "    public void a() {}\n\n"
                        + "    public void b() {}\n\n"
                        + "    public void c() {}\n\n"
                        + "    public void d() {}\n"
                        + "}\n");
        ParsingResult parsingResult = SrcAstTranslator.parse(unicodeTranslatedSrcFile);
        SpoonAstModel spoonAstModel = parsingResult.getSpoonAstModel();
        CtType<?> sampleType =
                spoonAstModel.getCompilationUnit().getDeclaredTypes().get(0);
        CtMethod<?> methodA = requireMethodByName(sampleType, "a");
        CtMethod<?> methodB = requireMethodByName(sampleType, "b");
        CtMethod<?> methodC = requireMethodByName(sampleType, "c");
        CtMethod<?> methodD = requireMethodByName(sampleType, "d");
        // Simulate original order: [c, d, a, b]
        List<CtTypeMember> simulatedOriginalOrder = List.of(methodC, methodD, methodA, methodB);

        // When
        List<MemberRelocation> relocations =
                findRelocations(simulatedOriginalOrder, spoonAstModel.getCompilationUnit());

        // Then — patience-sort LIS keeps the latest-finishing increasing run [c, d] stable;
        // [a, b] is reported as the single moved chunk inserted before c
        assertThat(relocations).hasSize(1);
        assertThat(relocations.get(0).getRelocatedMembers()).containsExactly(methodA, methodB);
        assertThat(relocations.get(0).getSortedPredecessor()).isNull();
        assertThat(relocations.get(0).getSortedSuccessor()).isEqualTo(methodC);
    }

    @Test
    void findRelocations_memberBelongingToRelocatedType_notFlaggedAsMemberViolation() {
        // Given
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile = createUnicodeTranslatedSrcFile(
                Path.of("Sample.java"), "class Alpha { static String label() {} }\nclass Beta {}\n");
        ParsingResult parsingResult = SrcAstTranslator.parse(unicodeTranslatedSrcFile);
        SpoonAstModel spoonAstModel = parsingResult.getSpoonAstModel();
        CtType<?> alpha = spoonAstModel.getCompilationUnit().getDeclaredTypes().get(0);
        CtType<?> beta = spoonAstModel.getCompilationUnit().getDeclaredTypes().get(1);
        CtTypeMember labelMethod = alpha.getMethods().iterator().next();
        // Simulate original order: Beta first, Alpha second; label stays as Alpha's only member.
        List<CtTypeMember> simulatedOriginalOrder = List.of(beta, alpha, labelMethod);

        // When
        List<MemberRelocation> relocations =
                findRelocations(simulatedOriginalOrder, spoonAstModel.getCompilationUnit());

        // Then
        assertThat(relocations)
                .noneMatch(relocation -> relocation.getRelocatedMembers().contains(labelMethod));
    }

    @Test
    void findRelocations_noChanges_returnsEmptyList() {
        // Given
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile = createUnicodeTranslatedSrcFile(
                Path.of("Sample.java"), "public class Sample {\n    public void a() {}\n\n    public void b() {}\n}\n");
        ParsingResult parsingResult = SrcAstTranslator.parse(unicodeTranslatedSrcFile);
        SpoonAstModel spoonAstModel = parsingResult.getSpoonAstModel();
        List<CtTypeMember> originalMemberOrder =
                collectTypesAndExplicitMembersInDeclarationOrder(spoonAstModel.getCompilationUnit());

        // When
        List<MemberRelocation> relocations = findRelocations(originalMemberOrder, spoonAstModel.getCompilationUnit());

        // Then
        assertThat(relocations).isEmpty();
    }

    @Test
    void findRelocations_oneMemberMovedFromLastToFirst_reportsSingleRelocationForMovedMember() {
        // Given — source-file AST has the "sorted" order [d, a, b, c] (d was last, now first)
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile = createUnicodeTranslatedSrcFile(
                Path.of("Sample.java"),
                "public class Sample {\n"
                        + "    public void d() {}\n\n"
                        + "    public void a() {}\n\n"
                        + "    public void b() {}\n\n"
                        + "    public void c() {}\n"
                        + "}\n");
        ParsingResult parsingResult = SrcAstTranslator.parse(unicodeTranslatedSrcFile);
        SpoonAstModel spoonAstModel = parsingResult.getSpoonAstModel();
        CtType<?> sampleType =
                spoonAstModel.getCompilationUnit().getDeclaredTypes().get(0);
        CtMethod<?> methodD = requireMethodByName(sampleType, "d");
        CtMethod<?> methodA = requireMethodByName(sampleType, "a");
        CtMethod<?> methodB = requireMethodByName(sampleType, "b");
        CtMethod<?> methodC = requireMethodByName(sampleType, "c");
        // Simulate original order: [a, b, c, d] — d was last
        List<CtTypeMember> simulatedOriginalOrder = List.of(methodA, methodB, methodC, methodD);

        // When
        List<MemberRelocation> relocations =
                findRelocations(simulatedOriginalOrder, spoonAstModel.getCompilationUnit());

        // Then — minimal moved set is just {d}; [a, b, c] remain stable as the longest increasing subsequence
        assertThat(relocations).hasSize(1);
        assertThat(relocations.get(0).getRelocatedMembers()).containsExactly(methodD);
        assertThat(relocations.get(0).getSortedPredecessor()).isNull();
        assertThat(relocations.get(0).getSortedSuccessor()).isEqualTo(methodA);
    }

    @Test
    void findRelocations_withEmptyOriginalMemberOrder_returnsEmptyList() {
        // Given
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile = createUnicodeTranslatedSrcFile(
                Path.of("Sample.java"), "public class Sample {\n    public void a() {}\n}\n");
        ParsingResult parsingResult = SrcAstTranslator.parse(unicodeTranslatedSrcFile);
        SpoonAstModel spoonAstModel = parsingResult.getSpoonAstModel();

        // When
        List<MemberRelocation> relocations = findRelocations(List.of(), spoonAstModel.getCompilationUnit());

        // Then
        assertThat(relocations).isEmpty();
    }

    @Test
    void streamTypesAndExplicitMembersInDeclarationOrder_multiRootTypeFile_collectsMembersInSourceOrder() {
        // Given
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile = createUnicodeTranslatedSrcFile(
                Path.of("Sample.java"), "class Alpha { static String label() {} }\nclass Beta {}\n");
        ParsingResult parsingResult = SrcAstTranslator.parse(unicodeTranslatedSrcFile);
        SpoonAstModel spoonAstModel = parsingResult.getSpoonAstModel();
        CtType<?> alpha = spoonAstModel.getCompilationUnit().getDeclaredTypes().get(0);
        CtType<?> beta = spoonAstModel.getCompilationUnit().getDeclaredTypes().get(1);
        CtTypeMember labelMethod = alpha.getMethods().iterator().next();

        // When
        List<CtTypeMember> memberOrder =
                collectTypesAndExplicitMembersInDeclarationOrder(spoonAstModel.getCompilationUnit());

        // Then — DFS source order: Alpha, Alpha.label, Beta
        assertThat(memberOrder).containsExactly(alpha, labelMethod, beta);
    }

    @NonNull
    private static CtMethod<?> requireMethodByName(CtType<?> type, String name) {
        return type.getMethods().stream()
                .filter(method -> method.getSimpleName().equals(name))
                .findFirst()
                .orElseThrow(
                        () -> new IllegalStateException("No method named '" + name + "' in " + type.getSimpleName()));
    }
}
