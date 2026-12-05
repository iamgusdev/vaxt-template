package com.valcub.modules.organization.commands;

import com.valcub.modules.organization.domain.error.OrganizationError;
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
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Vertical slice for updating an organization ({@code POST /organizations/{id}?revision=...}).
 */
@RestController
public class UpdateOrganization {

    public record Request(
            @NotBlank @Size(max = 64) String parentId,
            @NotBlank @Size(max = 100) String name,
            Boolean enabled
    ) {
    }

    public record Response(String id, int level, long revision) {
    }

    private final ClockProvider clockProvider;
    private final AccessRevisionPort accessRevisionPort;
    private final OrganizationRepository organizationRepository;
    private final EventPublisher eventPublisher;

    public UpdateOrganization(
            ClockProvider clockProvider,
            AccessRevisionPort accessRevisionPort,
            OrganizationRepository organizationRepository,
            EventPublisher eventPublisher
    ) {
        this.clockProvider = clockProvider;
        this.accessRevisionPort = accessRevisionPort;
        this.organizationRepository = organizationRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    @PreAuthorize("hasAuthority('organizations:update')")
    @PostMapping("/organizations/{id}")
    public ApiResponse<Response> handle(
            @PathVariable String id,
            @RequestParam long revision,
            @Valid @RequestBody Request request,
            CurrentUser user,
            RequestContext ctx
    ) {
        Instant now = clockProvider.now();
        long currentRevision = accessRevisionPort.lockRevision();
        OrganizationDraft draft = new OrganizationDraft(request.parentId(), request.name(), request.enabled());

        return OrganizationDecider.update(
                        id,
                        organizationRepository.findAll(currentRevision),
                        draft,
                        revision + 1L,
                        now
                )
                .fold(
                        outcome -> {
                            if (!accessRevisionPort.verifyAndBumpRevision(revision)) {
                                return ApiResponse.fail(OrganizationError.REVISION_CONFLICT);
                            }
                            organizationRepository.update(
                                    outcome.newState().node(),
                                    outcome.newState().cascadedLevelUpdates(),
                                    ActorId.resolve(user),
                                    now,
                                    ctx.clientIp()
                            );
                            eventPublisher.publishAll(outcome.events());
                            return ApiResponse.ok(new Response(
                                    outcome.newState().node().id(),
                                    outcome.newState().node().level(),
                                    revision + 1L
                            ));
                        },
                        ApiResponse::fail
                );
    }
}
