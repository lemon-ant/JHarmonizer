// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.e2e;

import static io.github.lemon_ant.jharmonizer.core.e2e.JavaRunMainTestUtils.runJavaMainMethod;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lemon_ant.globpathfinder.GlobPathFinder;
import io.github.lemon_ant.globpathfinder.PathQuery;
import io.github.lemon_ant.jharmonizer.core.SrcProcessingResult;
import io.github.lemon_ant.jharmonizer.core.SrcProcessor;
import io.github.lemon_ant.jharmonizer.core.config.input.jharmonizer.JHarmonizerConfigurationManager;
import io.github.lemon_ant.jharmonizer.core.config.unified.FlexibleUnifiedConfig;
import io.github.lemon_ant.jharmonizer.core.flow.FlowType;
import io.github.lemon_ant.jharmonizer.core.processing_stat.ProcessingStatisticsMode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import lombok.NonNull;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
abstract class AbstractSrcProcessorScenarioE2ETest<ValidationStateT> {
    private static final String EXPECTED_DIRECTORY = "expected";
    private static final String INPUT_DIRECTORY = "input";
    private static final String INPUT_FILES_GLOB = "**/" + INPUT_DIRECTORY + "/*.java";
    private static final Pattern SCENARIO_PREFIX_PATTERN = Pattern.compile("^(\\d+)-.+$");

    @TempDir
    Path temporaryDirectory;

    @Test
    void fixtureScenarioDirectories_numberedScenarios_haveConsecutivePrefixes() throws IOException {
        // Given
        List<String> scenarioNames;
        try (Stream<Path> children = Files.list(getFixturesRoot())) {
            scenarioNames = children.filter(Files::isDirectory)
                    .map(path -> path.getFileName().toString())
                    .sorted(Comparator.naturalOrder())
                    .toList();
        }

        // When / Then
        assertThat(scenarioNames)
                .as("Expected at least one fixture scenario directory")
                .isNotEmpty();

        int[] scenarioNumbers = scenarioNames.stream()
                .mapToInt(scenarioName -> {
                    Matcher matcher = SCENARIO_PREFIX_PATTERN.matcher(scenarioName);
                    assertThat(matcher.matches())
                            .as(
                                    "Scenario directory should start with a numeric prefix followed by '-': %s",
                                    scenarioName)
                            .isTrue();
                    return Integer.parseInt(matcher.group(1));
                })
                .toArray();

        assertThat(scenarioNumbers)
                .as("Scenario numbering must be consecutive starting from 1")
                .containsExactly(
                        IntStream.rangeClosed(1, scenarioNumbers.length).toArray());
    }

    @ParameterizedTest(name = "[{index}] {0}/{1}")
    @MethodSource("fixtureInputFiles")
    void processFixtureInputFile_configuredScenario_matchesExpectedAndPreservesCompilation(
            @NonNull Path scenarioDir, @NonNull Path srcFile) throws Exception {
        Path fixtureScenario = getFixturesRoot().resolve(scenarioDir);
        String originalSrcCode =
                Files.readString(resolveInput(fixtureScenario).resolve(srcFile), StandardCharsets.UTF_8);
        String expectedSrcCode =
                Files.readString(resolveExpected(fixtureScenario).resolve(srcFile), StandardCharsets.UTF_8);
        processSrcCodeMatchesExpectedAndCompileAfter(
                temporaryDirectory, fixtureScenario, srcFile, originalSrcCode, expectedSrcCode);
    }

    protected static void assertMainMethodExecutionSucceedsWhenPresent(Path srcFile, Path compiledOutputDirectory)
            throws IOException, InterruptedException {
        if (doesntContainMainMethodDeclaration(srcFile)) {
            return;
        }

        JavaRunMainTestUtils.RunResult runResult = runJavaMainMethod(srcFile, compiledOutputDirectory);
        assertThat(runResult.getExitCode())
                .as(
                        "Expected main method execution to succeed for %s. Output:%n%s",
                        runResult.getClassName(), runResult.getOutput())
                .isZero();
    }

    @NonNull
    private static SrcProcessor buildSrcProcessor(Path scenarioConfigPath) {
        if (scenarioConfigPath == null) {
            return new SrcProcessor(FlexibleUnifiedConfig.builder()
                    .processingStatisticsMode(ProcessingStatisticsMode.DISABLED)
                    .build());
        }

        FlexibleUnifiedConfig flexibleConfig =
                JHarmonizerConfigurationManager.parseFlexibleUnifiedConfigFromClasspathResource(
                        E2EFileUtils.toUrl(scenarioConfigPath));
        return new SrcProcessor(disableProcessingStatisticsOutput(flexibleConfig));
    }

    @NonNull
    private static FlexibleUnifiedConfig disableProcessingStatisticsOutput(FlexibleUnifiedConfig flexibleConfig) {
        return FlexibleUnifiedConfig.builder()
                .annotationOrderingRules(
                        flexibleConfig.getAnnotationOrderingRules().orElse(null))
                .topLevelTypesOrdering(flexibleConfig.getTopLevelTypesOrdering().orElse(null))
                .formatting(flexibleConfig.getFormatting().orElse(null))
                .backupsEnabled(flexibleConfig.getBackupsEnabled().orElse(null))
                .processingStatisticsMode(ProcessingStatisticsMode.DISABLED)
                .headerLine(flexibleConfig.getHeaderLine().orElse(null))
                .rootMemberGroups(flexibleConfig.getRootMemberGroups().orElse(null))
                .build();
    }

    protected static boolean doesntContainMainMethodDeclaration(Path srcFile) {
        try (Stream<String> lines = Files.lines(srcFile, StandardCharsets.UTF_8)) {
            return lines.map(String::trim).noneMatch(line -> line.contains("public static void main("));
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to inspect source file for main method: " + srcFile, exception);
        }
    }

