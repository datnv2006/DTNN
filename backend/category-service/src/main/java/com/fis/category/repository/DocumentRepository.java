package com.fis.category.repository;

import com.fis.category.entity.Document;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DocumentRepository extends BaseRepository<Document, Long> {
}
