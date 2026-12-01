PACKAGE PCK_RPT_QUALITY_STORAGE AS
  -- i_source: NULL = Lập bước 1 · 0/SYSTEM = dữ liệu hệ thống · 1/SIGNED = dữ liệu đã ký (Bảng T5)
  PROCEDURE SP_CLBQG(
    i_org_unit_id        IN NUMBER,     -- WAREHOUSE_ID của đơn vị
    i_period_type        IN VARCHAR2,   -- p_CHUKYBC: T / Q
    i_time               IN DATE,       -- p_TIME: một ngày trong kỳ
    i_source             IN VARCHAR2,   -- p_NguonDL
    i_org_level          IN VARCHAR2,   -- p_CapDonVi (biểu mẫu luôn chi tiết tới lô — FR-024, không dùng)
    i_report_instance_id IN NUMBER,     -- FIS_REPORT_INSTANCE_ID: đọc lại số liệu đã chụp của bản
    i_lowest_level       IN VARCHAR2,   -- FIS_LOWEST_LEVEL (SITE)
    o_cursor             OUT SYS_REFCURSOR);

  -- Thóc: cùng tham số và cùng luồng với SP_CLBQG
  PROCEDURE SP_CLBQT(
    i_org_unit_id        IN NUMBER,     -- WAREHOUSE_ID của đơn vị
    i_period_type        IN VARCHAR2,   -- p_CHUKYBC: T / Q
    i_time               IN DATE,       -- p_TIME: một ngày trong kỳ
    i_source             IN VARCHAR2,   -- p_NguonDL
    i_org_level          IN VARCHAR2,   -- p_CapDonVi (biểu mẫu luôn chi tiết tới lô — FR-024, không dùng)
    i_report_instance_id IN NUMBER,     -- FIS_REPORT_INSTANCE_ID: đọc lại số liệu đã chụp của bản
    i_lowest_level       IN VARCHAR2,   -- FIS_LOWEST_LEVEL (SITE)
    o_cursor             OUT SYS_REFCURSOR);
END PCK_RPT_QUALITY_STORAGE;