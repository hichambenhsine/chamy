package io.github.hichambenhsine.chamy.infrastructure.provider.node;

import io.github.hichambenhsine.chamy.domain.model.TechStack;
import io.github.hichambenhsine.chamy.domain.port.outbound.WorkspaceProvider;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class NodeWorkspaceProvider implements WorkspaceProvider {

    public static final TechStack STACK = TechStack.of("NODE");
    private static final int MAX_ANCESTOR_DEPTH = 8;

    @Override
    public TechStack getStack() {
        return STACK;
    }

    @Override
    public boolean detect(Path directory) {
        return directory != null && Files.isRegularFile(directory.resolve("package.json"));
    }

    @Override
    public Map<String, String> extractMetadata(Path rootDirectory) {
        if (!detect(rootDirectory)) {
            return Collections.emptyMap();
        }

        Optional<PackageJsonParser.PackageJsonMetadata> parsed = PackageJsonParser.parse(rootDirectory.resolve("package.json"));
        String packageName = parsed.map(PackageJsonParser.PackageJsonMetadata::packageName).orElse("").trim();
        String packageManagerField = parsed.map(PackageJsonParser.PackageJsonMetadata::packageManagerField).orElse("");
        String pm = resolvePackageManager(rootDirectory, packageManagerField);

        Map<String, String> metadata = new LinkedHashMap<>();
        if (!packageName.isEmpty()) {
            metadata.put("node.package", packageName);
        }
        metadata.put("node.pm", pm);
        return Collections.unmodifiableMap(metadata);
    }

    @Override
    public Class<?> getSnapshotType() {
        return NodeWorkspaceSnapshot.class;
    }

    @Override
    public Optional<Object> captureSnapshot(Path rootDirectory) {
        if (!detect(rootDirectory)) {
            return Optional.empty();
        }

        Optional<PackageJsonParser.PackageJsonMetadata> parsed = PackageJsonParser.parse(rootDirectory.resolve("package.json"));
        String packageName = parsed.map(PackageJsonParser.PackageJsonMetadata::packageName).orElse("");
        String packageManagerField = parsed.map(PackageJsonParser.PackageJsonMetadata::packageManagerField).orElse("");
        Map<String, String> scripts = parsed.map(PackageJsonParser.PackageJsonMetadata::scripts).orElse(Collections.emptyMap());

        String pm = resolvePackageManager(rootDirectory, packageManagerField);

        return Optional.of(new NodeWorkspaceSnapshot(
                rootDirectory,
                packageName,
                pm,
                scripts
        ));
    }

    private static String resolvePackageManager(Path rootDirectory, String packageManagerField) {
        String localPm = detectLockfileInDirectory(rootDirectory);
        if (localPm != null) {
            return localPm;
        }

        String declaredPm = parsePackageManagerField(packageManagerField);
        if (declaredPm != null) {
            return declaredPm;
        }

        if (!Files.exists(rootDirectory.resolve(".git"))) {
            Path current = rootDirectory.getParent();
            int depth = 0;
            while (current != null && depth < MAX_ANCESTOR_DEPTH) {
                boolean isWorkspaceCandidate = Files.isRegularFile(current.resolve("package.json"))
                        || Files.isRegularFile(current.resolve("pnpm-workspace.yaml"));
                if (isWorkspaceCandidate) {
                    String ancestorPm = detectLockfileInDirectory(current);
                    if (ancestorPm != null) {
                        return ancestorPm;
                    }
                }
                if (Files.exists(current.resolve(".git"))) {
                    break;
                }
                current = current.getParent();
                depth++;
            }
        }

        return "npm";
    }

    private static String detectLockfileInDirectory(Path directory) {
        if (Files.isRegularFile(directory.resolve("pnpm-lock.yaml"))) {
            return "pnpm";
        }
        if (Files.isRegularFile(directory.resolve("yarn.lock"))) {
            return "yarn";
        }
        if (Files.isRegularFile(directory.resolve("package-lock.json"))
                || Files.isRegularFile(directory.resolve("npm-shrinkwrap.json"))) {
            return "npm";
        }
        return null;
    }

    private static String parsePackageManagerField(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim().toLowerCase(Locale.ROOT);
        int atIdx = trimmed.indexOf('@');
        String name = (atIdx > 0) ? trimmed.substring(0, atIdx).trim() : trimmed;
        return switch (name) {
            case "pnpm", "yarn", "npm" -> name;
            default -> null;
        };
    }
}