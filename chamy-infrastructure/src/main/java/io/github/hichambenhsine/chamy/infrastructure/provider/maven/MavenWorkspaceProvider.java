package io.github.hichambenhsine.chamy.infrastructure.provider.maven;

import io.github.hichambenhsine.chamy.domain.model.TechStack;
import io.github.hichambenhsine.chamy.domain.port.outbound.WorkspaceProvider;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class MavenWorkspaceProvider implements WorkspaceProvider {

    public static final TechStack STACK = TechStack.of("MAVEN");
    private static final int MAX_ANCESTOR_DEPTH = 8;

    private final boolean windows;

    public MavenWorkspaceProvider() {
        this(isWindowsOs());
    }

    MavenWorkspaceProvider(boolean windows) {
        this.windows = windows;
    }

    @Override
    public TechStack getStack() {
        return STACK;
    }

    @Override
    public boolean detect(Path directory) {
        return directory != null && Files.isRegularFile(directory.resolve("pom.xml"));
    }

    @Override
    public Map<String, String> extractMetadata(Path rootDirectory) {
        if (rootDirectory == null) {
            return Collections.emptyMap();
        }
        return PomParser.parse(rootDirectory.resolve("pom.xml"))
                .map(PomParser.PomMetadata::artifactId)
                .filter(id -> !id.isBlank())
                .map(id -> Map.of("maven.artifact", id))
                .orElse(Collections.emptyMap());
    }

    @Override
    public Class<?> getSnapshotType() {
        return MavenWorkspaceSnapshot.class;
    }

    @Override
    public Optional<Object> captureSnapshot(Path rootDirectory) {
        if (!detect(rootDirectory)) {
            return Optional.empty();
        }

        Path pomFile = rootDirectory.resolve("pom.xml");
        Optional<PomParser.PomMetadata> parsed = PomParser.parse(pomFile);

        String artifactId = parsed.map(PomParser.PomMetadata::artifactId).orElse("");
        String packaging = parsed.map(PomParser.PomMetadata::packaging).orElse("");
        List<String> modules = parsed.map(PomParser.PomMetadata::modules).orElse(List.of());
        List<String> profiles = collectProfilesWithAncestors(
                rootDirectory,
                parsed.map(PomParser.PomMetadata::profiles).orElse(List.of())
        );
        String executable = resolveExecutable(rootDirectory);

        return Optional.of(new MavenWorkspaceSnapshot(
                rootDirectory,
                artifactId,
                packaging,
                executable,
                modules,
                profiles
        ));
    }

    private List<String> collectProfilesWithAncestors(Path rootDirectory, List<String> localProfiles) {
        Set<String> allProfiles = new LinkedHashSet<>(localProfiles);
        Path current = rootDirectory.getParent();
        int depth = 0;

        while (current != null && depth < MAX_ANCESTOR_DEPTH) {
            Path parentPom = current.resolve("pom.xml");
            if (!Files.isRegularFile(parentPom)) {
                break;
            }
            PomParser.parse(parentPom).ifPresent(meta -> allProfiles.addAll(meta.profiles()));
            current = current.getParent();
            depth++;
        }

        return List.copyOf(allProfiles);
    }

    private String resolveExecutable(Path rootDirectory) {
        String wrapperName = windows ? "mvnw.cmd" : "mvnw";
        Path localWrapper = rootDirectory.resolve(wrapperName);
        if (Files.isRegularFile(localWrapper)) {
            return windows ? "mvnw.cmd" : "./mvnw";
        }

        Path current = rootDirectory.getParent();
        int depth = 0;
        while (current != null && depth < MAX_ANCESTOR_DEPTH) {
            boolean partOfReactor = Files.isRegularFile(current.resolve("pom.xml"))
                    || Files.isDirectory(current.resolve(".mvn"));
            if (!partOfReactor) {
                break;
            }
            Path ancestorWrapper = current.resolve(wrapperName);
            if (Files.isRegularFile(ancestorWrapper)) {
                String relative = rootDirectory.relativize(ancestorWrapper).toString();
                return windows ? relative.replace('/', '\\') : relative.replace('\\', '/');
            }
            current = current.getParent();
            depth++;
        }

        return "mvn";
    }

    private static boolean isWindowsOs() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }
}