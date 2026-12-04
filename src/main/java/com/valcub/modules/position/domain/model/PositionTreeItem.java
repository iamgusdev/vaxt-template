package com.valcub.modules.position.domain.model;

/**
 * Node payload for the organization-position navigation tree.
 */
public record PositionTreeItem(String id, String name, boolean position) {
}
