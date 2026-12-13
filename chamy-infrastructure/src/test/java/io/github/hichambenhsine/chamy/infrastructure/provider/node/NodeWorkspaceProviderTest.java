package io.github.hichambenhsine.chamy.infrastructure.provider.node;

import io.github.hichambenhsine.chamy.domain.port.outbound.WorkspaceProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.*;

class NodeWorkspaceProviderTest {

    private final NodeWorkspaceProvider provider = new NodeWorkspaceProvider();

    @TempDir
    Path tempDir;

    @Test
    void shouldBeDiscoveredViaServiceLoader() {
        boolean found = ServiceLoader.load(WorkspaceProvider.class).stream()
                .anyMatch(p -> p.type().equals(NodeWorkspaceProvider.class));

        assertTrue(found, "NodeWorkspaceProvider must be registered in META-INF/services WorkspaceProvider.");
    }

    @Test
    void shouldDetectLocalLockfilesAndFallbackToPackageManagerField() throws IOException {
        assertFalse(provider.detect(null));
        assertFalse(provider.detect(tempDir));

        Files.writeString(tempDir.resolve("package.json"), """
                {
                  "name": "web-app",
                  "packageManager": "yarn@4.1.0",
                  "scripts": { "dev": "vite" }
                }
                """, StandardCharsets.UTF_8);

        assertTrue(provider.detect(tempDir));
        assertEquals(Map.of("node.package", "web-app", "node.pm", "yarn"), provider.extractMetadata(tempDir));

        // Local lockfile overrides packageManager field
        Files.writeString(tempDir.resolve("pnpm-lock.yaml"), "lockfileVersion: '9.0'\n", StandardCharsets.UTF_8);
        NodeWorkspaceSnapshot snapshot = (NodeWorkspaceSnapshot) provider.captureSnapshot(tempDir).orElseThrow();
        assertEquals("pnpm", snapshot.packageManager());
        assertEquals("vite", snapshot.scripts().get("dev"));
    }

    @Test
    void shouldResolveMonorepoAncestorLockfileAcrossIntermediateDirsAndStopAtGitBoundary() throws IOException {
        // External lockfile above .git must NOT be picked up
        Files.writeString(tempDir.resolve("package.json"), "{\"name\":\"outer\"}", StandardCharsets.UTF_8);
        Files.writeString(tempDir.resolve("yarn.lock"), "", StandardCharsets.UTF_8);

        Path repoRoot = tempDir.resolve("repo");
        Path webApp = repoRoot.resolve("apps").resolve("web");
        Files.createDirectories(repoRoot.resolve(".git"));
        Files.createDirectories(webApp);
        Files.writeString(repoRoot.resolve("package.json"), "{\"name\":\"monorepo\",\"private\":true}", StandardCharsets.UTF_8);
        Files.writeString(webApp.resolve("package.json"), "{\"name\":\"web\"}", StandardCharsets.UTF_8);

        // No lockfile inside repo -> must stop at .git and fallback to npm (ignore outer yarn.lock)
        NodeWorkspaceSnapshot fallbackSnapshot = (NodeWorkspaceSnapshot) provider.captureSnapshot(webApp).orElseThrow();
        assertEquals("npm", fallbackSnapshot.packageManager());

        // Add pnpm-lock.yaml at repoRoot -> skips intermediate 'apps/' dir and detects pnpm
        Files.writeString(repoRoot.resolve("pnpm-lock.yaml"), "lockfileVersion: '9.0'\n", StandardCharsets.UTF_8);
        NodeWorkspaceSnapshot monorepoSnapshot = (NodeWorkspaceSnapshot) provider.captureSnapshot(webApp).orElseThrow();
        assertEquals("pnpm", monorepoSnapshot.packageManager());
    }

    @Test
    void shouldReturnFallbackSnapshotWhenPackageJsonIsTemporarilyMalformed() throws IOException {
        Files.writeString(tempDir.resolve("package.json"), "{ broken", StandardCharsets.UTF_8);

        NodeWorkspaceSnapshot snapshot = (NodeWorkspaceSnapshot) provider.captureSnapshot(tempDir).orElseThrow();

        assertEquals("", snapshot.packageName());
        assertEquals("npm", snapshot.packageManager());
        assertTrue(snapshot.scripts().isEmpty());
    }
}