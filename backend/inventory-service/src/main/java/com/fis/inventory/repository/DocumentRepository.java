package com.fis.inventory.repository;

import com.fis.inventory.entity.Document;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DocumentRepository extends BaseRepository<Document, Long> {
}
