package com.fis.data.repository.impl;

import com.fis.data.repository.BaseRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaDelete;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.metamodel.SingularAttribute;
import org.springframework.data.jpa.repository.support.JpaEntityInformation;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;
import org.springframework.transaction.annotation.Transactional;

import java.io.Serializable;
import java.util.*;

/**
 * @author Phuc Vu Minh
 * @since 14/08/2025
 */
public class BaseRepositoryImpl<T, I extends Serializable> extends SimpleJpaRepository<T, I> implements BaseRepository<T, I> {
    
    private static final String HIBERNATE_BATCH_SIZE_KEY = "hibernate.jdbc.batch_size";
    private static final int DEFAULT_BATCH_SIZE = 100;
    private static final int MAX_IN_CLAUSE = 900;
    
    private final EntityManager entityManager;
    private final int batchSize;
    
    private final JpaEntityInformation<T, ?> entityInfo;
    private final Class<T> domainClass;
    private final Class<I> idType;
    private final String idAttrName;
    
    public BaseRepositoryImpl(JpaEntityInformation<T, ?> entityInformation, EntityManager entityManager) {
        super(entityInformation, entityManager);
        
        this.entityManager = entityManager;
        this.entityInfo = entityInformation;
        this.domainClass = entityInformation.getJavaType();
        
        @SuppressWarnings("unchecked")
        Class<I> idT = (Class<I>) entityInformation.getIdType();
        
        this.idType = idT;
        SingularAttribute<? super T, ?> idAttr = entityManager.getMetamodel().entity(domainClass).getId(idType);
        this.idAttrName = idAttr.getName();
        
        this.batchSize = resolveBatchSize(entityManager);
    }
    
    @Override
    @Transactional
    public <S extends T> List<S> insertBatch(Iterable<S> entities) {
        List<S> result = preSizedList(entities);
        
        int i = 0;
        for (S e : entities) {
            entityManager.persist(e);
            result.add(e);
            i++;
            if (i % batchSize == 0) {
                flushAndClear();
            }
        }
        if (i % batchSize != 0) {
            flushAndClear();
        }
        return result;
    }
    
    @Override
    @Transactional
    public <S extends T> List<S> updateBatch(Iterable<S> entities) {
        List<S> result = preSizedList(entities);
        
        int i = 0;
        for (S e : entities) {
            final S managed;
            if (entityManager.contains(e)) {
                // Already managed: no need to merge; JPA will flush changes
                managed = e;
            } else {
                // Detached (or transient): merge to produce a managed copy
                managed = entityManager.merge(e);
            }
            result.add(managed);
            
            if (++i % batchSize == 0) {
                flushAndClear();
            }
        }
        if (i % batchSize != 0) {
            flushAndClear();
        }
        return result;
    }
    
    @Override
    public <S extends T> List<S> insertOrUpdateBatch(Iterable<S> entities) {
        List<S> result = preSizedList(entities);
        
        int i = 0;
        for (S e : entities) {
            final S out;
            if (entityInfo.isNew(e)) {
                entityManager.persist(e);
                out = e;
            } else {
                out = entityManager.contains(e) ? e : entityManager.merge(e);
            }
            result.add(out);
            
            if (++i % batchSize == 0) {
                flushAndClear();
            }
        }
        if (i % batchSize != 0) {
            flushAndClear();
        }
        return result;
    }
    
    @Override
    @Transactional
    public int deleteBatchByIds(Iterable<I> ids) {
        List<I> all = toList(ids);
        if (all.isEmpty()) {
            return 0;
        }
        
        int total = 0;
        for (List<I> chunk : partitions(all, MAX_IN_CLAUSE)) {
            CriteriaBuilder cb = entityManager.getCriteriaBuilder();
            CriteriaDelete<T> cd = cb.createCriteriaDelete(domainClass);
            Root<T> root = cd.from(domainClass);
            cd.where(root.get(idAttrName).in(chunk));
            total += entityManager.createQuery(cd).executeUpdate();
            entityManager.clear();
        }
        return total;
    }
    
