package io.github.hichambenhsine.chamy.infrastructure.provider.maven;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PomParserTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldExtractProjectFieldsWithoutParentOrDependencyCollisions() throws IOException {
        Path pom = tempDir.resolve("pom.xml");
        Files.writeString(pom, """
                <project xmlns="http://maven.apache.org/POM/4.0.0">
                    <modelVersion>4.0.0</modelVersion>
                    <parent>
                        <groupId>io.github.hichambenhsine</groupId>
                        <artifactId>parent-root</artifactId>
                        <version>1.0.0</version>
                    </parent>
                    <artifactId>chamy-infra</artifactId>
                    <packaging>pom</packaging>
                    <modules>
                        <module>mod-a</module>
                        <module>  mod-b  </module>
                        <module>mod-a</module>
                    </modules>
                    <dependencies>
                        <dependency>
                            <groupId>org.junit.jupiter</groupId>
                            <artifactId>junit-jupiter</artifactId>
                        </dependency>
                    </dependencies>
                    <profiles>
                        <profile>
                            <id>dev</id>
                        </profile>
                        <profile>
                            <id>native</id>
                        </profile>
                    </profiles>
                </project>
                """, StandardCharsets.UTF_8);

        PomParser.PomMetadata metadata = PomParser.parse(pom).orElseThrow();

        assertEquals("chamy-infra", metadata.artifactId());
        assertEquals("pom", metadata.packaging());
        assertEquals(List.of("mod-a", "mod-b"), metadata.modules());
        assertEquals(List.of("dev", "native"), metadata.profiles());
    }

    @Test
    void shouldDefaultPackagingToJarWhenOmittedInValidPom() throws IOException {
        Path pom = tempDir.resolve("pom.xml");
        Files.writeString(pom, """
                <project>
                    <artifactId>simple-app</artifactId>
                </project>
                """, StandardCharsets.UTF_8);

        PomParser.PomMetadata metadata = PomParser.parse(pom).orElseThrow();

        assertEquals("simple-app", metadata.artifactId());
        assertEquals("jar", metadata.packaging());
        assertTrue(metadata.modules().isEmpty());
        assertTrue(metadata.profiles().isEmpty());
    }

    @Test
    void shouldRejectXxeDoctypeDeclarations() throws IOException {
        Path pom = tempDir.resolve("pom.xml");
        Files.writeString(pom, """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE project [
                  <!ENTITY secret SYSTEM "file:///etc/passwd">
                ]>
                <project>
                    <artifactId>&secret;</artifactId>
                </project>
                """, StandardCharsets.UTF_8);

        Optional<PomParser.PomMetadata> result = PomParser.parse(pom);

        assertTrue(result.isEmpty(), "DOCTYPE declarations must be rejected to block XXE.");
    }

    @Test
    void shouldReturnEmptyForMalformedOrMissingPom() throws IOException {
        assertTrue(PomParser.parse(tempDir.resolve("missing.xml")).isEmpty());

        Path broken = tempDir.resolve("pom.xml");
        Files.writeString(broken, "<project><artifactId>unclosed", StandardCharsets.UTF_8);
        assertTrue(PomParser.parse(broken).isEmpty());
    }
}