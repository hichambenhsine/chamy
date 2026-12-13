package io.github.hichambenhsine.chamy.infrastructure.scanner;

import io.github.hichambenhsine.chamy.domain.model.TechStack;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import io.github.hichambenhsine.chamy.domain.port.outbound.ContextAnalyzer;
import io.github.hichambenhsine.chamy.domain.port.outbound.WorkspaceProvider;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class NioContextAnalyzer implements ContextAnalyzer {

    private final List<WorkspaceProvider> providers;

    public NioContextAnalyzer(List<WorkspaceProvider> providers) {
        this.providers = List.copyOf(Objects.requireNonNull(providers, "Providers cannot be null."));
    }

    @Override
    public WorkspaceContext scan(Path targetDirectory) {
        if (targetDirectory == null || !Files.isDirectory(targetDirectory)) {
            throw new IllegalArgumentException("Provided path must be a valid directory: " + targetDirectory);
        }

        Path normalizedTarget = targetDirectory.toAbsolutePath().normalize();
        Map<WorkspaceProvider, Path> resolvedProviderRoots = resolveProviderRoots(normalizedTarget);

        Path globalRoot = resolvedProviderRoots.values().stream()
                .min(Comparator.comparingInt(Path::getNameCount))
                .orElse(normalizedTarget);

        Set<TechStack> detectedStacks = new HashSet<>();
        Map<String, String> aggregatedMetadata = new HashMap<>();
        Map<Class<?>, Object> snapshotCache = new HashMap<>();

        for (Map.Entry<WorkspaceProvider, Path> entry : resolvedProviderRoots.entrySet()) {
            WorkspaceProvider provider = entry.getKey();
            Path providerRoot = entry.getValue();


            detectedStacks.add(provider.getStack());
            aggregatedMetadata.putAll(provider.extractMetadata(providerRoot));

            Class<?> snapshotType = provider.getSnapshotType();
            if(snapshotType != Void.class) {
                provider.captureSnapshot(providerRoot).ifPresent(snapshot ->
                        snapshotCache.put(snapshotType, snapshot)
                );
            }
        }

        return new WorkspaceContext(
                normalizedTarget,
                globalRoot,
                detectedStacks,
                aggregatedMetadata,
                snapshotCache
        );
    }

    private Map<WorkspaceProvider, Path> resolveProviderRoots(Path startPath) {
        Map<WorkspaceProvider, Path> resolved = new LinkedHashMap<>();
        Path current = startPath;

        while (current != null && resolved.size() < providers.size()) {
            try {
                for (WorkspaceProvider provider : providers) {
                    if (!resolved.containsKey(provider) && provider.detect(current)) {
                        resolved.put(provider, current);
                    }
                }
            } catch (SecurityException e) {
                break;
            }
            current = current.getParent();
        }
        return resolved;
    }
}