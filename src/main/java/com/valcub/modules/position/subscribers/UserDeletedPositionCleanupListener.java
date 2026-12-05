package com.valcub.modules.position.subscribers;

import com.valcub.modules.position.repository.PositionMapper;
import com.valcub.shared.events.UserDeletedIntegrationEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cleans up position group memberships when a user is deleted.
 */
@Component
public class UserDeletedPositionCleanupListener {

    private final PositionMapper positionMapper;

    public UserDeletedPositionCleanupListener(PositionMapper positionMapper) {
        this.positionMapper = positionMapper;
    }

    @EventListener
    @Transactional
    public void onUserDeleted(UserDeletedIntegrationEvent event) {
        positionMapper.deleteGroupMembersByUserId(event.userId());
    }
}
