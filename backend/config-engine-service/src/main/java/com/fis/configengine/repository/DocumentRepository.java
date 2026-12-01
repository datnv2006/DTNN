package com.fis.configengine.repository;

import com.fis.configengine.entity.Document;
import com.fis.data.repository.BaseRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DocumentRepository extends BaseRepository<Document, Long> {
}
