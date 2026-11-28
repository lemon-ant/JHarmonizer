// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.e2e;

import static io.github.lemon_ant.jharmonizer.core.testutils.JavaCompileTestUtils.compileJavaSourcesWithRelease21;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lemon_ant.jharmonizer.core.testutils.JavaCompileTestUtils;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import lombok.NonNull;

abstract class AbstractCompilableSrcProcessorE2ETest
        extends AbstractSrcProcessorScenarioE2ETest<AbstractCompilableSrcProcessorE2ETest.ValidationState> {
    private static void assertCompilesAndRuns(Path srcFile, Path outputDirectory) throws Exception {
        JavaCompileTestUtils.CompileResult result = compileJavaSourcesWithRelease21(List.of(srcFile), outputDirectory);
        assertThat(result.getExitCode())
                .as("Expected javac --release 21 to compile %s. Diagnostics:%n%s", srcFile, result.getOutput())
                .isZero();
        assertMainMethodExecutionSucceedsWhenPresent(srcFile, outputDirectory);
    }

    @NonNull
    @Override
    protected final Optional<Path> findScenarioConfigPath(@NonNull Path fixtureScenario) {
        return Optional.of(fixtureScenario.resolve("config.yml"));
    }

    @NonNull
    @Override
    protected final String resolveDirectoryNamePrefix() {
        return getClass().getSimpleName();
    }

    @Override
    protected final void validateAfterProcessing(
            @NonNull Path workingInputFile, @NonNull Path compileAfterOutput, @NonNull ValidationState validationState)
            throws Exception {
        assertCompilesAndRuns(workingInputFile, compileAfterOutput);
    }

    @NonNull
    @Override
    protected final ValidationState validateBeforeProcessing(
            @NonNull Path workingInputFile, @NonNull Path compileBeforeOutput) throws Exception {
        assertCompilesAndRuns(workingInputFile, compileBeforeOutput);
        return ValidationState.INSTANCE;
    }

    enum ValidationState {
        INSTANCE
    }
}
