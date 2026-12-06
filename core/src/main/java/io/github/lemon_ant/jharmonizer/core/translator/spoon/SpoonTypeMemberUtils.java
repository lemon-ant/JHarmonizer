// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator.spoon;

import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import spoon.reflect.code.CtComment;
import spoon.reflect.code.CtComment.CommentType;
import spoon.reflect.cu.SourcePosition;
import spoon.reflect.cu.position.BodyHolderSourcePosition;
import spoon.reflect.declaration.CtCompilationUnit;
import spoon.reflect.declaration.CtType;
import spoon.reflect.declaration.CtTypeMember;

/** Inspects source boundaries and attached comments when printing types and their members. */
@UtilityClass
class SpoonTypeMemberUtils {

    /**
     * Returns the source end of the last trailing comment attached by Spoon to this member,
     * or the member's own source end when no such comment exists.
     * This prevents trailing comments from being cut off when there is no next member.
     *
     * @param member the type member to inspect
     * @return the inclusive source index of the effective end of this member
     */
    static int findEffectiveMemberEnd(@NonNull CtTypeMember member) {
        int memberEnd = member.getPosition().getSourceEnd();
        SourcePosition ownerPosition = member.getDeclaringType().getPosition();
        return member.getComments().stream()
                .filter(comment -> comment.getPosition().isValidPosition())
                .filter(comment -> comment.getPosition().getSourceStart() > memberEnd)
                // TODO(Spoon 11.5.0): Spoon's class comment builder selects a nearby member by source distance.
                // In "class A { int x; } // footer", x.getComments() includes the footer beyond the closing brace.
                // Extending the field's range would copy the brace with x. Drop the body-end filter once Spoon
                // keeps the footer outside the field's attached comments.
                .filter(comment -> !(ownerPosition instanceof BodyHolderSourcePosition body)
                        || comment.getPosition().getSourceStart() < body.getBodyEnd())
                .mapToInt(comment -> comment.getPosition().getSourceEnd())
                .max()
                .orElse(memberEnd);
    }

    /**
     * Finds the last character to print with a top-level type, including its attached line comment at EOF.
     * @param unicodeTranslatedSrcFile original source and its Unicode translation
     * @param rootType top-level type whose source range is being printed
     * @return inclusive end offset in the original source
     */
    static int findEffectiveRootTypeEnd(
            @NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile, @NonNull CtType<?> rootType) {
        int reportedOriginalEnd = rootType.getPosition().getSourceEnd();
        String translatedSrcCode = unicodeTranslatedSrcFile.getTranslatedSrcCode();
        // In compilable Java, a final translated backslash can only occur in a line comment.
        // TODO(Spoon 11.5.0): In EscapedBackslashFooter (printer scenario 16), the reported type range stops
        // before the six-character escape ending its attached line comment. printTail would move it to a new line.
        // Drop this extension once the type range includes the final backslash's full spelling, escaped or literal.
        if (translatedSrcCode.endsWith("\\")
                && reportedOriginalEnd + 1
                        >= unicodeTranslatedSrcFile.findOriginalOffset(translatedSrcCode.length() - 1)) {
            return unicodeTranslatedSrcFile.getOriginalSrcCode().length() - 1;
        }
        return reportedOriginalEnd;
    }

    /**
     * Finds comments adjacent to the first type that Spoon left outside its source range.
     * @param unicodeTranslatedSrcFile source text and its Unicode translation
     * @param compilationUnit Spoon model of the source file containing the original comments
     * @param originalTypeStart first type's original source start
     * @return original source offset of the type's leading comments, excluding a separate file header
     */
    static int findLeadingTypeCommentStart(
            @NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile,
            @NonNull CtCompilationUnit compilationUnit,
            int originalTypeStart) {
        // TODO(Spoon 11.5.0): TypeJavaDocPreservation (printer scenario 19) has no package or imports.
        // Spoon attaches both file header comments and the first type's JavaDoc to CtCompilationUnit. Moving the
        // reported type range would leave its JavaDoc behind. Drop this scan once the range includes the adjacent
        // type comments and JavaDoc and excludes the separate file header.
        List<CtComment> commentsBeforeTypeInReverseSrcOrder = compilationUnit.getComments().stream()
                .filter(comment -> comment.getPosition().isValidPosition())
                .filter(comment -> comment.getPosition().getSourceEnd() < originalTypeStart)
                .sorted(Comparator.comparingInt(
                                (CtComment comment) -> comment.getPosition().getSourceStart())
                        .reversed())
                .toList();
        int originalFirstCommentStart = originalTypeStart;
        int originalFirstJavaDocStart = originalTypeStart;
        for (CtComment comment : commentsBeforeTypeInReverseSrcOrder) {
            SourcePosition commentPosition = comment.getPosition();
            // An escaped line break or space can separate the comment from its declaration.
            String translatedGap = unicodeTranslatedSrcFile.readTranslatedRange(
                    commentPosition.getSourceEnd() + 1, originalFirstCommentStart);
            if (!CommentGapPatterns.ADJACENT_COMMENT_GAP.matcher(translatedGap).matches()) {
                break;
            }
            originalFirstCommentStart = commentPosition.getSourceStart();
            if (comment.getCommentType() == CommentType.JAVADOC) {
                originalFirstJavaDocStart = originalFirstCommentStart;
            }
        }
        // The loop collected one adjacent block of any length, with no blank line or source text between its
        // comments and the first type. If only whitespace precedes this block, treat it as reaching the file start.
        // Split such a block at the earliest JavaDoc in source order: earlier comments belong to the file;
        // the JavaDoc and all following comments in the block belong to the type.
        // Without JavaDoc, originalFirstJavaDocStart remains originalTypeStart, so the whole block belongs to the file.
        // If any non-whitespace content precedes the block (e.g. a separate license header), the entire adjacent
        // block belongs to the type, starting at originalFirstCommentStart.
        // The caller keeps text before the returned offset at the file top; comments from that offset move with the
        // type.
        // Examples (\n denotes a line break):
        // "// license\nclass A {}" -> originalTypeStart: the license stays at the top of the file.
        // "// license\n/** A docs */\n// details\nclass A {}" -> JavaDoc and details move with A.
        // "// license\n\n// A docs\nclass A {}" -> originalFirstCommentStart: the adjacent comment moves with A.
        return unicodeTranslatedSrcFile
                        .readTranslatedRange(0, originalFirstCommentStart)
                        .isBlank()
                ? originalFirstJavaDocStart
                : originalFirstCommentStart;
    }

