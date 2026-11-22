// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.optout;

import static io.github.lemon_ant.jharmonizer.core.utilities.JavaTokenSourceUtils.createCommentTokenScanner;
import static io.github.lemon_ant.jharmonizer.core.utilities.JavaTokenSourceUtils.readTranslatedSource;

import io.github.lemon_ant.jharmonizer.core.files_handler.SrcFile;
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
     * Collects line, block, and Javadoc comments for file-scope opt-out checks. In package and module descriptors
     * and in files without declared types, Spoon may leave a directive comment unattached to a declaration.
     * The JDT scanner recognizes comment delimiters after Java Unicode translation. A string literal such as
     * {@code "// @jharmonizer:fully-off"} is a string token, so it cannot disable the file.
     *
     * @param srcCode original Java source text
     * @return comments in source order, each with its translated text and starting offset in the original source
     */
    @NonNull
    static List<SrcComment> collectSrcComments(@NonNull String srcCode) {
        IScanner scanner = createCommentTokenScanner(srcCode);
        List<SrcComment> comments = new ArrayList<>();
        try {
            int token = scanner.getNextToken();
            while (token != ITerminalSymbols.TokenNameEOF) {
                if (token == ITerminalSymbols.TokenNameCOMMENT_LINE
                        || token == ITerminalSymbols.TokenNameCOMMENT_BLOCK
                        || token == ITerminalSymbols.TokenNameCOMMENT_JAVADOC) {
                    int start = scanner.getCurrentTokenStartPosition();
                    int endExclusive = scanner.getCurrentTokenEndPosition() + 1;
                    comments.add(new SrcComment(start, readTranslatedSource(srcCode, start, endExclusive)));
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
     * Formats an absolute character offset to path:line:column.
     *
     * @param srcFile source file that owns the offset
     * @param srcOffset absolute source offset
     * @return formatted location string
     */
    @NonNull
    static String formatLocation(@NonNull SrcFile srcFile, int srcOffset) {
        int line = 1;
        int column = 1;
        String srcCode = srcFile.getSrcCode();
        for (int index = 0; index < srcOffset && index < srcCode.length(); index++) {
            if (srcCode.charAt(index) == LINE_FEED) {
                line++;
                column = 1;
                continue;
            }
            column++;
        }
        return srcFile.getPath() + ":" + line + ":" + column;
    }

    /**
     * Formats a source position to path:line:column.
     *
     * @param srcFile source file that owns the position
     * @param srcPosition Spoon source position
     * @return formatted location string
     */
    @NonNull
    static String formatLocation(@NonNull SrcFile srcFile, @NonNull SourcePosition srcPosition) {
        return srcFile.getPath() + ":" + srcPosition.getLine() + ":" + srcPosition.getColumn();
    }

    /**
     * Logs that a file-scope directive was ignored.
     *
     * @param commentOffset absolute offset of ignored directive
     * @param message ignore reason
     * @param srcFile source file used for location formatting
     */
    static void logIgnoredFileOptOut(int commentOffset, @NonNull String message, @NonNull SrcFile srcFile) {
        if (log.isWarnEnabled()) {
            log.warn("{} at {}", message, formatLocation(srcFile, commentOffset));
        }
    }

    /**
     * Logs that a resolved file-scope directive candidate was ignored.
     *
     * @param location formatted location
     * @param message ignore reason
     */
    static void logIgnoredFileOptOutAtLocation(@NonNull String location, @NonNull String message) {
        if (log.isWarnEnabled()) {
            log.warn("{} at {}", message, location);
        }
    }

    /**
     * Logs that a type-level directive was ignored.
     *
     * @param comment comment that contained the ignored directive
     * @param message ignore reason
     * @param srcFile source file used for location formatting
     */
    static void logIgnoredTypeOptOut(@NonNull CtComment comment, @NonNull String message, @NonNull SrcFile srcFile) {
        if (log.isWarnEnabled()) {
            log.warn("{} at {}", message, formatLocation(srcFile, comment.getPosition()));
        }
    }

    /**
     * Parses a file-scope opt-out directive from a translated comment token.
     *
     * @param translatedComment Java comment text after Unicode translation
     * @param commentOffset absolute offset in the source file
     * @param srcFile source file used for warning location formatting
     * @return resolved mode, or {@code null} when the comment does not contain a valid opt-out directive
     */
    @Nullable
    static JHarmonizerOptOutMode parseFileScopeOptOutMode(
            @NonNull String translatedComment, int commentOffset, @NonNull SrcFile srcFile) {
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
            logIgnoredFileOptOut(commentOffset, "Javadoc opt-out comments are ignored", srcFile);
            return null;
        }

        // Directive token must start at the beginning of comment payload after normalization.
        if (tokenPrefixIndex != 0) {
            logIgnoredFileOptOut(commentOffset, "Malformed opt-out comment is ignored", srcFile);
            return null;
        }

        // Delegate token-to-mode conversion to canonical enum parser and log unsupported tokens.
        try {
            return JHarmonizerOptOutMode.fromToken(normalizedContent);
        } catch (IllegalArgumentException exception) {
            logIgnoredFileOptOut(commentOffset, exception.getMessage(), srcFile);
            return null;
        }
    }

    /**
     * Parses a type-level opt-out directive from a Spoon comment.
     *
     * @param srcCode original source used to read the comment text
     * @param comment candidate comment attached to a type
     * @return resolved mode, or {@code null} when the comment does not contain a valid opt-out directive
     */
    @Nullable
    static JHarmonizerOptOutMode parseTypeOptOutMode(@NonNull String srcCode, @NonNull CtComment comment) {
        if (comment.getCommentType() == CommentType.JAVADOC) {
            return null;
        }
        // Spoon cleans the original spelling. Translate the reported range before cleaning it.
        SourcePosition position = comment.getPosition();
        String translatedComment =
                readTranslatedSource(srcCode, position.getSourceStart(), position.getSourceEnd() + 1);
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

    @Value
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    static class SrcComment {
        int commentOffset;

        @NonNull
        String translatedComment;
    }
}
