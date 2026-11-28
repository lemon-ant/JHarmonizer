// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.optout;

import static io.github.lemon_ant.jharmonizer.core.utilities.JavaTokenSourceUtils.createCommentTokenScanner;
import static io.github.lemon_ant.jharmonizer.core.utilities.SrcCodeUtils.findLineEnd;

import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.jdt.core.compiler.IScanner;
import org.eclipse.jdt.core.compiler.ITerminalSymbols;
import org.eclipse.jdt.core.compiler.InvalidInputException;
import org.jspecify.annotations.Nullable;
import spoon.reflect.code.CtComment;
import spoon.reflect.code.CtComment.CommentType;
import spoon.reflect.cu.SourcePosition;
import spoon.support.compiler.jdt.JDTCommentBuilder;

@Slf4j
@UtilityClass
class JHarmonizerOptOutCommentUtilities {
    private static final char LINE_FEED = '\n';

    /**
     * Scans the entire source file through EOF and returns every line, block, and Javadoc comment in source order.
     * The file-scope resolver uses this scan for package and module descriptors and files without declared types,
     * where Spoon can leave comments unattached. The resolver checks the returned comments for directives.
     * JDT recognizes comment delimiters after Unicode translation. A string literal such as
     * {@code "// @jharmonizer:fully-off"} is a string token and is skipped.
     *
     * @param unicodeTranslatedSrcFile original and translated Java source text
     * @return comments in source order, each with its translated text and starting offset in the original source
     */
    @NonNull
    static List<SrcComment> collectAllSrcComments(@NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile) {
        IScanner scanner = createCommentTokenScanner(unicodeTranslatedSrcFile.getOriginalSrcCode());
        List<SrcComment> comments = new ArrayList<>();
        try {
            int token = scanner.getNextToken();
            while (token != ITerminalSymbols.TokenNameEOF) {
                if (token == ITerminalSymbols.TokenNameCOMMENT_LINE
                        || token == ITerminalSymbols.TokenNameCOMMENT_BLOCK
                        || token == ITerminalSymbols.TokenNameCOMMENT_JAVADOC) {
                    int originalStart = scanner.getCurrentTokenStartPosition();
                    int originalEndExclusive = scanner.getCurrentTokenEndPosition() + 1;
                    comments.add(new SrcComment(
                            originalStart,
                            readTranslatedComment(unicodeTranslatedSrcFile, originalStart, originalEndExclusive)));
                }
                token = scanner.getNextToken();
            }
        } catch (InvalidInputException exception) {
            throw new IllegalArgumentException(
                    "Cannot scan Java comments at source offset " + scanner.getCurrentTokenStartPosition(), exception);
        }
        return Collections.unmodifiableList(comments);
    }

    /**
     * Formats the original file path, line and column for a UTF-16 offset. Lines and columns start at one.
     * Each LF starts a new line, and each UTF-16 code unit in the original spelling counts as one column.
     *
     * @param unicodeTranslatedSrcFile source file that owns the offset
     * @param originalOffset zero-based UTF-16 offset in the original source
     * @return diagnostic coordinates in {@code path:line:column} format
     */
    @NonNull
    static String formatOriginalSrcPathWithLineAndColumn(
            @NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile, int originalOffset) {
        int line = 1;
        int column = 1;
        String originalSrcCode = unicodeTranslatedSrcFile.getOriginalSrcCode();
        for (int index = 0; index < originalOffset && index < originalSrcCode.length(); index++) {
            if (originalSrcCode.charAt(index) == LINE_FEED) {
                line++;
                column = 1;
                continue;
            }
            column++;
        }
        return unicodeTranslatedSrcFile.getPath() + ":" + line + ":" + column;
    }

    /**
     * Formats the original file path with the line and column reported by Spoon.
     *
     * @param unicodeTranslatedSrcFile source file that owns the position
     * @param spoonPosition position in the parsed original source
     * @return diagnostic coordinates in {@code path:line:column} format
     */
    @NonNull
    static String formatOriginalSrcPathWithLineAndColumn(
            @NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile, @NonNull SourcePosition spoonPosition) {
        return unicodeTranslatedSrcFile.getPath() + ":" + spoonPosition.getLine() + ":" + spoonPosition.getColumn();
    }

    /**
     * Logs that a file-scope directive was ignored.
     *
     * @param originalCommentOffset absolute offset of ignored directive
     * @param message ignore reason
     * @param unicodeTranslatedSrcFile source file used for location formatting
     */
    static void logIgnoredFileOptOut(
            int originalCommentOffset,
            @NonNull String message,
            @NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile) {
        if (log.isWarnEnabled()) {
            log.warn(
                    "{} at {}",
                    message,
                    formatOriginalSrcPathWithLineAndColumn(unicodeTranslatedSrcFile, originalCommentOffset));
        }
    }

    /**
     * Logs that a resolved file-scope directive candidate was ignored.
     *
     * @param formattedOriginalSrcCoordinates original file path, line and column of the directive
     * @param message ignore reason
     */
    static void logIgnoredFileOptOut(@NonNull String formattedOriginalSrcCoordinates, @NonNull String message) {
        if (log.isWarnEnabled()) {
            log.warn("{} at {}", message, formattedOriginalSrcCoordinates);
        }
    }

