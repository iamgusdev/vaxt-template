package com.valcub.modules.organization.commands;

import com.valcub.modules.organization.domain.rule.OrganizationDecider;
import com.valcub.modules.organization.repository.OrganizationRepository;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.shared.port.OrganizationReadPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.EventPublisher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Vertical slice for deleting a leaf, unreferenced organization ({@code POST /organizations/{id}/delete}).
 */
@RestController
public class DeleteOrganization {

    public record Response(String id, long revision) {
    }

    private final ClockProvider clockProvider;
    private final AccessRevisionPort accessRevisionPort;
    private final OrganizationReadPort organizationReadPort;
    private final OrganizationRepository organizationRepository;
    private final EventPublisher eventPublisher;

    public DeleteOrganization(
            ClockProvider clockProvider,
            AccessRevisionPort accessRevisionPort,
            OrganizationReadPort organizationReadPort,
            OrganizationRepository organizationRepository,
            EventPublisher eventPublisher
    ) {
        this.clockProvider = clockProvider;
        this.accessRevisionPort = accessRevisionPort;
        this.organizationReadPort = organizationReadPort;
        this.organizationRepository = organizationRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    @PreAuthorize("hasAuthority('organizations:delete')")
    @PostMapping("/organizations/{id}/delete")
    public ApiResponse<Response> handle(@PathVariable String id) {
        Instant now = clockProvider.now();
        long currentRevision = accessRevisionPort.lockRevision();
        boolean referenced = organizationReadPort.isOrganizationReferenced(id);

        return OrganizationDecider.delete(id, organizationRepository.findAll(currentRevision), referenced, now)
                .fold(
                        event -> {
                            organizationRepository.deleteById(id);
                            long nextRevision = accessRevisionPort.bumpRevision();
                            eventPublisher.publishAll(List.of(event));
                            return ApiResponse.ok(new Response(id, nextRevision));
                        },
                        ApiResponse::fail
                );
    }
}
