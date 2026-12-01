package com.fis.data.service.impl;

import com.fis.data.repository.BaseRepository;
import com.fis.data.service.BaseService;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.transaction.annotation.Transactional;

import java.io.Serializable;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * @author Phuc Vu Minh
 * @since 14/08/2025
 */
@Transactional(readOnly = true)
public class BaseServiceImpl<T, I extends Serializable, R extends BaseRepository<T, I>> implements BaseService<T, I> {
    
    // region Wiring & Dependencies
    protected R repo;
    
    @Autowired
    void setRepository(R repository) {
        this.repo = repository;
    }
    
    // endregion
    
    // region Basic Reads
    
    @Override
    public Optional<T> findById(I id) {
        return repo.findById(id);
    }
    
    /**
     * Get the entity or throw {@link EntityNotFoundException}.
     *
     * @param id entity identifier
     * @return entity found
     */
    protected T getOrThrow(I id) {
        return findById(id).orElseThrow(() -> new EntityNotFoundException("Entity not found: " + id));
    }
    
    @Override
    public List<T> findAll() {
        return repo.findAll();
    }
    
    // endregion
    
    // region Reads by IDs
    
    @Override
    public List<T> findAllByIds(Iterable<I> ids) {
        return repo.findAllByIds(ids);
    }
    
    @Override
    public List<T> findAllByIdsOrdered(Iterable<I> ids) {
        return repo.findAllByIdsOrdered(ids);
    }
    
    // endregion
    
    // region Specification-based Reads
    
    @Override
    public List<T> findAll(Specification<T> spec) {
        // Null spec means "no predicate" per Spring Data semantics.
        return repo.findAll(spec);
    }
    
    @Override
    public Page<T> findAll(Specification<T> spec, Pageable pageable) {
        return repo.findAll(spec, pageable);
    }
    
    // endregion
    
    // region Count & Existence
    
    @Override
    public long count() {
        return repo.count();
    }
    
    @Override
    public long count(Specification<T> spec) {
        return repo.count(spec);
    }
    
    @Override
    public Set<I> findExistingIds(Iterable<I> ids) {
        return repo.findExistingIds(ids);
    }
    
    // endregion
    
    // region Save
    
    @Override
    @Transactional
    public <S extends T> S save(S entity) {
        return repo.save(entity);
    }
    
    @Override
    @Transactional
    public <S extends T> List<S> saveAll(Iterable<S> entities) {
        return repo.saveAll(entities);
    }
    
    // endregion
    
    // region Batch Persistence
    
    @Override
    @Transactional
    public <S extends T> List<S> insertBatch(Iterable<S> entities) {
        return repo.insertBatch(entities);
    }
    
    @Override
    @Transactional
    public <S extends T> List<S> updateBatch(Iterable<S> entities) {
        return repo.updateBatch(entities);
    }
    
    @Override
    @Transactional
    public <S extends T> List<S> insertOrUpdateBatch(Iterable<S> entities) {
        return repo.insertOrUpdateBatch(entities);
    }
    
    // endregion
    
    // region Delete
    
    @Override
    @Transactional
    public void deleteById(I id) {
        repo.deleteById(id);
    }
    
    @Override
    @Transactional
    public int deleteBatchByIds(Iterable<I> ids) {
        return repo.deleteBatchByIds(ids);
    }
    
    // endregion
}
