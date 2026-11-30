// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.utilities;

import static io.github.lemon_ant.jharmonizer.core.utilities.SrcCodeUtils.findLineEnd;

import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import lombok.NonNull;
import lombok.experimental.UtilityClass;
import org.eclipse.jdt.core.compiler.IScanner;
import org.eclipse.jdt.core.compiler.ITerminalSymbols;
import org.eclipse.jdt.internal.compiler.classfmt.ClassFileConstants;
import org.eclipse.jdt.internal.core.util.PublicScanner;

/**
 * Creates Java token scanners and reads or measures validated source ranges.
 */
@UtilityClass
public class JavaTokenSourceUtils {

    /** Scans the original Java 21 source so JDT reports original token offsets. Emits comments and skips whitespace. */
    @NonNull
    public static IScanner createCommentTokenScanner(@NonNull String originalSrcCode) {
        // PublicScanner supplies JDT tokens without the Eclipse platform classes required by ToolFactory.
        IScanner scanner = new PublicScanner(
                true, false, false, ClassFileConstants.JDK21, ClassFileConstants.JDK21, null, null, true, false, false);
        scanner.setSource(originalSrcCode.toCharArray());
        return scanner;
    }

    /**
     * Finds the exclusive end of a line comment in the Unicode-translated source.
     * @param unicodeTranslatedSrcFile source file containing the comment
     * @param translatedStart offset of the opening delimiter in the translated source
     * @return translated offset of the first CR or LF, or the translated source length at EOF
     */
    public static int findTranslatedLineCommentEnd(
            @NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile, int translatedStart) {
        // TODO(JDT 3.46.0): For "//" followed by a Unicode-escaped backslash at EOF, JDT reports exclusive end 7
        // inside the eight-character spelling. Use the reported range, excluding the terminator, once JDT and Spoon
        // cover the whole escape at EOF and correctly delimit the comment before a following Unicode-escaped newline.
        return findLineEnd(translatedStart, unicodeTranslatedSrcFile.getTranslatedSrcCode());
    }

    /**
     * Measures the original token spelling, excluding line-comment terminators and incidental text-block
     * whitespace. Text-block line separators are measured after normalization.
     * @param unicodeTranslatedSrcFile source text and offsets prepared for the file
     * @param originalStart first original token offset
     * @param originalEndExclusive first offset after the original token
     * @param token JDT public token identifier
     * @return measured source length in UTF-16 code units, or zero for EOF
     */
    public static int measureOriginalTokenLength(
            @NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile,
            int originalStart,
            int originalEndExclusive,
            int token) {
        if (token == ITerminalSymbols.TokenNameEOF) {
            return 0;
        }
        if (token == ITerminalSymbols.TokenNameCOMMENT_LINE) {
            int translatedStart = unicodeTranslatedSrcFile.findTranslatedOffset(originalStart);
            int translatedLineEnd = findTranslatedLineCommentEnd(unicodeTranslatedSrcFile, translatedStart);
            return unicodeTranslatedSrcFile.findOriginalOffset(translatedLineEnd) - originalStart;
        }
        if (token == ITerminalSymbols.TokenNameTextBlock) {
            return measureOriginalTextBlockLength(unicodeTranslatedSrcFile, originalStart, originalEndExclusive);
        }
        return originalEndExclusive - originalStart;
    }

    /**
     * Reads a text block after Unicode translation, retaining delimiters and Java string escape spellings.
     * {@link String#stripIndent()} normalizes its incidental whitespace and line endings.
     * @param unicodeTranslatedSrcFile source text and offsets prepared for the file
     * @param originalStart first offset of the opening delimiter
     * @param originalEndExclusive first offset after the closing delimiter
     * @return token text without evaluating Java string escapes
     */
    @NonNull
    public static String readTranslatedTextBlockToken(
            @NonNull UnicodeTranslatedSrcFile unicodeTranslatedSrcFile, int originalStart, int originalEndExclusive) {
        // TODO(JDT 3.46.0): For text blocks, getCurrentTokenSource() can delegate to getCurrentTextBlock(), which
        // strips indentation and evaluates escapes. The triple quotes disappear and a written \s becomes a space.
        // Read the translated range so annotation argument comparisons keep the delimiters and written Java escapes.
        // Use scanner text for those comparisons once it preserves both.
        String translatedTokenText = unicodeTranslatedSrcFile.readTranslatedRange(originalStart, originalEndExclusive);
        return "\"\"\""
                + translatedTokenText
                        .substring(3, translatedTokenText.length() - 3)
                        .stripIndent() + "\"\"\"";
    }

    /** Measures original text-block spellings after incidental-whitespace and line-ending normalization. */
    private static int measureOriginalTextBlockLength(
            UnicodeTranslatedSrcFile unicodeTranslatedSrcFile, int originalStart, int originalEndExclusive) {
        String translatedSrcCode = unicodeTranslatedSrcFile.getTranslatedSrcCode();
        int translatedBodyStart = unicodeTranslatedSrcFile.findTranslatedOffset(originalStart) + 3;
        int translatedBodyEndExclusive = unicodeTranslatedSrcFile.findTranslatedOffset(originalEndExclusive) - 3;
        String translatedBody = translatedSrcCode.substring(translatedBodyStart, translatedBodyEndExclusive);
        // Java string notation: "\"\"\"\n  a\n  \"\"\"" has raw length 13 and normalized length 3+1+1+1+3 = 9.
        // Spelling a as backslash-u0061 contributes six original units instead of one, yielding measured length 14.
        // Split CRLF, CR or LF, retaining the final empty line so closing-delimiter indentation participates.
        String[] translatedLines = translatedBody.split("\\r\\n|\\r|\\n", -1);
        String[] normalizedLines = translatedBody.stripIndent().split("\n", -1);
        // Count both delimiters using their original spellings, including escaped quotes.
        int originalLength = unicodeTranslatedSrcFile.findOriginalOffset(translatedBodyStart)
                - originalStart
                + (originalEndExclusive - unicodeTranslatedSrcFile.findOriginalOffset(translatedBodyEndExclusive));
        int translatedLineStart = translatedBodyStart;
        for (int lineIndex = 0; lineIndex < translatedLines.length; lineIndex++) {
            String translatedLine = translatedLines[lineIndex];
            int retainedEnd = translatedLine.stripTrailing().length();
            int retainedStart = retainedEnd - normalizedLines[lineIndex].length();
            // A line spelled two spaces then backslash-u0061 retains all six escape characters after stripping
            // indentation. Mapping both slice boundaries also removes complete escaped spaces or tabs.
            originalLength += unicodeTranslatedSrcFile.findOriginalOffset(translatedLineStart + retainedEnd)
                    - unicodeTranslatedSrcFile.findOriginalOffset(translatedLineStart + retainedStart);
            int translatedSeparatorStart = translatedLineStart + translatedLine.length();
            if (translatedSeparatorStart < translatedBodyEndExclusive) {
                // stripIndent normalizes CRLF to LF; retain the final separator character's original range.
                if (translatedSrcCode.charAt(translatedSeparatorStart) == '\r'
                        && translatedSeparatorStart + 1 < translatedBodyEndExclusive
                        && translatedSrcCode.charAt(translatedSeparatorStart + 1) == '\n') {
                    translatedSeparatorStart++;
                }
                originalLength += unicodeTranslatedSrcFile.findOriginalOffset(translatedSeparatorStart + 1)
                        - unicodeTranslatedSrcFile.findOriginalOffset(translatedSeparatorStart);
                translatedLineStart = translatedSeparatorStart + 1;
            }
        }
        return originalLength;
    }
}
