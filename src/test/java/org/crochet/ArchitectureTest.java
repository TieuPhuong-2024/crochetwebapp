package org.crochet;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.repository.Repository;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

class ArchitectureTest {

    private static JavaClasses productionClasses;

    @BeforeAll
    static void importProductionClasses() {
        productionClasses = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("org.crochet");
    }

    @Test
    void controllersShouldNotDependOnRepositoriesDirectly() {
        noClasses()
                .that().areAnnotatedWith(RestController.class)
                .should().dependOnClassesThat().haveSimpleNameEndingWith("Repository")
                .because("controllers must delegate data access through services rather than calling repositories directly")
                .check(productionClasses);
    }

    @Test
    void commonModuleShouldNotDependOnOtherModules() {
        noClasses()
                .that().resideInAPackage("org.crochet.common..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.crochet.auth..",
                        "org.crochet.user..",
                        "org.crochet.catalog..",
                        "org.crochet.blog..",
                        "org.crochet.engagement..",
                        "org.crochet.payment..",
                        "org.crochet.media..",
                        "org.crochet.content..",
                        "org.crochet.security..",
                        "org.crochet.config..",
                        "org.crochet.infrastructure.."
                )
                .because("common module must remain pure and independent of business, security, config, and infrastructure modules")
                .check(productionClasses);
    }

    @Test
    void restControllersShouldHaveControllerSuffix() {
        classes()
                .that().areAnnotatedWith(RestController.class)
                .should().haveSimpleNameEndingWith("Controller")
                .because("classes annotated with @RestController must follow the *Controller naming convention")
                .check(productionClasses);
    }

    @Test
    void springDataRepositoriesShouldHaveRepositorySuffix() {
        classes()
                .that().areInterfaces()
                .and().areAssignableTo(Repository.class)
                .should().haveSimpleNameEndingWith("Repository")
                .because("Spring Data repository interfaces must follow the *Repository naming convention")
                .check(productionClasses);
    }

    @Test
    void noServiceImplClassesShouldExist() {
        noClasses()
                .that().resideInAPackage("org.crochet..")
                .should().haveSimpleNameEndingWith("ServiceImpl")
                .because("1-to-1 Service/ServiceImpl pairs are disallowed; use concrete @Service classes instead")
                .check(productionClasses);
    }

    @Test
    void noAutowiredFieldInjectionShouldBeUsed() {
        noFields()
                .that().areDeclaredInClassesThat().resideInAPackage("org.crochet..")
                .should().beAnnotatedWith(Autowired.class)
                .because("use constructor injection instead of @Autowired field injection")
                .check(productionClasses);
    }

    @Test
    void allTopLevelClassesShouldResideInApprovedTwelveModules() {
        classes()
                .that().areTopLevelClasses()
                .and().resideInAPackage("org.crochet..")
                .and().doNotHaveFullyQualifiedName(CrochetApplication.class.getName())
                .should().resideInAnyPackage(
                        "org.crochet.auth..",
                        "org.crochet.blog..",
                        "org.crochet.catalog..",
                        "org.crochet.common..",
                        "org.crochet.config..",
                        "org.crochet.content..",
                        "org.crochet.engagement..",
                        "org.crochet.infrastructure..",
                        "org.crochet.media..",
                        "org.crochet.payment..",
                        "org.crochet.security..",
                        "org.crochet.user.."
                )
                .because("all production classes must reside inside one of the 12 Modular Monolith root packages")
                .check(productionClasses);
    }
}
