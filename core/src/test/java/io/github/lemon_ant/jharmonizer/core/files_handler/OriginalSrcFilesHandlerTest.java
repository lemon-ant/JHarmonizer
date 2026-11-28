// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.files_handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import lombok.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class OriginalSrcFilesHandlerTest {

    @TempDir
    Path tempDir;

    @Test
    void backup_directoryPath_throwsIOException() throws IOException {
        // Given
        Path directoryPath = Files.createDirectory(tempDir.resolve("mydir"));

        // When
        Throwable thrown = catchThrowable(() -> SrcFilesHandler.renameToBackup(directoryPath));

        // Then
        assertThat(thrown).isInstanceOf(UncheckedIOException.class).hasMessageContaining("not a valid file");
    }

    @Test
    void backup_existingBackup_replacesBackupWithLatestSource() throws IOException {
        // Given
        Path srcFile = Files.writeString(tempDir.resolve("Example.java"), "class Latest {}");
        Path backupFile = Files.writeString(tempDir.resolve("Example.java.bak"), "class OldBackup {}");

        // When
        SrcFilesHandler.renameToBackup(srcFile);

        // Then
        assertThat(backupFile).exists();
        assertThat(Files.readString(backupFile)).isEqualTo("class Latest {}");
        assertThat(srcFile).doesNotExist();
    }

    @Test
    void backup_existingFile_renamedWithBakExtension() throws IOException {
        // Given
        Path srcFile = Files.writeString(tempDir.resolve("Example.java"), "class Example {}");

        // When
        SrcFilesHandler.renameToBackup(srcFile);

        // Then
        Path expectedBackup = tempDir.resolve("Example.java.bak");
        assertThat(expectedBackup).exists();
        assertThat(srcFile).doesNotExist();
    }

    @Test
    void backup_nonExistingFile_throwsIOException() {
        // Given
        Path missingFile = tempDir.resolve("DoesNotExist.java");

        // When
        Throwable thrown = catchThrowable(() -> SrcFilesHandler.renameToBackup(missingFile));

        // Then
        assertThat(thrown).isInstanceOf(UncheckedIOException.class).hasMessageContaining("does not exist");
    }

    @Test
    void fileContent_twoInstancesWithSameValues_equalsAndHashCodeMatch() {
        // Given
        Path path1 = tempDir.resolve("A.java");
        Path path2 = tempDir.resolve("B.java");

        OriginalSrcFile fc1a = new OriginalSrcFile("x", path1);
        OriginalSrcFile fc1b = new OriginalSrcFile("x", path1);
        OriginalSrcFile fc2 = new OriginalSrcFile("y", path2);

        // When / Then
        assertThat(fc1a).isEqualTo(fc1b);
        assertThat(fc1a.hashCode()).isEqualTo(fc1b.hashCode());
        assertThat(fc1a).isNotEqualTo(fc2);
    }

    @Test
    void overwrite_existingFile_replacesFileContent() throws IOException {
        // Given
        Path srcPath = Files.writeString(tempDir.resolve("Overwrite.java"), "old content");

        // When
        SrcFilesHandler.overwrite(srcPath, "new content");

        // Then
        String newText = Files.readString(srcPath);
        assertThat(newText).isEqualTo("new content");
    }

    @ParameterizedTest
    @ValueSource(strings = {"class My\\u0043lass {}", "// \\uXYZZ"})
    void readJavaFiles_matchingFile_returnsPathAndOriginalSpelling(@NonNull String originalSrcCode) throws IOException {
        // Given
        Path javaFile = Files.writeString(tempDir.resolve("MyClass.java"), originalSrcCode);
        Files.writeString(tempDir.resolve("notes.txt"), "not java");

        // When
        List<OriginalSrcFile> originalSrcFiles = SrcFilesHandler.readJavaFiles(tempDir, Set.of("**.java"), Set.of())
                .toList();

        // Then
        assertThat(originalSrcFiles)
                .containsExactly(new OriginalSrcFile(
                        originalSrcCode, javaFile.normalize().toAbsolutePath()));
    }
}
