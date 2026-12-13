package io.github.hichambenhsine.chamy.infrastructure.provider.node;

import java.nio.file.Path;
import java.util.*;

public record NodeWorkspaceSnapshot(
        Path rootDirectory,
        String packageName,
        String packageManager,
        Map<String, String> scripts
) {
    public NodeWorkspaceSnapshot {
        Objects.requireNonNull(rootDirectory, "Root directory cannot be null.");
        Objects.requireNonNull(packageManager, "Package manager cannot be null.");
        if (packageManager.isBlank()) {
            throw new IllegalArgumentException("Package manager cannot be blank.");
        }
        packageName = (packageName != null) ? packageName.trim() : "";
        packageManager = packageManager.trim().toLowerCase(Locale.ROOT);

        if (scripts == null || scripts.isEmpty()) {
            scripts = Collections.emptyMap();
        } else {
            Map<String, String> ordered = new LinkedHashMap<>();
            for (Map.Entry<String, String> entry : scripts.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null) {
                    ordered.put(entry.getKey(), entry.getValue());
                }
            }
            scripts = Collections.unmodifiableMap(ordered);
        }
    }
}