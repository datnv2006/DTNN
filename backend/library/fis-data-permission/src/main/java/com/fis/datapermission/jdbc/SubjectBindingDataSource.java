package com.fis.datapermission.jdbc;

import org.springframework.jdbc.datasource.DelegatingDataSource;

import javax.sql.DataSource;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.function.Supplier;

/**
 * DataSource bọc ngoài pool: câu chuẩn bị ({@code prepareStatement} / {@code prepareCall}) có {@link SubjectBinding#MARKER}
 * thì đặt {@code CLIENT_IDENTIFIER} của connection = user của luồng hiện tại NGAY TRƯỚC khi chuẩn bị câu (Oracle gửi kèm
 * lượt gọi kế tiếp — không thêm round-trip). Câu khác không đụng gì. Không có user ⇒ đặt rỗng ⇒ mệnh đề theo user không
 * khớp dòng nào (đóng, không lộ). Không cài {@code close()} (Spring đóng pool trên bean gốc).
 */
public class SubjectBindingDataSource extends DelegatingDataSource {

    private final Supplier<String> subject;

    public SubjectBindingDataSource(DataSource target, Supplier<String> subject) {
        super(target);
        this.subject = subject;
    }

    @Override
    public Connection getConnection() throws SQLException {
        return wrap(obtainTargetDataSource().getConnection(), subject);
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return wrap(obtainTargetDataSource().getConnection(username, password), subject);
    }

    static Connection wrap(Connection target, Supplier<String> subject) {
        return (Connection) Proxy.newProxyInstance(SubjectBindingDataSource.class.getClassLoader(),
                new Class<?>[]{Connection.class}, new Handler(target, subject));
    }

    private record Handler(Connection target, Supplier<String> subject) implements InvocationHandler {
        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            String name = method.getName();
            if (("prepareStatement".equals(name) || "prepareCall".equals(name)) && args != null && args.length > 0
                    && args[0] instanceof String sql && SubjectBinding.needsSubject(sql)) {
                String user = subject.get();
                target.setClientInfo(SubjectBinding.CLIENT_ID_PROPERTY, user == null || user.isBlank() ? null : user.trim());
            }
            if ("unwrap".equals(name) && args != null && args[0] instanceof Class<?> type && type.isInstance(proxy)) {
                return proxy;
            }
            if ("isWrapperFor".equals(name) && args != null && args[0] instanceof Class<?> type && type.isInstance(proxy)) {
                return true;
            }
            if ("equals".equals(name)) {
                return args != null && proxy == args[0];
            }
            if ("hashCode".equals(name)) {
                return System.identityHashCode(proxy);
            }
            if ("toString".equals(name)) {
                return "SubjectBinding[" + target + "]";
            }
            try {
                return method.invoke(target, args);
            } catch (InvocationTargetException e) {
                throw e.getTargetException();
            }
        }
    }
}
