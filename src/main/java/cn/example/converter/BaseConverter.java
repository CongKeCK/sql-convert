package cn.example.converter;

import com.alibaba.druid.sql.ast.SQLExpr;
import com.alibaba.druid.sql.ast.SQLStatement;
import com.alibaba.druid.sql.ast.statement.SQLAlterTableStatement;
import com.alibaba.druid.sql.ast.statement.SQLCreateIndexStatement;
import com.alibaba.druid.sql.ast.statement.SQLDropTableStatement;
import com.alibaba.druid.sql.ast.statement.SQLSelectStatement;
import com.alibaba.druid.sql.ast.statement.SQLTruncateStatement;
import com.alibaba.druid.sql.dialect.mysql.ast.statement.MySqlCreateTableStatement;
import com.alibaba.druid.sql.dialect.mysql.ast.statement.MySqlDeleteStatement;
import com.alibaba.druid.sql.dialect.mysql.ast.statement.MySqlInsertStatement;
import com.alibaba.druid.sql.dialect.mysql.ast.statement.MySqlRenameTableStatement;
import com.alibaba.druid.sql.dialect.mysql.ast.statement.MySqlUpdateStatement;
import org.apache.commons.collections.CollectionUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * @Auther: CongKe
 * @Date: 2025/5/15 16:17
 * @Description: BaseConverter
 */
public abstract class BaseConverter {

    /**
     * 语法树
     */
    public SQLStatement statement;

    public List<String> creatTableList = new ArrayList<>();

    public List<String> commentList = new ArrayList<>();

    public List<String> indexList = new ArrayList<>();

    public List<String> alterList = new ArrayList<>();

    public List<String> insertList = new ArrayList<>();

    public List<String> updateList = new ArrayList<>();

    public List<String> selectList = new ArrayList<>();

    public List<String> sequenceList = new ArrayList<>();

    public List<String> alterSequenceList = new ArrayList<>();

    /**
     * sql别名及函数
     */
    public final Map<String, SQLExpr> selectAliasMap = new HashMap<>();


    /**
     * 转换器适配
     *
     * @param dbType 数据库类型
     * @return 是否适配
     */
    abstract boolean support(String dbType);


    /**
     * 翻译转换
     *
     * @return 结果集
     */
    public List<String> convert() {
        // 语法树翻译转化
        convertStatement();
        List<String> result = new ArrayList<>();
        if (CollectionUtils.isNotEmpty(creatTableList)) {
            result.addAll(creatTableList);
        }
        if (CollectionUtils.isNotEmpty(alterSequenceList)) {
            result.addAll(alterSequenceList);
        }
        if (CollectionUtils.isNotEmpty(sequenceList)) {
            result.addAll(sequenceList);
        }
        if (CollectionUtils.isNotEmpty(commentList)) {
            result.addAll(commentList);
        }
        if (CollectionUtils.isNotEmpty(indexList)) {
            result.addAll(indexList);
        }
        if (CollectionUtils.isNotEmpty(alterList)) {
            result.addAll(alterList);
        }
        if (CollectionUtils.isNotEmpty(insertList)) {
            result.addAll(insertList);
        }
        if (CollectionUtils.isNotEmpty(updateList)) {
            result.addAll(updateList);
        }
        if (CollectionUtils.isNotEmpty(selectList)) {
            result.addAll(selectList);
        }
        return result;
    }

    /**
     * 语法树翻译转化
     */
    private void convertStatement() {
        if (statement instanceof MySqlCreateTableStatement) {
            convertCreateTabletStatement((MySqlCreateTableStatement) statement);
        } else if (statement instanceof MySqlInsertStatement) {
            convertInsertStatement((MySqlInsertStatement) statement);
        } else if (statement instanceof SQLCreateIndexStatement) {
            convertCreateIndexStatement((SQLCreateIndexStatement) statement);
        } else if (statement instanceof MySqlUpdateStatement) {
            convertUpdateStatement((MySqlUpdateStatement) statement);
        } else if (statement instanceof MySqlDeleteStatement) {
            convertDeleteStatement((MySqlDeleteStatement) statement);
        } else if (statement instanceof SQLAlterTableStatement) {
            convertAlterTableStatement((SQLAlterTableStatement) statement);
        } else if (statement instanceof MySqlRenameTableStatement) {
            convertRenameTableStatement((MySqlRenameTableStatement) statement);
        } else if (statement instanceof SQLDropTableStatement) {
            convertDropTableStatement((SQLDropTableStatement) statement);
        } else if (statement instanceof SQLTruncateStatement) {
            convertTruncateStatement((SQLTruncateStatement) statement);
        } else if (statement instanceof SQLSelectStatement) {
            convertQueryStatement((SQLSelectStatement) statement);
        }
    }


    abstract void convertCreateTabletStatement(MySqlCreateTableStatement statement);

    abstract void convertInsertStatement(MySqlInsertStatement statement);

    abstract void convertCreateIndexStatement(SQLCreateIndexStatement statement);

    abstract void convertUpdateStatement(MySqlUpdateStatement statement);

    abstract void convertDeleteStatement(MySqlDeleteStatement statement);

    abstract void convertAlterTableStatement(SQLAlterTableStatement statement);

    abstract void convertRenameTableStatement(MySqlRenameTableStatement statement);

    abstract void convertDropTableStatement(SQLDropTableStatement statement);

    abstract void convertTruncateStatement(SQLTruncateStatement statement);

    abstract void convertQueryStatement(SQLSelectStatement statement);

}
