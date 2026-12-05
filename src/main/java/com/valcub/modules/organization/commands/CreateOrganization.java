package com.valcub.modules.organization.commands;

import com.valcub.modules.organization.domain.rule.OrganizationDecider;
import com.valcub.modules.organization.domain.rule.OrganizationDecider.OrganizationDraft;
import com.valcub.modules.organization.repository.OrganizationRepository;
import com.valcub.shared.kernel.ActorId;
import com.valcub.shared.port.AccessRevisionPort;
import com.valcub.vaxt.model.ApiResponse;
import com.valcub.vaxt.model.CurrentUser;
import com.valcub.vaxt.model.RequestContext;
import com.valcub.vaxt.port.ClockProvider;
import com.valcub.vaxt.port.EventPublisher;
import com.valcub.vaxt.port.IdGenerator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Vertical slice for creating an organization ({@code POST /organizations}).
 */
@RestController
public class CreateOrganization {

    public record Request(
            @NotBlank @Size(max = 64) String parentId,
            @NotBlank @Size(max = 100) String name,
            Boolean enabled
    ) {
    }

    public record Response(String id, int level, long revision) {
    }

    private final IdGenerator idGenerator;
    private final ClockProvider clockProvider;
    private final AccessRevisionPort accessRevisionPort;
    private final OrganizationRepository organizationRepository;
    private final EventPublisher eventPublisher;

    public CreateOrganization(
            IdGenerator idGenerator,
            ClockProvider clockProvider,
            AccessRevisionPort accessRevisionPort,
            OrganizationRepository organizationRepository,
            EventPublisher eventPublisher
    ) {
        this.idGenerator = idGenerator;
        this.clockProvider = clockProvider;
        this.accessRevisionPort = accessRevisionPort;
        this.organizationRepository = organizationRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    @PreAuthorize("hasAuthority('organizations:create')")
    @PostMapping("/organizations")
    public ApiResponse<Response> handle(
            @Valid @RequestBody Request request,
            CurrentUser user,
            RequestContext ctx
    ) {
        String id = String.valueOf(idGenerator.nextId());
        Instant now = clockProvider.now();
        long currentRevision = accessRevisionPort.lockRevision();

        OrganizationDraft draft = new OrganizationDraft(request.parentId(), request.name(), request.enabled());

        return OrganizationDecider.create(
                        id,
                        organizationRepository.findAll(currentRevision),
                        draft,
                        currentRevision + 1L,
                        now
                )
                .fold(
                        outcome -> {
                            organizationRepository.insert(
                                    outcome.newState().node(),
                                    outcome.newState().cascadedLevelUpdates(),
                                    ActorId.resolve(user),
                                    now,
                                    ctx.clientIp()
                            );
                            long nextRevision = accessRevisionPort.bumpRevision();
                            eventPublisher.publishAll(outcome.events());
                            return ApiResponse.ok(new Response(
                                    outcome.newState().node().id(),
                                    outcome.newState().node().level(),
                                    nextRevision
                            ));
                        },
                        ApiResponse::fail
                );
    }
}
