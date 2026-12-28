package net.bakaar.authz;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

/**
 * Checks that the rules in {@link ArchitectureTest} really fail on bad code. The bad classes live in the test
 * sources (package archfixtures) and are not part of the analyzed application.
 */
class ArchitectureRulesDetectViolationsTest {

    private static final JavaClasses VIOLATIONS = new ClassFileImporter().importPackages("archfixtures");

    private static void assertViolation(ArchRule rule) {
        assertThat(rule.evaluate(VIOLATIONS).hasViolation())
                .as("Expected a violation for rule: " + rule.getDescription())
                .isTrue();
    }

    @Test
    void should_detect_a_violation_when_the_domain_uses_helidon() {
        assertViolation(ArchitectureTest.domainAndApplicationAreFrameworkFree);
    }

    @Test
    void should_detect_a_violation_when_the_domain_uses_json() {
        assertViolation(ArchitectureTest.domainAndApplicationHaveNoOrmOrJson);
    }

    @Test
    void should_detect_a_violation_when_the_domain_uses_the_application() {
        assertViolation(ArchitectureTest.domainIsSelfContained);
    }

    @Test
    void should_detect_a_violation_when_a_service_uses_an_adapter() {
        assertViolation(ArchitectureTest.servicesDoNotUseAdapters);
        assertViolation(ArchitectureTest.applicationDoesNotDependOnAdapters);
    }

    @Test
    void should_detect_a_violation_when_common_uses_the_domain() {
        assertViolation(ArchitectureTest.commonIsIndependent);
    }

    @Test
    void should_detect_a_violation_when_an_inbound_adapter_uses_an_outbound_adapter() {
        assertViolation(ArchitectureTest.inboundAdaptersDoNotUseOutboundAdapters);
    }

    @Test
    void should_detect_a_violation_when_an_inbound_adapter_uses_a_service_or_an_outgoing_port() {
        assertViolation(ArchitectureTest.inboundAdaptersUseOnlyIncomingPorts);
    }

    @Test
    void should_detect_a_violation_when_a_web_adapter_uses_another() {
        assertViolation(ArchitectureTest.webAdaptersAreIndependent);
    }

    @Test
    void should_detect_a_violation_when_a_command_is_outside_incoming_ports() {
        assertViolation(ArchitectureTest.commandsLiveInIncomingPorts);
    }

    @Test
    void should_detect_a_violation_when_an_outbound_adapter_uses_an_inbound_adapter() {
        assertViolation(ArchitectureTest.outboundAdaptersDoNotUseInboundAdapters);
    }

    @Test
    void should_detect_a_violation_when_an_adapter_uses_a_configuration_class() {
        assertViolation(ArchitectureTest.onlyTheCompositionRootUsesConfiguration);
    }

    @Test
    void should_detect_a_violation_when_an_adapter_is_public() {
        assertViolation(ArchitectureTest.adaptersArePackagePrivate);
    }

    @Test
    void should_detect_a_violation_when_a_raw_http_client_is_used() {
        assertViolation(ArchitectureTest.noRawHttpClient);
    }

    @Test
    void should_detect_a_violation_when_a_port_is_not_an_interface() {
        assertViolation(ArchitectureTest.portsAreInterfaces);
    }

    @Test
    void should_detect_a_violation_when_an_interface_is_named_with_a_port_suffix_or_i_prefix() {
        assertViolation(ArchitectureTest.interfaceNamesFollowJavaConventions);
    }

    @Test
    void should_detect_a_violation_when_an_incoming_port_offers_two_use_cases() {
        assertViolation(ArchitectureTest.incomingPortsOfferOneUseCase);
    }

    @Test
    void should_detect_a_violation_when_an_incoming_port_inherits_a_second_use_case() {
        assertThat(ArchitectureTest.incomingPortsOfferOneUseCase.evaluate(VIOLATIONS).getFailureReport().getDetails())
                .contains("archfixtures.application.port.in.ThingRemoval declares 2 methods");
    }

    @Test
    void should_detect_a_violation_when_a_class_has_an_impl_suffix() {
        assertViolation(ArchitectureTest.noImplSuffixOnClasses);
    }
}
