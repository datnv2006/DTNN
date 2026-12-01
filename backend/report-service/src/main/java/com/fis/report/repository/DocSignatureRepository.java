package com.fis.report.repository;

import com.fis.data.repository.BaseRepository;
import com.fis.report.entity.DocSignature;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface DocSignatureRepository extends BaseRepository<DocSignature, Long> {

    List<DocSignature> findByOwnerTableAndOwnerIdOrderBySignOrderAsc(String ownerTable, Long ownerId);

    void deleteByOwnerTableAndOwnerId(String ownerTable, Long ownerId);
}
