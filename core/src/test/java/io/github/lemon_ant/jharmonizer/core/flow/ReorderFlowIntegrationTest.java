// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.flow;

import static io.github.lemon_ant.jharmonizer.core.files_handler.SrcFileCreator.createSrcFile;
import static io.github.lemon_ant.jharmonizer.core.testutils.TestCaseResourceUtils.readClasspathResourceAsString;
import static io.github.lemon_ant.jharmonizer.core.testutils.TestCaseResourceUtils.requireClasspathResourceUrl;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lemon_ant.jharmonizer.core.config.ConfigurationManager;
import io.github.lemon_ant.jharmonizer.core.config.compiled.CompiledConfig;
import io.github.lemon_ant.jharmonizer.core.files_handler.OriginalSrcFile;
import io.github.lemon_ant.jharmonizer.core.formatter.Formatter;
import io.github.lemon_ant.jharmonizer.core.sorter.Sorter;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.PrinterConfig;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import lombok.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ReorderFlowIntegrationTest {

    @NonNull
    private static final URL INVALID_REPEATABLE_CONTAINER = requireClasspathResourceUrl(
            "/test-cases/core/source-processor/flow-level/invalid/InvalidRepeatableContainer.java");

    @TempDir
    Path temporaryDirectory;

    @Test
    void isSuccessful_withOrWithoutModifications_alwaysReturnsTrue() {
        // Given
        ReorderFlow reorderFlow = createFlow(false);

        // When / Then
        assertThat(reorderFlow.isSuccessful(false)).isTrue();
        assertThat(reorderFlow.isSuccessful(true)).isTrue();
    }

    @Test
    void processStream_alreadyFormattedAndOrdered_returnsUnchangedResultAndLeavesFileIntact() throws IOException {
        // Given
        String alreadyFormattedSrcCode = "class A {\n    void a() {}\n\n    void b() {}\n}\n";
        Path javaFilePath = writeJavaFile("A.java", alreadyFormattedSrcCode);
        OriginalSrcFile originalSrcFile = createSrcFile(alreadyFormattedSrcCode, javaFilePath);
        ReorderFlow reorderFlow = createFlow(false);

        // When
        FileProcessingResult fileProcessingResult = reorderFlow
                .processStream(Stream.of(originalSrcFile))
                .findFirst()
                .orElseThrow();

        // Then
        assertThat(fileProcessingResult.getFileProcessingStatus()).isEqualTo(FileProcessingStatus.UNCHANGED);
        assertThat(Files.readString(javaFilePath, StandardCharsets.UTF_8)).isEqualTo(alreadyFormattedSrcCode);
    }

    @Test
    void processStream_fullyOffOptOut_returnsSkippedResultAndLeavesFileUnchanged() throws IOException {
        // Given
        String originalSrcCode = "// @jharmonizer:fully-off\nclass Z { void b() {} void a() {} }\n";
        Path javaFilePath = writeJavaFile("Z.java", originalSrcCode);
        OriginalSrcFile originalSrcFile = createSrcFile(originalSrcCode, javaFilePath);
        ReorderFlow reorderFlow = createFlow(false);

        // When
        FileProcessingResult fileProcessingResult = reorderFlow
                .processStream(Stream.of(originalSrcFile))
                .findFirst()
                .orElseThrow();

        // Then
        assertThat(fileProcessingResult.getFileProcessingStatus()).isEqualTo(FileProcessingStatus.SKIPPED);
        assertThat(Files.readString(javaFilePath, StandardCharsets.UTF_8)).isEqualTo(originalSrcCode);
    }

    @Test
    void processStream_invalidRepeatableContainer_returnsErrorAndPreservesFileWithoutBackup() throws IOException {
        // Given
        String originalSrcCode = readClasspathResourceAsString(INVALID_REPEATABLE_CONTAINER);
        Path srcPath = writeJavaFile("InvalidRepeatableContainer.java", originalSrcCode);
        byte[] originalSrcBytes = Files.readAllBytes(srcPath);
        OriginalSrcFile originalSrcFile = createSrcFile(originalSrcCode, srcPath);
        ReorderFlow reorderFlow = createFlow(true);

        // When
        FileProcessingResult fileProcessingResult = reorderFlow
                .processStream(Stream.of(originalSrcFile))
                .findFirst()
                .orElseThrow();

        // Then
        assertThat(fileProcessingResult.getFileProcessingStatus()).isEqualTo(FileProcessingStatus.ERROR);
        assertThat(Files.readAllBytes(srcPath)).containsExactly(originalSrcBytes);
        assertThat(srcPath.resolveSibling(srcPath.getFileName() + ".bak")).doesNotExist();
    }

    @ParameterizedTest
    @MethodSource("provideOrderingStatuses")
    void processStream_orderingAndFormattingChanges_reportsMatchingStatus(
            @NonNull String originalSrcCode, @NonNull FileProcessingStatus expectedStatus) throws IOException {
        // Given
        Path javaFilePath = writeJavaFile("OrderingStatus.java", originalSrcCode);
        OriginalSrcFile originalSrcFile = createSrcFile(originalSrcCode, javaFilePath);
        ReorderFlow reorderFlow = createFlow(false);

        // When
        FileProcessingResult result = reorderFlow
                .processStream(Stream.of(originalSrcFile))
                .findFirst()
                .orElseThrow();

        // Then
        assertThat(result.getFileProcessingStatus()).isEqualTo(expectedStatus);
    }

    @Test
    void processStream_unformattedFileWithBackupsEnabled_rewritesFileAndCreatesBackup() throws IOException {
        // Given
        String unformattedSrcCode = "class C { void b() {} void a() {} }";
        Path javaFilePath = writeJavaFile("C.java", unformattedSrcCode);
        OriginalSrcFile originalSrcFile = createSrcFile(unformattedSrcCode, javaFilePath);
        ReorderFlow reorderFlow = createFlow(true);

        // When
        FileProcessingResult fileProcessingResult = reorderFlow
                .processStream(Stream.of(originalSrcFile))
                .findFirst()
                .orElseThrow();

        // Then
        assertThat(fileProcessingResult.getFileProcessingStatus()).isEqualTo(FileProcessingStatus.REORDERED);
        Path backupFilePath = javaFilePath.resolveSibling("C.java.bak");
        assertThat(backupFilePath).exists();
        assertThat(Files.readString(backupFilePath, StandardCharsets.UTF_8)).isEqualTo(unformattedSrcCode);
    }

    @Test
    void processStream_unformattedFileWithoutBackups_rewritesFileNoBackup() throws IOException {
        // Given
        String unformattedSrcCode = "class B { void b() {} void a() {} }";
        Path javaFilePath = writeJavaFile("B.java", unformattedSrcCode);
        OriginalSrcFile originalSrcFile = createSrcFile(unformattedSrcCode, javaFilePath);
        ReorderFlow reorderFlow = createFlow(false);

        // When
        FileProcessingResult fileProcessingResult = reorderFlow
                .processStream(Stream.of(originalSrcFile))
                .findFirst()
                .orElseThrow();

        // Then
        assertThat(fileProcessingResult.getFileProcessingStatus()).isEqualTo(FileProcessingStatus.REORDERED);
        assertThat(Files.readString(javaFilePath, StandardCharsets.UTF_8)).isNotEqualTo(unformattedSrcCode);
        Path backupFilePath = javaFilePath.resolveSibling("B.java.bak");
        assertThat(backupFilePath).doesNotExist();
    }

    @NonNull
    private static Stream<Arguments> provideOrderingStatuses() {
        return Stream.of(
                Arguments.of(
                        "@SuppressWarnings(\"all\") @Deprecated class OrderingStatus {}",
                        FileProcessingStatus.REORDERED),
                Arguments.of("class OrderingStatus {}", FileProcessingStatus.FORMATTED),
                Arguments.of(
                        "// @jharmonizer:sort-off\nclass OrderingStatus { void z() {} void a() {} }",
                        FileProcessingStatus.FORMATTED));
    }

    @NonNull
    private ReorderFlow createFlow(boolean backupsEnabled) {
        CompiledConfig compiledConfig = ConfigurationManager.loadDefaultConfig();
        Formatter formatter = new Formatter(
                compiledConfig.getFormatting().getFormatterStyle(),
                compiledConfig.getFormatting().isFixImports());
        Sorter sorter = new Sorter(compiledConfig);
        PrinterConfig printerConfig = new PrinterConfig(
                compiledConfig.getFormatting().isBlankLineAfterTypeHeader(),
                compiledConfig.getFormatting().isBlankLineBeforeComment(),
                compiledConfig.getFormatting().isBlankLineBetweenFields());
        return new ReorderFlow(formatter, backupsEnabled, sorter, printerConfig);
    }

    @NonNull
    private Path writeJavaFile(@NonNull String fileName, @NonNull String originalSrcCode) throws IOException {
        return Files.writeString(temporaryDirectory.resolve(fileName), originalSrcCode, StandardCharsets.UTF_8);
    }
}
