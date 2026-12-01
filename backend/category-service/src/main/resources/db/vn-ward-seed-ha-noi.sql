-- NGỪNG DÙNG (30/10/2026, phase M): địa giới hành chính chuẩn là SYNC_AREA (mã chính thức, đủ 34 tỉnh + 3321 xã).
-- AP_DOMAIN VN_WARD đã đặt STATUS=0 trên DEV; mọi nơi dùng đã chuyển sang SYNC_AREA. KHÔNG chạy lại file này,
-- không thêm chỗ dùng mới. Giữ file chỉ để tra lịch sử.
-- Seed AP_DOMAIN TYPE='VN_WARD' — 126 phường/xã của Hà Nội (DESCRIPTION = CODE tỉnh 'HA_NOI' trong VN_PROVINCE).
-- Nguồn: github.com/vietmap-company/vietnam_administrative_address (admin_new) — chưa đối chiếu văn bản chính thức.
-- Idempotent: chỉ insert khi (TYPE, CODE) chưa tồn tại.
INSERT INTO AP_DOMAIN (ID, TYPE, CODE, NAME, VALUE, DESCRIPTION, STATUS, CREATED_BY, CREATED_AT)
SELECT SEQ_AP_DOMAIN.NEXTVAL, 'VN_WARD', t.code, t.name, t.name, 'HA_NOI', 1, 'system', SYSTIMESTAMP
FROM (
       SELECT 'HA_NOI_PHUONG_BA_DINH' code, 'Phường Ba Đình' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_BACH_MAI' code, 'Phường Bạch Mai' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_BO_DE' code, 'Phường Bồ Đề' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_CAU_GIAY' code, 'Phường Cầu Giấy' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_CHUONG_MY' code, 'Phường Chương Mỹ' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_CUA_NAM' code, 'Phường Cửa Nam' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_DUONG_NOI' code, 'Phường Dương Nội' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_DAI_MO' code, 'Phường Đại Mỗ' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_DINH_CONG' code, 'Phường Định Công' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_DONG_DA' code, 'Phường Đống Đa' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_DONG_NGAC' code, 'Phường Đông Ngạc' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_GIANG_VO' code, 'Phường Giảng Võ' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_HA_DONG' code, 'Phường Hà Đông' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_HAI_BA_TRUNG' code, 'Phường Hai Bà Trưng' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_HOAN_KIEM' code, 'Phường Hoàn Kiếm' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_HOANG_LIET' code, 'Phường Hoàng Liệt' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_HOANG_MAI' code, 'Phường Hoàng Mai' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_HONG_HA' code, 'Phường Hồng Hà' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_KHUONG_DINH' code, 'Phường Khương Đình' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_KIEN_HUNG' code, 'Phường Kiến Hưng' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_KIM_LIEN' code, 'Phường Kim Liên' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_LANG' code, 'Phường Láng' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_LINH_NAM' code, 'Phường Lĩnh Nam' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_LONG_BIEN' code, 'Phường Long Biên' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_NGHIA_DO' code, 'Phường Nghĩa Đô' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_NGOC_HA' code, 'Phường Ngọc Hà' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_O_CHO_DUA' code, 'Phường Ô Chợ Dừa' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_PHU_DIEN' code, 'Phường Phú Diễn' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_PHU_LUONG' code, 'Phường Phú Lương' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_PHU_THUONG' code, 'Phường Phú Thượng' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_PHUC_LOI' code, 'Phường Phúc Lợi' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_PHUONG_LIET' code, 'Phường Phương Liệt' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_SON_TAY' code, 'Phường Sơn Tây' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_TAY_HO' code, 'Phường Tây Hồ' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_TAY_MO' code, 'Phường Tây Mỗ' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_TAY_TUU' code, 'Phường Tây Tựu' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_THANH_LIET' code, 'Phường Thanh Liệt' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_THANH_XUAN' code, 'Phường Thanh Xuân' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_THUONG_CAT' code, 'Phường Thượng Cát' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_TUNG_THIEN' code, 'Phường Tùng Thiện' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_TU_LIEM' code, 'Phường Từ Liêm' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_TUONG_MAI' code, 'Phường Tương Mai' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_VAN_MIEU_QUOC_TU_GIAM' code, 'Phường Văn Miếu-Quốc Tử Giám' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_VIET_HUNG' code, 'Phường Việt Hưng' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_VINH_HUNG' code, 'Phường Vĩnh Hưng' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_VINH_TUY' code, 'Phường Vĩnh Tuy' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_XUAN_DINH' code, 'Phường Xuân Đỉnh' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_XUAN_PHUONG' code, 'Phường Xuân Phương' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_YEN_HOA' code, 'Phường Yên Hòa' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_YEN_NGHIA' code, 'Phường Yên Nghĩa' name FROM dual
UNION ALL SELECT 'HA_NOI_PHUONG_YEN_SO' code, 'Phường Yên Sở' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_AN_KHANH' code, 'Xã An Khánh' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_BA_VI' code, 'Xã Ba Vì' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_BAT_TRANG' code, 'Xã Bát Tràng' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_BAT_BAT' code, 'Xã Bất Bạt' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_BINH_MINH' code, 'Xã Bình Minh' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_CHUYEN_MY' code, 'Xã Chuyên Mỹ' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_CHUONG_DUONG' code, 'Xã Chương Dương' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_CO_DO' code, 'Xã Cổ Đô' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_DAN_HOA' code, 'Xã Dân Hòa' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_DUONG_HOA' code, 'Xã Dương Hòa' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_DA_PHUC' code, 'Xã Đa Phúc' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_DAI_THANH' code, 'Xã Đại Thanh' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_DAI_XUYEN' code, 'Xã Đại Xuyên' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_DAN_PHUONG' code, 'Xã Đan Phượng' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_DOAI_PHUONG' code, 'Xã Đoài Phương' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_DONG_ANH' code, 'Xã Đông Anh' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_GIA_LAM' code, 'Xã Gia Lâm' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_HA_BANG' code, 'Xã Hạ Bằng' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_HAT_MON' code, 'Xã Hát Môn' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_HOA_LAC' code, 'Xã Hòa Lạc' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_HOA_PHU' code, 'Xã Hòa Phú' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_HOA_XA' code, 'Xã Hòa Xá' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_HOAI_DUC' code, 'Xã Hoài Đức' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_HONG_SON' code, 'Xã Hồng Sơn' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_HONG_VAN' code, 'Xã Hồng Vân' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_HUNG_DAO' code, 'Xã Hưng Đạo' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_HUONG_SON' code, 'Xã Hương Sơn' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_KIEU_PHU' code, 'Xã Kiều Phú' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_KIM_ANH' code, 'Xã Kim Anh' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_LIEN_MINH' code, 'Xã Liên Minh' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_ME_LINH' code, 'Xã Mê Linh' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_MINH_CHAU' code, 'Xã Minh Châu' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_MY_DUC' code, 'Xã Mỹ Đức' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_NAM_PHU' code, 'Xã Nam Phù' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_NGOC_HOI' code, 'Xã Ngọc Hồi' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_NOI_BAI' code, 'Xã Nội Bài' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_O_DIEN' code, 'Xã Ô Diên' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_PHU_CAT' code, 'Xã Phú Cát' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_PHU_DONG' code, 'Xã Phù Đổng' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_PHU_NGHIA' code, 'Xã Phú Nghĩa' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_PHU_XUYEN' code, 'Xã Phú Xuyên' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_PHUC_LOC' code, 'Xã Phúc Lộc' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_PHUC_SON' code, 'Xã Phúc Sơn' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_PHUC_THINH' code, 'Xã Phúc Thịnh' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_PHUC_THO' code, 'Xã Phúc Thọ' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_PHUONG_DUC' code, 'Xã Phượng Dực' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_QUANG_BI' code, 'Xã Quảng Bị' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_QUANG_MINH' code, 'Xã Quang Minh' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_QUANG_OAI' code, 'Xã Quảng Oai' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_QUOC_OAI' code, 'Xã Quốc Oai' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_SOC_SON' code, 'Xã Sóc Sơn' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_SON_DONG' code, 'Xã Sơn Đồng' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_SUOI_HAI' code, 'Xã Suối Hai' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_TAM_HUNG' code, 'Xã Tam Hưng' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_TAY_PHUONG' code, 'Xã Tây Phương' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_THACH_THAT' code, 'Xã Thạch Thất' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_THANH_OAI' code, 'Xã Thanh Oai' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_THANH_TRI' code, 'Xã Thanh Trì' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_THIEN_LOC' code, 'Xã Thiên Lộc' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_THUAN_AN' code, 'Xã Thuận An' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_THU_LAM' code, 'Xã Thư Lâm' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_THUONG_PHUC' code, 'Xã Thượng Phúc' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_THUONG_TIN' code, 'Xã Thường Tín' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_TIEN_THANG' code, 'Xã Tiến Thắng' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_TRAN_PHU' code, 'Xã Trần Phú' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_TRUNG_GIA' code, 'Xã Trung Giã' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_UNG_HOA' code, 'Xã Ứng Hòa' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_UNG_THIEN' code, 'Xã Ứng Thiên' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_VAN_DINH' code, 'Xã Vân Đình' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_VAT_LAI' code, 'Xã Vật Lại' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_VINH_THANH' code, 'Xã Vĩnh Thanh' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_XUAN_MAI' code, 'Xã Xuân Mai' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_YEN_BAI' code, 'Xã Yên Bài' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_YEN_LANG' code, 'Xã Yên Lãng' name FROM dual
UNION ALL SELECT 'HA_NOI_XA_YEN_XUAN' code, 'Xã Yên Xuân' name FROM dual
) t
WHERE NOT EXISTS (SELECT 1 FROM AP_DOMAIN d WHERE d.TYPE = 'VN_WARD' AND d.CODE = t.code);

COMMIT;
