package com.fis.inventory.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.inventory.dto.StockMovementDto;
import com.fis.inventory.dto.StockMovementDocumentDto;
import com.fis.inventory.model.request.StockMovementFilterRequest;
import java.util.List;

public interface StockMovementLookupService {
    PageableResponse<StockMovementDto> search(SearchRequest<StockMovementFilterRequest> request);
    List<StockMovementDocumentDto> documents(Long id);
    byte[] export(SearchRequest<StockMovementFilterRequest> request);
    byte[] exportDocuments(Long id);
}
