package io.github.hichambenhsine.chamy.infrastructure.provider.node;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PackageJsonParserTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldParseNamePackageManagerAndOrderedScriptsWithComplexValues() throws IOException {
        Path pkg = tempDir.resolve("package.json");
        Files.writeString(pkg, """
                \uFEFF{
                  "name": "lab-frontend",
                  "version": "1.0.0",
                  "private": true,
                  "packageManager": "pnpm@9.1.0+sha256.deadbeef",
                  "workspaces": ["apps/*", "packages/*"],
                  "config": {
                    "scripts": {
                      "nested-fake": "must-be-ignored"
                    }
                  },
                  "scripts": {
                    "dev": "ng serve",
                    "build": "node -e \\"console.log({ok: true, arr: [1, 2]})\\"",
                    "test": "vitest\\u0020run",
                    "noop": ""
                  },
                  "dependencies": {
                    "@angular/core": "^18.0.0"
                  },
                  "retries": 3,
                  "extra": null
                }
                """, StandardCharsets.UTF_8);

        PackageJsonParser.PackageJsonMetadata metadata = PackageJsonParser.parse(pkg).orElseThrow();

        assertEquals("lab-frontend", metadata.packageName());
        assertEquals("pnpm@9.1.0+sha256.deadbeef", metadata.packageManagerField());
        assertEquals(List.of("dev", "build", "test", "noop"), List.copyOf(metadata.scripts().keySet()));
        assertEquals("ng serve", metadata.scripts().get("dev"));
        assertEquals("node -e \"console.log({ok: true, arr: [1, 2]})\"", metadata.scripts().get("build"));
        assertEquals("vitest run", metadata.scripts().get("test"));
        assertFalse(metadata.scripts().containsKey("nested-fake"));
    }

    @Test
    void shouldRejectMalformedTrailingOrOverlyNestedJson() {
        assertTrue(PackageJsonParser.parseContent("").isEmpty());
        assertTrue(PackageJsonParser.parseContent("[]").isEmpty());
        assertTrue(PackageJsonParser.parseContent("{\"scripts\": {\"a\": \"1\",}}").isEmpty());
        assertTrue(PackageJsonParser.parseContent("{\"name\": \"app\"} trailing").isEmpty());
        assertTrue(PackageJsonParser.parseContent("{\"name\": \"unterminated}").isEmpty());

        String deep = "{\"a\":".repeat(70) + "1" + "}".repeat(70);
        assertTrue(PackageJsonParser.parseContent(deep).isEmpty());

        Optional<PackageJsonParser.PackageJsonMetadata> missing = PackageJsonParser.parse(tempDir.resolve("missing.json"));
        assertTrue(missing.isEmpty());
    }
}