    /**
     * Logs that a type-level directive was ignored.
     *
     * @param comment comment that contained the ignored directive
     * @param message ignore reason
     * @param unicodeTranslatedSrcFile source file used for location formatting
     */
    static void logIgnoredTypeOptOut(
            @NonNull CtComment comment,
            @NonNull String message,
            @NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile) {
        if (log.isWarnEnabled()) {
            log.warn(
                    "{} at {}",
                    message,
                    formatOriginalSrcPathWithLineAndColumn(unicodeTranslatedSrcFile, comment.getPosition()));
        }
    }

    /**
     * Parses a file-scope opt-out directive from a translated comment token.
     *
     * @param translatedComment Java comment text after Unicode translation
     * @param originalCommentOffset absolute offset in the source file
     * @param unicodeTranslatedSrcFile source file used for warning location formatting
     * @return resolved mode, or {@code null} when the comment does not contain a valid opt-out directive
     */
    @Nullable
    static JHarmonizerOptOutMode parseFileScopeOptOutMode(
            @NonNull String translatedComment,
            int originalCommentOffset,
            @NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile) {
        String normalizedContent = translatedComment
                .replaceFirst("^//", "")
                .replaceFirst("^/\\*+", "")
                .replaceFirst("\\*+/$", "")
                .trim()
                .toLowerCase(Locale.ROOT);

        // Locate the directive token in normalized comment content.
        int tokenPrefixIndex = normalizedContent.indexOf(JHarmonizerOptOutMode.TOKEN_PREFIX);

        // Fast-exit for regular comments without any JHarmonizer directive token.
        if (tokenPrefixIndex < 0) {
            return null;
        }

        // Keep parity with AST parsing rules: Javadoc comments are never treated as opt-out directives.
        if (translatedComment.startsWith("/**")) {
            logIgnoredFileOptOut(
                    originalCommentOffset, "Javadoc opt-out comments are ignored", unicodeTranslatedSrcFile);
            return null;
        }

        // Directive token must start at the beginning of comment payload after normalization.
        if (tokenPrefixIndex != 0) {
            logIgnoredFileOptOut(
                    originalCommentOffset, "Malformed opt-out comment is ignored", unicodeTranslatedSrcFile);
            return null;
        }

        // Delegate token-to-mode conversion to canonical enum parser and log unsupported tokens.
        try {
            return JHarmonizerOptOutMode.fromToken(normalizedContent);
        } catch (IllegalArgumentException exception) {
            logIgnoredFileOptOut(originalCommentOffset, exception.getMessage(), unicodeTranslatedSrcFile);
            return null;
        }
    }

    /**
     * Parses a type-level opt-out directive from a Spoon comment.
     *
     * @param unicodeTranslatedSrcFile translated text indexed by the original source offsets
     * @param comment candidate comment attached to a type
     * @return resolved mode, or {@code null} when the comment does not contain a valid opt-out directive
     */
    @Nullable
    static JHarmonizerOptOutMode parseTypeOptOutMode(
            @NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile, @NonNull CtComment comment) {
        if (comment.getCommentType() == CommentType.JAVADOC) {
            return null;
        }
        // TODO(Spoon 11.5.0): Spoon's JDTCommentBuilder creates CtComment nodes using comment ranges from Eclipse JDT.
        // It passes the original source slice to CtCommentImpl.setContent(), which uses cleanComment() to strip
        // comment delimiters. A Unicode-escaped '@' therefore stays escaped in getContent(), hiding the directive
        // prefix. Here we call the same cleanComment() on the Unicode-translated slice so we recognize the directive.
        // Use getContent() directly once Spoon handles both escaped directive prefixes and escaped comment delimiters.
        SourcePosition position = comment.getPosition();
        String translatedComment =
                readTranslatedComment(unicodeTranslatedSrcFile, position.getSourceStart(), position.getSourceEnd() + 1);
        String normalizedContent =
                JDTCommentBuilder.cleanComment(translatedComment).toLowerCase(Locale.ROOT);
        if (!normalizedContent.startsWith(JHarmonizerOptOutMode.TOKEN_PREFIX)) {
            return null;
        }

        try {
            return JHarmonizerOptOutMode.fromToken(normalizedContent);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    @NonNull
    private static String readTranslatedComment(
            UnicodeTranslatedSrcFile unicodeTranslatedSrcFile, int originalStart, int originalEndExclusive) {
        String translatedSrcCode = unicodeTranslatedSrcFile.getTranslatedSrcCode();
        int translatedStart = unicodeTranslatedSrcFile.findTranslatedOffset(originalStart);
        // TODO(JDT 3.46.0): For "//" followed by a Unicode-escaped backslash at EOF, JDT's lookahead backs up one
        // character. It reports exclusive end 7 inside the eight-character comment, where no translated boundary
        // exists. Scan to the translated line end. Use the reported range once JDT and Spoon cover the whole escape
        // at EOF and handle an immediately following Unicode-escaped newline.
        int translatedEndExclusive = translatedSrcCode.startsWith("//", translatedStart)
                ? findLineEnd(translatedStart, translatedSrcCode)
                : unicodeTranslatedSrcFile.findTranslatedOffset(originalEndExclusive);
        return translatedSrcCode.substring(translatedStart, translatedEndExclusive);
    }

    @Value
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    static class SrcComment {
        int originalCommentOffset;

        @NonNull
        String translatedComment;
    }
}
