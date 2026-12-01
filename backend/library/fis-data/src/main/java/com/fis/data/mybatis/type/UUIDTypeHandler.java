package com.fis.data.mybatis.type;

import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.MappedJdbcTypes;
import org.apache.ibatis.type.MappedTypes;

import java.nio.ByteBuffer;
import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;

/**
 * @author Phuc Vu Minh
 * @since 15/08/2025
 */
@Slf4j
@MappedTypes(UUID.class)
@MappedJdbcTypes(value = {
        JdbcType.OTHER, // PostgreSQL UUID
        JdbcType.BINARY, // Oracle RAW(16), MySQL BINARY(16)
        JdbcType.VARBINARY, // MySQL VARBINARY(16)
        JdbcType.CHAR, // CHAR(36)
        JdbcType.VARCHAR // VARCHAR(36)
}, includeNullJdbcType = true)
public class UUIDTypeHandler extends BaseTypeHandler<UUID> {
    
    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, UUID parameter, JdbcType jdbcType) throws SQLException {
        if (jdbcType == null) {
            try {
                ps.setObject(i, parameter);
                return;
            } catch (SQLException ex) {
                log.warn("Failed to set object directly, falling back to setString: {}", parameter, ex);
            }
            ps.setString(i, parameter.toString());
            return;
        }
        
        switch (jdbcType) {
            case OTHER -> ps.setObject(i, parameter); // PostgreSQL UUID
            case BINARY, VARBINARY -> ps.setBytes(i, toBytes(parameter)); // RAW(16) / BINARY(16)
            case CHAR, VARCHAR -> ps.setString(i, parameter.toString()); // Textual UUID
            default -> ps.setObject(i, parameter);
        }
    }
    
    @Override
    public UUID getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return toUUID(rs.getObject(columnName));
    }
    
    @Override
    public UUID getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return toUUID(rs.getObject(columnIndex));
    }
    
    @Override
    public UUID getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return toUUID(cs.getObject(columnIndex));
    }
    
    private static UUID toUUID(Object val) throws SQLException {
        if (val == null) {
            return null;
        }
        
        if (val instanceof CharSequence) {
            String s = val.toString().trim();
            return s.isEmpty() ? null : UUID.fromString(s);
        }
        
        if (val instanceof UUID uuid) {
            return uuid;
        }
        
        // Binary form (RAW(16), BINARY(16), VARBINARY(16))
        if (val instanceof byte[] b) {
            if (b.length != 16) {
                throw new SQLException("Invalid UUID byte[] length: " + b.length);
            }
            ByteBuffer bb = ByteBuffer.wrap(b);
            return new UUID(bb.getLong(), bb.getLong());
        }
        
        // Fallback: stringify any other object
        String s = val.toString().trim();
        return s.isEmpty() ? null : UUID.fromString(s);
    }
    
    private static byte[] toBytes(UUID uuid) {
        ByteBuffer bb = ByteBuffer.allocate(16);
        bb.putLong(uuid.getMostSignificantBits());
        bb.putLong(uuid.getLeastSignificantBits());
        return bb.array();
    }
}
