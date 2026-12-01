package com.fis.data.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.io.Serializable;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * @author Phuc Vu Minh
 * @since 14/08/2025
 */
public interface BaseService<T, I extends Serializable> {
    
    // region Basic Reads
    
    /**
     * Retrieve an entity by its id.
     *
     * @param id identifier of the entity
     * @return optional containing the entity if found, otherwise empty
     */
    Optional<T> findById(I id);
    
    /**
     * Retrieve all entities.
     *
     * @return list of all entities
     */
    List<T> findAll();
    
    // endregion
    
    // region Reads by IDs
    
    /**
     * Retrieve entities by given IDs. Order is not guaranteed.
     *
     * @param ids identifiers of entities to retrieve
     * @return list of entities whose IDs exist
     */
    List<T> findAllByIds(Iterable<I> ids);
    
    /**
     * Retrieve entities by given IDs while preserving the order of input.
     * Duplicates are preserved and missing IDs are skipped.
     *
     * @param ids identifiers of entities to retrieve
     * @return list of entities aligned with the input ID order
     */
    List<T> findAllByIdsOrdered(Iterable<I> ids);
    
    // endregion
    
    // region Specification-based Reads
    
    /**
     * Retrieve all entities that match the given specification (no pagination).
     * If {@code spec} is {@code null}, all entities are returned.
     *
     * @param spec JPA specification used for filtering (nullable)
     * @return list of matching entities
     */
    List<T> findAll(Specification<T> spec);
    
    /**
     * Retrieve entities matching the given specification with pagination.
     *
     * @param spec     JPA specification for filtering
     * @param pageable pagination and sorting information
     * @return paginated list of entities
     */
    Page<T> findAll(Specification<T> spec, Pageable pageable);
    
    // endregion
    
    // region Count & Existence
    
    /**
     * Count the total number of entities.
     *
     * @return total number of entities
     */
    long count();
    
    /**
     * Count the number of entities matching the given specification.
     *
     * @param spec JPA specification for filtering
     * @return number of matching entities
     */
    long count(Specification<T> spec);
    
    /**
     * Find and return the subset of provided identifiers that exist in the database.
     *
     * @param ids identifiers to check for existence
     * @return set of identifiers present in the database
     */
    Set<I> findExistingIds(Iterable<I> ids);
    
    // endregion
    
    // region Save
    
    /**
     * Save a single entity.
     *
     * @param entity entity to save
     * @param <S>    entity type
     * @return saved entity
     */
    <S extends T> S save(S entity);
    
    /**
     * Save multiple entities in one operation.
     *
     * @param entities entities to save
     * @param <S>      entity type
     * @return list of saved entities
     */
    <S extends T> List<S> saveAll(Iterable<S> entities);
    
    // endregion
    
    // region Batch Persistence
    
    /**
     * Insert a batch of entities with periodic flush and clear based on {@code batchSize}.
     *
     * @param entities entities to insert
     * @param <S>      entity type
     * @return list of inserted entities
     */
    <S extends T> List<S> insertBatch(Iterable<S> entities);
    
    /**
     * Update a batch of entities with periodic flush and clear based on {@code batchSize}.
     *
     * @param entities entities to update
     * @param <S>      entity type
     * @return list of updated entities
     */
    <S extends T> List<S> updateBatch(Iterable<S> entities);
    
    /**
     * Insert or update a batch of entities with periodic flush and clear based on {@code batchSize}.
     *
     * @param entities entities to insert or update
     * @param <S>      entity type
     * @return list of persisted or updated entities
     */
    <S extends T> List<S> insertOrUpdateBatch(Iterable<S> entities);
    
    // endregion
    
    // region Delete
    
    /**
     * Delete an entity by its identifier.
     *
     * @param id identifier of the entity to delete
     */
    void deleteById(I id);
    
    /**
     * Delete entities in batches based on their identifiers.
     *
     * @param ids identifiers of entities to delete
     * @return number of entities deleted
     */
    int deleteBatchByIds(Iterable<I> ids);
    
    // endregion
}