    @NonNull
    private static Path resolveExpected(Path scenario) {
        return scenario.resolve(EXPECTED_DIRECTORY);
    }

    @NonNull
    private static Path resolveInput(Path scenario) {
        return scenario.resolve(INPUT_DIRECTORY);
    }

    private void assertFileIsNotProcessedYet(Path fixtureScenario, Path workingInputFile, boolean unchangedFixture) {
        Path scenarioConfigPath = findScenarioConfigPath(fixtureScenario).orElse(null);
        SrcProcessingResult result =
                runProcessorForSingleFile(workingInputFile, scenarioConfigPath, FlowType.CHECK_FAIL_FAST);
        if (unchangedFixture) {
            assertThat(result.isSuccess()).isTrue();
            return;
        }
        assertThat(result.isSuccess()).isFalse();
    }

    private void assertFileProcessingIsDeterministic(Path fixtureScenario, Path workingInputFile) {
        SrcProcessingResult result = runProcessorForSingleFile(
                workingInputFile, findScenarioConfigPath(fixtureScenario).orElse(null), FlowType.CHECK_FAIL_FAST);
        assertThat(result.isSuccess()).isTrue();
    }

    @NonNull
    protected abstract Optional<Path> findScenarioConfigPath(Path fixtureScenario);

    @NonNull
    protected final Stream<Arguments> fixtureInputFiles() {
        Comparator<Path> fixtureExecutionOrder = Comparator.comparing(
                        this::resolveScenarioDirectoryName, Comparator.reverseOrder())
                .thenComparing(Path::getFileName, Comparator.naturalOrder());
        PathQuery pathQuery = PathQuery.builder()
                .baseDir(getFixturesRoot())
                .includeGlobs(Set.of(INPUT_FILES_GLOB))
                .build();
        List<Path> fixtureInputFiles;
        try (Stream<Path> foundPaths = GlobPathFinder.findPaths(pathQuery)) {
            fixtureInputFiles = foundPaths.sorted(fixtureExecutionOrder).toList();
        }
        return fixtureInputFiles.stream().map(fixtureInputFile -> {
            Path scenarioDir = fixtureInputFile.getParent().getParent().getFileName();
            Path srcFile = fixtureInputFile.getFileName();
            return Arguments.of(scenarioDir, srcFile);
        });
    }

    @NonNull
    protected abstract Path getFixturesRoot();

    private void processSrcCodeMatchesExpectedAndCompileAfter(
            Path temporaryDirectory, Path fixtureScenario, Path srcFile, String originalSrcCode, String expectedSrcCode)
            throws Exception {
        // Given
        String scenarioName = fixtureScenario.getFileName().toString();
        Path workingScenarioRoot = temporaryDirectory
                .resolve(resolveDirectoryNamePrefix() + "-working-dir")
                .resolve(scenarioName);
        Files.createDirectories(workingScenarioRoot);
        Path workingInputFile =
                Files.writeString(workingScenarioRoot.resolve(srcFile), originalSrcCode, StandardCharsets.UTF_8);
        Path compileBeforeOutput = temporaryDirectory
                .resolve(resolveDirectoryNamePrefix() + "-compile-before")
                .resolve(scenarioName);
        Path compileAfterOutput = temporaryDirectory
                .resolve(resolveDirectoryNamePrefix() + "-compile-after")
                .resolve(scenarioName);
        ValidationStateT beforeValidationState = validateBeforeProcessing(workingInputFile, compileBeforeOutput);
        assertFileIsNotProcessedYet(fixtureScenario, workingInputFile, originalSrcCode.equals(expectedSrcCode));

        // When
        SrcProcessingResult result = runProcessorForSingleFile(
                workingInputFile, findScenarioConfigPath(fixtureScenario).orElse(null), FlowType.REORDER);

        // Then
        assertThat(result.isSuccess()).isTrue();
        assertFileProcessingIsDeterministic(fixtureScenario, workingInputFile);
        validateAfterProcessing(workingInputFile, compileAfterOutput, beforeValidationState);
        assertThat(Files.readString(workingInputFile, StandardCharsets.UTF_8)).isEqualTo(expectedSrcCode);
    }

    protected final void processVariant(
            @NonNull String scenario,
            @NonNull String fileName,
            @NonNull String originalSrcCode,
            @NonNull String expectedSrcCode)
            throws Exception {
        processSrcCodeMatchesExpectedAndCompileAfter(
                Files.createTempDirectory(temporaryDirectory, "variant-"),
                getFixturesRoot().resolve(scenario),
                Path.of(fileName),
                originalSrcCode,
                expectedSrcCode);
    }

    @NonNull
    protected abstract String resolveDirectoryNamePrefix();

    @NonNull
    private String resolveScenarioDirectoryName(Path fixtureInputFile) {
        return fixtureInputFile.getParent().getParent().getFileName().toString();
    }

    @NonNull
    private SrcProcessingResult runProcessorForSingleFile(
            Path srcFilePath, Path scenarioConfigPath, FlowType flowType) {
        SrcProcessor srcProcessor = buildSrcProcessor(scenarioConfigPath);
        return srcProcessor.processSources(
                srcFilePath.getParent(), List.of(srcFilePath.getFileName().toString()), List.of(), flowType);
    }

    protected abstract void validateAfterProcessing(
            Path workingInputFile, Path compileAfterOutput, ValidationStateT validationState) throws Exception;

    @NonNull
    protected abstract ValidationStateT validateBeforeProcessing(Path workingInputFile, Path compileBeforeOutput)
            throws Exception;
}
