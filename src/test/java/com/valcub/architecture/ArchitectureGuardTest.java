package com.valcub.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import com.valcub.VaxtTemplateApplication;
import com.valcub.vaxt.model.ApiResponse;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * ArchUnit architecture guard enforcing Functional DDD &amp; Vertical Slice boundaries.
 */
@AnalyzeClasses(packages = "com.valcub", importOptions = ImportOption.DoNotIncludeTests.class)
public class ArchitectureGuardTest {

    @Test
    void applicationClasspathMustNotContainSqlScripts() throws IOException, URISyntaxException {
        Path root = Path.of(VaxtTemplateApplication.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        try (var files = Files.walk(root)) {
            assertEquals(List.of(), files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".sql"))
                    .map(root::relativize)
                    .toList(), "Keep database installation scripts under sql/");
        }
    }

    @ArchTest
    static final ArchRule domainMustNotDependOnSpringOrInfrastructure =
            noClasses()
                    .that().resideInAPackage("..domain..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            "org.springframework..",
                            "jakarta.servlet..",
                            "jakarta.validation..",
                            "com.fasterxml.jackson..",
                            "org.apache.ibatis..",
                            "org.mybatis..",
                            "org.redisson..",
                            "org.springframework.data.redis..",
                            "java.sql..",
                            "..repository..",
                            "..commands..",
                            "..queries..",
                            "..integrations..",
                            "..infra.."
                    );

    @ArchTest
    static final ArchRule modulesMustNotDependOnEachOther =
            SlicesRuleDefinition.slices()
                    .matching("com.valcub.modules.(*)..")
                    .should().notDependOnEachOther();

    @ArchTest
    static final ArchRule restControllerEndpointsMustExplicitlyReturnApiResponse =
            methods()
                    .that().areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
                    .and().arePublic()
                    .should().haveRawReturnType(ApiResponse.class);
}
