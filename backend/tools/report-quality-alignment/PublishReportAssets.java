import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.jasypt.encryption.pbe.PooledPBEStringEncryptor;
import org.jasypt.encryption.pbe.config.SimpleStringPBEConfig;

/** Publish only new content-addressed template keys, then verify the downloaded bytes. */
public class PublishReportAssets {
  static byte[] hmac(byte[] key,String text) throws Exception {
    var m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(key,"HmacSHA256"));return m.doFinal(text.getBytes(StandardCharsets.UTF_8));
  }
  static String hash(byte[] b) throws Exception {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));}
  static String decrypt(String yml,String key,PooledPBEStringEncryptor crypt) {
    var m=Pattern.compile("\\b"+key+":.*?ENC\\(v2:([^)]*)\\)").matcher(yml);
    if(!m.find())throw new IllegalStateException("Encrypted storage configuration missing: "+key);
    return crypt.decrypt(m.group(1));
  }
  static HttpResponse<byte[]> request(HttpClient client,URI uri,String method,byte[] bytes,String access,String secret) throws Exception {
    String stamp=DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC).format(Instant.now()),date=stamp.substring(0,8);
    String payload=hash(bytes),headers="host:"+uri.getAuthority()+"\nx-amz-content-sha256:"+payload+"\nx-amz-date:"+stamp+"\n";
    String signed="host;x-amz-content-sha256;x-amz-date",scope=date+"/us-east-1/s3/aws4_request";
    String canonical=method+"\n"+uri.getRawPath()+"\n\n"+headers+"\n"+signed+"\n"+payload;
    String toSign="AWS4-HMAC-SHA256\n"+stamp+"\n"+scope+"\n"+hash(canonical.getBytes(StandardCharsets.UTF_8));
    byte[] signing=hmac(hmac(hmac(hmac(("AWS4"+secret).getBytes(StandardCharsets.UTF_8),date),"us-east-1"),"s3"),"aws4_request");
    String auth="AWS4-HMAC-SHA256 Credential="+access+"/"+scope+", SignedHeaders="+signed+", Signature="+HexFormat.of().formatHex(hmac(signing,toSign));
    var builder=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30)).header("x-amz-date",stamp).header("x-amz-content-sha256",payload).header("Authorization",auth);
    if(method.equals("PUT"))builder.header("If-None-Match","*").header("Content-Type","application/xml").PUT(HttpRequest.BodyPublishers.ofByteArray(bytes));
    else builder.GET();
    return client.send(builder.build(),HttpResponse.BodyHandlers.ofByteArray());
  }
  public static void main(String[] args) throws Exception {
    Path repo=Path.of(args[0]),plan=Path.of(args[1]),templates=repo.resolve("tools/report-quality-alignment/templates");
    String master=Files.readAllLines(repo.resolve("library/fis-core/src/main/resources/.env")).stream()
      .map(String::trim).filter(s->s.startsWith("MASTER_PASSWORD=")).map(s->s.substring(s.indexOf('=')+1).trim())
      .map(s->s.length()>1&&(s.startsWith("\"")&&s.endsWith("\"")||s.startsWith("'")&&s.endsWith("'"))?s.substring(1,s.length()-1):s).findFirst().orElseThrow();
    var cfg=new SimpleStringPBEConfig();cfg.setPassword(master);cfg.setAlgorithm("PBEWITHHMACSHA512ANDAES_256");
    cfg.setKeyObtentionIterations("100000");cfg.setPoolSize("1");cfg.setProviderName("SunJCE");
    cfg.setSaltGeneratorClassName("org.jasypt.salt.RandomSaltGenerator");cfg.setIvGeneratorClassName("org.jasypt.iv.RandomIvGenerator");cfg.setStringOutputType("base64");
    var crypt=new PooledPBEStringEncryptor();crypt.setConfig(cfg);
    String yml=Files.readString(repo.resolve("report-service/src/main/resources/backend.yml"));
    String access=decrypt(yml,"access-key",crypt),secret=decrypt(yml,"secret-key",crypt);
    var endpoint=Pattern.compile("endpoint:\\s*\\$\\{CEPH_RGW_ENDPOINT:([^}]+)}").matcher(yml);
    if(!endpoint.find())throw new IllegalStateException("Storage endpoint missing");
    URI base=URI.create(endpoint.group(1));var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    var inventory=new ArrayList<String>();inventory.add("file\tobject_key\tbytes\tsha256\tverified");
    for(String line:Files.readAllLines(plan.resolve("upload-manifest.tsv"))) {
      if(line.isBlank())continue;String[] parts=line.split("\t",2);String file=parts[0],key=parts[1];
      if(!file.matches("[A-Z]+\\.jrxml"))throw new IllegalArgumentException("Unexpected file");
      byte[] bytes=Files.readAllBytes(templates.resolve(file));String digest=hash(bytes);
      String expected="report/template/quality-md-20261026/"+file.replace(".jrxml","")+"-"+digest+".jrxml";
      if(!key.equals(expected))throw new IllegalArgumentException("Manifest hash mismatch: "+file);
      URI uri=new URI(base.getScheme(),null,base.getHost(),base.getPort(),"/ims/"+key,null,null);
      var prior=request(client,uri,"GET",new byte[0],access,secret);
      if(prior.statusCode()==404) {
        var put=request(client,uri,"PUT",bytes,access,secret);
        if(put.statusCode()!=200&&put.statusCode()!=204)throw new IllegalStateException(file+" PUT HTTP "+put.statusCode());
      } else if(prior.statusCode()!=200||!hash(prior.body()).equals(digest))throw new IllegalStateException("Existing object differs or cannot be read: "+file);
      var after=request(client,uri,"GET",new byte[0],access,secret);
      if(after.statusCode()!=200||!hash(after.body()).equals(digest))throw new IllegalStateException("Uploaded bytes mismatch: "+file);
      inventory.add(file+"\t"+key+"\t"+bytes.length+"\t"+digest+"\ttrue");
      Files.write(plan.resolve("uploaded-inventory.tsv"),inventory);System.out.println(file+" uploaded and GET hash verified");
    }
  }
}
