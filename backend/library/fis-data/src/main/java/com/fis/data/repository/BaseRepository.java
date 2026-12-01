package com.fis.data.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.NoRepositoryBean;

import java.io.Serializable;
import java.util.List;
import java.util.Set;

/**
 * @author Phuc Vu Minh
 * @since 13/08/2025
 */
@NoRepositoryBean
public interface BaseRepository<T, I extends Serializable> extends JpaRepository<T, I>, JpaSpecificationExecutor<T> {
    
    /**
     * Persists a batch of entities with periodic flush and clear based on {@code batchSize}.
     *
     * @param <S>      entity type
     * @param entities entities to persist
     * @return list of persisted entities
     */
    <S extends T> List<S> insertBatch(Iterable<S> entities);
    
    /**
     * Persists a batch of entities with periodic flush and clear based on {@code batchSize}.
     *
     * @param <S>      entity type
     * @param entities entities to persist
     * @return list of persisted entities
     */
    <S extends T> List<S> updateBatch(Iterable<S> entities);
    
    /**
     * Persists or updates a batch of entities with periodic flush and clear based on {@code batchSize}.
     *
     * @param <S>      entity type
     * @param entities entities to persist or update
     * @return list of persisted or updated entities
     */
    <S extends T> List<S> insertOrUpdateBatch(Iterable<S> entities);
    
    /**
     * Deletes entities in batches based on their identifiers.
     *
     * @param ids identifiers of entities to delete
     * @return number of entities deleted
     */
    int deleteBatchByIds(Iterable<I> ids);
    
    /**
     * Finds and returns the subset of provided identifiers that exist in the database.
     *
     * @param ids identifiers to check for existence
     * @return set of identifiers that are present in the database
     */
    Set<I> findExistingIds(Iterable<I> ids);
    
    /**
     * Fetch entities by IDs using chunked IN queries. Order is not guaranteed.
     *
     * @param ids ids to fetch (duplicates are ignored)
     * @return entities whose IDs exist
     */
    List<T> findAllByIds(Iterable<I> ids);
    
    /**
     * Fetch entities by IDs and preserve the input order (duplicates preserved).
     * Missing IDs are skipped.
     *
     * @param ids ids to fetch (order may contain duplicates)
     * @return entities aligned with the input id order (missing ids omitted)
     */
    List<T> findAllByIdsOrdered(Iterable<I> ids);
}
