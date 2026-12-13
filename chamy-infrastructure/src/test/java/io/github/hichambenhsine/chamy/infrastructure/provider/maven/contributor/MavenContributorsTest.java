package io.github.hichambenhsine.chamy.infrastructure.provider.maven.contributor;

import io.github.hichambenhsine.chamy.domain.model.ContextualAction;
import io.github.hichambenhsine.chamy.domain.model.WorkspaceContext;
import io.github.hichambenhsine.chamy.domain.port.outbound.ActionContributor;
import io.github.hichambenhsine.chamy.infrastructure.provider.maven.MavenWorkspaceProvider;
import io.github.hichambenhsine.chamy.infrastructure.provider.maven.MavenWorkspaceSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class MavenContributorsTest {

    private final MavenLifecycleContributor lifecycleContributor = new MavenLifecycleContributor();
    private final MavenStructureContributor structureContributor = new MavenStructureContributor();

    @TempDir
    Path tempDir;

    @Test
    void shouldDiscoverBothMavenContributorsViaServiceLoader() {
        Set<Class<?>> loaded = ServiceLoader.load(ActionContributor.class).stream()
                .map(ServiceLoader.Provider::type)
                .collect(java.util.stream.Collectors.toSet());

        assertTrue(loaded.contains(MavenLifecycleContributor.class));
        assertTrue(loaded.contains(MavenStructureContributor.class));
    }

    @Test
    void lifecycleShouldUseResolvedExecutableAndSynthesizeSafely() {
        WorkspaceContext context = contextFor(new MavenWorkspaceSnapshot(
                tempDir, "app", "jar", "mvnw.cmd", List.of(), List.of()
        ));

        assertTrue(lifecycleContributor.supports(context));
        List<String> t0Commands = lifecycleContributor.discoverActions(context).stream()
                .map(ContextualAction::rawCommand)
                .toList();
        assertTrue(t0Commands.contains("mvnw.cmd test"));
        assertTrue(t0Commands.contains("mvnw.cmd clean package -DskipTests"));

        // Explicit mvn query upgrades to mvnw.cmd
        assertEquals(
                List.of("mvnw.cmd clean verify -X"),
                commands(lifecycleContributor.synthesizeActions(context, "mvn clean verify -X"))
        );

        // Skip shorthand
        assertEquals(
                List.of("mvnw.cmd clean install -DskipTests"),
                commands(lifecycleContributor.synthesizeActions(context, "clean install skip"))
        );

        // Clean + phase pair
        assertEquals(
                List.of("mvnw.cmd clean verify"),
                commands(lifecycleContributor.synthesizeActions(context, "clean verify"))
        );

        // Single generic keyword must not synthesize (avoid cross-stack collisions)
        assertTrue(lifecycleContributor.synthesizeActions(context, "test").isEmpty());
        assertTrue(lifecycleContributor.synthesizeActions(context, "install").isEmpty());

        // Shell metacharacters must be rejected
        assertTrue(lifecycleContributor.synthesizeActions(context, "mvn clean && dir").isEmpty());
        assertTrue(lifecycleContributor.synthesizeActions(context, "package skip; whoami").isEmpty());
    }

    @Test
    void structureContributorShouldRequireModulesOrProfiles() {
        WorkspaceContext emptyStructure = contextFor(new MavenWorkspaceSnapshot(
                tempDir, "app", "jar", "mvn", List.of(), List.of()
        ));
        WorkspaceContext withModules = contextFor(new MavenWorkspaceSnapshot(
                tempDir, "app", "pom", "mvn", List.of("mod-a"), List.of()
        ));

        assertFalse(structureContributor.supports(null));
        assertFalse(structureContributor.supports(emptyStructure));
        assertTrue(structureContributor.supports(withModules));
    }

    @Test
    void structureContributorShouldCapT0AndSynthesizeModulesAndProfiles() {
        List<String> manyModules = IntStream.range(0, 25)
                .mapToObj(i -> "module-" + i)
                .toList();
        manyModules = new java.util.ArrayList<>(manyModules);
        manyModules.add("chamy-domain");
        manyModules.add("chamy-infrastructure");

        WorkspaceContext context = contextFor(new MavenWorkspaceSnapshot(
                tempDir,
                "chamy-parent",
                "pom",
                "mvn",
                manyModules,
                List.of("dev", "native")
        ));

        List<ContextualAction> t0 = structureContributor.discoverActions(context);
        long moduleActions = t0.stream().filter(a -> a.rawCommand().contains(" -pl ")).count();
        assertEquals(40, moduleActions, "T=0 discovery should cap at 20 modules (2 actions each).");

        // T>0 still finds modules beyond the T=0 cap
        assertEquals(
                List.of("mvn compile -pl chamy-domain -am"),
                commands(structureContributor.synthesizeActions(context, "compile domain"))
        );
        assertEquals(
                List.of("mvn test -pl chamy-infrastructure -am"),
                commands(structureContributor.synthesizeActions(context, "pl infra"))
        );

        // Profile targeting
        assertEquals(
                List.of("mvn test -Pnative"),
                commands(structureContributor.synthesizeActions(context, "-Pnative"))
        );
        assertEquals(
                List.of("mvn verify -Pdev"),
                commands(structureContributor.synthesizeActions(context, "verify -P dev"))
        );

        // Shell metacharacter guard
        assertTrue(structureContributor.synthesizeActions(context, "compile domain && calc").isEmpty());
    }

    private static List<String> commands(List<ContextualAction> actions) {
        return actions.stream().map(ContextualAction::rawCommand).toList();
    }

    private static WorkspaceContext contextFor(MavenWorkspaceSnapshot snapshot) {
        return new WorkspaceContext(
                snapshot.rootDirectory(),
                snapshot.rootDirectory(),
                Set.of(MavenWorkspaceProvider.STACK),
                Map.of("maven.artifact", snapshot.artifactId()),
                Map.of(MavenWorkspaceSnapshot.class, snapshot)
        );
    }
}