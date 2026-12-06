package com.ultikits.plugins.login;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("BuiltModule: version and JAR of the build under test, with no version written in the tests")
class BuiltModuleTest {

    @TempDir
    Path target;

    private void pluginYml(String versionLine) throws IOException {
        Files.createDirectories(target.resolve("classes"));
        Files.write(target.resolve("classes").resolve("plugin.yml"),
                ("name: X\n" + versionLine + "\nmain: a.B\n").getBytes(StandardCharsets.UTF_8));
    }

    private void touch(String name) throws IOException {
        Files.write(target.resolve(name), new byte[0]);
    }

    @Test
    void readsTheFilteredVersion() throws IOException {
        pluginYml("version: '9.9.9'");
        assertThat(BuiltModule.version(target)).isEqualTo("9.9.9");
        pluginYml("version: 4.5.6-SNAPSHOT");
        assertThat(BuiltModule.version(target)).isEqualTo("4.5.6-SNAPSHOT");
    }

    @Test
    void refusesAnUnfilteredVersion() throws IOException {
        pluginYml("version: '${project.version}'");
        assertThatThrownBy(() -> BuiltModule.version(target)).hasMessageContaining("not Maven-filtered");
    }

    @Test
    void picksTheOneModuleJarAndIgnoresShadeSourcesAndJavadocCopies() throws IOException {
        pluginYml("version: '9.9.9'");
        touch("M-9.9.9.jar");
        touch("original-M-9.9.9.jar");
        touch("M-9.9.9-sources.jar");
        touch("M-9.9.9-javadoc.jar");
        touch("Other-9.9.9.jar");
        assertThat(BuiltModule.jar(target, "M")).isEqualTo(target.resolve("M-9.9.9.jar"));
    }

    @Test
    void failsWhenNoModuleJarExists() throws IOException {
        pluginYml("version: '9.9.9'");
        touch("original-M-9.9.9.jar");
        assertThatThrownBy(() -> BuiltModule.jar(target, "M")).hasMessageContaining("exactly one");
    }

    @Test
    void failsWhenMoreThanOneModuleJarMatches() throws IOException {
        pluginYml("version: '9.9.9'");
        touch("M-9.9.9.jar");
        touch("M-9.9.8.jar");
        assertThatThrownBy(() -> BuiltModule.jar(target, "M")).hasMessageContaining("exactly one");
    }

    @Test
    void failsWhenTheJarIsNotNamedForTheBuiltVersion() throws IOException {
        pluginYml("version: '9.9.9'");
        touch("M-3.0.0-SNAPSHOT.jar");
        assertThatThrownBy(() -> BuiltModule.jar(target, "M")).hasMessageContaining("is not M-9.9.9.jar");
    }
}
