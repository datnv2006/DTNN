package com.fis.category.service.impl;

import com.business.common.entity.ApDomain;
import com.business.common.repository.ApDomainRepository;
import com.fis.category.constants.AppConstants;
import com.fis.category.dto.GoodsCategoryTreeDto;
import com.fis.category.dto.GoodsChildDto;
import com.fis.category.repository.GoodsCategoryRepository;
import com.fis.category.dto.GoodsDto;
import com.fis.category.dto.GoodsImportResultDto;
import com.fis.category.dto.GoodsTreeNode;
import com.fis.category.entity.*;
import com.fis.common.constants.ZoneIdConstants;
import com.fis.category.model.mapper.GoodsMapper;
import com.fis.category.model.request.GoodsAttrAssignPayload;
import com.fis.category.model.request.GoodsFilterRequest;
import com.fis.category.model.request.GoodsWithAttrRequest;
import com.fis.category.model.response.GoodsAttributeAssignResponse;
import com.fis.category.model.response.GoodsWithAttrResponse;
import com.fis.category.model.response.RegulationTypeAttachmentRes;
import com.fis.category.repository.*;
import com.fis.category.service.GoodsService;
import com.fis.category.specification.GoodsSpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.data.util.JpaOrderUtils;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.multipart.MultipartFile;
import com.fis.category.service.GoodsAttachmentService;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Nghiệp vụ Danh mục hàng hóa (GOODS).
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class GoodsServiceImpl extends BaseServiceImpl<Goods, Long, GoodsRepository> implements GoodsService {

    // Khai báo các hằng số chuẩn định danh cho Hàng hóa (GOODS)
    private static final String OBJECT_TYPE = "GOODS";
    private static final String GOODS_NOT_FOUND_MESSAGE = "goods.message.notFound";
    private static final String GOODS_HAS_CHILDREN_MESSAGE = "goods.message.validation.hasChildren";
    private static final String GOODS_DUPLICATE_MESSAGE = "goods.message.validation.duplicate";
    private static final String RICE_GOODS_CATEGORY_CODE = "LT";
    private static final String LEGACY_STORAGE_DURATION_ATTRIBUTE_CODE = "TT-THLK";
    private static final Pattern GOODS_CODE_PATTERN = Pattern.compile("^[A-Z0-9/_-]+$");
    private static final int MAX_NAME_LENGTH = 255;
    private static final int MAX_SYMBOL_LENGTH = 50;
    private static final int MAX_UOM_LENGTH = 30;
    private static final int MAX_MANAGING_LEVEL_LENGTH = 20;
    private static final int MAX_INSURANCE_GROUP_LENGTH = 20;
    private static final int MAX_SCOPE_LENGTH = 20;
    private static final String GOODS_CODE_HEADER = "Mã hàng hóa";
    private static final String PARENT_GOODS_CODE_HEADER = "Mã hàng cha";
    private static final String GOODS_NAME_HEADER = "Tên hàng hóa";
    private static final String SORT_ORDER_HEADER = "Thứ tự";
    private static final String SCOPE_HEADER = "Phạm vi";
    private static final String GOODS_CATEGORY_NAME_HEADER = "Phân loại hàng";
    private static final String UOM_HEADER = "Đơn vị tính";
    /** Danh mục ĐVT dùng chung: GOODS.UOM lưu MÃ của AP_DOMAIN TYPE=UNIT, hiển thị/in bằng NAME. */
    private static final String UNIT_DOMAIN_TYPE = "UNIT";
    private static final String DESCRIPTION_HEADER = "Mô tả chi tiết";
    private static final String REGULATION_TYPE_HEADER = "Quy chuẩn, tiêu chuẩn";
    private static final String STORAGE_DURATION_HEADER = "Thời gian lưu kho (tháng)";
    private static final String PRESERVATION_METHOD_HEADER = "Phương pháp bảo quản";
    private static final String MANAGE_SERIAL_HEADER = "Quản lý theo số serial";
    private static final String INSURANCE_GROUP_HEADER = "Nhóm bảo hiểm";
    private static final String ACTIVE_STATUS_HEADER = "Hoạt động";
    private static final String GOODS_STATUS_HEADER = "Trạng thái";
    private static final String ACTIVE_STATUS_LABEL = "Hoạt động";
    private static final String INACTIVE_STATUS_LABEL = "Hết hiệu lực";
    private static final String IMPORT_ROW_PREFIX = "Dòng ";
    private static final String LEGACY_CATEGORY_CODE_HEADER = "Mã loại hàng hóa";
    private static final String LEGACY_PARENT_GOODS_CODE_HEADER = "Mã hàng hóa cha";
    private static final String LEGACY_SORT_ORDER_HEADER = "Thứ tự sắp xếp";
    private static final String LEGACY_SYMBOL_HEADER = "Ký hiệu";
    private static final String LEGACY_MANAGING_LEVEL_HEADER = "Cấp quản lý";
    private static final String LEGACY_STORAGE_DURATION_HEADER = "Thời hạn lưu kho";
    private static final String LEGACY_RICE_TYPE_HEADER = "Loại hạt";
    private static final String LEGACY_BROKEN_RATE_HEADER = "Tỉ lệ tấm";
    private static final String LEGACY_BROKEN_RATE_ALT_HEADER = "Tỷ lệ tấm";
    private static final String LEGACY_PRESERVATION_METHOD_HEADER = "Phương thức bảo quản";
    private static final String LEGACY_MANAGE_SERIAL_HEADER = "Quản lý serial";
    private final GoodsAttachmentService goodsAttachmentService;
    private final GoodsCategoryRepository goodsCategoryRepository;
    private final MessageHelper messageHelper;
    private final GoodsMapper goodsMapper;
    private final GoodsAttributeAssignRepository goodsAttributeAssignRepository;
    private final GoodsCategoryMinistryRepository goodsCategoryMinistryRepository;
    private final ApDomainRepository apDomainRepository;
    private final DocumentLinkRepository documentLinkRepository;
    private final DocumentRepository documentRepository;
    private final RegulationTypeRepository regulationTypeRepository;
    private final GoodsAttributeRepository goodsAttributeRepository;
    private final ObjectProvider<GoodsService> selfProvider;

    private static final String[] EXCEL_HEADERS = {
            GOODS_CODE_HEADER,
            PARENT_GOODS_CODE_HEADER,
            GOODS_NAME_HEADER,
            SORT_ORDER_HEADER,
            SCOPE_HEADER,
            GOODS_CATEGORY_NAME_HEADER,
            UOM_HEADER,
            DESCRIPTION_HEADER,
            REGULATION_TYPE_HEADER,
            STORAGE_DURATION_HEADER,
            PRESERVATION_METHOD_HEADER,
            MANAGE_SERIAL_HEADER,
            INSURANCE_GROUP_HEADER,
            ACTIVE_STATUS_HEADER,
            GOODS_STATUS_HEADER
    };

    private void uploadFiles(Long objectId, GoodsWithAttrRequest request, List<MultipartFile> files) {
        List<MultipartFile> uploadedFiles = files == null ? List.of() : files;

        List<GoodsWithAttrRequest.GoodsAttachmentPayload> metadata = request.getAttachments() == null
                ? List.of()
                : request.getAttachments();

        if (request.getId() != null) {
            Set<Long> retainedLinkIds = metadata.stream()
                .map(GoodsWithAttrRequest.GoodsAttachmentPayload::getLinkId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

            documentLinkRepository.findByObjectTypeAndObjectId(OBJECT_TYPE, objectId).stream()
                .filter(link -> !retainedLinkIds.contains(link.getLinkId()))
                .forEach(link -> goodsAttachmentService.deleteAttachment(link.getLinkId()));
        }

        int newFileIndex = 0;
        for (GoodsWithAttrRequest.GoodsAttachmentPayload attachment : metadata) {
            if (attachment.getDocumentId() != null) {
                documentRepository.findById(attachment.getDocumentId()).ifPresent(document -> {
                    document.setDescription(attachment.getContent());
                    documentRepository.save(document);
                });
            } else if (newFileIndex < uploadedFiles.size()) {
                goodsAttachmentService.uploadAttachments(
                        objectId,
                        attachment.getContent(),
                        List.of(uploadedFiles.get(newFileIndex++))
                );
            }
        }

        while (newFileIndex < uploadedFiles.size()) {
            goodsAttachmentService.uploadAttachments(objectId, null, List.of(uploadedFiles.get(newFileIndex++)));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<GoodsCategoryTreeDto> getTree() {
        log.info("Bắt đầu lấy cây hàng hóa kèm thông tin Bộ/ngành");
        List<GoodsCategory> categories = goodsCategoryRepository.findAll(Sort.by(Sort.Direction.ASC, "id"));
        List<Goods> allGoods = repo.findAllByOrderBySortOrderAscGoodsIdAsc();
        Map<Long, Goods> goodsById = allGoods.stream()
                .filter(goods -> goods.getGoodsId() != null)
                .collect(Collectors.toMap(Goods::getGoodsId, Function.identity(), (first, second) -> first));
        Map<Long, GoodsTreeNode> nodeById = allGoods.stream()
                .filter(goods -> goods.getGoodsId() != null)
                .collect(Collectors.toMap(
                        Goods::getGoodsId,
                        this::toTreeNode,
                        (first, second) -> first
                ));
        for (Goods goods : allGoods) {
            if (goods.getParentId() == null) {
                continue;
            }
            Goods parent = goodsById.get(goods.getParentId());
            if (parent == null
                    || !Objects.equals(parent.getGoodsCategoryId(), goods.getGoodsCategoryId())) {
                log.warn("Bỏ qua hàng hóa có quan hệ cha không hợp lệ trên cây: goodsId={}, parentId={}",
                        goods.getGoodsId(), goods.getParentId());
                continue;
            }
            GoodsTreeNode parentNode = nodeById.get(goods.getParentId());
            GoodsTreeNode childNode = nodeById.get(goods.getGoodsId());
            if (parentNode != null && childNode != null) {
                parentNode.getChildren().add(childNode);
            }
        }
        Map<Long, List<GoodsTreeNode>> goodsByCategoryMap = allGoods.stream()
                .filter(goods -> goods.getParentId() == null && goods.getGoodsCategoryId() != null)
                .collect(Collectors.groupingBy(
                        Goods::getGoodsCategoryId,
                        Collectors.mapping(goods -> nodeById.get(goods.getGoodsId()), Collectors.toList())
                ));
        // 2. Lấy toàn bộ Bộ/ngành liên kết của các Loại hàng hóa
        List<Long> categoryIds = categories.stream().map(GoodsCategory::getId).toList();
        List<GoodsCategoryMinistry> allMinistries = goodsCategoryMinistryRepository.findByGoodsCategoryIdIn(categoryIds);
        Map<Long, List<String>> ministryCodesByCatMap = allMinistries.stream()
                .collect(Collectors.groupingBy(
                        GoodsCategoryMinistry::getGoodsCategoryId,
                        Collectors.mapping(GoodsCategoryMinistry::getMinistryCode, Collectors.toList())
                ));
        // 3. Map danh mục Bộ/ngành từ AP_DOMAIN (TYPE = 'MINISTRY') để lấy tên hiển thị
        Map<String, String> ministryNameMap = apDomainRepository.findByTypeActive("MINISTRY").stream()
                .collect(Collectors.toMap(
                        ApDomain::getCode,
                        ap -> ap.getCode() + " - " + ap.getName(),
                        (existing, replacement) -> existing
                ));
        // 4. Build danh sách GoodsCategoryTreeDto
        return categories.stream().map(cat -> {
            List<GoodsTreeNode> childGoods = goodsByCategoryMap.getOrDefault(cat.getId(), Collections.emptyList());
            List<String> minCodes = ministryCodesByCatMap.getOrDefault(cat.getId(), Collections.emptyList());
            // Tạo chuỗi tên hiển thị Bộ/ngành (VD: "BTC - Bộ Tài chính, BQP - Bộ Quốc phòng")
            String minNames = minCodes.stream()
                    .map(code -> ministryNameMap.getOrDefault(code, code))
                    .collect(Collectors.joining(", "));
            return GoodsCategoryTreeDto.builder()
                    .id(cat.getId())
                    .code(cat.getCategoryCode())
                    .name(cat.getGoodsClassName())
                    .description(cat.getDescription())
                    .ministryCode(!minCodes.isEmpty() ? String.join(",", minCodes) : null)
                    .ministryCodes(minCodes)
                    .ministryName(!minNames.isBlank() ? minNames : null)
                    .status(cat.getStatus())
                    .goodsList(childGoods)
                    .build();
        }).toList();
    }

    private GoodsTreeNode toTreeNode(Goods goods) {
        return GoodsTreeNode.builder()
                .id(goods.getGoodsId())
                .code(goods.getGoodsCode())
                .name(goods.getGoodsName())
                .manageSerial(goods.getManageSerial())
                .riceType(goods.getRiceType())
                .brokenRate(goods.getBrokenRate())
                .preservationMethod(goods.getPreservationMethod())
                .storageDuration(goods.getStorageDuration())
                .scope(goods.getScope())
                .sortOrder(goods.getSortOrder())
                .status(goods.getStatus())
                .parentId(goods.getParentId())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public GoodsWithAttrResponse getGoodsWithAttributeById(Long goodsId) {
        Goods goods = repo.findById(goodsId)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(GOODS_NOT_FOUND_MESSAGE)));
        GoodsWithAttrResponse response = goodsToRes(goods);
        // 1. Query danh sách tệp đính kèm từ bảng DOCUMENT_LINK (OBJECT_TYPE = "GOODS")
        List<RegulationTypeAttachmentRes> links = documentLinkRepository
                .findAttachmentsByObjectTypeAndObjectIds(OBJECT_TYPE, List.of(goodsId));
        // 2. Map dữ liệu tệp đính kèm vào response trả về cho Frontend
        if (links != null && !links.isEmpty()) {
            List<GoodsWithAttrResponse.GoodsAttachmentRes> attachments = links.stream()
                    .map(att -> GoodsWithAttrResponse.GoodsAttachmentRes.builder()
                            .linkId(att.getLinkId())
                            .documentId(att.getDocumentId())
                            .content(att.getContent())   // Trích yếu / Nội dung
                            .fileName(att.getFileName())  // Tên file đính kèm
                            .fileUrl("/api/category/api/goods/attachments/" + att.getDocumentId() + "/download")
                            .build())
                    .toList();
            response.setAttachments(attachments);
        }
        return response;
    }


    @Override
    @Transactional
    public GoodsWithAttrResponse createGoodsWithAttributes(GoodsWithAttrRequest request, List<MultipartFile> files) {
        if (request.getScope() == null) {
            request.setScope(AppConstants.GoodsScope.BO_NGANH);
        }
        if (request.getManageSerial() == null) {
            request.setManageSerial(0);
        }
        request.setAttributes(withoutLegacyStorageDurationAssignments(request.getAttributes()));
        validateGoods(request, true);
        validateNoDuplicateActiveAttributeAssignments(null, request.getAttributes());
        Goods goods = goodsMapper.payloadToEntity(request);
        goods.setGoodsId(null);
        goods.setParentId(request.getParentId());
        goods.setCreatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        goods.setCreatedBy(CoreUtils.getUsername());
        Goods savedGoods = repo.save(goods);
        if (request.getAttributes() != null && !request.getAttributes().isEmpty()) {
            Long goodsId = savedGoods.getGoodsId();
            List<GoodsAttributeAssign> attrEntities = new ArrayList<>();
            LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
            String currentUsername = CoreUtils.getUsername();
            for (var attrAssignPayload : request.getAttributes()) {
                GoodsAttributeAssign attr = new GoodsAttributeAssign();
                attr.setAssignId(null);
                attr.setGoodsId(goodsId);
                attr.setAttributeId(attrAssignPayload.getAttributeId());
                attr.setValueId(attrAssignPayload.getValueId());
                attr.setAttrValue(attrAssignPayload.getAttrValue());
                attr.setSortOrder(attrAssignPayload.getSortOrder());
                attr.setStatus(1);
                attr.setCreatedAt(now);
                attr.setCreatedBy(currentUsername);
                attr.setUpdatedAt(nextAssignmentUpdatedAt(goodsId, attr.getAttributeId(), 1, attrEntities));
                attr.setUpdatedBy(currentUsername);
                attrEntities.add(attr);
            }

            goodsAttributeAssignRepository.saveAll(attrEntities);
        }

        // 2. Gọi hàm uploadFiles lưu tệp đính kèm vào Storage & DOCUMENT_LINK
        uploadFiles(savedGoods.getGoodsId(), request, files);
        return selfProvider.getObject().getGoodsWithAttributeById(savedGoods.getGoodsId());
    }

    @Transactional
    public GoodsWithAttrResponse updateGoodsWithAttributes(GoodsWithAttrRequest request, List<MultipartFile> files) {

        if (request.getId() == null) {
            throw new ValidationException(messageHelper.getMessage("goods.message.validation.idRequired"));
        }

        Goods existing = repo.findById(request.getId())
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(GOODS_NOT_FOUND_MESSAGE)));

        request.setGoodsCategoryId(existing.getGoodsCategoryId());
        if (request.getManageSerial() == null) {
            request.setManageSerial(existing.getManageSerial() == null ? 0 : existing.getManageSerial());
        }
        request.setAttributes(withoutLegacyStorageDurationAssignments(request.getAttributes()));
        validateGoods(request, false);
        validateNoDuplicateActiveAttributeAssignments(existing.getGoodsId(), request.getAttributes());

        existing.setRegulationTypeId(request.getRegulationTypeId());

        existing.setGoodsCode(request.getCode());
        existing.setGoodsName(request.getName());
        existing.setParentId(request.getParentId());
        existing.setSymbol(request.getSymbol());
        existing.setUom(request.getUom());
        existing.setDescription(request.getDescription());
        existing.setManagingLevel(request.getManagingLevel());
        existing.setInsuranceGroup(request.getInsuranceGroup());
        existing.setScope(request.getScope());
        existing.setManageSerial(request.getManageSerial());
        existing.setRiceType(request.getRiceType());
        existing.setBrokenRate(request.getBrokenRate());
        existing.setPreservationMethod(request.getPreservationMethod());
        existing.setStorageDuration(request.getStorageDuration());
        existing.setSortOrder(request.getSortOrder());
        if (request.getStatus() != null) {
            existing.setStatus(request.getStatus());
        }
        existing.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        existing.setUpdatedBy(CoreUtils.getUsername());
        Goods savedGoods = repo.save(existing);
        Long goodsId = existing.getGoodsId();

        if (request.getAttributes() != null) {
            updateGoodsAttributeAssignments(goodsId, request.getAttributes());
        }

        // Lưu tệp đính kèm bổ sung
        uploadFiles(savedGoods.getGoodsId(), request, files);
        return selfProvider.getObject().getGoodsWithAttributeById(savedGoods.getGoodsId());
    }

    private void updateGoodsAttributeAssignments(Long goodsId, List<GoodsAttrAssignPayload> attributes) {
        List<GoodsAttributeAssign> allAssignments = goodsAttributeAssignRepository.findByGoodsId(goodsId);
        List<GoodsAttributeAssign> existingAttrs = allAssignments.stream()
                .filter(assign -> Integer.valueOf(1).equals(assign.getStatus()))
                .toList();
        Map<Long, GoodsAttributeAssign> existingByAssignIdMap = existingAttrs.stream()
                .collect(Collectors.toMap(GoodsAttributeAssign::getAssignId, Function.identity()));

        Set<Long> processedAssignIds = new HashSet<>();
        List<GoodsAttributeAssign> toSaveNew = new ArrayList<>();
        List<GoodsAttributeAssign> toUpdateOld = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        String currentUsername = CoreUtils.getUsername();

        for (GoodsAttrAssignPayload attrReq : attributes) {
            Long assignId = attrReq.getId();
            GoodsAttributeAssign existingAttr = assignId == null ? null : existingByAssignIdMap.get(assignId);
            if (existingAttr == null) {
                GoodsAttributeAssign newAttr = createAttributeAssignment(goodsId, attrReq, now, currentUsername,
                        allAssignments);
                toSaveNew.add(newAttr);
                allAssignments.add(newAttr);
                continue;
            }

            processedAssignIds.add(assignId);
            if (isAttributeAssignmentChanged(existingAttr, attrReq)) {
                existingAttr.setStatus(0);
                existingAttr.setUpdatedAt(nextAssignmentUpdatedAt(
                        goodsId, existingAttr.getAttributeId(), 0, allAssignments));
                existingAttr.setUpdatedBy(currentUsername);
                toUpdateOld.add(existingAttr);

                GoodsAttributeAssign newAttr = createAttributeAssignment(goodsId, attrReq, now, currentUsername,
                        allAssignments);
                toSaveNew.add(newAttr);
                allAssignments.add(newAttr);
            }
        }

        for (GoodsAttributeAssign existingAttr : existingAttrs) {
            if (!processedAssignIds.contains(existingAttr.getAssignId())) {
                existingAttr.setStatus(0);
                existingAttr.setUpdatedAt(nextAssignmentUpdatedAt(
                        goodsId, existingAttr.getAttributeId(), 0, allAssignments));
                existingAttr.setUpdatedBy(currentUsername);
                toUpdateOld.add(existingAttr);
            }
        }

        if (!toUpdateOld.isEmpty()) {
            goodsAttributeAssignRepository.saveAll(toUpdateOld);
        }
        if (!toSaveNew.isEmpty()) {
            goodsAttributeAssignRepository.saveAll(toSaveNew);
        }
    }

    private GoodsAttributeAssign createAttributeAssignment(Long goodsId, GoodsAttrAssignPayload attrReq,
                                                            LocalDateTime now, String username,
                                                            List<GoodsAttributeAssign> assignments) {
        GoodsAttributeAssign assignment = new GoodsAttributeAssign();
        assignment.setGoodsId(goodsId);
        assignment.setAttributeId(attrReq.getAttributeId());
        assignment.setValueId(attrReq.getValueId());
        assignment.setAttrValue(attrReq.getAttrValue());
        assignment.setStatus(1);
        assignment.setCreatedAt(now);
        assignment.setCreatedBy(username);
        assignment.setUpdatedAt(nextAssignmentUpdatedAt(
                goodsId, assignment.getAttributeId(), 1, assignments));
        assignment.setUpdatedBy(username);
        return assignment;
    }

    private boolean isAttributeAssignmentChanged(GoodsAttributeAssign existing,
                                                GoodsAttrAssignPayload requested) {
        return !Objects.equals(existing.getAttributeId(), requested.getAttributeId())
                || !Objects.equals(existing.getValueId(), requested.getValueId())
                || !Objects.equals(existing.getAttrValue(), requested.getAttrValue())
                || !Objects.equals(existing.getSortOrder(), requested.getSortOrder());
    }

    @Override
    @Transactional(readOnly = true)
    public GoodsDto getGoodsById(Long id) {
        log.info("Lấy chi tiết hàng hóa: id={}", id);
        Goods goods = repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(GOODS_NOT_FOUND_MESSAGE)));
        return toGoodsDto(goods);
    }

    @Override
    @Transactional(readOnly = true)
    public List<GoodsChildDto> getGoodsChildren(Long parentId) {
        return repo.findAllByParentIdOrderBySortOrderAscGoodsIdAsc(parentId).stream()
                .map(goods -> GoodsChildDto.builder()
                        .id(goods.getGoodsId())
                        .code(goods.getGoodsCode())
                        .name(goods.getGoodsName())
                        .uom(goods.getUom())
                        .storageDuration(goods.getStorageDuration())
                        .preservationMethod(goods.getPreservationMethod())
                        .manageSerial(goods.getManageSerial())
                        .status(goods.getStatus())
                        .build())
                .toList();
    }

    //Xóa cứng
    @Override
    @Transactional
    public void deleteGoods(Long id) {
        log.info("Bắt đầu xóa hàng hóa: id={}", id);
        if (!repo.existsById(id)) {
            throw new ValidationException(messageHelper.getMessage(GOODS_NOT_FOUND_MESSAGE));
        }
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByParentId(id)))) {
            throw new ValidationException(messageHelper.getMessage(
                    GOODS_HAS_CHILDREN_MESSAGE));
        }
        repo.deleteById(id);
        //Lấy danh sách assign hiện tại trong DB của sản phẩm và xóa (goods_attribute_assign)
        List<GoodsAttributeAssign> existingAttrAssigns = goodsAttributeAssignRepository.findByGoodsId(id);
        goodsAttributeAssignRepository.deleteAll(existingAttrAssigns);

        log.info("Xóa hàng hóa thành công: id={}", id);
    }
    //Xóa mềm
    @Override
    @Transactional
    public void inActiveGoods(Long id) {
        log.info("Bắt đầu xóa hàng hóa: id={}", id);
        Goods goods = repo.findById(id).orElse(null);
        if (goods == null) {
            throw new ValidationException(messageHelper.getMessage(GOODS_NOT_FOUND_MESSAGE));
        }

        // 1. Xóa mềm hàng hóa
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByParentId(id)))) {
            throw new ValidationException(messageHelper.getMessage(
                    GOODS_HAS_CHILDREN_MESSAGE));
        }
        goods.setStatus(0);
        goods.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        goods.setUpdatedBy(CoreUtils.getUsername());
        repo.save(goods); // gọi save để cập nhật xuống DB

        // 2. Xóa mềm danh sách attributeAssign hiện tại của sản phẩm
        List<GoodsAttributeAssign> allAssignments = goodsAttributeAssignRepository.findByGoodsId(id);
        List<GoodsAttributeAssign> activeAssignments = allAssignments.stream()
                .filter(assign -> Integer.valueOf(1).equals(assign.getStatus()))
                .toList();
        if (!activeAssignments.isEmpty()) {
            LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
            String username = CoreUtils.getUsername();

            for (GoodsAttributeAssign a : activeAssignments) {
                a.setStatus(0);
                a.setUpdatedAt(nextAssignmentUpdatedAt(
                        a.getGoodsId(), a.getAttributeId(), 0, allAssignments));
                a.setUpdatedBy(username);
            }
            // Lưu lại danh sách các bản ghi đã chuyển status = 0
            goodsAttributeAssignRepository.saveAll(activeAssignments);
        }

        log.info("Xóa hàng hóa thành công: id={}", id);
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<GoodsDto> searchGoods(SearchRequest<GoodsFilterRequest> request) {
        GoodsFilterRequest filter = request.getFilter() != null ? request.getFilter() : new GoodsFilterRequest();
        log.info("Tìm kiếm hàng hóa với filter: {}", filter);

        Specification<Goods> specification = GoodsSpecification.hasGoodsCode(filter.getGoodsCode())
                .and(GoodsSpecification.hasGoodsName(filter.getGoodsName()))
                .and(GoodsSpecification.hasGoodsClass(filter.getGoodsClass()))
                .and(GoodsSpecification.hasGoodsCategoryId(filter.getGoodsCategoryId()))
                .and(GoodsSpecification.hasStatus(filter.getStatus()));

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            page = request.getPagination().getPage() - 1;
            if (page < 0) {
                page = 0;
            }
            size = request.getPagination().getSize();
        }

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "goodsId"));
        if (!CollectionUtils.isEmpty(request.getSorts())) {
            Sort sort = JpaOrderUtils.buildSort(request.getSorts());
            pageable = PageRequest.of(page, size, sort);
        }

        Page<Goods> goodsPage = repo.findAll(specification, pageable);
        List<GoodsDto> content = goodsPage.getContent().stream()
                .map(this::toGoodsDto)
                .toList();

        log.info("Tìm kiếm hàng hóa thành công - tổng: {}", goodsPage.getTotalElements());
        return PageableResponse.<GoodsDto>builder()
                .content(content)
                .pageNumber(goodsPage.getNumber())
                .pageSize(goodsPage.getSize())
                .totalPages(goodsPage.getTotalPages())
                .totalElements(goodsPage.getTotalElements())
                .numberOfElements(goodsPage.getNumberOfElements())
                .build();
    }

    /** Kiểm tra hợp lệ + trùng mã hàng hóa. */
    private void validateGoods(GoodsDto dto, boolean isCreate) {
        if (dto.getManageSerial() == null) {
            dto.setManageSerial(0);
        }
        String normalizedCode = normalizeGoodsCode(dto.getCode());
        if (ValidationUtils.isNullOrEmpty(normalizedCode)) {
            throw new ValidationException(messageHelper.getMessage("goods.message.validation.goodsCodeRequired"));
        }
        validateFieldLength(normalizedCode, 50, "goods.message.validation.codeMaxLength");
        if (!GOODS_CODE_PATTERN.matcher(normalizedCode).matches()) {
            throw new ValidationException(messageHelper.getMessage("goods.message.validation.codePattern"));
        }
        dto.setCode(normalizedCode);

        if (ValidationUtils.isNullOrEmpty(dto.getName())) {
            throw new ValidationException(messageHelper.getMessage("goods.message.validation.goodsNameRequired"));
        }
        validateGoodsFields(goodsMapper.toEntity(dto));
        if (!isRiceGoodsCategory(dto.getGoodsCategoryId())) {
            dto.setRiceType(null);
            dto.setBrokenRate(null);
        }
        validateGoodsSpecificFields(dto.getManageSerial(), dto.getRiceType(),
                dto.getBrokenRate(), dto.getPreservationMethod(), dto.getStorageDuration());
        validateGoodsHierarchy(isCreate ? null : dto.getId(), dto.getGoodsCategoryId(),
                dto.getParentId(), dto.getStatus());
        // Check trùng: BỎ enforce phân quyền dữ liệu — nếu bị lọc thì bản ghi trùng của
        // người khác không thấy được -> INSERT -> vỡ unique constraint (500) thay vì báo nghiệp vụ.
        if (isCreate && Boolean.TRUE.equals(
                DataScopeContext.runUnscoped(() -> repo.existsByGoodsCode(dto.getCode())))) {
            throw new ValidationException(
                    messageHelper.getMessage(GOODS_DUPLICATE_MESSAGE, dto.getCode()));
        }
        if (!isCreate && DataScopeContext.runUnscoped(
                () -> repo.existsByGoodsCodeAndGoodsIdNot(dto.getCode(), dto.getId()))) {
            throw new ValidationException(
                    messageHelper.getMessage(GOODS_DUPLICATE_MESSAGE, dto.getCode()));
        }
    }

    private void validateGoods(GoodsWithAttrRequest request, boolean isCreate) {
        if (request.getManageSerial() == null) {
            request.setManageSerial(0);
        }
        String normalizedCode = normalizeGoodsCode(request.getCode());
        if (ValidationUtils.isNullOrEmpty(normalizedCode)) {
            throw new ValidationException(messageHelper.getMessage("goods.message.validation.goodsCodeRequired"));
        }
        validateFieldLength(normalizedCode, 50, "goods.message.validation.codeMaxLength");
        if (!GOODS_CODE_PATTERN.matcher(normalizedCode).matches()) {
            throw new ValidationException(messageHelper.getMessage("goods.message.validation.codePattern"));
        }
        request.setCode(normalizedCode);

        if (ValidationUtils.isNullOrEmpty(request.getName())) {
            throw new ValidationException(messageHelper.getMessage("goods.message.validation.goodsNameRequired"));
        }
        validateGoodsFields(goodsMapper.payloadToEntity(request));
        if (!isRiceGoodsCategory(request.getGoodsCategoryId())) {
            request.setRiceType(null);
            request.setBrokenRate(null);
        }
        validateGoodsSpecificFields(request.getManageSerial(), request.getRiceType(),
                request.getBrokenRate(), request.getPreservationMethod(), request.getStorageDuration());
        validateGoodsHierarchy(request.getId(), request.getGoodsCategoryId(),
                request.getParentId(), request.getStatus());
        // Check trùng: BỎ enforce phân quyền dữ liệu — nếu bị lọc thì bản ghi trùng của
        // người khác không thấy được -> INSERT -> vỡ unique constraint (500) thay vì báo nghiệp vụ.
        if (isCreate && Boolean.TRUE.equals(
                DataScopeContext.runUnscoped(() -> repo.existsByGoodsCode(request.getCode())))) {
            throw new ValidationException(
                    messageHelper.getMessage(GOODS_DUPLICATE_MESSAGE, request.getCode()));
        }

        if (!isCreate && Boolean.TRUE.equals(DataScopeContext.runUnscoped(
                () -> repo.existsByGoodsCodeAndGoodsIdNot(request.getCode(), request.getId())))) {
            throw new ValidationException(
                    messageHelper.getMessage(GOODS_DUPLICATE_MESSAGE, request.getCode()));
        }
    }

    private void validateGoodsHierarchy(Long goodsId, Long goodsCategoryId, Long parentId, Integer requestedStatus) {
        validateGoodsCategory(goodsCategoryId);
        validateNoActiveChildrenWhenDisabling(goodsId, requestedStatus);
        validateParent(goodsId, goodsCategoryId, parentId);
    }

    private void validateGoodsCategory(Long goodsCategoryId) {
        if (goodsCategoryId == null) {
            throw new ValidationException(messageHelper.getMessage(
                    "goods.message.validation.goodsCategoryRequired"));
        }
        GoodsCategory category = DataScopeContext.runUnscoped(
                        () -> goodsCategoryRepository.findById(goodsCategoryId))
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(
                        "goods.message.validation.goodsCategoryNotFound")));
        if (!Integer.valueOf(1).equals(category.getStatus())) {
            throw new ValidationException(messageHelper.getMessage(
                    "goods.message.validation.goodsCategoryInactive"));
        }
    }

    private void validateNoActiveChildrenWhenDisabling(Long goodsId, Integer requestedStatus) {
        boolean hasChildren = goodsId != null
                && Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByParentId(goodsId)));
        if (hasChildren && Integer.valueOf(0).equals(requestedStatus)) {
            throw new ValidationException(messageHelper.getMessage(
                    GOODS_HAS_CHILDREN_MESSAGE));
        }
    }

    private void validateParent(Long goodsId, Long goodsCategoryId, Long parentId) {
        if (parentId == null) {
            return;
        }
        if (Objects.equals(goodsId, parentId)) {
            throw new ValidationException(messageHelper.getMessage(
                    "goods.message.validation.parentSelf"));
        }
        Goods parent = DataScopeContext.runUnscoped(() -> repo.findById(parentId))
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(
                        "goods.message.validation.parentNotFound")));
        if (!Integer.valueOf(1).equals(parent.getStatus())) {
            throw new ValidationException(messageHelper.getMessage(
                    "goods.message.validation.parentInactive"));
        }
        if (!Objects.equals(parent.getGoodsCategoryId(), goodsCategoryId)) {
            throw new ValidationException(messageHelper.getMessage(
                    "goods.message.validation.parentCategoryMismatch"));
        }
        validateParentCycle(goodsId, parent);
    }

    private void validateParentCycle(Long goodsId, Goods parent) {
        Set<Long> visitedParentIds = new HashSet<>();
        Goods ancestor = parent;
        while (ancestor != null) {
            if (Objects.equals(ancestor.getGoodsId(), goodsId)) {
                throw new ValidationException(messageHelper.getMessage(
                        "goods.message.validation.parentCycle"));
            }
            if (!visitedParentIds.add(ancestor.getGoodsId())) {
                throw new ValidationException(messageHelper.getMessage(
                        "goods.message.validation.parentCycle"));
            }
            if (ancestor.getParentId() == null) {
                break;
            }
            Long ancestorId = ancestor.getParentId();
            ancestor = DataScopeContext.runUnscoped(() -> repo.findById(ancestorId)).orElse(null);
        }
    }

    private String normalizeGoodsCode(String code) {
        if (code == null) {
            return null;
        }
        return code.trim().replaceAll("\\s+", "").toUpperCase(java.util.Locale.ROOT);
    }

    private void validateFieldLength(String value, int maxLength, String messageKey) {
        if (value == null) {
            return;
        }
        if (value.length() > maxLength) {
            throw new ValidationException(messageHelper.getMessage(messageKey, maxLength));
        }
    }

    private GoodsDto toGoodsDto(Goods goods) {
        GoodsDto dto = goodsMapper.toDto(goods);
        if (dto != null) {
            dto.setManageSerial(goods.getManageSerial());
        }
        return dto;
    }

    private boolean isRiceGoodsCategory(Long goodsCategoryId) {
        if (goodsCategoryId == null) {
            return false;
        }
        return DataScopeContext.runUnscoped(() -> goodsCategoryRepository.findById(goodsCategoryId))
                .map(category -> RICE_GOODS_CATEGORY_CODE.equalsIgnoreCase(category.getCategoryCode()))
                .orElse(false);
    }

    private void validateGoodsSpecificFields(Integer manageSerial, String riceType, String brokenRate,
                                             String preservationMethod, Long storageDuration) {
        if (manageSerial == null || (manageSerial != 0 && manageSerial != 1)) {
            throw new ValidationException(messageHelper.getMessage("goods.message.validation.manageSerialInvalid"));
        }
        validateFieldLength(riceType, 30, "goods.message.validation.riceTypeMaxLength");
        validateFieldLength(brokenRate, 10, "goods.message.validation.brokenRateMaxLength");
        validateFieldLength(preservationMethod, 30, "goods.message.validation.preservationMethodMaxLength");
        if (storageDuration != null && storageDuration < 0) {
            throw new ValidationException(messageHelper.getMessage(
                    "goods.message.validation.storageDurationNonNegative"));
        }
    }

    private void validatePositiveOrNull(Long value, String messageKey) {
        if (value != null && value <= 0) {
            throw new ValidationException(messageHelper.getMessage(messageKey));
        }
    }

    private void validateSortOrder(Integer sortOrder) {
        if (sortOrder != null && sortOrder < 0) {
            throw new ValidationException(messageHelper.getMessage("goods.message.validation.sortOrderMin"));
        }
    }

    private void validateStatus(Integer status) {
        if (status != null && status != 0 && status != 1) {
            throw new ValidationException(messageHelper.getMessage("goods.message.validation.statusInvalid"));
        }
    }

    /** ĐVT (nếu có) phải là mã còn hiệu lực của AP_DOMAIN TYPE=UNIT. */
    private void validateUnitCode(String uom) {
        if (uom == null || uom.isBlank()) {
            return;
        }
        boolean valid = activeUnits().stream().anyMatch(u -> uom.equals(u.getCode()));
        if (!valid) {
            throw new ValidationException(messageHelper.getMessage("goods.message.validation.uomInvalid", uom));
        }
    }

    private List<ApDomain> activeUnits() {
        return apDomainRepository.findByTypeActive(UNIT_DOMAIN_TYPE);
    }

    private static Map<String, String> unitNamesByCode(List<ApDomain> units) {
        return units.stream().collect(Collectors.toMap(
                ApDomain::getCode, u -> u.getName() == null ? u.getCode() : u.getName(), (first, second) -> first));
    }

    /** Mã UNIT theo ô Excel: nhận mã hoặc tên/mô tả (không phân biệt hoa thường); không khớp ⇒ null. */
    static String resolveUnitCode(String raw, List<ApDomain> units) {
        String key = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (key.isEmpty()) {
            return null;
        }
        List<Function<ApDomain, String>> fields = List.of(ApDomain::getCode, ApDomain::getName, ApDomain::getDescription);
        for (Function<ApDomain, String> field : fields) {
            for (ApDomain u : units) {
                String v = field.apply(u);
                if (v != null && v.trim().toLowerCase(Locale.ROOT).equals(key)) {
                    return u.getCode();
                }
            }
        }
        return null;
    }

    private void validateGoodsFields(Goods goods) {
        validateFieldLength(goods.getGoodsName(), MAX_NAME_LENGTH, "goods.message.validation.nameMaxLength");
        validateFieldLength(goods.getSymbol(), MAX_SYMBOL_LENGTH, "goods.message.validation.symbolMaxLength");
        validateFieldLength(goods.getUom(), MAX_UOM_LENGTH, "goods.message.validation.uomMaxLength");
        validateUnitCode(goods.getUom());
        validateFieldLength(goods.getManagingLevel(), MAX_MANAGING_LEVEL_LENGTH,
                "goods.message.validation.managingLevelMaxLength");
        validateFieldLength(goods.getInsuranceGroup(), MAX_INSURANCE_GROUP_LENGTH,
                "goods.message.validation.insuranceGroupMaxLength");
        validateFieldLength(goods.getScope(), MAX_SCOPE_LENGTH, "goods.message.validation.scopeMaxLength");
        validatePositiveOrNull(goods.getGoodsCategoryId(), "goods.message.validation.goodsCategoryIdPositive");
        validatePositiveOrNull(goods.getRegulationTypeId(), "goods.message.validation.regulationTypeIdPositive");
        validateSortOrder(goods.getSortOrder());
        validateStatus(goods.getStatus());
    }

    //Chuyển Goods -> GoodsWithAttrResponse
    private GoodsWithAttrResponse goodsToRes(Goods goods){
        if (goods == null) {
            return null;
        }

        List<GoodsAttributeAssignResponse> attributes = Optional.ofNullable(
                        goodsAttributeAssignRepository.findResponseByGoodsId(goods.getGoodsId()))
                .orElseGet(Collections::emptyList).stream()
                .filter(attribute -> !LEGACY_STORAGE_DURATION_ATTRIBUTE_CODE
                        .equalsIgnoreCase(attribute.getAttributeCode()))
                .toList();
        return GoodsWithAttrResponse.builder()
                .id(goods.getGoodsId())
                .code(goods.getGoodsCode())
                .name(goods.getGoodsName())
                .manageSerial(goods.getManageSerial())
                .description(goods.getDescription())
                .goodsCategoryId(goods.getGoodsCategoryId())
                .parentId(goods.getParentId())
                .symbol(goods.getSymbol())
                .uom(goods.getUom())
                .managingLevel(goods.getManagingLevel())
                .regulationTypeId(goods.getRegulationTypeId())
                .insuranceGroup(goods.getInsuranceGroup())
                .scope(goods.getScope())
                .riceType(goods.getRiceType())
                .brokenRate(goods.getBrokenRate())
                .preservationMethod(goods.getPreservationMethod())
                .storageDuration(goods.getStorageDuration())
                .sortOrder(goods.getSortOrder())
                .status(goods.getStatus())
                .createdBy(goods.getCreatedBy())
                .createdAt(goods.getCreatedAt())
                .updatedBy(goods.getUpdatedBy())
                .updatedAt(goods.getUpdatedAt())
                .attributes(attributes != null ? attributes : Collections.emptyList())
                .build();
    }

    @Override
    public GoodsDto createGoods(GoodsDto dto) {
        log.info("Bắt đầu tạo hàng hóa: goodsCode={}", dto.getCode());
        if (dto.getScope() == null) {
            dto.setScope(AppConstants.GoodsScope.BO_NGANH);
        }
        if (dto.getManageSerial() == null) {
            dto.setManageSerial(0);
        }
        validateGoods(dto, true);

        Goods goods = goodsMapper.toEntity(dto);
        goods.setGoodsId(null);
        goods.setParentId(dto.getParentId());
        goods.setCreatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        goods.setCreatedBy(CoreUtils.getUsername());
        Goods saved = repo.save(goods);

        log.info("Tạo hàng hóa thành công: id={}, goodsCode={}", saved.getGoodsId(), saved.getGoodsCode());
        return toGoodsDto(saved);
    }

    @Override
    public GoodsDto updateGoods(GoodsDto dto) {
        log.info("Bắt đầu cập nhật hàng hóa: id={}", dto.getId());
        if (dto.getId() == null) {
            throw new ValidationException(messageHelper.getMessage("goods.message.validation.idRequired"));
        }

        Goods existing = repo.findById(dto.getId())
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(GOODS_NOT_FOUND_MESSAGE)));
        dto.setGoodsCategoryId(existing.getGoodsCategoryId());
        if (dto.getManageSerial() == null) {
            dto.setManageSerial(existing.getManageSerial() == null ? 0 : existing.getManageSerial());
        }
        validateGoods(dto, false);

        // Cập nhật các trường nghiệp vụ (giữ nguyên khóa/định danh + audit tạo)
        existing.setGoodsCode(dto.getCode());
        existing.setGoodsName(dto.getName());
        existing.setParentId(dto.getParentId());
        existing.setDescription(dto.getDescription());
        existing.setSymbol(dto.getSymbol());
        existing.setUom(dto.getUom());
        existing.setManagingLevel(dto.getManagingLevel());
        existing.setRegulationTypeId(dto.getRegulationTypeId());
        existing.setInsuranceGroup(dto.getInsuranceGroup());
        existing.setScope(dto.getScope());
        existing.setManageSerial(dto.getManageSerial());
        existing.setRiceType(dto.getRiceType());
        existing.setBrokenRate(dto.getBrokenRate());
        existing.setPreservationMethod(dto.getPreservationMethod());
        existing.setStorageDuration(dto.getStorageDuration());
        existing.setSortOrder(dto.getSortOrder());
        if (dto.getStatus() != null) {
            existing.setStatus(dto.getStatus());
        }
        existing.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        existing.setUpdatedBy(CoreUtils.getUsername());
        Goods saved = repo.save(existing);

        log.info("Cập nhật hàng hóa thành công: id={}", saved.getGoodsId());
        return toGoodsDto(saved);
    }

    // ==================== EXPORT EXCEL ====================
    @Override
    @Transactional(readOnly = true)
    public byte[] exportToExcel() {
        List<Goods> goodsList = repo.findAllByOrderBySortOrderAscGoodsIdAsc();

        Map<Long, GoodsCategory> categoryMap = goodsCategoryRepository.findAll()
                .stream().collect(Collectors.toMap(GoodsCategory::getId, Function.identity(), (first, second) -> first));
        Map<Long, RegulationType> regulationTypeMap = regulationTypeRepository.findAll().stream()
                .collect(Collectors.toMap(RegulationType::getId, Function.identity(), (first, second) -> first));
        Map<Long, Goods> goodsById = goodsList.stream()
                .filter(goods -> goods.getGoodsId() != null)
                .collect(Collectors.toMap(Goods::getGoodsId, Function.identity(), (first, second) -> first));

        Map<String, String> unitNames = unitNamesByCode(activeUnits());

        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Danh mục Hàng hóa");
            writeGoodsExcelHeader(sheet, workbook);
            writeGoodsExcelRows(sheet, goodsList, categoryMap, goodsById, regulationTypeMap, unitNames);
            autoSizeGoodsExcelColumns(sheet);
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi xuất file Excel Hàng hóa: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể xuất file Excel", e);
        }
    }

    private void writeGoodsExcelHeader(Sheet sheet, Workbook workbook) {
        CellStyle headerStyle = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        headerStyle.setFont(font);
        headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

        Row headerRow = sheet.createRow(0);
        for (int i = 0; i < EXCEL_HEADERS.length; i++) {
            Cell cell = headerRow.createCell(i);
            cell.setCellValue(EXCEL_HEADERS[i]);
            cell.setCellStyle(headerStyle);
        }
    }

    private void writeGoodsExcelRows(Sheet sheet, List<Goods> goodsList,
                                     Map<Long, GoodsCategory> categoryMap,
                                     Map<Long, Goods> goodsById,
                                     Map<Long, RegulationType> regulationTypeMap,
                                     Map<String, String> unitNames) {
        int rowIdx = 1;
        for (Goods goods : goodsList) {
            Row row = sheet.createRow(rowIdx++);
            GoodsCategory category = categoryMap.get(goods.getGoodsCategoryId());
            Goods parent = goods.getParentId() == null ? null : goodsById.get(goods.getParentId());

            setExcelCellValue(row, 0, goods.getGoodsCode());
            setExcelCellValue(row, 1, parent == null ? null : parent.getGoodsCode());
            setExcelCellValue(row, 2, goods.getGoodsName());
            setExcelCellValue(row, 3, goods.getSortOrder());
            setExcelCellValue(row, 4, goods.getScope());
            setExcelCellValue(row, 5, category == null ? null : category.getCategoryName());
            setExcelCellValue(row, 6, unitName(goods.getUom(), unitNames));
            setExcelCellValue(row, 7, goods.getDescription());
            setExcelCellValue(row, 8, regulationTypeValue(goods.getRegulationTypeId(), regulationTypeMap));
            setExcelCellValue(row, 9, goods.getStorageDuration());
            setExcelCellValue(row, 10, goods.getPreservationMethod());
            setExcelCellValue(row, 11, goods.getManageSerial());
            setExcelCellValue(row, 12, goods.getInsuranceGroup());
            setExcelCellValue(row, 13, category != null && Integer.valueOf(1).equals(category.getStatus())
                    ? ACTIVE_STATUS_LABEL : INACTIVE_STATUS_LABEL);
            setExcelCellValue(row, 14, goods.getStatus() != null && goods.getStatus() == 1
                    ? ACTIVE_STATUS_LABEL : INACTIVE_STATUS_LABEL);
        }
    }

    private void autoSizeGoodsExcelColumns(Sheet sheet) {
        for (int i = 0; i < EXCEL_HEADERS.length; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private void setExcelCellValue(Row row, int index, Object value) {
        Cell cell = row.createCell(index);
        if (value instanceof Number number) {
            cell.setCellValue(number.doubleValue());
        } else {
            cell.setCellValue(value == null ? "" : value.toString());
        }
    }

    // ==================== IMPORT EXCEL ====================
    @Override
    @Transactional
    public GoodsImportResultDto importExcel(MultipartFile file) {
        validateImportFile(file);

        List<String> errors = new ArrayList<>();
        List<Goods> importList = new ArrayList<>();
        Map<Goods, String> parentCodeByGoods = new HashMap<>();
        Map<Goods, Integer> rowNumberByGoods = new HashMap<>();
        Set<String> seenGoodsCodes = new HashSet<>();

        List<GoodsCategory> allCategories = DataScopeContext.runUnscoped(
                (Supplier<List<GoodsCategory>>) goodsCategoryRepository::findAll);
        Map<String, GoodsCategory> categoryMap = allCategories.stream()
                .collect(Collectors.toMap(GoodsCategory::getCategoryCode, Function.identity(), (first, second) -> first));
        Map<String, List<GoodsCategory>> categoriesByName = allCategories.stream()
                .filter(category -> category.getCategoryName() != null)
                .collect(Collectors.groupingBy(category -> normalizeHeader(category.getCategoryName())));
        Map<Long, GoodsCategory> categoriesById = allCategories.stream()
                .collect(Collectors.toMap(GoodsCategory::getId, Function.identity(), (first, second) -> first));

        List<RegulationType> allRegulationTypes = regulationTypeRepository.findAll();
        Map<String, RegulationType> regulationTypeMap = allRegulationTypes.stream()
                .collect(Collectors.toMap(RegulationType::getDocCode, Function.identity(), (first, second) -> first));
        Map<Long, RegulationType> regulationTypesById = allRegulationTypes.stream()
                .collect(Collectors.toMap(RegulationType::getId, Function.identity(), (first, second) -> first));

        int unchangedInactiveRows = 0;
        List<ApDomain> units = activeUnits();
        Map<String, String> unitNames = unitNamesByCode(units);

        try (InputStream is = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(is)) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getPhysicalNumberOfRows() == 0) {
                throw new ValidationException(messageHelper.getMessage("goods.message.validation.file.empty"));
            }

            Row headerRow = sheet.getRow(0);
            if (headerRow == null || isBlankRow(headerRow)) {
                throw new ValidationException(messageHelper.getMessage("goods.message.validation.file.header.required"));
            }

            List<String> missingHeaders = findMissingRequiredHeaders(headerRow);
            if (!missingHeaders.isEmpty()) {
                throw new ValidationException(messageHelper.getMessage(
                        "goods.message.validation.file.missingRequiredColumns",
                        String.join(", ", missingHeaders)
                ));
            }
            Map<String, Integer> headerIndexes = getHeaderIndexes(headerRow);
            boolean hasParentColumn = findHeaderIndex(
                    headerIndexes, PARENT_GOODS_CODE_HEADER, LEGACY_PARENT_GOODS_CODE_HEADER) != null;
            boolean hasStorageDurationColumn = findHeaderIndex(
                    headerIndexes, STORAGE_DURATION_HEADER, LEGACY_STORAGE_DURATION_HEADER) != null;
            boolean hasManageSerialColumn = findHeaderIndex(
                    headerIndexes, MANAGE_SERIAL_HEADER, LEGACY_MANAGE_SERIAL_HEADER) != null;
            boolean hasPreservationMethodColumn = findHeaderIndex(
                    headerIndexes, PRESERVATION_METHOD_HEADER, LEGACY_PRESERVATION_METHOD_HEADER) != null;
            boolean hasRiceTypeColumn = findHeaderIndex(headerIndexes, LEGACY_RICE_TYPE_HEADER) != null;
            boolean hasBrokenRateColumn = findHeaderIndex(
                    headerIndexes, LEGACY_BROKEN_RATE_HEADER, LEGACY_BROKEN_RATE_ALT_HEADER) != null;

            int totalRows = sheet.getLastRowNum();
            if (totalRows <= 0) {
                throw new ValidationException(messageHelper.getMessage("goods.message.validation.file.empty"));
            }

            for (int r = 1; r <= totalRows; r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;

                String goodsCode = getCellValueAsString(row, headerIndexes, GOODS_CODE_HEADER);
                String categoryCode = getCellValueAsString(row, headerIndexes, LEGACY_CATEGORY_CODE_HEADER);
                String goodsName = getCellValueAsString(row, headerIndexes, GOODS_NAME_HEADER);
                String sortOrderStr = getCellValueAsString(
                        row, headerIndexes, SORT_ORDER_HEADER, LEGACY_SORT_ORDER_HEADER);
                String scope = getCellValueAsString(row, headerIndexes, SCOPE_HEADER);
                String categoryName = getCellValueAsString(row, headerIndexes, GOODS_CATEGORY_NAME_HEADER);
                String uom = getCellValueAsString(row, headerIndexes, UOM_HEADER);
                String symbol = getCellValueAsString(row, headerIndexes, LEGACY_SYMBOL_HEADER);
                String description = getCellValueAsString(row, headerIndexes, DESCRIPTION_HEADER);
                String managingLevel = getCellValueAsString(row, headerIndexes, LEGACY_MANAGING_LEVEL_HEADER);
                String regulationTypeRaw = getCellValueAsString(row, headerIndexes, REGULATION_TYPE_HEADER);
                String insuranceGroup = getCellValueAsString(row, headerIndexes, INSURANCE_GROUP_HEADER);
                String activeStatusStr = getCellValueAsString(row, headerIndexes, ACTIVE_STATUS_HEADER);
                String goodsStatusStr = getCellValueAsString(row, headerIndexes, GOODS_STATUS_HEADER);
                String storageDuration = getCellValueAsString(
                        row, headerIndexes, STORAGE_DURATION_HEADER, LEGACY_STORAGE_DURATION_HEADER);
                String riceType = getCellValueAsString(row, headerIndexes, LEGACY_RICE_TYPE_HEADER);
                String brokenRate = getCellValueAsString(
                        row, headerIndexes, LEGACY_BROKEN_RATE_HEADER, LEGACY_BROKEN_RATE_ALT_HEADER);
                String preservationMethod = getCellValueAsString(
                        row, headerIndexes, PRESERVATION_METHOD_HEADER, LEGACY_PRESERVATION_METHOD_HEADER);
                String manageSerialRaw = getCellValueAsString(
                        row, headerIndexes, MANAGE_SERIAL_HEADER, LEGACY_MANAGE_SERIAL_HEADER);
                String parentCode = getCellValueAsString(
                        row, headerIndexes, PARENT_GOODS_CODE_HEADER, LEGACY_PARENT_GOODS_CODE_HEADER);

                if (categoryCode.isBlank() && !parentCode.isBlank() && categoryMap.containsKey(parentCode)) {
                    categoryCode = parentCode;
                    parentCode = "";
                }

                if (goodsCode.isBlank() || goodsName.isBlank()) {
                    errors.add(IMPORT_ROW_PREFIX + (r + 1) + ": Mã hàng hóa và Tên hàng hóa không được để trống");
                    continue;
                }
                String normalizedGoodsCode = normalizeGoodsCode(goodsCode);
                if (!seenGoodsCodes.add(normalizedGoodsCode)) {
                    errors.add(IMPORT_ROW_PREFIX + (r + 1) + ": Mã hàng hóa bị trùng trong file (" + normalizedGoodsCode + ")");
                    continue;
                }

                // Kiểm tra sự tồn tại của Goods trong DB
                Optional<Goods> existingGoodsOpt = DataScopeContext.runUnscoped(
                        () -> repo.findByGoodsCode(normalizedGoodsCode));
                if (existingGoodsOpt.isPresent()) {
                    Goods existingGoods = existingGoodsOpt.get();
                    if (existingGoods.getStatus() != null && existingGoods.getStatus() == 0) {
                        if (isUnchangedExportedGoodsRow(
                                existingGoods, row, headerIndexes, categoriesById, regulationTypesById, unitNames)) {
                            unchangedInactiveRows++;
                            continue;
                        }
                        errors.add(IMPORT_ROW_PREFIX + (r + 1) + ": Hàng hóa [" + goodsCode + "] đang hết hiệu lực (status = 0), không được phép chỉnh sửa");
                        continue;
                    }
                }

                // ĐVT nhận mã hoặc tên → lưu MÃ UNIT; kiểm trước khi đụng vào entity
                String unitCode = null;
                if (findHeaderIndex(headerIndexes, UOM_HEADER) != null && !uom.isBlank()) {
                    unitCode = resolveUnitCode(uom, units);
                    if (unitCode == null) {
                        errors.add(IMPORT_ROW_PREFIX + (r + 1) + ": Đơn vị tính không hợp lệ (" + uom + ")");
                        continue;
                    }
                }

                Goods goods = existingGoodsOpt.orElse(new Goods());
                goods.setGoodsCode(normalizedGoodsCode);
                goods.setGoodsName(goodsName);
                if (hasParentColumn && parentCode.isBlank()) {
                    goods.setParentId(null);
                }
                if (findHeaderIndex(headerIndexes, LEGACY_SYMBOL_HEADER) != null) {
                    goods.setSymbol(symbol.isBlank() ? null : symbol);
                }
                if (findHeaderIndex(headerIndexes, UOM_HEADER) != null) {
                    goods.setUom(unitCode);
                }
                if (findHeaderIndex(headerIndexes, LEGACY_MANAGING_LEVEL_HEADER) != null) {
                    goods.setManagingLevel(managingLevel.isBlank() ? null : managingLevel);
                }
                if (findHeaderIndex(headerIndexes, INSURANCE_GROUP_HEADER) != null) {
                    goods.setInsuranceGroup(insuranceGroup.isBlank() ? null : insuranceGroup);
                }
                if (findHeaderIndex(headerIndexes, SCOPE_HEADER) != null) {
                    goods.setScope(scope.isBlank() ? null : scope);
                }
                if (findHeaderIndex(headerIndexes, DESCRIPTION_HEADER) != null) {
                    goods.setDescription(description.isBlank() ? null : description);
                }

                List<GoodsCategory> nameMatches = categoriesByName.getOrDefault(
                        normalizeHeader(categoryName), Collections.emptyList());
                GoodsCategory category = categoryCode.isBlank()
                        ? (nameMatches.size() == 1 ? nameMatches.get(0) : null)
                        : categoryMap.get(categoryCode);
                if (categoryCode.isBlank() && nameMatches.size() > 1) {
                    errors.add(IMPORT_ROW_PREFIX + (r + 1)
                            + ": Phân loại hàng hóa không duy nhất (" + categoryName + ")");
                    continue;
                }
                if (category == null) {
                    String missingCategory = categoryCode.isBlank() ? categoryName : categoryCode;
                    errors.add(IMPORT_ROW_PREFIX + (r + 1)
                            + ": Mã loại hàng hóa không tồn tại (" + missingCategory + ")");
                    continue;
                }
                if (!Integer.valueOf(1).equals(category.getStatus())) {
                    errors.add(IMPORT_ROW_PREFIX + (r + 1) + ": Loại hàng hóa ["
                            + category.getCategoryCode() + "] không hoạt động");
                    continue;
                }
                if (!categoryName.isBlank()
                        && !category.getCategoryName().equalsIgnoreCase(categoryName)) {
                    errors.add(IMPORT_ROW_PREFIX + (r + 1) + ": Mã loại hàng hóa không khớp với phân loại hàng");
                    continue;
                }
                if (existingGoodsOpt.isPresent()
                        && !Objects.equals(existingGoodsOpt.get().getGoodsCategoryId(), category.getId())) {
                    errors.add(IMPORT_ROW_PREFIX + (r + 1) + ": Không được phép thay đổi loại hàng hóa của hàng hóa đã tồn tại");
                    continue;
                }
                goods.setGoodsCategoryId(existingGoodsOpt.isPresent()
                        ? existingGoodsOpt.get().getGoodsCategoryId() : category.getId());
                if (hasRiceTypeColumn) {
                    goods.setRiceType(RICE_GOODS_CATEGORY_CODE.equalsIgnoreCase(category.getCategoryCode())
                            ? (riceType.isBlank() ? null : riceType) : null);
                }
                if (hasBrokenRateColumn) {
                    goods.setBrokenRate(RICE_GOODS_CATEGORY_CODE.equalsIgnoreCase(category.getCategoryCode())
                            ? (brokenRate.isBlank() ? null : brokenRate) : null);
                }
                if (hasPreservationMethodColumn) {
                    goods.setPreservationMethod(preservationMethod.isBlank() ? null : preservationMethod);
                }

                if (hasStorageDurationColumn && !storageDuration.isBlank()) {
                    try {
                        long parsedStorageDuration = Long.parseLong(storageDuration);
                        if (parsedStorageDuration < 0) {
                            errors.add(IMPORT_ROW_PREFIX + (r + 1) + ": Thời hạn lưu kho phải lớn hơn hoặc bằng 0");
                            continue;
                        }
                        goods.setStorageDuration(parsedStorageDuration);
                    } catch (NumberFormatException e) {
                        errors.add(IMPORT_ROW_PREFIX + (r + 1) + ": Thời hạn lưu kho phải là số nguyên");
                        continue;
                    }
                } else if (hasStorageDurationColumn) {
                    goods.setStorageDuration(null);
                }
                if (hasManageSerialColumn && !manageSerialRaw.isBlank()) {
                    try {
                        int manageSerial = Integer.parseInt(manageSerialRaw);
                        if (manageSerial != 0 && manageSerial != 1) {
                            errors.add(IMPORT_ROW_PREFIX + (r + 1) + ": Quản lý serial chỉ nhận giá trị 0 hoặc 1");
                            continue;
                        }
                        goods.setManageSerial(manageSerial);
                    } catch (NumberFormatException e) {
                        errors.add(IMPORT_ROW_PREFIX + (r + 1) + ": Quản lý serial chỉ nhận giá trị 0 hoặc 1");
                        continue;
                    }
                } else if (goods.getManageSerial() == null) {
                    goods.setManageSerial(0);
                }
                try {
                    validateGoodsSpecificFields(goods.getManageSerial(), goods.getRiceType(), goods.getBrokenRate(),
                            goods.getPreservationMethod(), goods.getStorageDuration());
                } catch (ValidationException e) {
                    errors.add(IMPORT_ROW_PREFIX + (r + 1) + ": " + e.getMessage());
                    continue;
                }

                String expectedActiveStatus = Integer.valueOf(1).equals(category.getStatus())
                        ? ACTIVE_STATUS_LABEL : INACTIVE_STATUS_LABEL;
                if (!activeStatusStr.isBlank() && !activeStatusStr.equalsIgnoreCase(expectedActiveStatus)) {
                    errors.add(IMPORT_ROW_PREFIX + (r + 1)
                            + ": Cột Hoạt động không khớp với trạng thái của phân loại hàng");
                    continue;
                }

                // Quy chuẩn, tiêu chuẩn
                if (regulationTypeRaw.isBlank()) {
                    goods.setRegulationTypeId(null);
                } else {
                    Long regulationTypeId = findRegulationTypeIdByNumericId(regulationTypeRaw);

                    if (regulationTypeId == null) {
                        regulationTypeId = regulationTypeMap.values().stream()
                                .filter(regulationType -> regulationType.getSymbol() != null
                                        && (regulationType.getSymbol().equalsIgnoreCase(regulationTypeRaw)
                                                || (regulationType.getSymbol() + " - " + regulationType.getDocName())
                                                        .equalsIgnoreCase(regulationTypeRaw)))
                                .map(RegulationType::getId)
                                .findFirst()
                                .orElse(null);
                    }

                    if (regulationTypeId == null) {
                        errors.add(IMPORT_ROW_PREFIX + (r + 1) + ": Quy chuẩn không hợp lệ (" + regulationTypeRaw + ")");
                        continue;
                    }
                    goods.setRegulationTypeId(regulationTypeId);
                }

                if (!sortOrderStr.isBlank()) {
                    try {
                        goods.setSortOrder(Integer.parseInt(sortOrderStr));
                    } catch (NumberFormatException e) {
                        errors.add(IMPORT_ROW_PREFIX + (r + 1) + ": Thứ tự phải là số nguyên");
                        continue;
                    }
                }

                goods.setStatus("0".equals(goodsStatusStr)
                        || INACTIVE_STATUS_LABEL.equalsIgnoreCase(goodsStatusStr) ? 0 : 1);

                importList.add(goods);
                parentCodeByGoods.put(goods, parentCode.isBlank() ? "" : normalizeGoodsCode(parentCode));
                rowNumberByGoods.put(goods, r + 1);
            }

            GoodsImportPlan importPlan = planGoodsImport(
                    importList, parentCodeByGoods, rowNumberByGoods, hasParentColumn, errors);

            if (!errors.isEmpty()) {
                return GoodsImportResultDto.builder()
                        .totalRows(totalRows)
                        .successRows(0)
                        .errorRows(errors.size())
                        .errorMessages(errors)
                        .build();
            }

            int successRows = unchangedInactiveRows + persistGoodsImport(importPlan);

            return GoodsImportResultDto.builder()
                    .totalRows(totalRows)
                    .successRows(successRows)
                    .errorRows(errors.size())
                    .errorMessages(errors)
                    .build();
        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            log.error("Lỗi import file Excel: {}", e.getMessage(), e);
            throw new IllegalStateException("Xử lý file Excel thất bại", e);
        }
    }

    private GoodsImportPlan planGoodsImport(List<Goods> importList,
                                            Map<Goods, String> parentCodeByGoods,
                                            Map<Goods, Integer> rowNumberByGoods,
                                            boolean hasParentColumn,
                                            List<String> errors) {
        Map<Goods, Goods> parentByGoods = new HashMap<>();
        List<List<Goods>> saveBatches = new ArrayList<>();
        if (importList.isEmpty()) {
            return new GoodsImportPlan(saveBatches, parentByGoods);
        }

        Map<String, Goods> importedGoodsByCode = importList.stream()
                .collect(Collectors.toMap(
                        goods -> normalizeGoodsCode(goods.getGoodsCode()),
                        Function.identity(),
                        (first, second) -> first
                ));
        List<Goods> validGoods = new ArrayList<>();
        for (Goods goods : importList) {
            ParentResolution parentResolution = resolveImportedParent(goods, parentCodeByGoods.get(goods),
                    hasParentColumn, importedGoodsByCode, rowNumberByGoods, errors);
            if (parentResolution.hasError()) {
                continue;
            }
            Goods parent = parentResolution.parent();
            if (parent != null) {
                parentByGoods.put(goods, parent);
                goods.setParentId(parent.getGoodsId());
            } else if (hasParentColumn) {
                goods.setParentId(null);
            }
            if (hasActiveChildrenWhileDisabling(goods, rowNumberByGoods, errors)) {
                continue;
            }
            validGoods.add(goods);
        }

        List<Goods> pendingGoods = new ArrayList<>(validGoods);
        Set<Goods> plannedGoods = new HashSet<>();
        while (!pendingGoods.isEmpty()) {
            List<Goods> readyToSave = pendingGoods.stream()
                    .filter(goods -> {
                        Goods parent = parentByGoods.get(goods);
                        return parent == null || parent.getGoodsId() != null || plannedGoods.contains(parent);
                    })
                    .toList();
            if (readyToSave.isEmpty()) {
                for (Goods unresolved : pendingGoods) {
                    errors.add(IMPORT_ROW_PREFIX + rowNumberByGoods.get(unresolved)
                            + ": Quan hệ hàng hóa cha tạo thành vòng lặp hoặc không hợp lệ");
                }
                break;
            }
            plannedGoods.addAll(readyToSave);
            saveBatches.add(readyToSave);
            pendingGoods.removeAll(readyToSave);
        }
        return new GoodsImportPlan(saveBatches, parentByGoods);
    }

    private ParentResolution resolveImportedParent(Goods goods, String parentCode, boolean hasParentColumn,
                                                   Map<String, Goods> importedGoodsByCode,
                                                   Map<Goods, Integer> rowNumberByGoods,
                                                   List<String> errors) {
        if (parentCode != null && !parentCode.isBlank()) {
            Goods parent = importedGoodsByCode.get(parentCode);
            if (parent == null) {
                parent = DataScopeContext.runUnscoped(() -> repo.findByGoodsCode(parentCode)).orElse(null);
            }
            if (parent == null) {
                errors.add(IMPORT_ROW_PREFIX + rowNumberByGoods.get(goods)
                        + ": Không tìm thấy hàng hóa cha đang hoạt động (" + parentCode + ")");
                return new ParentResolution(null, true);
            }
            String parentError = validateImportedParent(goods, parent);
            if (parentError != null) {
                errors.add(IMPORT_ROW_PREFIX + rowNumberByGoods.get(goods) + ": " + parentError);
                return new ParentResolution(null, true);
            }
            return new ParentResolution(parent, false);
        }
        if (!hasParentColumn && goods.getParentId() != null) {
            Goods parent = DataScopeContext.runUnscoped(() -> repo.findById(goods.getParentId())).orElse(null);
            if (parent == null) {
                errors.add(IMPORT_ROW_PREFIX + rowNumberByGoods.get(goods)
                        + ": Không tìm thấy hàng hóa cha đang được liên kết");
                return new ParentResolution(null, true);
            }
            String parentError = validateImportedParent(goods, parent);
            if (parentError != null) {
                errors.add(IMPORT_ROW_PREFIX + rowNumberByGoods.get(goods) + ": " + parentError);
                return new ParentResolution(null, true);
            }
            return new ParentResolution(parent, false);
        }
        return new ParentResolution(null, false);
    }

    private boolean hasActiveChildrenWhileDisabling(Goods goods,
                                                     Map<Goods, Integer> rowNumberByGoods,
                                                     List<String> errors) {
        if (goods.getGoodsId() == null
                || !Boolean.TRUE.equals(DataScopeContext.runUnscoped(
                        () -> repo.existsByParentId(goods.getGoodsId())))
                || !Integer.valueOf(0).equals(goods.getStatus())) {
            return false;
        }
        errors.add(IMPORT_ROW_PREFIX + rowNumberByGoods.get(goods)
                + ": Không thể ngừng hoạt động khi vẫn còn hàng con");
        return true;
    }

    private int persistGoodsImport(GoodsImportPlan importPlan) {
        int savedCount = 0;
        for (List<Goods> batch : importPlan.saveBatches()) {
            for (Goods goods : batch) {
                Goods parent = importPlan.parentByGoods().get(goods);
                goods.setParentId(parent == null ? null : parent.getGoodsId());
            }
            savedCount += repo.saveAll(batch).size();
        }
        return savedCount;
    }

    private record GoodsImportPlan(List<List<Goods>> saveBatches, Map<Goods, Goods> parentByGoods) {
    }

    private record ParentResolution(Goods parent, boolean hasError) {
    }

    private void validateImportFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("goods.message.validation.file.required"));
        }
    }

    private boolean isBlankRow(Row row) {
        for (int c = 0; c <= row.getLastCellNum(); c++) {
            Cell cell = row.getCell(c, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
            if (cell != null && cell.getCellType() != CellType.BLANK && !getCellValueAsString(cell).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private List<String> findMissingRequiredHeaders(Row headerRow) {
        Map<String, Integer> headerIndex = getHeaderIndexes(headerRow);

        List<String> missing = new ArrayList<>();
        if (findHeaderIndex(headerIndex, GOODS_CODE_HEADER) == null) {
            missing.add(GOODS_CODE_HEADER);
        }
        if (findHeaderIndex(headerIndex, GOODS_NAME_HEADER) == null) {
            missing.add(GOODS_NAME_HEADER);
        }
        if (findHeaderIndex(headerIndex, GOODS_CATEGORY_NAME_HEADER, LEGACY_CATEGORY_CODE_HEADER) == null) {
            missing.add(GOODS_CATEGORY_NAME_HEADER + " hoặc " + LEGACY_CATEGORY_CODE_HEADER);
        }
        return missing;
    }

    private Map<String, Integer> getHeaderIndexes(Row headerRow) {
        Map<String, Integer> indexes = new HashMap<>();
        for (int i = 0; i <= headerRow.getLastCellNum(); i++) {
            String header = getCellValueAsString(
                    headerRow.getCell(i, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL));
            if (!header.isBlank()) {
                indexes.put(normalizeHeader(header), i);
            }
        }
        return indexes;
    }

    private Integer findHeaderIndex(Map<String, Integer> headerIndexes, String... headers) {
        for (String header : headers) {
            Integer index = headerIndexes.get(normalizeHeader(header));
            if (index != null) {
                return index;
            }
        }
        return null;
    }

    private String getCellValueAsString(Row row, Map<String, Integer> headerIndexes, String... headers) {
        Integer index = findHeaderIndex(headerIndexes, headers);
        return index == null ? "" : getCellValueAsString(row.getCell(index));
    }

    private String validateImportedParent(Goods goods, Goods parent) {
        if (parent == null) {
            return "Không tìm thấy hàng hóa cha";
        }
        if ((goods.getGoodsId() != null && Objects.equals(goods.getGoodsId(), parent.getGoodsId()))
                || Objects.equals(normalizeGoodsCode(goods.getGoodsCode()),
                        normalizeGoodsCode(parent.getGoodsCode()))) {
            return "Hàng hóa không thể tự làm cha của chính nó";
        }
        if (!Integer.valueOf(1).equals(parent.getStatus())) {
            return "Hàng hóa cha không hoạt động";
        }
        if (!Objects.equals(goods.getGoodsCategoryId(), parent.getGoodsCategoryId())) {
            return "Loại hàng hóa phải trùng với loại hàng của hàng hóa cha";
        }
        if (goods.getGoodsId() != null) {
            Set<Long> seen = new HashSet<>();
            Goods ancestor = parent;
            while (ancestor != null && ancestor.getGoodsId() != null) {
                if (Objects.equals(ancestor.getGoodsId(), goods.getGoodsId())) {
                    return "Quan hệ hàng hóa cha tạo thành vòng lặp";
                }
                if (!seen.add(ancestor.getGoodsId())) {
                    return "Quan hệ hàng hóa cha hiện có vòng lặp";
                }
                if (ancestor.getParentId() == null) {
                    break;
                }
                Long ancestorId = ancestor.getParentId();
                ancestor = DataScopeContext.runUnscoped(() -> repo.findById(ancestorId)).orElse(null);
            }
        }
        return null;
    }

    private String normalizeHeader(String value) {
        if (value == null) return "";
        String normalized = java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("\\s+", " ")
                .trim();
        return normalized.toLowerCase(Locale.ROOT);
    }

    private boolean isUnchangedExportedGoodsRow(Goods goods, Row row, Map<String, Integer> headerIndexes,
                                                 Map<Long, GoodsCategory> categoriesById,
                                                 Map<Long, RegulationType> regulationTypesById,
                                                 Map<String, String> unitNames) {
        for (String header : EXCEL_HEADERS) {
            if (findHeaderIndex(headerIndexes, header) == null) {
                return false;
            }
        }

        GoodsCategory category = categoriesById.get(goods.getGoodsCategoryId());
        String parentCode = goods.getParentId() == null
                ? ""
                : DataScopeContext.runUnscoped(() -> repo.findById(goods.getParentId()))
                        .map(Goods::getGoodsCode)
                        .orElse("");
        String[] exportedValues = {
                excelCellValue(goods.getGoodsCode()),
                excelCellValue(parentCode),
                excelCellValue(goods.getGoodsName()),
                excelCellValue(goods.getSortOrder()),
                excelCellValue(goods.getScope()),
                excelCellValue(category == null ? null : category.getCategoryName()),
                excelCellValue(unitName(goods.getUom(), unitNames)),
                excelCellValue(goods.getDescription()),
                excelCellValue(regulationTypeValue(goods.getRegulationTypeId(), regulationTypesById)),
                excelCellValue(goods.getStorageDuration()),
                excelCellValue(goods.getPreservationMethod()),
                excelCellValue(goods.getManageSerial()),
                excelCellValue(goods.getInsuranceGroup()),
                excelCellValue(category != null && Integer.valueOf(1).equals(category.getStatus())
                        ? ACTIVE_STATUS_LABEL : INACTIVE_STATUS_LABEL),
                excelCellValue(Integer.valueOf(1).equals(goods.getStatus())
                        ? ACTIVE_STATUS_LABEL : INACTIVE_STATUS_LABEL)
        };

        for (int i = 0; i < EXCEL_HEADERS.length; i++) {
            if (!Objects.equals(exportedValues[i], getCellValueAsString(row, headerIndexes, EXCEL_HEADERS[i]))) {
                return false;
            }
        }
        return true;
    }

    private String excelCellValue(Object value) {
        return value == null ? "" : value.toString().trim();
    }

    private LocalDateTime nextAssignmentUpdatedAt(Long goodsId, Long attributeId, Integer status,
                                                   List<GoodsAttributeAssign> assignments) {
        Set<LocalDateTime> usedTimestamps = assignments.stream()
                .filter(assign -> Objects.equals(assign.getGoodsId(), goodsId)
                        && Objects.equals(assign.getAttributeId(), attributeId)
                        && Objects.equals(assign.getStatus(), status)
                        && assign.getUpdatedAt() != null)
                .map(assign -> assign.getUpdatedAt().withNano(0))
                .collect(Collectors.toSet());

        LocalDateTime candidate = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH).withNano(0);
        while (usedTimestamps.contains(candidate)) {
            candidate = candidate.plusSeconds(1);
        }
        return candidate;
    }

    private void validateNoDuplicateActiveAttributeAssignments(Long goodsId,
                                                                 List<GoodsAttrAssignPayload> attributes) {
        if (attributes == null || attributes.isEmpty()) {
            return;
        }
        Set<ActiveAttributeAssignmentKey> keys = new HashSet<>();
        for (GoodsAttrAssignPayload attribute : attributes) {
            ActiveAttributeAssignmentKey key = new ActiveAttributeAssignmentKey(
                    goodsId, attribute.getAttributeId(), attribute.getValueId(), attribute.getAttrValue(), 1);
            if (!keys.add(key)) {
                throw new ValidationException(
                        messageHelper.getMessage("goods.message.validation.attributeDuplicateInRequest"));
            }
        }
    }

    private List<GoodsAttrAssignPayload> withoutLegacyStorageDurationAssignments(
            List<GoodsAttrAssignPayload> attributes) {
        if (attributes == null || attributes.isEmpty()) {
            return attributes;
        }
        Set<Long> legacyAttributeIds = DataScopeContext.runUnscoped(
                (Supplier<List<GoodsAttribute>>) goodsAttributeRepository::findAll).stream()
                .filter(attribute -> LEGACY_STORAGE_DURATION_ATTRIBUTE_CODE.equalsIgnoreCase(attribute.getAttributeCode()))
                .map(GoodsAttribute::getId)
                .collect(Collectors.toSet());
        return attributes.stream()
                .filter(attribute -> !legacyAttributeIds.contains(attribute.getAttributeId()))
                .toList();
    }

    private record ActiveAttributeAssignmentKey(Long goodsId, Long attributeId, Long valueId,
                                                String attrValue, Integer status) {
    }

    // ==================== DOWNLOAD TEMPLATE ====================
    @Override
    public byte[] downloadTemplate() {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Mau");

            CellStyle headerStyle = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            headerStyle.setFont(font);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < EXCEL_HEADERS.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(EXCEL_HEADERS[i]);
                cell.setCellStyle(headerStyle);
            }

            for (int i = 0; i < EXCEL_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Tạo file mẫu Excel thất bại", e);
            throw new IllegalStateException("Tạo file mẫu thất bại", e);
        }
    }

    /** Giá trị ô là ID số của quy chuẩn và ID đó tồn tại -> trả ID; không phải số / không tồn tại -> null. */
    private Long findRegulationTypeIdByNumericId(String raw) {
        try {
            Long byId = Long.parseLong(raw.trim());
            return regulationTypeRepository.existsById(byId) ? byId : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private String getCellValueAsString(Cell cell) {
        if (cell == null) return "";
        DataFormatter formatter = new DataFormatter();
        return formatter.formatCellValue(cell).trim();
    }

    private static String unitName(String code, Map<String, String> unitNames) {
        return code == null ? null : unitNames.getOrDefault(code, code);
    }

    private String regulationTypeValue(Long regulationTypeId, Map<Long, RegulationType> regulationTypeMap) {
        RegulationType regulationType = regulationTypeId == null ? null : regulationTypeMap.get(regulationTypeId);
        if (regulationType == null || regulationType.getSymbol() == null || regulationType.getDocName() == null) {
            return "";
        }
        return regulationType.getSymbol() + " - " + regulationType.getDocName();
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getActiveGoodsNames(Long goodsCategoryId) {
        return loadActiveGoodsNames(goodsCategoryId, null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getActiveGoodsNames(Long goodsCategoryId, String goodsClassName) {
        return loadActiveGoodsNames(goodsCategoryId, goodsClassName);
    }

    /** Thân dùng chung của hai overload {@code getActiveGoodsNames}; gọi nội bộ không qua {@code this} proxy. */
    private List<String> loadActiveGoodsNames(Long goodsCategoryId, String goodsClassName) {
        if (goodsCategoryId != null) {
            return repo.findDistinctActiveGoodsNamesByCategoryId(goodsCategoryId);
        }
        if (goodsClassName != null && !goodsClassName.trim().isEmpty()) {
            List<Long> catIds = goodsCategoryRepository.findIdsByTen(goodsClassName.trim());
            if (!catIds.isEmpty()) {
                return repo.findDistinctActiveGoodsNamesByCategoryIds(catIds);
            }
            return Collections.emptyList();
        }
        return repo.findDistinctActiveGoodsNames();
    }


}
