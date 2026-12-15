package dev.perecollet.agentoffice;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.type;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Entity;
import org.springframework.stereotype.Service;

@AnalyzeClasses(packagesOf = AgentOfficeApplication.class, importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

	private static final String ROOT = "dev.perecollet.agentoffice";
	private static final String DOMAIN = ROOT + ".domain..";
	private static final String APPLICATION = ROOT + ".application..";
	private static final String INFRASTRUCTURE = ROOT + ".infrastructure..";
	private static final String INBOUND = ROOT + ".infrastructure.in..";
	private static final String OUTBOUND = ROOT + ".infrastructure.out..";
	private static final String PERSISTENCE = ROOT + ".infrastructure.out.persistence..";

	@ArchTest
	static final ArchRule domain_depends_only_on_the_jdk_and_itself = classes()
		.that().resideInAPackage(DOMAIN)
		.should().onlyDependOnClassesThat().resideInAnyPackage("java..", DOMAIN);

	@ArchTest
	static final ArchRule application_does_not_depend_on_infrastructure = noClasses()
		.that().resideInAPackage(APPLICATION)
		.should().dependOnClassesThat().resideInAPackage(INFRASTRUCTURE);

	@ArchTest
	static final ArchRule application_uses_only_service_and_transactional_from_frameworks = noClasses()
		.that().resideInAPackage(APPLICATION)
		.should().dependOnClassesThat(
			resideInAnyPackage("org.springframework..", "jakarta.persistence..", "org.hibernate..")
				.and(type(Service.class).or(resideInAPackage("org.springframework.transaction.annotation")).negate()));

	@ArchTest
	static final ArchRule inbound_adapters_do_not_depend_on_outbound_adapters = noClasses()
		.that().resideInAPackage(INBOUND)
		.should().dependOnClassesThat().resideInAPackage(OUTBOUND)
		.allowEmptyShould(true); // TODO(0.4): remove once this package has classes

	@ArchTest
	static final ArchRule outbound_adapters_do_not_depend_on_inbound_adapters = noClasses()
		.that().resideInAPackage(OUTBOUND)
		.should().dependOnClassesThat().resideInAPackage(INBOUND)
		.allowEmptyShould(true); // TODO(0.4): remove once this package has classes

	@ArchTest
	static final ArchRule jpa_entities_live_only_in_persistence = noClasses()
		.that().resideOutsideOfPackage(PERSISTENCE)
		.should().beAnnotatedWith(Entity.class);

}
