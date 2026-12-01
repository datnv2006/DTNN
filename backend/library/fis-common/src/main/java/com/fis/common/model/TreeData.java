package com.fis.common.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Transient;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * @author Phuc Vu Minh
 * @since 04/09/2025
 */
@Getter
@Setter
@MappedSuperclass
@JsonInclude(JsonInclude.Include.NON_EMPTY)
@JsonIgnoreProperties({"nodeId", "parentNodeId", "childrenTyped"})
public abstract class TreeData<I> {
    
    /**
     * 0-based level (root = 0).
     */
    @Transient
    private Integer level = 0;
    
    /**
     * Children list.
     */
    @Transient
    private List<TreeData<I>> children;
    
    /**
     * Unique identifier of this node.
     */
    public abstract I getNodeId();
    
    /**
     * Parent identifier of this node (null if root).
     */
    public abstract I getParentNodeId();
    
    /**
     * Is a root node (no parent).
     */
    public boolean isRoot() {
        return getParentNodeId() == null;
    }
    
    /**
     * Has at least one child.
     */
    public boolean hasChildren() {
        return children != null && !children.isEmpty();
    }
    
    /**
     * Replace children defensively (never keep external list reference).
     */
    public void setChildren(List<? extends TreeData<I>> children) {
        if (children == null || children.isEmpty()) {
            this.children = new ArrayList<>();
            return;
        }
        this.children = new ArrayList<>(children);
    }
    
    /**
     * Typed view of children.
     */
    @SuppressWarnings("unchecked")
    public <T extends TreeData<I>> List<T> getChildrenTyped() {
        if (children == null || children.isEmpty()) {
            return Collections.emptyList();
        }
        return (List<T>) children;
    }
}
