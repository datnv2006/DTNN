import java.nio.file.*;
import java.math.BigDecimal;
import java.sql.DriverManager;
import java.util.*;
import net.sf.jasperreports.engine.*;
import net.sf.jasperreports.engine.data.JRMapCollectionDataSource;
import net.sf.jasperreports.engine.export.ooxml.JRXlsxExporter;
import net.sf.jasperreports.export.*;

/** Compile the live template, fill explicit hierarchy fixtures and optional read-only Oracle cases. */
public class MaintenanceLayoutCheck {
  static Map<String,Object> parameters(JasperReport report,String level,Long goods) {
    var p=new HashMap<String,Object>();
    for(JRParameter parameter:report.getParameters())if(!parameter.isSystemDefined())p.put(parameter.getName(),null);
    p.put("p_OrgUnitId",5L);p.put("p_TenHang",goods);p.put("p_TIME",java.sql.Date.valueOf("2026-11-01"));
    p.put("p_NguoiLap","Nguyễn Văn An");p.put("p_DiaDanh","Hà Nội");p.put("p_NgayDuyet",java.sql.Date.valueOf("2026-10-26"));
    var header=new HashMap<String,Object>();
    header.put("NAME","CỤC DỰ TRỮ NHÀ NƯỚC");header.put("ORG_LEVEL",Map.of("DEPT","CUC","BRANCH","CHI_CUC","SITE","DIEM_KHO","BUILDING","KHO").get(level));
    header.put("SIGN_PLACE","Hà Nội");header.put("BRANCH_NAME",level.equals("DEPT")?null:"CHI CỤC DỰ TRỮ NHÀ NƯỚC KHU VỰC I");
    header.put("SITE_CODE",Set.of("SITE","BUILDING").contains(level)?"ĐK1.KV1":null);
    p.put("QA_HEADER_ROWS",List.of(header));
    p.put("QA_GOODS_ROWS",List.of(Map.of("GOODS_NAME",goods==null||goods==0L?"Tất cả":"Nhà bạt cứu sinh")));
    return p;
  }
  static List<Map<String,?>> rows(JasperReport report,String scope) {
    var data=new ArrayList<Map<String,Object>>();
    for(int i=0;i<3;i++) {
      if((scope.equals("parent")||scope.equals("site"))&&i==2|| (scope.equals("leaf")||scope.equals("building"))&&i!=0)continue;
      var r=new HashMap<String,Object>();for(JRField f:report.getFields())r.put(f.getName(),null);
      r.put("C1",String.valueOf(i+1));r.put("C2",i==2?"Kho Đông Anh":"Kho Từ Liêm");r.put("C3",i==2?"Chiếc":"Bộ");r.put("GOODS_UOM",r.get("C3"));
      r.put("C4",new String[]{"6","9","4"}[i]);r.put("QTY",new BigDecimal((String)r.get("C4")));
      r.put("C5",i==0?"03/04/2020":"07/05/2021");r.put("C6","14/11/2026");r.put("C7","18/10/2026");
      r.put("BRANCH_PATH","Chi cục khu vực I");r.put("SITE_PATH",i==2?"Điểm kho ĐK2.KV1":"Điểm kho ĐK1.KV1");r.put("BUILDING_PATH",r.get("C2"));
      r.put("GOODS_PATH",i==2?"Phao áo cứu sinh":"Nhà bạt cứu sinh");r.put("TYPE_PATH",i==2?null:i==0?"Nhà bạt loại 24,5 m²":"Nhà bạt loại 16,5 m²");
      r.put("ROW_LEVEL","LOT");r.put("LOT_KEY","LOT-"+i);r.put("GOODS_KEY","GOOD-"+i);r.put("ROW_KEY","ROW-"+i);
      r.put("DATA_DATE",java.sql.Date.valueOf("2026-11-14"));r.put("BRANCH_STT","1");
      r.put("GOODS_STT",i==2?"2":"1");r.put("TYPE_STT",i==0?"1.1":"1.2");
      data.add(r);
    }
    for(var r:data)for(var aggregate:Map.of("BRANCH_QTY",List.of("BRANCH_PATH"),"GOODS_QTY",List.of("BRANCH_PATH","GOODS_PATH"),
        "TYPE_QTY",List.of("BRANCH_PATH","GOODS_PATH","TYPE_PATH"),"SITE_QTY",List.of("BRANCH_PATH","GOODS_PATH","TYPE_PATH","SITE_PATH")).entrySet()) {
      var total=data.stream().filter(other->aggregate.getValue().stream().allMatch(k->Objects.equals(r.get(k),other.get(k))))
        .map(other->(BigDecimal)other.get("QTY")).reduce(BigDecimal.ZERO,BigDecimal::add);r.put(aggregate.getKey(),total);
    }
    return new ArrayList<>(data);
  }
  static void export(JasperPrint print,Path out,String name) throws Exception {
    if(print.getPages().isEmpty())throw new IllegalStateException("No pages: "+name);
    JasperExportManager.exportReportToPdfFile(print,out.resolve(name+".pdf").toString());
    var exporter=new JRXlsxExporter();exporter.setExporterInput(new SimpleExporterInput(print));
    exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(out.resolve(name+".xlsx").toFile()));exporter.exportReport();
    System.out.println(name+" PDF pages="+print.getPages().size()+"; XLSX exported");
  }
  public static void main(String[] args) throws Exception {
    var original=JasperCompileManager.compileReport(args[0]);var fixture=JasperCompileManager.compileReport(args[1]);
    Path out=Path.of(args[2]);Files.createDirectories(out);
    for(String scenario:List.of("branch","parent","leaf","site","building","empty-all","empty-root","empty-goods")) {
      Long goods=scenario.equals("empty-root")?Long.valueOf(0):Set.of("parent","leaf","empty-goods").contains(scenario)?Long.valueOf(1001):null;
      String level=scenario.equals("site")?"SITE":scenario.equals("building")?"BUILDING":"BRANCH";
      var data=scenario.startsWith("empty")?List.<Map<String,?>>of():rows(fixture,scenario);
      export(JasperFillManager.fillReport(fixture,parameters(fixture,level,goods),new JRMapCollectionDataSource(data)),out,scenario);
    }
    if(System.getenv("DB_PASSWORD")!=null) {
      try(var connection=DriverManager.getConnection("jdbc:oracle:thin:@//10.15.24.105:1521/orcl","dtnn_business",System.getenv("DB_PASSWORD"))) {
        connection.setAutoCommit(false);try(var statement=connection.createStatement()){statement.execute("SET TRANSACTION READ ONLY");}
        for(String scenario:List.of("live-all","live-root","live-goods")) {
          Long goods=scenario.equals("live-root")?Long.valueOf(0):scenario.equals("live-goods")?Long.valueOf(25):null;
          export(JasperFillManager.fillReport(original,parameters(original,"DEPT",goods),connection),out,scenario);
        }
        connection.rollback();
      }
    }
  }
}
