// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.optout;

import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import java.util.Comparator;
import java.util.List;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import spoon.reflect.code.CtComment;
import spoon.reflect.cu.SourcePosition;
import spoon.reflect.declaration.CtCompilationUnit;
import spoon.reflect.declaration.CtElement;
import spoon.reflect.visitor.filter.TypeFilter;

@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
final class JHarmonizerOptOutFileScopeResolver {

    @NonNull
    private final CtCompilationUnit compilationUnit;

    @NonNull
    private final UnicodeTranslatedSrcFile unicodeTranslatedSrcFile;

    /**
     * In ordinary files with declared types, checks Spoon comments ending before the first top-level type's
     * reported start. In package and module descriptors and files without declared types, checks comment tokens
     * throughout the source file.
     *
     * @param unicodeTranslatedSrcFile prepared Java source associated with the parsed Spoon model
     * @param compilationUnit Spoon model of the source file
     * @return resolved file-scope opt-out mode, or {@code null} when no directive is present
     */
    @Nullable
    static JHarmonizerOptOutMode resolveFileOptOutMode(
            @NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile, @NonNull CtCompilationUnit compilationUnit) {
        return new JHarmonizerOptOutFileScopeResolver(compilationUnit, unicodeTranslatedSrcFile)
                .resolveFileOptOutMode();
    }

    private static boolean isBeforeFirstDeclaredType(CtComment comment, CtCompilationUnit compilationUnit) {
        return comment.getPosition().getSourceEnd()
                < compilationUnit.getDeclaredTypes().stream()
                        .map(CtElement::getPosition)
                        .mapToInt(SourcePosition::getSourceStart)
                        .min()
                        .orElse(Integer.MAX_VALUE);
    }

    @Nullable
    private static JHarmonizerOptOutMode resolveFromCandidates(List<FileScopeOptOutCandidate> optOutCandidates) {
        JHarmonizerOptOutMode fileOptOutMode = null;
        FileScopeOptOutCandidate previousCandidate = null;
        for (FileScopeOptOutCandidate optOutCandidate : optOutCandidates) {
            JHarmonizerOptOutMode currentMode = optOutCandidate.getOptOutMode();
            if (currentMode == null) {
                continue;
            }
            if (fileOptOutMode != null) {
                JHarmonizerOptOutCommentUtilities.logIgnoredFileOptOut(
                        optOutCandidate.getFormattedOriginalSrcCoordinates(),
                        "Later file-scope opt-out replaces the previously parsed one from %s; the last applicable"
                                        .formatted(previousCandidate.getFormattedOriginalSrcCoordinates())
                                + " file-scope opt-out wins");
            }

            fileOptOutMode = currentMode;
            previousCandidate = optOutCandidate;
            if (fileOptOutMode == JHarmonizerOptOutMode.FULLY_OFF) {
                break;
            }
        }
        return fileOptOutMode;
    }

    private boolean requiresCommentTokenScan() {
        // TODO(Spoon 11.5.0): In reorder scenario 21, CtCompilationUnit traversal returns no comments for
        // package-info.java, module-info.java or CommentOnly.java, although each contains an opt-out directive.
        // Scan their comment tokens so the directives take effect. Remove this scan once traversal returns the
        // directive comments for all three inputs.
        CtCompilationUnit.UNIT_TYPE unitType = compilationUnit.getUnitType();
        if (unitType == CtCompilationUnit.UNIT_TYPE.PACKAGE_DECLARATION
                || unitType == CtCompilationUnit.UNIT_TYPE.MODULE_DECLARATION) {
            return true;
        }
        return unitType == CtCompilationUnit.UNIT_TYPE.TYPE_DECLARATION
                && compilationUnit.getDeclaredTypes().isEmpty();
    }

    @Nullable
    private JHarmonizerOptOutMode resolveFileOptOutMode() {
        if (requiresCommentTokenScan()) {
            return resolveFromCommentTokens();
        }
        return resolveFromAstComments();
    }

    @Nullable
    private JHarmonizerOptOutMode resolveFromAstComments() {
        List<FileScopeOptOutCandidate> fileComments =
                compilationUnit.getElements(new TypeFilter<>(CtComment.class)).stream()
                        .filter(comment -> isBeforeFirstDeclaredType(comment, compilationUnit))
                        .sorted(Comparator.comparingInt(
                                comment -> comment.getPosition().getSourceStart()))
                        .map(comment -> new FileScopeOptOutCandidate(
                                JHarmonizerOptOutCommentUtilities.formatOriginalSrcPathWithLineAndColumn(
                                        unicodeTranslatedSrcFile, comment.getPosition()),
                                JHarmonizerOptOutCommentUtilities.parseTypeOptOutMode(
                                        unicodeTranslatedSrcFile, comment)))
                        .toList();
        return resolveFromCandidates(fileComments);
    }

    @Nullable
    private JHarmonizerOptOutMode resolveFromCommentTokens() {
        List<FileScopeOptOutCandidate> fileComments =
                JHarmonizerOptOutCommentUtilities.collectAllSrcComments(unicodeTranslatedSrcFile).stream()
                        .map(comment -> new FileScopeOptOutCandidate(
                                JHarmonizerOptOutCommentUtilities.formatOriginalSrcPathWithLineAndColumn(
                                        unicodeTranslatedSrcFile, comment.getOriginalCommentOffset()),
                                JHarmonizerOptOutCommentUtilities.parseFileScopeOptOutMode(
                                        comment.getTranslatedComment(),
                                        comment.getOriginalCommentOffset(),
                                        unicodeTranslatedSrcFile)))
                        .toList();
        return resolveFromCandidates(fileComments);
    }

    @Value
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    private static class FileScopeOptOutCandidate {

        @NonNull
        String formattedOriginalSrcCoordinates;

        @Nullable
        JHarmonizerOptOutMode optOutMode;
    }
}
