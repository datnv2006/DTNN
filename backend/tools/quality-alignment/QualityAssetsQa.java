package com.fis.configengine.service.quality;

import io.github.cdimascio.dotenv.Dotenv;
import org.jasypt.encryption.pbe.PooledPBEStringEncryptor;
import org.jasypt.encryption.pbe.config.SimpleStringPBEConfig;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import java.net.URI;
import java.nio.file.*;
import java.util.Map;
import java.util.regex.Pattern;

/** Explicit operational read of the two configured templates/workflow files. Never logs credentials. */
public final class QualityAssetsQa {
    public static void main(String[] args) throws Exception {
        Path root=Path.of(args[0]),out=Path.of(args[1]);Files.createDirectories(out);
        String master=Dotenv.configure().directory(root.resolve("library/fis-core/src/main/resources").toString()).load().get("MASTER_PASSWORD");
        var config=new SimpleStringPBEConfig();config.setPassword(master);config.setAlgorithm("PBEWITHHMACSHA512ANDAES_256");
        config.setKeyObtentionIterations("100000");config.setPoolSize("1");config.setProviderName("SunJCE");
        config.setSaltGeneratorClassName("org.jasypt.salt.RandomSaltGenerator");config.setIvGeneratorClassName("org.jasypt.iv.RandomIvGenerator");
        config.setStringOutputType("base64");var crypt=new PooledPBEStringEncryptor();crypt.setConfig(config);
        String yml=Files.readString(root.resolve("config-engine-service/src/main/resources/backend.yml"));
        String access=decrypt(yml,"access-key",crypt),secret=decrypt(yml,"secret-key",crypt);
        try(var s3=S3Client.builder().region(Region.US_EAST_1).endpointOverride(URI.create("http://10.15.24.200:7480"))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(access,secret)))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build()).build()) {
            Map<String,String> files=Map.of("BBBGHSO.docx","category/doc-templates/quality-md-20261023/BBBGHSO-0e6b996e1ffc8168.docx",
                    "PKNCL.docx","category/doc-templates/quality-md-20261023/PKNCL-d134545064885e17.docx",
                    "QLCL_HANDOVER.bpmn20.xml","category/workflow-drafts/QLCL_HANDOVER.bpmn20.xml",
                    "QLCL_LAB.bpmn20.xml","category/workflow-drafts/QLCL_LAB.bpmn20.xml");
            for(var e:files.entrySet()) {
                byte[] bytes=s3.getObjectAsBytes(b->b.bucket("ims").key(e.getValue())).asByteArray();
                Files.write(out.resolve(e.getKey()),bytes);System.out.println("Downloaded "+e.getKey()+" ("+bytes.length+" bytes)");
            }
        }
        String snapshot=System.getenv("QUALITY_QA_SNAPSHOT");
        if(snapshot!=null && !snapshot.isBlank()) renderFixtures(Path.of(snapshot),out);
    }

    private static void renderFixtures(Path snapshot,Path out) throws Exception {
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper();var data=mapper.readTree(snapshot.toFile());
        String password=System.getenv("DB_PASSWORD");
        if(password==null)throw new IllegalStateException("DB_PASSWORD is required for read-only template QA");
        try(var connection=java.sql.DriverManager.getConnection("jdbc:oracle:thin:@10.15.24.105:1521/orcl","dtnn_business",password)) {
            connection.setAutoCommit(false);
            connection.createStatement().execute("SET TRANSACTION READ ONLY");
            var jdbc=new org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate(new org.springframework.jdbc.datasource.SingleConnectionDataSource(connection,true));
            var service=new QualityDocumentService(mapper,jdbc);
            String lot=jdbc.queryForList("SELECT TO_CHAR(w.WAREHOUSE_ID) FROM WAREHOUSE w WHERE w.WH_LEVEL='LOT' AND w.STATUS=1 "
                    +"AND 4=(SELECT COUNT(DISTINCT p.WH_LEVEL) FROM WAREHOUSE p WHERE p.WH_LEVEL IN ('SITE','BUILDING','COMPARTMENT','LOT') "
                    +"START WITH p.WAREHOUSE_ID=w.WAREHOUSE_ID CONNECT BY NOCYCLE PRIOR p.PARENT_ID=p.WAREHOUSE_ID) ORDER BY w.WAREHOUSE_ID",Map.of(),String.class).get(0);
            var nodes=jdbc.queryForList("SELECT WH_LEVEL,WAREHOUSE_ID FROM WAREHOUSE START WITH WAREHOUSE_ID=:id CONNECT BY NOCYCLE PRIOR PARENT_ID=WAREHOUSE_ID",Map.of("id",Long.valueOf(lot)));
            Path rendered=out.resolve("filled");Files.createDirectories(rendered);
            for(String code:new String[]{"BBBGHSO","PKNCL"}) for(String goods:new String[]{"GAO","THOC","MUOI","BLANK"}) {
                long id=code.equals("BBBGHSO") ? 276:394;
                var attrs=new java.util.LinkedHashMap<String,String>();
                if(!goods.equals("BLANK")) {
                    for(var f:data.path("DOC_TYPE_FIELD")) if(f.path("DOC_TYPE_ID").asLong()==id && f.path("GRID_KEY").isNull()) {
                        String expr=f.path("DEFAULT_EXPR").asText("");
                        if(expr.matches("[0-9]+")) attrs.put(f.path("FIELD_KEY").asText(),expr);
                        else if(expr.startsWith("'") && expr.endsWith("'"))attrs.put(f.path("FIELD_KEY").asText(),expr.substring(1,expr.length()-1));
                    }
                    attrs.putAll(Map.of("GOODS_CATEGORY",code.equals("BBBGHSO")?goods:goods.equals("GAO")?"Gạo":goods.equals("THOC")?"Thóc":"Muối",
                            "GOODS_GROUP",goods.equals("MUOI")?"MUOI":"LT","DOC_DATE","2026-10-24","SAMPLING_DATE","2026-10-24",
                            "LOT_FULL_DATE","2026-10-23","LAB_TEST_DATE","2026-10-24","STORED_QTY","25000","STOREKEEPER_NAME","Nguyễn Văn Minh"));
                    attrs.putAll(Map.of("SUPPLIER_NAME","Công ty TNHH Thương mại Hòa Bình","PACKAGE_NAME","Gói thầu số 30",
                            "ISSUE_PLACE","phòng Kỹ thuật bảo quản, Chi cục DTNN khu vực I","RESULT","0","CRITERIA_BASIS","CONTRACT",
                            "BBBGHS_SAMPLE_TOTAL","3","BBBGHS_BAG_TOTAL","2","BBBGHS_SAMPLE_HANDOVER_QTY","1","BBBGHS_BAG_HANDOVER_QTY","1"));
                    Map<String,String> levels=Map.of("SITE","WAREHOUSE_ID","BUILDING","STOREHOUSE_ID","COMPARTMENT","COMPARTMENT_ID","LOT","LOT_ID");
                    nodes.forEach(n->{String key=levels.get(n.get("WH_LEVEL"));if(key!=null)attrs.put(key,n.get("WAREHOUSE_ID").toString());});
                }
                var grids=new java.util.LinkedHashMap<String,Map<Integer,Map<String,String>>>();
                if(!goods.equals("BLANK")) {
                    if(code.equals("BBBGHSO")) {
                        grids.put("RECEIVER_REPS",Map.of(1,Map.of("MEMBER_NAME","Nguyễn Văn An","MEMBER_POSITION","Chuyên viên Phòng KTBQ","IS_SIGNER","1")));
                        grids.put("WAREHOUSE_REPS",Map.of(1,Map.of("MEMBER_NAME","Trần Văn Bình","MEMBER_POSITION","Lãnh đạo Điểm kho","IS_SIGNER","1")));
                        grids.put("DELIVERER_REPS",Map.of(1,Map.of("MEMBER_NAME","Lê Văn Cường","MEMBER_POSITION","Giám đốc","IS_SIGNER","1")));
                    } else {
                        grids.put("CRITERIA_SENSORY",Map.of(1,Map.of("CRITERIA_NAME","Màu sắc","CRITERIA_REQUIREMENT","Đặc trưng của sản phẩm","CRITERIA_VALUE","0","CRITERIA_RESULT","0","TEST_METHOD","Cảm quan")));
                        grids.put("CRITERIA_TECH",Map.of(1,Map.of("CRITERIA_NAME","Độ ẩm","CRITERIA_REQUIREMENT","Không lớn hơn 14%","CRITERIA_VALUE","13,5","CRITERIA_RESULT","0","UOM","%","TEST_METHOD","Theo QCVN áp dụng")));
                        grids.put("DOSSIER_DOC",Map.of(1,Map.of("ATTACH_DOC_TYPE","CHUNG_THU_GD","ATTACH_DOC_NO","CT-001/2026","ATTACH_DOC_ISSUE_DATE","2026-10-23","ATTACH_DOC_ISSUER","Vinacontrol")));
                    }
                }
                var config=new com.fis.configengine.dto.DocTypeConfigDto();var rule=new com.fis.configengine.dto.DocFieldRuleConfigDto();
                rule.setRuleKind("QUALITY_POLICY");rule.setRuleParam("{\"kind\":\""+(code.equals("BBBGHSO")?"HANDOVER":"LAB")+"\",\"processKey\":\"QA\"}");config.setRules(java.util.List.of(rule));
                service.preparePrint(config,attrs,grids,Map.of());
                var fill=com.fis.file.document.model.DocxFillData.create();var mapped=new java.util.LinkedHashMap<String,java.util.List<com.fasterxml.jackson.databind.JsonNode>>();
                for(var tf:data.path("DOC_TEMPLATE_FIELD")) if(tf.path("DOC_TYPE_ID").asLong()==id && tf.path("STATUS").asInt()==1) {
                    String grid=tf.path("GRID_KEY").asText("");
                    if(!grid.isEmpty()) {mapped.computeIfAbsent(grid,k->new java.util.ArrayList<>()).add(tf);continue;}
                    String key=tf.path("FIELD_KEY").asText();String value=attrs.get(key);
                    if(tf.path("SOURCE_KIND").asText().equals("HEADER") && key.equals("DOC_NO"))value=goods.equals("BLANK")?"":code+"-0001-2026-CCKV1-QLCL";
                    fill.put(tf.path("PLACEHOLDER").asText(),display(value,tf));
                }
                for(var entry:mapped.entrySet()) {
                    var keys=entry.getValue().stream().map(tf->tf.path("PLACEHOLDER").asText()).toList();
                    fill.declareGrid(entry.getKey(),keys);
                    for(var row:grids.getOrDefault(entry.getKey(),Map.of()).values()) {
                        var values=new java.util.LinkedHashMap<String,String>();
                        for(var tf:entry.getValue())values.put(tf.path("PLACEHOLDER").asText(),display(row.get(tf.path("FIELD_KEY").asText()),tf));
                        fill.addGridRow(entry.getKey(),values);
                    }
                }
                byte[] bytes=new com.fis.file.document.DocxTemplateFiller().fill(Files.readAllBytes(out.resolve(code+".docx")),fill);
                Files.write(rendered.resolve(code+"-"+goods+".docx"),bytes);
                System.out.println("Rendered fixture "+code+"-"+goods);
            }
            connection.rollback();
        }
    }
    private static String display(String value,com.fasterxml.jackson.databind.JsonNode tf) {
        if(value==null || value.isBlank())return tf.path("DEFAULT_TEXT").asText("");
        String pattern=tf.path("FORMAT_PATTERN").asText("");
        try {if(!pattern.isBlank())return new java.text.DecimalFormat(pattern).format(new java.math.BigDecimal(value));}catch(Exception ignored){}
        try {if(tf.path("TRANSFORM").asText("").contains("DATE_VI"))return java.time.LocalDate.parse(value).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));}catch(Exception ignored){}
        return value;
    }
    private static String decrypt(String yml,String key,PooledPBEStringEncryptor crypt) {
        var m=Pattern.compile("\\b"+key+":.*?ENC\\(v2:([^)]*)\\)").matcher(yml);
        if(!m.find())throw new IllegalStateException("Missing encrypted "+key);
        return crypt.decrypt(m.group(1));
    }
}
