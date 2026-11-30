// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.optout;

import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import spoon.reflect.code.CtComment;
import spoon.reflect.declaration.CtCompilationUnit;
import spoon.reflect.declaration.CtType;

@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class JHarmonizerOptOutResolver {

    @NonNull
    private final CtCompilationUnit compilationUnit;

    @NonNull
    private final UnicodeTranslatedSrcFile unicodeTranslatedSrcFile;

    /**
     * Resolves file-level and type-level opt-out directives from a parsed source file.
     *
     * @param unicodeTranslatedSrcFile prepared Java source associated with the parsed Spoon model
     * @param compilationUnit Spoon model of the source file to inspect
     * @return the resolved opt-out summary
     */
    @NonNull
    public static JHarmonizerOptOuts resolve(
            @NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile, @NonNull CtCompilationUnit compilationUnit) {
        return new JHarmonizerOptOutResolver(compilationUnit, unicodeTranslatedSrcFile).resolve();
    }

    @NonNull
    private static List<CtComment> collectLeadingTypeComments(CtType<?> currentType) {
        return currentType.getComments().stream()
                .filter(comment -> comment.getPosition().getEndLine()
                        < currentType.getPosition().getLine())
                .sorted(Comparator.comparingInt(comment -> comment.getPosition().getSourceStart()))
                .toList();
    }

    private void collectTypeOptOutModes(
            CtType<?> currentType,
            boolean sortingDisabledInParents,
            Map<CtType<?>, JHarmonizerOptOutMode> typeOptOutModes) {
        JHarmonizerOptOutMode directOptOutMode = findTypeOptOutMode(currentType);
        if (directOptOutMode == JHarmonizerOptOutMode.FULLY_OFF) {
            typeOptOutModes.put(currentType, JHarmonizerOptOutMode.FULLY_OFF);
            return;
        }

        boolean sortingDisabledForCurrentType = sortingDisabledInParents;
        if (directOptOutMode == JHarmonizerOptOutMode.SORTING_OFF && !sortingDisabledInParents) {
            typeOptOutModes.put(currentType, JHarmonizerOptOutMode.SORTING_OFF);
            sortingDisabledForCurrentType = true;
        }

        for (CtType<?> nestedType : currentType.getNestedTypes()) {
            collectTypeOptOutModes(nestedType, sortingDisabledForCurrentType, typeOptOutModes);
        }
    }

    @Nullable
    private JHarmonizerOptOutMode findTypeOptOutMode(CtType<?> currentType) {
        JHarmonizerOptOutMode typeOptOutMode = null;
        CtComment previousTypeComment = null;
        for (CtComment leadingTypeComment : collectLeadingTypeComments(currentType)) {
            Optional<JHarmonizerOptOutMode> currentMode =
                    JHarmonizerOptOutCommentUtilities.parseTypeOptOutMode(unicodeTranslatedSrcFile, leadingTypeComment);
            if (currentMode.isEmpty()) {
                continue;
            }
            if (previousTypeComment != null) {
                String previousCommentCoordinates =
                        JHarmonizerOptOutCommentUtilities.formatOriginalSrcPathWithLineAndColumn(
                                unicodeTranslatedSrcFile, previousTypeComment.getPosition());
                JHarmonizerOptOutCommentUtilities.logIgnoredTypeOptOut(
                        leadingTypeComment,
                        "Later opt-out comment for type '%s' replaces the previously parsed one from %s; the last"
                                        .formatted(currentType.getQualifiedName(), previousCommentCoordinates)
                                + " applicable type-level opt-out wins",
                        unicodeTranslatedSrcFile);
            }

            typeOptOutMode = currentMode.orElseThrow();
            previousTypeComment = leadingTypeComment;
            if (typeOptOutMode == JHarmonizerOptOutMode.FULLY_OFF) {
                break;
            }
        }
        return typeOptOutMode;
    }

    @NonNull
    private JHarmonizerOptOuts resolve() {
        JHarmonizerOptOutMode fileOptOutMode = JHarmonizerOptOutFileScopeResolver.resolveFileOptOutMode(
                        unicodeTranslatedSrcFile, compilationUnit)
                .orElse(null);
        if (fileOptOutMode == JHarmonizerOptOutMode.FULLY_OFF) {
            return new JHarmonizerOptOuts(JHarmonizerOptOutMode.FULLY_OFF, Map.of());
        }

        @SuppressWarnings("PMD.UseConcurrentHashMap")
        Map<CtType<?>, JHarmonizerOptOutMode> typeOptOutModes = new HashMap<>();
        boolean sortingDisabledInParents = fileOptOutMode == JHarmonizerOptOutMode.SORTING_OFF;
        for (CtType<?> declaredType : compilationUnit.getDeclaredTypes()) {
            collectTypeOptOutModes(declaredType, sortingDisabledInParents, typeOptOutModes);
        }

        return typeOptOutModes.isEmpty() && fileOptOutMode == null
                ? JHarmonizerOptOuts.empty()
                : new JHarmonizerOptOuts(fileOptOutMode, Collections.unmodifiableMap(typeOptOutModes));
    }
}
