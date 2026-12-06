package com.ultikits.plugins.login;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The module build under test, as Maven produced it: the version Maven filtered into
 * {@code target/classes/plugin.yml}, and the one module JAR in {@code target/}.
 * Nothing here names a version, so a version bump never needs a test edit.
 */
final class BuiltModule {

    private static final Pattern VERSION_LINE =
            Pattern.compile("^version:\\s*['\"]?([^'\"\\s]+)['\"]?\\s*$", Pattern.MULTILINE);

    private BuiltModule() {
    }

    /** The version Maven filtered into {@code <target>/classes/plugin.yml}. */
    static String version(Path target) throws IOException {
        Path pluginYml = target.resolve("classes").resolve("plugin.yml");
        Matcher matcher = VERSION_LINE.matcher(new String(Files.readAllBytes(pluginYml), StandardCharsets.UTF_8));
        if (!matcher.find()) {
            throw new IllegalStateException("no version line in " + pluginYml);
        }
        String version = matcher.group(1);
        if (version.contains("${")) {
            throw new IllegalStateException(pluginYml + " is not Maven-filtered: version " + version);
        }
        return version;
    }

    /**
     * The single {@code <artifactId>-*.jar} in {@code target}, ignoring the shade plugin's {@code original-} copy and
     * any {@code -sources} or {@code -javadoc} JAR. Fails unless exactly one matches and it is named for
     * {@link #version(Path)}.
     */
    static Path jar(Path target, String artifactId) throws IOException {
        List<Path> matches;
        try (Stream<Path> files = Files.list(target)) {
            matches = files.filter(path -> {
                String name = path.getFileName().toString();
                return name.startsWith(artifactId + "-") && name.endsWith(".jar")
                        && !name.startsWith("original-")
                        && !name.endsWith("-sources.jar") && !name.endsWith("-javadoc.jar");
            }).sorted().collect(Collectors.toList());
        }
        if (matches.size() != 1) {
            throw new IllegalStateException("expected exactly one " + artifactId + " JAR in " + target
                    + " (run mvn package first), found " + matches);
        }
        String expected = artifactId + "-" + version(target) + ".jar";
        Path jar = matches.get(0);
        if (!jar.getFileName().toString().equals(expected)) {
            throw new IllegalStateException("module JAR " + jar.getFileName() + " is not " + expected);
        }
        return jar;
    }
}
