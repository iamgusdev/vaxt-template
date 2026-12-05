package com.valcub.modules.role.subscribers;

import com.valcub.modules.role.repository.RoleMapper;
import com.valcub.shared.events.UserDeletedIntegrationEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cleans up group memberships and member-level data scopes when a user is deleted.
 */
@Component
public class UserDeletedRoleCleanupListener {

    private final RoleMapper roleMapper;

    public UserDeletedRoleCleanupListener(RoleMapper roleMapper) {
        this.roleMapper = roleMapper;
    }

    @EventListener
    @Transactional
    public void onUserDeleted(UserDeletedIntegrationEvent event) {
        roleMapper.deleteMemberScopesByUserId(event.userId());
        roleMapper.deleteGroupMembersByUserId(event.userId());
    }
}
