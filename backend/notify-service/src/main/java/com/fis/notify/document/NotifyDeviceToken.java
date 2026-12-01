package com.fis.notify.document;

import java.time.LocalDateTime;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Một thiết bị đã đăng ký nhận push kênh MOBILE (FCM registration token).
 *
 * <p><b>Khoá là {@link #token}, không phải username.</b> Một người có nhiều máy; một máy đăng nhập
 * lần lượt nhiều người thì token đi theo NGƯỜI ĐĂNG KÝ SAU CÙNG — không thì người cũ vẫn nhận push
 * của mình trên máy người khác đang cầm.
 *
 * <p>Ở Mongo, cùng chỗ với {@code notify_send_log}: không cần join Oracle, số dòng tỉ lệ số máy.
 *
 * @since 2026-10-12
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@CompoundIndex(name = "ix_device_user_app_seen", def = "{'username':1,'appCode':1,'lastSeenAt':-1}")
@Document(collection = NotifyDeviceToken.COLLECTION)
public class NotifyDeviceToken {

    public static final String COLLECTION = "notify_device_token";
    static final String TTL = "90d";

    @Id
    private String id;

    /** FCM registration token — duy nhất toàn collection. */
    @Indexed(name = "ux_device_token", unique = true)
    @Field("token")
    private String token;

    /** {@code preferred_username} của token Keycloak lúc đăng ký — khớp {@code recipientType=USERNAME}. */
    @Indexed(name = "ix_device_username")
    @Field("username")
    private String username;

    /** ANDROID / IOS — chỉ để tra cứu, không ảnh hưởng cách gửi (FCM lo). */
    @Field("platform")
    private String platform;

    /**
     * {@code NTF_CLIENT_APP.APP_CODE} của app đăng ký — quyết định máy này nhận thông báo của phân hệ nào
     * và gửi bằng credential Firebase nào. Bản ghi cũ (trước 13/10) không có trường này nên không khớp
     * app nào và bị bỏ qua khi gửi.
     */
    @Field("appCode")
    private String appCode;

    @Field("createdAt")
    private LocalDateTime createdAt;

    /**
     * Lần đăng ký lại gần nhất. App gọi lại mỗi lần mở — {@value #TTL} không thấy là máy đã bỏ app,
     * Mongo tự xoá (cả token rác đăng ký bừa: FCM trả 400 chứ không UNREGISTERED nên không bị xoá ở bộ gửi).
     */
    @Indexed(name = "ttl_device_last_seen", expireAfter = TTL)
    @Field("lastSeenAt")
    private LocalDateTime lastSeenAt;
}
