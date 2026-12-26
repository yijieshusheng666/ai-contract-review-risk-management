package com.aiclm.security;

import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** 仅在明确标记的字段生效，编号和统计字段可正常检索。 */
public final class ProtectedTextHandler extends BaseTypeHandler<String> {
    private final StorageCipher cipher = new StorageCipher(System.getenv("DATA_KEY"));

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, String value, JdbcType type) throws SQLException {
        ps.setString(i, cipher.encode(value));
    }

    @Override
    public String getNullableResult(ResultSet rs, String column) throws SQLException {
        return cipher.decode(rs.getString(column));
    }

    @Override
    public String getNullableResult(ResultSet rs, int column) throws SQLException {
        return cipher.decode(rs.getString(column));
    }

    @Override
    public String getNullableResult(CallableStatement cs, int column) throws SQLException {
        return cipher.decode(cs.getString(column));
    }
}