    /**
     * Detects leading comments, excluding misplaced trailing comments and enclosing-type JavaDoc.
     * @param member the member to inspect
     * @param memberDeclarationEndLines the set of last source lines of declarations in the same type
     * @param typeDeclarationStartLine the enclosing type's declaration line
     * @return {@code true} if the member has a genuine leading comment
     */
    static boolean hasLeadingCommentOnSeparateLine(
            @NonNull CtTypeMember member,
            @NonNull Set<Integer> memberDeclarationEndLines,
            int typeDeclarationStartLine) {
        return member.getComments().stream()
                .filter(comment -> comment.getPosition().isValidPosition())
                // TODO(Spoon 11.5.0): In TestListener (regression 10), the spaces after conn place "// keep volatile"
                // closer to the following field, config. Spoon picks config by source distance. With a single space
                // it picks conn. Treating this as a leading comment adds a blank line before config. Drop the line
                // filter once Spoon attaches the comment to conn with either spacing.
                .filter(comment -> !memberDeclarationEndLines.contains(
                        comment.getPosition().getLine()))
                // TODO(Spoon 11.5.0): Spoon's interface comment builder looks for the nearest field or method.
                // In the expected RegistryService (regression 11), it attaches Builder's JavaDoc to build().
                // Treating it as method JavaDoc would add a blank line after Builder's opening brace. Drop the
                // line filter once Spoon attaches the JavaDoc to Builder itself.
                .filter(comment -> comment.getPosition().getLine() >= typeDeclarationStartLine)
                .anyMatch(comment -> comment.getPosition().getEndLine()
                        < member.getPosition().getLine());
    }

    /**
     * Returns whether the member has a leading comment whose content matches the given group header.
     *
     * @param member      the type member to inspect
     * @param groupHeader the expected group header text (trimmed, without comment delimiters)
     * @return {@code true} if a matching leading comment exists
     */
    static boolean hasMatchingLeadingComment(@NonNull CtTypeMember member, @NonNull String groupHeader) {
        return member.getComments().stream()
                .filter(comment -> comment.getPosition().getEndLine()
                        < member.getPosition().getLine())
                .map(comment -> comment.getContent().trim())
                .anyMatch(groupHeader::equals);
    }

    /** Whitespace rules for associating leading comments with a type. */
    @UtilityClass
    private static final class CommentGapPatterns {

        /**
         * Matches the entire gap between a comment and the following comment or type declaration.
         * Allows spaces, tabs ({@code \t}), and form feeds ({@code \f}) around zero or one line separator:
         * LF ({@code \n}), CR ({@code \r}), or CRLF ({@code \r\n}). Two separators form a blank line,
         * separating an earlier comment block from the type. Any other character also breaks adjacency.
         *
         * <p>Examples use Java string notation:
         * <pre>{@code
         * ""           -> matches: no gap
         * " \t\f"      -> matches: spaces, tabs, and form feeds
         * "\n    "     -> matches: LF followed by indentation
         * " \r\t"      -> matches: one CR with surrounding whitespace
         * " \r\n\t"    -> matches: CRLF counts as one separator
         * "\n\n"       -> does not match: a blank line
         * "\r\n \r\n"  -> does not match: a blank line containing a space
         * " class "    -> does not match: source text in the gap
         * }</pre>
         */
        @NonNull
        private static final Pattern ADJACENT_COMMENT_GAP = Pattern.compile("[ \\t\\f]*(?:\\r\\n|\\r|\\n)?[ \\t\\f]*");
    }
}
