package io.github.hichambenhsine.chamy.infrastructure.provider.maven;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

public record MavenWorkspaceSnapshot(
        Path rootDirectory,
        String artifactId,
        String packaging,
        String executable,
        List<String> modules,
        List<String> profiles
) {
    public MavenWorkspaceSnapshot {
        Objects.requireNonNull(rootDirectory, "Root directory cannot be null.");
        Objects.requireNonNull(executable, "Executable cannot be null.");
        if (executable.isBlank()) {
            throw new IllegalArgumentException("Executable cannot be blank.");
        }
        executable = executable.trim();
        artifactId = (artifactId != null) ? artifactId.trim() : "";
        packaging = (packaging != null) ? packaging.trim() : "";
        modules = (modules != null) ? List.copyOf(modules) : List.of();
        profiles = (profiles != null) ? List.copyOf(profiles) : List.of();
    }
}