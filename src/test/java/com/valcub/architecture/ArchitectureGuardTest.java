package com.valcub.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import com.valcub.vaxt.model.ApiResponse;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * ArchUnit architecture guard enforcing Functional DDD &amp; Vertical Slice boundaries.
 */
@AnalyzeClasses(packages = "com.valcub", importOptions = ImportOption.DoNotIncludeTests.class)
public class ArchitectureGuardTest {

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
