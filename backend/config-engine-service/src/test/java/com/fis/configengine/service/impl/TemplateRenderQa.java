package com.fis.configengine.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.file.document.DocxTemplateFiller;
import com.fis.file.document.model.DocxFillData;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Operational visual-QA fixture generator. Arguments: template folder, mapping JSON, output folder.
 * Uses the production filler/conditional/rich-text code; does not access services or a database.
 */
public final class TemplateRenderQa {
    public static void main(String[] args) throws Exception {
        Path source=Path.of(args[0]), output=Path.of(args[2]);Files.createDirectories(output);
        JsonNode mappings=new ObjectMapper().readTree(Path.of(args[1]).toFile());
        for(String code:new String[]{"LNK","BBXNKL","BBDC","BKCH","BCKQ","BBGN"}) {
            String[] variants=code.equals("BKCH")?new String[]{"EXPERT","NO_SCALE","BOTH"}
                    :code.equals("BCKQ")||code.equals("BBGN")?new String[]{"IMPORT","EXPORT"}:new String[]{"IMPORT"};
            for(String variant:variants) {
                DocxFillData data=DocxFillData.create();Map<String,String> html=new LinkedHashMap<>();
                Map<String,Map<String,String>> grids=new LinkedHashMap<>();
                for(JsonNode field:mappings.get(code)) {
                    String token=field.path("PLACEHOLDER").asText(),key=field.path("FIELD_KEY").asText();
                    String grid=field.path("GRID_KEY").asText("");String transform=field.path("TRANSFORM").asText("");
                    String value=sample(key);
                    if(transform.equals("NUMBER_TO_WORDS"))value="Mười tám triệu đồng";
                    if(transform.equals("NUMBER_TO_TEXT"))value="Một nghìn hai trăm phẩy năm";
                    if(transform.equals("ROW_INDEX"))value="1";
                    if(transform.equals("HTML")) {
                        value="QA_RICH_REPORT";
                        html.put(value,"<p class='ql-align-center'><strong>KẾT QUẢ CÔNG TÁC NHẬP HÀNG</strong></p>"
                                +"<p>Chi cục báo cáo kết quả thực hiện kế hoạch nhập hàng dự trữ quốc gia năm 2026.</p>"
                                +"<ol><li>Đã hoàn tất hồ sơ nhập kho.</li><li>Chất lượng hàng hóa đáp ứng yêu cầu.</li></ol>"
                                +"<table><tr><th>Tên hàng</th><th>Số lượng (kg)</th></tr><tr><td>Gạo tẻ</td><td>1.200,5</td></tr></table>");
                    }
                    if(grid.isBlank())data.put(token,value);else grids.computeIfAbsent(grid,g->new LinkedHashMap<>()).put(token,value);
                }
                grids.forEach((grid,row)-> { data.declareGrid(grid,row.keySet());data.addGridRow(grid,row);if(!code.equals("LNK"))data.addGridRow(grid,row); });
                Map<String,String> context=Map.of("DIRECTION",variant.equals("EXPORT")?"EXPORT":"IMPORT","METHOD","NHAP_DTHAU",
                        "WEIGH_METHOD_EXPERT",variant.equals("NO_SCALE")?"false":"true",
                        "WEIGH_METHOD_NO_SCALE",variant.equals("EXPERT")?"false":"true");
                byte[] selected=DocxTemplateBlocks.select(Files.readAllBytes(source.resolve(code+".docx")),context);
                byte[] rendered=DocxRichTextBlocks.insert(new DocxTemplateFiller().fill(selected,data),html);
                String xml=DocxTemplateBlocksTest.part(rendered,"word/document.xml");
                if(xml.contains("${")||xml.contains("QA_RICH_REPORT"))throw new AssertionError("Unresolved template token: "+code+variant);
                Files.write(output.resolve(code+"-"+variant+".docx"),rendered);
                System.out.println("Rendered "+code+"-"+variant);
            }
        }
    }

    private static String sample(String key) {
        if(java.util.Set.of("CREATOR","CHIEF_ACCOUNTANT","GOODS_MGMT_HEAD","QUALITY_HEAD","BRANCH_LEADER","KEEPER").contains(key))return "Nguyễn Văn An";
        if(key.equals("GOVERNING_AGENCY"))return "CỤC DỰ TRỮ NHÀ NƯỚC";
        if(key.equals("ORG_UNIT_NAME"))return "CHI CỤC DỰ TRỮ NHÀ NƯỚC KHU VỰC I";
        if(key.equals("WAREHOUSE_PROVINCE"))return "Hà Nội";
        if(key.equals("GOODS_SYMBOL"))return "GT05";
        if(key.equals("GOODS_NAME"))return "Gạo tẻ";
        if(key.equals("BROKEN_RATIO"))return "5% tấm";
        if(key.equals("CROP_SEASON"))return "Đông Xuân";
        if(key.equals("ORIGIN"))return "Việt Nam";
        if(key.equals("LINE_NOTE"))return "";
        if(key.equals("COMPARTMENT_NAME")||key.equals("COMPARTMENT_ID"))return "Ngăn A1";
        if(key.equals("LOT_ID"))return "Lô 01";
        if(key.equals("STOREHOUSE_ID"))return "Nhà kho A";
        if(key.equals("WAREHOUSE_TYPE"))return "Kho kín";
        if(key.contains("ADDRESS"))return "Hà Nội";
        if(key.equals("MEMBER_ORG"))return "Điểm kho";
        if(key.equals("BUDGET_REL_CODE"))return "1234567";
        if(key.equals("VEHICLE_NO"))return "29H-12345";
        if(key.equals("TRAILER_NO"))return "29R-12345";
        if(key.equals("WEIGH_CODE"))return "MC-01";
        if(key.equals("BAG_TARE_WEIGHT"))return "0,25";
        if(key.equals("NOSCALE_NET_WEIGHT_TEXT"))return "Một nghìn hai trăm phẩy năm ki lô gam";
        if(key.equals("PLAN_YEAR")||key.equals("IMPORT_YEAR"))return "2026";
        if(key.endsWith("_DATE")||key.contains("TIME"))return "ngày 21 tháng 10 năm 2026";
        if(key.contains("AMOUNT"))return "18.000.000";
        if(key.contains("QTY")||key.contains("WEIGHT"))return "1.200,5";
        if(key.contains("PRICE"))return "15.000";
        if(key.equals("UOM"))return "kg";
        if(key.contains("POSITION"))return "Phụ trách điểm kho";
        if(key.contains("NAME")&&!key.contains("GOODS"))return "Nguyễn Văn An";
        if(key.contains("GOODS"))return "Gạo tẻ 5% tấm, Đông Xuân, 2026, Việt Nam";
        if(key.contains("NO"))return "03/2026/CCKV1";
        if(key.contains("WAREHOUSE")||key.contains("STOREHOUSE")||key.contains("SITE"))return "Điểm kho Hà Nội";
        if(key.contains("PROVINCE")||key.contains("PLACE")||key.contains("LOCATION"))return "Hà Nội";
        if(key.contains("ORG")||key.contains("AGENCY"))return "CHI CỤC DỰ TRỮ NHÀ NƯỚC KHU VỰC I";
        if(key.contains("CONTENT")||key.contains("ABSTRACT"))return "Về việc nhập hàng dự trữ quốc gia theo kế hoạch năm 2026";
        if(key.contains("SIGN")||key.equals("CREATOR")||key.contains("LEADER")||key.contains("HEAD")||key.equals("KEEPER"))return "Nguyễn Văn An";
        return "Thông tin kiểm tra mẫu in";
    }
}
