// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.files_handler;

import io.github.lemon_ant.jharmonizer.core.preprocessor.JavaUnicodeSourceTranslator;
import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import java.nio.file.Path;
import lombok.NonNull;
import lombok.experimental.UtilityClass;

@UtilityClass
public class SrcFileCreator {

    @NonNull
    // TODO Change parameters order
    public static OriginalSrcFile createSrcFile(@NonNull String originalSrcCode, @NonNull Path path) {
        return new OriginalSrcFile(originalSrcCode, path);
    }

    @NonNull
    public static UnicodeTranslatedSrcFile createUnicodeTranslatedSrcFile(
            @NonNull Path path, @NonNull String originalSrcCode) {
        return JavaUnicodeSourceTranslator.translate(new OriginalSrcFile(originalSrcCode, path));
    }
}
