// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.files_handler;

import java.nio.file.Path;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.NonNull;
import lombok.Value;

/** Source path and original Java text before Unicode escape translation. */
@Value
@AllArgsConstructor(access = AccessLevel.PACKAGE)
public class OriginalSrcFile {

    @NonNull
    String originalSrcCode;

    @NonNull
    Path path;
}
