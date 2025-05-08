package cn.example.converter;

import com.alibaba.druid.DbType;
import com.alibaba.druid.sql.SQLUtils;
import com.alibaba.druid.sql.ast.*;
import com.alibaba.druid.util.JdbcConstants;
import org.junit.*;
import java.util.*;

public class ConverterTest {

    @Test
    public void testScriptExportTriggerWithDelimiter() throws Exception {
        final DbType dbType = JdbcConstants.MYSQL;
        String sql = "";
        List<SQLStatement> stmtList = SQLUtils.parseStatements(sql, dbType);
        stmtList.forEach(item -> {
            GBaseConverter damengConverter = new GBaseConverter(item,null);
            List<String> result = damengConverter.convertStatement();
            result.forEach(sss -> {
                System.out.println(sss);
            });
        });
    }
}
