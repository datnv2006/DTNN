PACKAGE PCK_RPT_QUALITY_GRAINS AUTHID DEFINER AS

  FUNCTION FN_DECISION_MATCH(i_doc_id IN NUMBER,i_no IN VARCHAR2,i_date IN DATE) RETURN NUMBER;

  FUNCTION FN_SAFE_DATE(i_value IN VARCHAR2, i_format IN VARCHAR2) RETURN DATE;



  PROCEDURE SP_CLGXK(

    i_org_unit_id IN NUMBER,

    i_time IN DATE,

    i_from_date IN DATE,

    i_to_date IN DATE,

    i_source IN VARCHAR2,

    o_cursor OUT SYS_REFCURSOR,

    i_org_level IN VARCHAR2 DEFAULT NULL,

    i_report_instance_id IN NUMBER DEFAULT NULL,

    i_unit_level IN VARCHAR2 DEFAULT NULL,

    i_lowest_level IN VARCHAR2 DEFAULT NULL,

    i_decision_no IN VARCHAR2 DEFAULT NULL,

    i_decision_date IN DATE DEFAULT NULL);



  PROCEDURE SP_CLTXK(

    i_org_unit_id IN NUMBER,

    i_time IN DATE,

    i_from_date IN DATE,

    i_to_date IN DATE,

    i_source IN VARCHAR2,

    o_cursor OUT SYS_REFCURSOR,

    i_org_level IN VARCHAR2 DEFAULT NULL,

    i_decision_no IN VARCHAR2 DEFAULT NULL,

    i_decision_date IN DATE DEFAULT NULL,

    i_report_instance_id IN NUMBER DEFAULT NULL);



  PROCEDURE SP_HHG(

    i_org_unit_id IN NUMBER,

    i_import_year IN DATE,

    i_export_year IN DATE,

    i_source IN VARCHAR2,

    o_cursor OUT SYS_REFCURSOR,

    i_org_level IN VARCHAR2 DEFAULT NULL,

    i_report_instance_id IN NUMBER DEFAULT NULL,
    i_decision_no IN VARCHAR2 DEFAULT NULL,
    i_decision_date IN DATE DEFAULT NULL);



  PROCEDURE SP_HHT(

    i_org_unit_id IN NUMBER,

    i_import_year IN DATE,

    i_export_year IN DATE,

    i_source IN VARCHAR2,

    o_cursor OUT SYS_REFCURSOR,

    i_org_level IN VARCHAR2 DEFAULT NULL,

    i_report_instance_id IN NUMBER DEFAULT NULL,
    i_decision_no IN VARCHAR2 DEFAULT NULL,
    i_decision_date IN DATE DEFAULT NULL);



  PROCEDURE SP_GHH(

    i_org_unit_id IN NUMBER,

    i_time IN DATE,

    o_cursor OUT SYS_REFCURSOR);



  PROCEDURE SP_THH(

    i_org_unit_id IN NUMBER,

    i_time IN DATE,

    o_cursor OUT SYS_REFCURSOR);



  PROCEDURE SP_DON_VI(i_org_unit_id IN NUMBER, o_cursor OUT SYS_REFCURSOR);

  PROCEDURE SP_DON_VI_KHO(i_warehouse_id IN NUMBER, o_cursor OUT SYS_REFCURSOR);

END PCK_RPT_QUALITY_GRAINS;