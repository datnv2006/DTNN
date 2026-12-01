import java.nio.file.*;
import java.math.BigDecimal;
import java.util.*;
import net.sf.jasperreports.engine.*;
import net.sf.jasperreports.engine.data.JRMapCollectionDataSource;
import net.sf.jasperreports.engine.export.ooxml.JRXlsxExporter;
import net.sf.jasperreports.export.*;

/** Compile every real asset, then fill query-free fixture copies for PDF/XLSX layout QA. */
public class TemplateLayoutCheck {
  public static void main(String[] args) throws Exception {
    Path original=Path.of(args[0]),fixtures=Path.of(args[1]),out=Path.of(args[2]);Files.createDirectories(out);
    try(var files=Files.list(original)) {
      for(Path file:files.filter(p->p.toString().endsWith(".jrxml")).sorted().toList()) {
        JasperReport real=JasperCompileManager.compileReport(file.toString());
        String code=real.getName();
        JasperReport report=JasperCompileManager.compileReport(fixtures.resolve(file.getFileName()).toString());
        for(String level:code.equals("CLGXK")?List.of("BRANCH","SITE","DEPT"):List.of("BRANCH")) {
          Map<String,Object> p=new HashMap<>();
          for(JRParameter parameter:report.getParameters()) {
            if(parameter.isSystemDefined())continue;
            String cls=parameter.getValueClassName(),name=parameter.getName();Object v=null;
            if(cls.equals("java.util.Date"))v=java.sql.Date.valueOf(name.equals("p_NamNhap")?"2024-01-01":name.equals("p_NamXuat")?"2025-01-01":"2026-04-01");
            else if(cls.equals("java.lang.Long"))v=16L;
            else if(cls.equals("java.lang.Integer"))v=1;
            else if(cls.equals("java.lang.String"))v="";
            p.put(name,v);
          }
          p.put("p_CHUKYBC",code.equals("CLBQM")?"Q":Set.of("GHH","THH","VTHHLK","VTDHBH").contains(code)?"T":"N");
          p.put("p_SoQD","123/QĐ-DTNN");p.put("p_DotNhap","1");
          p.put("FIS_REPORT_CODE",code+"/001/2026/CC-HN");p.put("p_SoBaoCao",code+"/001/2026/CC-HN");
          p.put("p_DiaDanh","Hà Nội");p.put("p_NguoiLap","Nguyễn Văn An");p.put("p_NguoiKiemTra","Trần Văn Bình");p.put("p_ThuTruong","Lê Văn Cường");
          String displayLevel=Map.of("DEPT","CUC","BRANCH","CHI_CUC","SITE","DIEM_KHO").get(level);
          p.put("QA_HEADER_ROWS",List.of(Map.of("NAME",level.equals("SITE")?"ĐIỂM KHO HÀ NỘI":"CHI CỤC DỰ TRỮ NHÀ NƯỚC HÀ NỘI","ORG_LEVEL",displayLevel,
              "SIGN_PLACE","Hà Nội","BRANCH_NAME","CHI CỤC DỰ TRỮ NHÀ NƯỚC HÀ NỘI","SITE_CODE","HN","GOODS_NAME","Muối","DISPLAY_LABEL","Điểm kho Hà Nội")));
          List<Map<String,?>> rows=new ArrayList<>();
          for(int n=1;n<=2;n++) {
            Map<String,Object> r=new HashMap<>();
            for(JRField field:report.getFields()) {
              String cls=field.getValueClassName();
              r.put(field.getName(),cls.equals("java.math.BigDecimal")?new BigDecimal("12.5"):cls.equals("java.util.Date")?java.sql.Date.valueOf("2026-04-01"):"");
            }
            r.putAll(Map.of("STT",String.valueOf(n),"LOCATION_NAME","Ngăn kho A"+n,"GOODS_NAME",code.equals("THH")?"Thóc":"Gạo","PRODUCTION_YEAR","2024","ORIGIN","Việt Nam","KEEPER","Nguyễn Văn An"));
            r.putAll(Map.of("BRANCH_PATH","1|Chi cục Hà Nội","SITE_PATH","1|2|Điểm kho Hà Nội","BUILDING_PATH","1|2|3|Kho A","ROW_LEVEL","LOT","SELECTED_LEVEL",level,"GOODS_UOM","Tấn","BRANCH_STT","1","SITE_STT","1","BUILDING_STT","1"));
            r.putAll(Map.of("GOODS_PATH","Muối","TYPE_PATH","Loại A","LOT_KEY","L"+n,"COMPARTMENT_KEY","N"+n,"GOODS_KEY","G1","ROW_KEY","R"+n,"IMPORT_DATE","08/04/2024","EXPORT_DATE","09/04/2025","EXPIRY_DATE","08/10/2025","LAST_CHECK","09/04/2026"));
            for(int i=1;i<=20;i++)if(r.containsKey("C"+i))r.put("C"+i,"12.5");
            if(r.containsKey("C2")) {
              r.put("C1",String.valueOf(n));r.put("C2","Ngăn kho A"+n);r.put("C3",code.equals("HHM")?"Nguyễn Văn An":code.startsWith("VT")?"Tấn":"12.5");
              for(int i:new int[]{5,6,7})if(Set.of("VTHHLK","VTDHBH").contains(code))r.put("C"+i,"08/04/2026");
            }
            var dateFields=java.util.regex.Pattern.compile("LocalDate.parse\\(\\$F\\{([^}]+)}").matcher(Files.readString(file));
            while(dateFields.find())r.put(dateFields.group(1),"08/04/2026");
            r.put("GOODS_STT","1");r.put("TYPE_STT","1");
            rows.add(r);
          }
          JasperPrint print=JasperFillManager.fillReport(report,p,new JRMapCollectionDataSource(rows));
          String name=code+"-"+level;Path pdf=out.resolve(name+".pdf");
          JasperExportManager.exportReportToPdfFile(print,pdf.toString());
          var exporter=new JRXlsxExporter();exporter.setExporterInput(new SimpleExporterInput(print));
          exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(out.resolve(name+".xlsx").toFile()));
          exporter.exportReport();
          if(print.getPages().isEmpty())throw new IllegalStateException("No pages: "+name);
          System.out.println(name+" compiled; PDF pages="+print.getPages().size()+"; XLSX exported");
        }
      }
    }
  }
}
