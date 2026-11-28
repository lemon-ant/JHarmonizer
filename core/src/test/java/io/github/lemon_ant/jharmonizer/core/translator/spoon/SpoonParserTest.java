// SPDX-FileCopyrightText: 2026 Anton Lem <antonlem78@gmail.com>
// SPDX-License-Identifier: Apache-2.0
package io.github.lemon_ant.jharmonizer.core.translator.spoon;

import static io.github.lemon_ant.jharmonizer.core.files_handler.SrcFileCreator.createUnicodeTranslatedSrcFile;
import static io.github.lemon_ant.jharmonizer.core.testutils.SpoonTestCaseUtils.parseAstModelFromJavaFixtureResource;
import static io.github.lemon_ant.jharmonizer.core.testutils.TestCaseResourceUtils.readClasspathResourceAsString;
import static io.github.lemon_ant.jharmonizer.core.testutils.TestCaseResourceUtils.requireClasspathResourceUrl;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import io.github.lemon_ant.jharmonizer.core.preprocessor.UnicodeTranslatedSrcFile;
import io.github.lemon_ant.jharmonizer.core.translator.SpoonModelBuildException;
import io.github.lemon_ant.jharmonizer.core.translator.spoon.annotation.AnnotationSrcGroup;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URL;
import java.nio.file.Path;
import lombok.NonNull;
import org.junit.jupiter.api.Test;
import spoon.Launcher;
import spoon.reflect.declaration.CtField;

class SpoonParserTest {

    @NonNull
    private static final URL TYPE_USE_ANNOTATIONS = requireClasspathResourceUrl(
            "/test-cases/core/e2e/printer/scenarios/18-annotation-language-constructs/input/TypeUseAnnotationOrdering.java");

    @Test
    void buildSpoonAstModel_launcherBuildFails_wrapsWithSpoonModelBuildException() throws Exception {
        // Given
        RuntimeException launcherFailure = new RuntimeException("boom");
        Launcher launcher = mock(Launcher.class);
        doThrow(launcherFailure).when(launcher).buildModel();
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile =
                createUnicodeTranslatedSrcFile(Path.of("Sample.java"), "class Sample {}");

        // When
        SpoonModelBuildException thrown = catchThrowableOfType(
                SpoonModelBuildException.class, () -> invokeBuildSpoonAstModel(unicodeTranslatedSrcFile, launcher));

        // Then
        assertThat(thrown.getSrcPath()).isEqualTo(Path.of("Sample.java"));
        assertThat(thrown)
                .hasMessageContaining("RuntimeException")
                .hasMessageContaining("boom")
                .hasCause(launcherFailure);
    }

    @Test
    void parseJavaSrcFile_arrayAndReceiverAnnotations_preservesLexicalSourceGroups() {
        // Given
        String originalSrcCode = readClasspathResourceAsString(TYPE_USE_ANNOTATIONS);
        int firstDimensionStart = originalSrcCode.indexOf("@Z @A []");
        int secondDimensionStart = originalSrcCode.indexOf("@D @C []");
        int receiverStart = originalSrcCode.indexOf("@Z @A TypeUseAnnotationOrdering this");

        // When
        SpoonAstModel spoonAstModel = parseAstModelFromJavaFixtureResource(TYPE_USE_ANNOTATIONS);

        // Then
        assertThat(spoonAstModel.getOriginalAnnotationSrcGroups())
                .filteredOn(group -> group.getStart() == firstDimensionStart
                        || group.getStart() == secondDimensionStart
                        || group.getStart() == receiverStart)
                .extracting(
                        AnnotationSrcGroup::getStart,
                        AnnotationSrcGroup::getEndExclusive,
                        AnnotationSrcGroup::getOriginalSrcCode)
                .containsExactly(
                        tuple(firstDimensionStart, originalSrcCode.indexOf("[]", firstDimensionStart), "@Z @A "),
                        tuple(secondDimensionStart, originalSrcCode.indexOf("[]", secondDimensionStart), "@D @C "),
                        tuple(
                                receiverStart,
                                originalSrcCode.indexOf("TypeUseAnnotationOrdering this", receiverStart),
                                "@Z @A "));
    }

    @Test
    void parseJavaSrcFile_escapeProducesBackslash_keepsDeclarationInsideLineComment() {
        // Given
        String originalSrcCode = "class Sample { // \\u005cu000a @Deprecated int hidden;\n int visible; }";
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile =
                createUnicodeTranslatedSrcFile(Path.of("Sample.java"), originalSrcCode);

        // When
        SpoonAstModel model = SpoonParser.parseJavaSrcFile(unicodeTranslatedSrcFile);

        // Then
        assertThat(model.getUnicodeTranslatedSrcFile()).isSameAs(unicodeTranslatedSrcFile);
        assertThat(model.getMainType().orElseThrow().getFields())
                .extracting(CtField::getSimpleName)
                .containsExactly("visible");
        assertThat(model.getOriginalAnnotationSrcGroups()).isEmpty();
    }

    @Test
    void parseJavaSrcFile_finalCommentEndsWithEscapedBackslash_preservesAnnotationGroup() {
        // Given
        UnicodeTranslatedSrcFile unicodeTranslatedSrcFile =
                createUnicodeTranslatedSrcFile(Path.of("Sample.java"), "@Deprecated class Sample {} //\\u005c");

        // When
        SpoonAstModel model = SpoonParser.parseJavaSrcFile(unicodeTranslatedSrcFile);

        // Then
        assertThat(model.getOriginalAnnotationSrcGroups())
                .extracting(AnnotationSrcGroup::getOriginalSrcCode)
                .containsExactly("@Deprecated ");
    }

    @NonNull
    private static SpoonAstModel invokeBuildSpoonAstModel(
            UnicodeTranslatedSrcFile unicodeTranslatedSrcFile, Launcher launcher) throws Exception {
        Method buildSpoonAstModel = SpoonParser.class.getDeclaredMethod(
                "buildSpoonAstModel", UnicodeTranslatedSrcFile.class, Launcher.class);
        buildSpoonAstModel.setAccessible(true);
        try {
            return (SpoonAstModel) buildSpoonAstModel.invoke(null, unicodeTranslatedSrcFile, launcher);
        } catch (InvocationTargetException exception) {
            if (exception.getCause() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw exception;
        }
    }
}