    @Override
    public Set<I> findExistingIds(Iterable<I> ids) {
        List<I> all = toList(ids);
        if (all.isEmpty()) {
            return Collections.emptySet();
        }
        
        Set<I> result = HashSet.newHashSet(all.size());
        for (List<I> chunk : partitions(all, MAX_IN_CLAUSE)) {
            CriteriaBuilder cb = entityManager.getCriteriaBuilder();
            CriteriaQuery<I> cq = cb.createQuery(idType);
            Root<T> root = cq.from(domainClass);
            cq.select(root.get(idAttrName)).where(root.get(idAttrName).in(chunk));
            result.addAll(entityManager.createQuery(cq).getResultList());
        }
        return result;
    }
    
    @Override
    @Transactional(readOnly = true)
    public List<T> findAllByIds(Iterable<I> ids) {
        // De-duplicate to minimize IN size
        LinkedHashSet<I> unique = new LinkedHashSet<>();
        for (I id : ids) {
            if (id != null) {
                unique.add(id);
            }
        }
        if (unique.isEmpty()) {
            return Collections.emptyList();
        }
        
        List<T> out = new ArrayList<>(unique.size());
        for (List<I> chunk : partitions(new ArrayList<>(unique), MAX_IN_CLAUSE)) {
            CriteriaBuilder cb = entityManager.getCriteriaBuilder();
            CriteriaQuery<T> cq = cb.createQuery(domainClass);
            Root<T> root = cq.from(domainClass);
            cq.select(root).where(root.get(idAttrName).in(chunk));
            out.addAll(entityManager.createQuery(cq).getResultList());
        }
        return out;
    }
    
    @Override
    @Transactional(readOnly = true)
    public List<T> findAllByIdsOrdered(Iterable<I> ids) {
        List<I> input = toList(ids);
        if (input.isEmpty()) {
            return Collections.emptyList();
        }
        
        // Query unique IDs once
        LinkedHashSet<I> unique = new LinkedHashSet<>();
        for (I id : input) {
            if (id != null) {
                unique.add(id);
            }
        }
        
        Map<I, T> byId = HashMap.newHashMap(unique.size());
        for (List<I> chunk : partitions(new ArrayList<>(unique), MAX_IN_CLAUSE)) {
            CriteriaBuilder cb = entityManager.getCriteriaBuilder();
            CriteriaQuery<T> cq = cb.createQuery(domainClass);
            Root<T> root = cq.from(domainClass);
            cq.select(root).where(root.get(idAttrName).in(chunk));
            for (T e : entityManager.createQuery(cq).getResultList()) {
                @SuppressWarnings("unchecked")
                I eid = (I) entityInfo.getId(e);
                byId.put(eid, e);
            }
        }
        
        // Rebuild result in the same order (skip missing IDs; keep duplicates)
        List<T> out = new ArrayList<>(input.size());
        for (I id : input) {
            T e = byId.get(id);
            if (e != null)
                out.add(e);
        }
        return out;
    }
    
    // region Private Methods
    
    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
    
    private static <E> List<E> toList(Iterable<E> it) {
        if (it instanceof List<? extends E> list) {
            return new ArrayList<>(list);
        }
        
        List<E> out = new ArrayList<>();
        for (E e : it) {
            out.add(e);
        }
        return out;
    }
    
    private static <E> List<List<E>> partitions(List<E> list, int size) {
        if (list.isEmpty()) {
            return List.of();
        }
        
        int n = (list.size() + size - 1) / size;
        List<List<E>> parts = new ArrayList<>(n);
        for (int i = 0; i < list.size(); i += size) {
            parts.add(list.subList(i, Math.min(i + size, list.size())));
        }
        return parts;
    }
    
    private static <S> List<S> preSizedList(Iterable<S> entities) {
        return (entities instanceof Collection<?> c) ? new ArrayList<>(c.size()) : new ArrayList<>();
    }
    
    private static int resolveBatchSize(EntityManager em) {
        try {
            Object v = em.getEntityManagerFactory().getProperties().get(HIBERNATE_BATCH_SIZE_KEY);
            String s = (v == null) ? "" : v.toString().trim();
            return s.isEmpty() ? DEFAULT_BATCH_SIZE : Integer.parseInt(s);
        } catch (Exception e) {
            return DEFAULT_BATCH_SIZE;
        }
    }
    
    // endregion
}
