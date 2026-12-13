package io.github.hichambenhsine.chamy.infrastructure.provider.maven;

import io.github.hichambenhsine.chamy.domain.port.outbound.WorkspaceProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.*;

class MavenWorkspaceProviderTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldBeDiscoveredViaServiceLoader() {
        boolean found = ServiceLoader.load(WorkspaceProvider.class).stream()
                .anyMatch(provider -> provider.type().equals(MavenWorkspaceProvider.class));

        assertTrue(found, "MavenWorkspaceProvider must be registered in META-INF/services WorkspaceProvider.");
    }

    @Test
    void shouldDetectPomAndExtractMetadata() throws IOException {
        MavenWorkspaceProvider provider = new MavenWorkspaceProvider(true);
        assertFalse(provider.detect(null));
        assertFalse(provider.detect(tempDir));

        Files.writeString(tempDir.resolve("pom.xml"), """
                <project>
                    <artifactId>billing-api</artifactId>
                </project>
                """, StandardCharsets.UTF_8);

        assertTrue(provider.detect(tempDir));
        assertEquals(Map.of("maven.artifact", "billing-api"), provider.extractMetadata(tempDir));
    }

    @Test
    void shouldResolveLocalWrappersPerOsOrFallbackToMvn() throws IOException {
        Files.writeString(tempDir.resolve("pom.xml"), "<project><artifactId>demo</artifactId></project>", StandardCharsets.UTF_8);

        MavenWorkspaceProvider windowsProvider = new MavenWorkspaceProvider(true);
        MavenWorkspaceProvider posixProvider = new MavenWorkspaceProvider(false);

        assertEquals("mvn", windowsProvider.captureSnapshot(tempDir).map(MavenWorkspaceSnapshot.class::cast).orElseThrow().executable());
        assertEquals("mvn", posixProvider.captureSnapshot(tempDir).map(MavenWorkspaceSnapshot.class::cast).orElseThrow().executable());

        Files.writeString(tempDir.resolve("mvnw.cmd"), "@echo off", StandardCharsets.UTF_8);
        Files.writeString(tempDir.resolve("mvnw"), "#!/bin/sh", StandardCharsets.UTF_8);

        assertEquals("mvnw.cmd", windowsProvider.captureSnapshot(tempDir).map(MavenWorkspaceSnapshot.class::cast).orElseThrow().executable());
        assertEquals("./mvnw", posixProvider.captureSnapshot(tempDir).map(MavenWorkspaceSnapshot.class::cast).orElseThrow().executable());
    }

    @Test
    void shouldResolveAncestorWrapperAndInheritReactorProfilesWithoutLeakingSiblingModules() throws IOException {
        Path child = tempDir.resolve("chamy-infra");
        Files.createDirectories(child);

        Files.writeString(tempDir.resolve("pom.xml"), """
                <project>
                    <artifactId>chamy-parent</artifactId>
                    <packaging>pom</packaging>
                    <modules>
                        <module>chamy-domain</module>
                        <module>chamy-infra</module>
                    </modules>
                    <profiles>
                        <profile><id>native</id></profile>
                    </profiles>
                </project>
                """, StandardCharsets.UTF_8);
        Files.writeString(tempDir.resolve("mvnw.cmd"), "@echo off", StandardCharsets.UTF_8);
        Files.writeString(tempDir.resolve("mvnw"), "#!/bin/sh", StandardCharsets.UTF_8);

        Files.writeString(child.resolve("pom.xml"), """
                <project>
                    <artifactId>chamy-infra</artifactId>
                    <profiles>
                        <profile><id>fast</id></profile>
                    </profiles>
                </project>
                """, StandardCharsets.UTF_8);

        MavenWorkspaceSnapshot winSnapshot = (MavenWorkspaceSnapshot) new MavenWorkspaceProvider(true)
                .captureSnapshot(child)
                .orElseThrow();
        MavenWorkspaceSnapshot posixSnapshot = (MavenWorkspaceSnapshot) new MavenWorkspaceProvider(false)
                .captureSnapshot(child)
                .orElseThrow();

        assertEquals("..\\mvnw.cmd", winSnapshot.executable());
        assertEquals("../mvnw", posixSnapshot.executable());
        assertTrue(winSnapshot.modules().isEmpty(), "Child snapshot must not inherit parent <modules>.");
        assertEquals(List.of("fast", "native"), winSnapshot.profiles());
    }

    @Test
    void shouldNotPickWrapperOutsideMavenReactor() throws IOException {
        Path project = tempDir.resolve("standalone-project");
        Files.createDirectories(project);

        Files.writeString(tempDir.resolve("mvnw.cmd"), "@echo off", StandardCharsets.UTF_8);
        Files.writeString(project.resolve("pom.xml"), "<project><artifactId>app</artifactId></project>", StandardCharsets.UTF_8);

        MavenWorkspaceSnapshot snapshot = (MavenWorkspaceSnapshot) new MavenWorkspaceProvider(true)
                .captureSnapshot(project)
                .orElseThrow();

        assertEquals("mvn", snapshot.executable());
    }
}