// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.preprocessor;

import io.github.lemon_ant.jharmonizer.core.files_handler.OriginalSrcFile;
import java.util.HexFormat;
import java.util.stream.IntStream;
import lombok.NonNull;
import lombok.experimental.UtilityClass;

/**
 * Translates Java Unicode escapes once per file for consumers that inspect source text.
 * The annotation scanner uses the translated text to detect escaped {@code @} signs, read text blocks, and
 * locate line-comment terminators. Opt-out checks use it to read directives in comments. The source printer
 * uses translated whitespace to attach leading comments to types and recognizes a final backslash in a line comment.
 *
 * <p>Spoon and JDT perform Unicode translation themselves when parsing the original source. Their offsets therefore
 * refer to original spellings. The offset index connects these spellings to the translated characters when measuring
 * annotation lengths or copying original text into the output.
 */
@UtilityClass
public class JavaUnicodeSourceTranslator {
    private static final int HEX_DIGIT_COUNT = 4;

    /**
     * Translates eligible escapes in one pass, retaining their complete source spellings for position lookups.
     * @param originalSrcFile input path and original Java source text
     * @return the source file with both text representations and their corresponding UTF-16 boundaries
     * @throws IllegalArgumentException if an eligible escape has fewer than four hexadecimal digits or invalid digits
     */
    @NonNull
    public static UnicodeTranslatedSrcFile translate(@NonNull OriginalSrcFile originalSrcFile) {
        // TODO(Spoon 11.5.0): Spoon decodes Unicode escapes while parsing but exposes positions in the original text.
        // It does not expose the translated text or its offset map. We build both so the annotation scanner sees
        // an escaped '@' as one character and the printer can copy its entire original spelling.
        // Replace this pass if Spoon provides both before parsing in-memory source and reports malformed escapes.
        String originalSrcCode = originalSrcFile.getOriginalSrcCode();
        int originalOffset = findFirstEligibleEscape(originalSrcCode);
        if (originalOffset < 0) {
            return new UnicodeTranslatedSrcFile(
                    UnicodeEscapeOffsets.EMPTY, originalSrcCode, originalSrcFile.getPath(), originalSrcCode);
        }
        StringBuilder translatedSrcCode =
                new StringBuilder(originalSrcCode.length()).append(originalSrcCode, 0, originalOffset);
        IntStream.Builder originalEscapeEndsBuilder = IntStream.builder();
        IntStream.Builder translatedEscapeEndsBuilder = IntStream.builder();
        int precedingBackslashes = 0;
        boolean previousCharacterWasEscape = false;
        while (originalOffset < originalSrcCode.length()) {
            int originalStart = originalOffset;
            char originalCharacter = originalSrcCode.charAt(originalOffset);
            originalOffset++;
            // Immediately after an escape a raw backslash is always eligible, even if the escape produced a backslash.
            boolean eligible = previousCharacterWasEscape || precedingBackslashes % 2 == 0;
            previousCharacterWasEscape =
                    eligible && originalCharacter == '\\' && originalSrcCode.startsWith("u", originalOffset);
            char translatedCharacter = originalCharacter;
            if (previousCharacterWasEscape) {
                int digitsStart = findHexDigitsStart(originalSrcCode, originalOffset);
                translatedCharacter = readEscapeCharacter(originalSrcCode, originalStart, digitsStart);
                originalOffset = digitsStart + HEX_DIGIT_COUNT;
                originalEscapeEndsBuilder.add(originalOffset);
                translatedEscapeEndsBuilder.add(translatedSrcCode.length() + 1);
            }
            translatedSrcCode.append(translatedCharacter);
            precedingBackslashes = translatedCharacter == '\\' ? precedingBackslashes + 1 : 0;
        }
        UnicodeEscapeOffsets escapeOffsets = new UnicodeEscapeOffsets(
                originalEscapeEndsBuilder.build().toArray(),
                translatedEscapeEndsBuilder.build().toArray());
        return new UnicodeTranslatedSrcFile(
                escapeOffsets, originalSrcCode, originalSrcFile.getPath(), translatedSrcCode.toString());
    }

    private static int findFirstEligibleEscape(String originalSrcCode) {
        int candidate = originalSrcCode.indexOf("\\u");
        while (candidate >= 0) {
            int runStart = candidate;
            while (runStart > 0 && originalSrcCode.charAt(runStart - 1) == '\\') {
                runStart--;
            }
            if ((candidate - runStart) % 2 == 0) {
                return candidate;
            }
            candidate = originalSrcCode.indexOf("\\u", candidate + 2);
        }
        return -1;
    }

    private static int findHexDigitsStart(String originalSrcCode, int firstUnicodeMarker) {
        int digitsStart = firstUnicodeMarker + 1;
        while (digitsStart < originalSrcCode.length() && originalSrcCode.charAt(digitsStart) == 'u') {
            digitsStart++;
        }
        return digitsStart;
    }

    private static char readEscapeCharacter(String originalSrcCode, int originalStart, int digitsStart) {
        try {
            return (char) HexFormat.fromHexDigits(originalSrcCode, digitsStart, digitsStart + HEX_DIGIT_COUNT);
        } catch (IllegalArgumentException | IndexOutOfBoundsException exception) {
            throw new IllegalArgumentException("Malformed Unicode escape at source offset " + originalStart, exception);
        }
    }
}
