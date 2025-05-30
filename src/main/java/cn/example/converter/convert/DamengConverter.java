package cn.example.converter.convert;

import cn.example.converter.constant.Constant;
import com.alibaba.druid.sql.ast.SQLCurrentTimeExpr;
import com.alibaba.druid.sql.ast.SQLDataTypeImpl;
import com.alibaba.druid.sql.ast.SQLExpr;
import com.alibaba.druid.sql.ast.SQLIndexDefinition;
import com.alibaba.druid.sql.ast.SQLLimit;
import com.alibaba.druid.sql.ast.SQLObject;
import com.alibaba.druid.sql.ast.SQLOrderBy;
import com.alibaba.druid.sql.ast.SQLOrderingSpecification;
import com.alibaba.druid.sql.ast.expr.SQLAggregateExpr;
import com.alibaba.druid.sql.ast.expr.SQLBinaryExpr;
import com.alibaba.druid.sql.ast.expr.SQLBinaryOpExpr;
import com.alibaba.druid.sql.ast.expr.SQLBinaryOperator;
import com.alibaba.druid.sql.ast.expr.SQLCharExpr;
import com.alibaba.druid.sql.ast.expr.SQLIdentifierExpr;
import com.alibaba.druid.sql.ast.expr.SQLInListExpr;
import com.alibaba.druid.sql.ast.expr.SQLIntegerExpr;
import com.alibaba.druid.sql.ast.expr.SQLMethodInvokeExpr;
import com.alibaba.druid.sql.ast.expr.SQLNullExpr;
import com.alibaba.druid.sql.ast.statement.SQLAlterTableAddColumn;
import com.alibaba.druid.sql.ast.statement.SQLAlterTableAddConstraint;
import com.alibaba.druid.sql.ast.statement.SQLAlterTableAddIndex;
import com.alibaba.druid.sql.ast.statement.SQLAlterTableStatement;
import com.alibaba.druid.sql.ast.statement.SQLAssignItem;
import com.alibaba.druid.sql.ast.statement.SQLColumnConstraint;
import com.alibaba.druid.sql.ast.statement.SQLColumnDefinition;
import com.alibaba.druid.sql.ast.statement.SQLConstraint;
import com.alibaba.druid.sql.ast.statement.SQLCreateIndexStatement;
import com.alibaba.druid.sql.ast.statement.SQLDropTableStatement;
import com.alibaba.druid.sql.ast.statement.SQLExprStatement;
import com.alibaba.druid.sql.ast.statement.SQLExprTableSource;
import com.alibaba.druid.sql.ast.statement.SQLJoinTableSource;
import com.alibaba.druid.sql.ast.statement.SQLNotNullConstraint;
import com.alibaba.druid.sql.ast.statement.SQLSelect;
import com.alibaba.druid.sql.ast.statement.SQLSelectItem;
import com.alibaba.druid.sql.ast.statement.SQLSelectOrderByItem;
import com.alibaba.druid.sql.ast.statement.SQLSelectQuery;
import com.alibaba.druid.sql.ast.statement.SQLSelectQueryBlock;
import com.alibaba.druid.sql.ast.statement.SQLSelectStatement;
import com.alibaba.druid.sql.ast.statement.SQLSubqueryTableSource;
import com.alibaba.druid.sql.ast.statement.SQLTableElement;
import com.alibaba.druid.sql.ast.statement.SQLTableSource;
import com.alibaba.druid.sql.ast.statement.SQLTruncateStatement;
import com.alibaba.druid.sql.ast.statement.SQLUnionQuery;
import com.alibaba.druid.sql.dialect.mysql.ast.MySqlKey;
import com.alibaba.druid.sql.dialect.mysql.ast.MySqlPrimaryKey;
import com.alibaba.druid.sql.dialect.mysql.ast.MySqlUnique;
import com.alibaba.druid.sql.dialect.mysql.ast.statement.MySqlAlterTableChangeColumn;
import com.alibaba.druid.sql.dialect.mysql.ast.statement.MySqlAlterTableModifyColumn;
import com.alibaba.druid.sql.dialect.mysql.ast.statement.MySqlCreateTableStatement;
import com.alibaba.druid.sql.dialect.mysql.ast.statement.MySqlDeleteStatement;
import com.alibaba.druid.sql.dialect.mysql.ast.statement.MySqlInsertStatement;
import com.alibaba.druid.sql.dialect.mysql.ast.statement.MySqlRenameTableStatement;
import com.alibaba.druid.sql.dialect.mysql.ast.statement.MySqlUpdateStatement;
import com.alibaba.druid.sql.visitor.SQLASTVisitor;
import com.alibaba.druid.sql.visitor.SQLASTVisitorAdapter;
import com.alibaba.druid.util.JdbcConstants;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @Auther: CongKe
 * @Date: 2025/5/15 16:17
 * @Description: DamengConverter
 */
@Slf4j
public class DamengConverter extends BaseConverter {

    /**
     * 初始化策略映射
     */
    public DamengConverter() {
        super();
    }

    /**
     * 定义MySQL和达梦数据库的函数映射
     */
    private static final Map<String, String> FUNCTION_MAPPING = new HashMap<>();

    static {
        FUNCTION_MAPPING.put("CONCAT", "||");
        FUNCTION_MAPPING.put("NOW()", "SYSDATE");
        FUNCTION_MAPPING.put(Constant.FUNC_CURRENT_TIMESTAMP, Constant.FUNC_CURRENT_TIMESTAMP);
        FUNCTION_MAPPING.put("DATE_FORMAT", "TO_CHAR");
        FUNCTION_MAPPING.put("SUBSTRING", "SUBSTR");
        FUNCTION_MAPPING.put("DATEDIFF", "-");
        FUNCTION_MAPPING.put("IFNULL", "NVL");
        FUNCTION_MAPPING.put("UUID", "SYS_GUID");
        FUNCTION_MAPPING.put("GROUP_CONCAT", "WM_CONCAT");
        FUNCTION_MAPPING.put("FIND_IN_SET", "INSTR");
        FUNCTION_MAPPING.put("UNIX_TIMESTAMP", "EXTRACT(EPOCH FROM SYSDATE)");
        FUNCTION_MAPPING.put("LOCATE", "INSTR");
        FUNCTION_MAPPING.put("COALESCE", "COALESCE");
        FUNCTION_MAPPING.put("REPLACE", "REPLACE");
    }

    /**
     * CURRENT_TIMESTAMP()
     */
    private static final String FUNCTION_CURRENT_TIMESTAMP = Constant.FUNC_CURRENT_TIMESTAMP + Constant.PARENTHESIS;


    /**
     * 转换器适配
     *
     * @param dbType 数据库类型
     * @return 是否适配
     */
    @Override
    public boolean support(String dbType) {
        return JdbcConstants.DM.name().equals(dbType);
    }


    /**
     * 查询语法树转换
     *
     * @param schema    数据库逻辑容器
     * @param statement 语法树
     */
    @Override
    public void convertQueryStatement(String schema, SQLSelectStatement statement) {
        SQLSelect select = statement.getSelect();
        if (Objects.isNull(select) || Objects.isNull(select.getQuery())) {
            return;
        }
        SQLSelectQuery query = select.getQuery();
        String convertedSql = processSelectQuery(query);
        if (StringUtils.isNotBlank(convertedSql)) {
            selectList.add(convertedSql);
        }
    }

    private String processSelectQuery(SQLSelectQuery query) {
        StringBuilder sb = new StringBuilder();
        if (query instanceof SQLSelectQueryBlock block) {
            // SELECT 列
            sb.append(Constant.SELECT);
            List<SQLSelectItem> selectItems = block.getSelectList();
            for (int i = 0; i < selectItems.size(); i++) {
                if (i > 0) {
                    sb.append(Constant.COMMA);
                }
                sb.append(processSelectItem(selectItems.get(i)));
            }
            // FROM 子句
            SQLTableSource from = block.getFrom();
            if (Objects.nonNull(from)) {
                sb.append(Constant.FROM).append(processTableSource(from));
            }

            // WHERE 条件
            SQLExpr where = block.getWhere();
            if (Objects.nonNull(where)) {
                sb.append(Constant.WHERE).append(processWhereCondition(where));
            }
            collectSelectAliases(block);
            // GROUP BY
            List<SQLExpr> groupBy = Objects.nonNull(block.getGroupBy()) ? block.getGroupBy().getItems() : Collections.emptyList();
            if (!groupBy.isEmpty()) {
                sb.append(Constant.GROUP_BY);
                for (int i = 0; i < groupBy.size(); i++) {
                    if (i > 0) {
                        sb.append(Constant.COMMA);
                    }
                    sb.append(groupBy.get(i).toString());
                }
                SQLExpr having = block.getGroupBy().getHaving();
                if (Objects.nonNull(having)) {
                    SQLExpr replacedHaving = replaceAliasWithExpr(having);
                    sb.append(Constant.HAVING).append(replacedHaving.toString());
                }
            }

            // ORDER BY
            SQLOrderBy orderBy = block.getOrderBy();
            if (Objects.nonNull(orderBy) && !CollectionUtils.isEmpty(orderBy.getItems())) {
                List<SQLSelectOrderByItem> orderByItems = orderBy.getItems();
                sb.append(Constant.ORDER_BY);
                for (int i = 0; i < orderByItems.size(); i++) {
                    SQLSelectOrderByItem item = orderByItems.get(i);
                    if (i > 0) {
                        sb.append(Constant.COMMA);
                    }
                    sb.append(item.getExpr().toString());
                    if (SQLOrderingSpecification.DESC == item.getType()) {
                        sb.append(Constant.SPACE).append(SQLOrderingSpecification.DESC.name);
                    } else {
                        sb.append(Constant.SPACE).append(SQLOrderingSpecification.ASC.name);
                    }
                }
            }

            // LIMIT / OFFSET 分页
            SQLLimit limit = block.getLimit();
            if (Objects.nonNull(limit)) {
                sb.append(Constant.SPACE).append(convertPagination(limit.toString()));
            }

        } else if (query instanceof SQLUnionQuery unionQuery) {
            sb.append(Constant.LEFT_PARENTHESIS).append(processSelectQuery(unionQuery.getLeft())).append(Constant.RIGHT_PARENTHESIS);
            sb.append(Constant.SPACE).append(unionQuery.getOperator()).append(Constant.SPACE);
            sb.append(Constant.LEFT_PARENTHESIS).append(processSelectQuery(unionQuery.getRight())).append(Constant.RIGHT_PARENTHESIS);
        }

        return sb.toString();
    }

    /**
     * 分页函数相关处理
     *
     * @param query 查询
     * @return 结果
     */
    private static String convertPagination(String query) {
        // 匹配 LIMIT offset, size
        Pattern pattern1 = Pattern.compile("LIMIT\\s+(\\d+)\\s*,\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
        Matcher matcher1 = pattern1.matcher(query);
        if (matcher1.find()) {
            String offset = matcher1.group(1);
            String limit = matcher1.group(2);
            return matcher1.replaceFirst("OFFSET " + offset + " FETCH FIRST " + limit + " ROWS ONLY");
        }

        // 匹配 LIMIT size OFFSET offset
        Pattern pattern2 = Pattern.compile("LIMIT\\s+(\\d+)\\s+OFFSET\\s+(\\d+)", Pattern.CASE_INSENSITIVE);
        Matcher matcher2 = pattern2.matcher(query);
        if (matcher2.find()) {
            String limit = matcher2.group(1);
            String offset = matcher2.group(2);
            return matcher2.replaceFirst("OFFSET " + offset + " FETCH FIRST " + limit + " ROWS ONLY");
        }

        return query;
    }

    /**
     * 别名语法树映射
     *
     * @param block 语法树
     */
    private void collectSelectAliases(SQLSelectQueryBlock block) {
        selectAliasMap.clear();
        block.getSelectList().stream().filter(Objects::nonNull).
                forEach(item -> selectAliasMap.put(item.getAlias(), item.getExpr()));
    }

    private SQLExpr replaceAliasWithExpr(SQLExpr expr) {
        if (expr instanceof SQLIdentifierExpr) {
            String aliasName = ((SQLIdentifierExpr) expr).getName();
            return selectAliasMap.getOrDefault(aliasName, expr);
        }
        if (expr instanceof SQLBinaryOpExpr binaryExpr) {
            SQLExpr left = replaceAliasWithExpr(binaryExpr.getLeft());
            SQLExpr right = replaceAliasWithExpr(binaryExpr.getRight());
            return new SQLBinaryOpExpr(left, binaryExpr.getOperator(), right);
        }
        // 可继续扩展其他类型...
        return expr;
    }

    private String processSelectItem(SQLSelectItem item) {
        item.getExpr().accept(createFunctionReplaceVisitor());
        String expr = item.getExpr().toString();
        if (Objects.nonNull(item.getAlias())) {
            return expr + Constant.AS + item.getAlias();
        }
        return expr;
    }

    private String processTableSource(SQLTableSource source) {
        if (source instanceof SQLExprTableSource) {
            SQLIdentifierExpr expr = (SQLIdentifierExpr) ((SQLExprTableSource) source).getExpr();
            return expr.getName().replace("`", Constant.EMPTY);
        }
        if (source instanceof SQLJoinTableSource join) {
            String left = processTableSource(join.getLeft());
            String right = processTableSource(join.getRight());
            String on = Objects.nonNull(join.getCondition()) ? Constant.ON + join.getCondition().toString() : Constant.EMPTY;
            return left + Constant.SPACE + join.getJoinType().nameLCase + Constant.SPACE + right + on;
        }
        if (source instanceof SQLSubqueryTableSource) {
            SQLSelect subQuery = ((SQLSubqueryTableSource) source).getSelect();
            String alias = source.getAlias();
            // ( subSql ) as alias
            return Constant.LEFT_PARENTHESIS + processSelectQuery(subQuery.getQuery()) + Constant.RIGHT_PARENTHESIS + Constant.AS + alias;
        }
        return source.toString();
    }

    private String processWhereCondition(SQLExpr where) {
        where.accept(createFunctionReplaceVisitor());
        return ((SQLSelectQueryBlock) where.getParent()).getWhere().toString();
    }

    private SQLASTVisitor createFunctionReplaceVisitor() {
        return new SQLASTVisitorAdapter() {
            @Override
            public boolean visit(SQLMethodInvokeExpr expr) {
                handleFunction(expr);
                return true;
            }

            @Override
            public boolean visit(SQLAggregateExpr expr) {
                handleFunction(expr);
                return true;
            }

            private void handleFunction(SQLMethodInvokeExpr expr) {
                String funcName = expr.getMethodName();
                log.info("funcName: " + funcName);
                String gbaseFunc = FUNCTION_MAPPING.get(funcName.toUpperCase());
                String gbaseFunc2 = Objects.isNull(gbaseFunc) ? FUNCTION_MAPPING.get(funcName.toUpperCase() + Constant.PARENTHESIS) : gbaseFunc;
                if (Objects.isNull(gbaseFunc2)) {
                    return;
                }
                // 特殊处理 GROUP_CONCAT -> STRING_AGG 需要加参数
                if (Constant.FUNC_GROUP_CONCAT.equalsIgnoreCase(funcName)) {
                    handleGroupConcat(expr, gbaseFunc2);
                } else if (Constant.FUNC_FIND_IN_SET.equalsIgnoreCase(funcName)) {
                    // FIND_IN_SET(a, b) => STRPOS(b, a) > 0
                    List<SQLExpr> parameters = expr.getParameters();
                    if (parameters.size() >= 2) {
                        // 'apple'
                        SQLExpr a = parameters.get(0);
                        // fruits
                        SQLExpr b = parameters.get(1);
                        // 构建 STRPOS(b, a)
                        SQLMethodInvokeExpr strpos = new SQLMethodInvokeExpr(Constant.FUNC_INSTR);
                        strpos.addParameter(b);
                        strpos.addParameter(a);
                        // 构建 STRPOS(...) > 0
                        SQLBinaryOpExpr gtZero = new SQLBinaryOpExpr(strpos, SQLBinaryOperator.GreaterThan, new SQLIntegerExpr(0));
                        SQLObject parent = expr.getParent();
                        if (parent instanceof SQLBinaryOpExpr) {
                            ((SQLBinaryOpExpr) parent).replace(expr, gtZero);
                        } else if (parent instanceof SQLSelectItem) {
                            ((SQLSelectItem) parent).setExpr(gtZero);
                        } else if (parent instanceof SQLExprStatement) {
                            ((SQLExprStatement) parent).setExpr(gtZero);
                        } else if (parent instanceof SQLSelectQueryBlock) {
                            // expr.setUsing(gtZero);
                            // expr.replace(expr, gtZero);
                            ((SQLSelectQueryBlock) parent).replace(expr, gtZero);
                        } else if (parent instanceof SQLInListExpr inListExpr) {
                            // 处理 FIND_IN_SET 在 IN 子句中的情况
                            inListExpr.addTarget(gtZero);
                        } else {
                            // 其他复杂结构需要单独处理
                            log.error("Unsupported parent type: " + parent.getClass());
                        }
                    }
                } else {
                    expr.setMethodName(gbaseFunc2.replace(Constant.PARENTHESIS, Constant.EMPTY));
                }

            }

            private void handleGroupConcat(SQLMethodInvokeExpr expr, String gbaseFunc2) {
                if (expr instanceof SQLAggregateExpr aggExpr) {
                    List<SQLExpr> parameters = aggExpr.getArguments();

                    if (parameters.size() >= 1) {
                        SQLExpr col = parameters.get(0);
                        SQLCharExpr defaultSep = new SQLCharExpr(Constant.COMMA);
                        // STRING_AGG
                        SQLMethodInvokeExpr stringAgg = new SQLMethodInvokeExpr(Constant.FUNC_WM_CONCAT);
                        stringAgg.addParameter(col);
                        stringAgg.addParameter(defaultSep);

                        SQLObject parent = expr.getParent();
                        if (parent instanceof SQLBinaryOpExpr) {
                            ((SQLBinaryOpExpr) parent).replace(expr, stringAgg);
                        } else if (parent instanceof SQLSelectItem) {
                            ((SQLSelectItem) parent).setExpr(stringAgg);
                        }
                    }
                } else if (Objects.nonNull(expr)) {
                    // 处理 GROUP_CONCAT 作为普通函数的情况（如果有的话）
                    List<SQLExpr> parameters = expr.getParameters();
                    if (parameters.size() == 1) {
                        SQLExpr col = parameters.get(0);
                        SQLCharExpr defaultSep = new SQLCharExpr(Constant.COMMA);
                        SQLMethodInvokeExpr stringAgg = new SQLMethodInvokeExpr(Constant.FUNC_STRING_AGG);
                        stringAgg.addParameter(col);
                        stringAgg.addParameter(defaultSep);
                        SQLObject parent = expr.getParent();
                        if (parent instanceof SQLBinaryOpExpr) {
                            ((SQLBinaryOpExpr) parent).replace(expr, stringAgg);
                        } else if (parent instanceof SQLSelectItem) {
                            ((SQLSelectItem) parent).setExpr(stringAgg);
                        }
                    }
                }
            }
        };
    }


    @Override
    public void convertCreateTabletStatement(String schema, MySqlCreateTableStatement statement) {
        String tableName = statement.getTableName()
                .replace("`", Constant.EMPTY).replace("\"", Constant.EMPTY).toUpperCase();
        String comment = null;
        if (Objects.nonNull(statement.getComment())) {
            comment = statement.getComment().toString().replace("'", Constant.EMPTY).replace("\"", Constant.EMPTY);
        }
        List<SQLTableElement> tableElementList = statement.getTableElementList();
        List<SQLAssignItem> tableOptions = statement.getTableOptions();
        Map<String, Object> sqlAssignMap = new HashMap<>();
        tableOptions.forEach(option -> {
            sqlAssignMap.put(option.getTarget().toString(), option.getValue());
        });
        if (StringUtils.isNotBlank(comment)) {
            commentList.add("COMMENT ON TABLE \"" + tableName + "\"" + " IS '" + comment + "';");
        }
        StringBuilder builder = new StringBuilder("CREATE TABLE ");
        builder.append("\"").append(tableName).append("\"").append("\n(");
        tableElementList.forEach(column -> {
            if (column instanceof SQLColumnDefinition) {
                SQLCharExpr commentSqlExpr = (SQLCharExpr) ((SQLColumnDefinition) column).getComment();
                String columnName = ((SQLColumnDefinition) column).getColumnName().replace("`", Constant.EMPTY).replace("\"", Constant.EMPTY).toUpperCase();
                String columnComment = null;
                if (Objects.nonNull(commentSqlExpr)) {
                    columnComment = commentSqlExpr.getText();
                }
                String autoIncrement = null;
                if (sqlAssignMap.containsKey("AUTO_INCREMENT")) {
                    autoIncrement = sqlAssignMap.get("AUTO_INCREMENT").toString();
                }
                builder.append(buildColumn((SQLColumnDefinition) column, autoIncrement));
                builder.append(",\n");
                if (StringUtils.isNotBlank(columnComment)) {
                    commentList.add("COMMENT ON COLUMN \"" + tableName + "\".\"" + columnName + "\" IS '" + columnComment + "';");
                }
            } else if (column instanceof MySqlPrimaryKey mySqlPrimaryKey) {
                List<SQLSelectOrderByItem> sqlSelectOrderByItems = mySqlPrimaryKey.getIndexDefinition().getColumns();
                SQLIdentifierExpr expr = (SQLIdentifierExpr) sqlSelectOrderByItems.get(0).getExpr();
                alterList.add("ALTER TABLE \"" + tableName + "\" ADD CONSTRAINT PRIMARY KEY(\"" + expr.getName().replace("`", Constant.EMPTY).toUpperCase() + "\");");
            } else if (column instanceof MySqlUnique) {
                MySqlUnique mySqlKey = (MySqlUnique) column;
                SQLIndexDefinition sqlIndexDefinition = mySqlKey.getIndexDefinition();
                List<SQLSelectOrderByItem> sqlSelectOrderByItems = sqlIndexDefinition.getColumns();
                List<String> keys = new ArrayList<>();
                sqlSelectOrderByItems.forEach(keyItem -> {
                    if (keyItem.getExpr() instanceof SQLIdentifierExpr expr) {
                        keys.add("\"" + expr.getName().replace("`", Constant.EMPTY).toUpperCase() + "\"");
                    } else if (keyItem.getExpr() instanceof SQLMethodInvokeExpr invokeExpr) {
                        keys.add("\"" + invokeExpr.getMethodName().replace("`", Constant.EMPTY).toUpperCase() + "\"");
                    }
                });
                String indexName = "UNIQUE_" + tableName + "_" + StringUtils.join(keys, "_").replace("\"", Constant.EMPTY);
                alterList.add("ALTER TABLE \"" + tableName + "\" ADD CONSTRAINT \"" + indexName + "\" UNIQUE(" + StringUtils.join(keys, Constant.COMMA) + ");");
            } else if (column instanceof MySqlKey) {
                MySqlKey mySqlKey = (MySqlKey) column;
                SQLIndexDefinition sqlIndexDefinition = mySqlKey.getIndexDefinition();
                List<SQLSelectOrderByItem> sqlSelectOrderByItems = sqlIndexDefinition.getColumns();
                List<String> keys = new ArrayList<>();
                sqlSelectOrderByItems.forEach(keyItem -> {
                    SQLIdentifierExpr expr = (SQLIdentifierExpr) keyItem.getExpr();
                    keys.add("\"" + expr.getName().replace("`", Constant.EMPTY).toUpperCase() + "\"");
                });
                String indexName = Constant.IDX + tableName + "_" + StringUtils.join(keys, "_").replace("\"", Constant.EMPTY);
                indexList.add("CREATE INDEX \"" + indexName + "\" ON \"" + tableName + "\"(" + StringUtils.join(keys, Constant.COMMA) + ");");
            }
        });
        builder.replace(builder.length() - 2, builder.length() - 1, Constant.EMPTY);
        builder.append(");\n");
        creatTableList.add(builder.toString());
    }

    @Override
    public void convertInsertStatement(String schema, MySqlInsertStatement statement) {
        String tableName = statement.getTableName().toString().replace("`", Constant.EMPTY).toUpperCase();
        insertList.add("SET IDENTITY_INSERT \"" + tableName + "\" ON;");
        String sql = statement.toString().replace("`", Constant.EMPTY).
                replace(FUNCTION_CURRENT_TIMESTAMP, Constant.FUNC_CURRENT_TIMESTAMP).
                replace(FUNCTION_CURRENT_TIMESTAMP.toLowerCase(), Constant.FUNC_CURRENT_TIMESTAMP).
                replace("b'0'", "0").replace("b'1'", "1");
        insertList.add(sql);

        insertList.add("SET IDENTITY_INSERT \"" + tableName + "\" OFF;");
    }

    @Override
    public void convertCreateIndexStatement(String schema, SQLCreateIndexStatement statement) {
        String tableName = statement.getTableName().replace("`", Constant.EMPTY).toUpperCase();
        SQLIndexDefinition sqlIndexDefinition = statement.getIndexDefinition();
        List<SQLSelectOrderByItem> sqlSelectOrderByItems = sqlIndexDefinition.getColumns();
        String type = null;
        if (StringUtils.isNotBlank(sqlIndexDefinition.getType())) {
            type = sqlIndexDefinition.getType().toUpperCase();
        }
        List<String> keys = new ArrayList<>();
        sqlSelectOrderByItems.forEach(keyItem -> {
            if (keyItem.getExpr() instanceof SQLIdentifierExpr expr) {
                keys.add("\"" + expr.getName().replace("`", Constant.EMPTY).toUpperCase() + "\"");
            } else if (keyItem.getExpr() instanceof SQLMethodInvokeExpr invokeExpr) {
                keys.add("\"" + invokeExpr.getMethodName().replace("`", Constant.EMPTY).toUpperCase() + "\"");
            }
        });
        if (StringUtils.isNotBlank(type) && "UNIQUE".equals(type)) {
            String indexName = "UNIQUE_" + tableName + "_" + StringUtils.join(keys, "_").replace("\"", Constant.EMPTY);
            indexList.add("ALTER TABLE \"" + tableName + "\" ADD CONSTRAINT \"" + indexName + "\" UNIQUE(" + StringUtils.join(keys, Constant.COMMA) + ");");
        } else {
            String indexName = Constant.IDX + tableName + "_" + StringUtils.join(keys, "_").replace("\"", Constant.EMPTY);
            indexList.add("CREATE INDEX \"" + indexName + "\" ON \"" + tableName + "\"(" + StringUtils.join(keys, Constant.COMMA) + ");");
        }
    }

    @Override
    public void convertUpdateStatement(String schema, MySqlUpdateStatement statement) {
//        StringBuilder builder = new StringBuilder("UPDATE \"");
//        String tableName = statement.getTableName().toString().replace("`Constant.COMMA").toUpperCase();
//        builder.append(tableName).append("\" ");
//        statement.getItems().forEach(sqlUpdateSetItem -> {
//            String updateColumn = sqlUpdateSetItem.getColumn().toString();
//            String updateColumnVaule = sqlUpdateSetItem.getValue().toString();
//            builder.append("SET \"").append(updateColumn).append("\"='").append(updateColumnVaule).append("',");
//        });
//        builder.replace(builder.length() -1, builder.length(), "");
//        SQLBinaryOpExpr sqlBinaryOpExpr = (SQLBinaryOpExpr) statement.getWhere();
//        if (Objects.nonNull(sqlBinaryOpExpr)) {
//            String where = buildWhere(sqlBinaryOpExpr);
//            builder.append(Constant.WHERE).append(where);
//        }
//        builder.append(";");
//        updateList.add(builder.toString());

        String sql = statement.toString().replace("`", Constant.EMPTY).replace(FUNCTION_CURRENT_TIMESTAMP, Constant.FUNC_CURRENT_TIMESTAMP).
                replace(FUNCTION_CURRENT_TIMESTAMP.toLowerCase(), Constant.FUNC_CURRENT_TIMESTAMP).replace("b'0'", "0").
                replace("b'1'", "1");
        updateList.add(sql);
    }

    @Override
    public void convertDeleteStatement(String schema, MySqlDeleteStatement statement) {
//        StringBuilder builder = new StringBuilder("DELETE FROM \"");
//        String tableName = statement.getTableName().toString().replace("`Constant.COMMA").toUpperCase();
//        builder.append(tableName).append("\" ");
//        SQLBinaryOpExpr sqlBinaryOpExpr = (SQLBinaryOpExpr) statement.getWhere();
//        if (Objects.nonNull(sqlBinaryOpExpr)) {
//            String where = buildWhere(sqlBinaryOpExpr);
//            builder.append(Constant.WHERE).append(where);
//        }
//        builder.append(";");
//        updateList.add(builder.toString());
        String sql = statement.toString().replace("`", Constant.EMPTY).replace("b'0'", "0").replace("b'1'", "1");
        updateList.add(sql);
    }

    @Override
    public void convertAlterTableStatement(String schema, SQLAlterTableStatement statement) {
        String tableName = statement.getTableName().replace("`", Constant.EMPTY).toUpperCase();
        statement.getItems().forEach(sqlAlterTableItem -> {
            if (sqlAlterTableItem instanceof SQLAlterTableAddColumn addColumn) {
                addColumn.getColumns().forEach(addColumnItem -> {
                    String builder = "ALTER TABLE \"" + tableName + "\"" +
                            " ADD " + buildColumn(addColumnItem, null) + ";\n";
                    SQLCharExpr commentSqlExpr = (SQLCharExpr) addColumnItem.getComment();
                    String columnName = addColumnItem.getColumnName().replace("`", Constant.EMPTY).replace("\"", Constant.EMPTY).toUpperCase();
                    String columnComment = null;
                    if (Objects.nonNull(commentSqlExpr)) {
                        columnComment = commentSqlExpr.getText();
                    }
                    if (StringUtils.isNotBlank(columnComment)) {
                        commentList.add("COMMENT ON COLUMN \"" + tableName + "\".\"" + columnName + "\" IS '" + columnComment + "';");
                    }
                    alterList.add(builder);
                });
            } else if (sqlAlterTableItem instanceof MySqlAlterTableModifyColumn alterColumn) {
                SQLColumnDefinition definition = alterColumn.getNewColumnDefinition();
                String builder = "ALTER TABLE \"" + tableName + "\"" +
                        " MODIFY " + buildColumn(definition, null) + ";\n";
                SQLCharExpr commentSqlExpr = (SQLCharExpr) definition.getComment();
                String columnName = definition.getColumnName().replace("`", Constant.EMPTY).replace("\"", Constant.EMPTY).toUpperCase();
                String columnComment = null;
                if (Objects.nonNull(commentSqlExpr)) {
                    columnComment = commentSqlExpr.getText();
                }
                if (StringUtils.isNotBlank(columnComment)) {
                    commentList.add("COMMENT ON COLUMN \"" + tableName + "\".\"" + columnName + "\" IS '" + columnComment + "';");
                }
                alterList.add(builder);
            } else if (sqlAlterTableItem instanceof SQLAlterTableAddIndex) {
                SQLAlterTableAddIndex addIndex = (SQLAlterTableAddIndex) sqlAlterTableItem;
                SQLIndexDefinition sqlIndexDefinition = addIndex.getIndexDefinition();
                List<SQLSelectOrderByItem> sqlSelectOrderByItems = sqlIndexDefinition.getColumns();
                List<String> keys = new ArrayList<>();
                sqlSelectOrderByItems.forEach(keyItem -> {
                    if (keyItem.getExpr() instanceof SQLIdentifierExpr expr) {
                        keys.add("\"" + expr.getName().replace("`", Constant.EMPTY).toUpperCase() + "\"");
                    } else if (keyItem.getExpr() instanceof SQLMethodInvokeExpr invokeExpr) {
                        keys.add("\"" + invokeExpr.getMethodName().replace("`", Constant.EMPTY).toUpperCase() + "\"");
                    }
                });
                String indexName = Constant.IDX + tableName + "_" + StringUtils.join(keys, "_").replace("\"", Constant.EMPTY);
                alterList.add("CREATE INDEX \"" + indexName + "\" ON \"" + tableName + "\"(" + StringUtils.join(keys, Constant.COMMA) + ");");
            } else if (sqlAlterTableItem instanceof SQLAlterTableAddConstraint) {
                SQLAlterTableAddConstraint addIndex = (SQLAlterTableAddConstraint) sqlAlterTableItem;
                SQLConstraint sqlConstraint = addIndex.getConstraint();
                if (sqlConstraint instanceof MySqlPrimaryKey) {
                    List<SQLSelectOrderByItem> sqlSelectOrderByItems = ((MySqlPrimaryKey) sqlConstraint).getIndexDefinition().getColumns();
                    SQLIdentifierExpr expr = (SQLIdentifierExpr) sqlSelectOrderByItems.get(0).getExpr();
                    alterList.add("ALTER TABLE \"" + tableName + "\" ADD CONSTRAINT  PRIMARY KEY(\"" + expr.getName().
                            replace("`", Constant.EMPTY).toUpperCase() + "\");");
                } else if (sqlConstraint instanceof MySqlUnique) {
                    MySqlUnique mySqlKey = (MySqlUnique) sqlConstraint;
                    SQLIndexDefinition sqlIndexDefinition = mySqlKey.getIndexDefinition();
                    List<SQLSelectOrderByItem> sqlSelectOrderByItems = sqlIndexDefinition.getColumns();
                    List<String> keys = new ArrayList<>();
                    sqlSelectOrderByItems.forEach(keyItem -> {
                        if (keyItem.getExpr() instanceof SQLIdentifierExpr expr) {
                            keys.add("\"" + expr.getName().replace("`", Constant.EMPTY).toUpperCase() + "\"");
                        } else if (keyItem.getExpr() instanceof SQLMethodInvokeExpr invokeExpr) {
                            keys.add("\"" + invokeExpr.getMethodName().replace("`", Constant.EMPTY).toUpperCase() + "\"");
                        }
                    });
                    String indexName = "UNIQUE_" + tableName + "_" + StringUtils.join(keys, "_").replace("\"", Constant.EMPTY);
                    alterList.add("ALTER TABLE \"" + tableName + "\" ADD CONSTRAINT \"" + indexName + "\" UNIQUE(\"" + StringUtils.join(keys, Constant.COMMA) + "\");");
                } else if (sqlConstraint instanceof MySqlKey) {
                    MySqlKey mySqlKey = (MySqlKey) sqlConstraint;
                    SQLIndexDefinition sqlIndexDefinition = mySqlKey.getIndexDefinition();
                    List<SQLSelectOrderByItem> sqlSelectOrderByItems = sqlIndexDefinition.getColumns();
                    List<String> keys = new ArrayList<>();
                    sqlSelectOrderByItems.forEach(keyItem -> {
                        if (keyItem.getExpr() instanceof SQLIdentifierExpr expr) {
                            keys.add("\"" + expr.getName().replace("`", Constant.EMPTY).toUpperCase() + "\"");
                        } else if (keyItem.getExpr() instanceof SQLMethodInvokeExpr invokeExpr) {
                            keys.add("\"" + invokeExpr.getMethodName().replace("`", Constant.EMPTY).toUpperCase() + "\"");
                        }
                    });
                    String indexName = Constant.IDX + tableName + "_" + StringUtils.join(keys, "_").replace("\"", Constant.EMPTY);
                    alterList.add("CREATE INDEX \"" + indexName + "\" ON \"" + tableName + "\"(" + StringUtils.join(keys, Constant.COMMA) + ");");
                }
            } else if (sqlAlterTableItem instanceof MySqlAlterTableChangeColumn) {
                String columnName = ((MySqlAlterTableChangeColumn) sqlAlterTableItem).getColumnName().getSimpleName().replace("`", Constant.EMPTY).
                        replace("\"", Constant.EMPTY).toUpperCase();
                SQLColumnDefinition newColumn = ((MySqlAlterTableChangeColumn) sqlAlterTableItem).getNewColumnDefinition();
                String newColumnName = newColumn.getColumnName().replace("`", Constant.EMPTY).replace("\"", Constant.EMPTY).toUpperCase();
                alterList.add("ALTER TABLE \"" + tableName + "\" ALTER \"" + columnName + "\" RENAME TO \"" + newColumnName + "\";");
                String builder = "ALTER TABLE \"" + tableName + "\"" +
                        " MODIFY " + buildColumn(newColumn, null) + ";\n";
                SQLCharExpr commentSqlExpr = (SQLCharExpr) newColumn.getComment();
                String columnComment = null;
                if (Objects.nonNull(commentSqlExpr)) {
                    columnComment = commentSqlExpr.getText();
                }
                if (StringUtils.isNotBlank(columnComment)) {
                    commentList.add("COMMENT ON COLUMN \"" + tableName + "\".\"" + newColumnName + "\" IS '" + columnComment + "';");
                }
                alterList.add(builder);
            }
        });
    }

    @Override
    public void convertRenameTableStatement(String schema, MySqlRenameTableStatement statement) {
        MySqlRenameTableStatement.Item item = statement.getItems().get(0);
        String name = item.getName().getSimpleName().replace("`", Constant.EMPTY).toUpperCase();
        String toName = item.getTo().getSimpleName().replace("`", Constant.EMPTY).toUpperCase();
        alterList.add("ALTER TABLE \"" + name + "\" RENAME TO \"" + toName + "\";");
    }

    @Override
    public void convertDropTableStatement(String schema, SQLDropTableStatement statement) {
        String table = ((SQLIdentifierExpr) statement.getTableSources().get(0).getExpr()).getName().replace("`", Constant.EMPTY).toUpperCase();
        alterList.add("DROP TABLE IF EXISTS \"" + table + "\";");
    }

    @Override
    public void convertTruncateStatement(String schema, SQLTruncateStatement statement) {
        String table = ((SQLIdentifierExpr) statement.getTableSources().get(0).getExpr()).getName().replace("`", Constant.EMPTY).toUpperCase();
        alterList.add("TRUNCATE TABLE \"" + table + "\";");
    }

    private String buildColumn(SQLColumnDefinition definition, String increment) {
        StringBuilder builder = new StringBuilder(Constant.EMPTY);
        String columnName = definition.getColumnName().replace("`", Constant.EMPTY).replace("\"", Constant.EMPTY).toUpperCase();
        boolean autoIncrement = definition.isAutoIncrement();
        SQLDataTypeImpl dataType = (SQLDataTypeImpl) definition.getDataType();
        List<SQLExpr> sqlExprs = dataType.getArguments();
        List<SQLColumnConstraint> constraints = definition.getConstraints();
        String dataTypeName = dataType.getName().toUpperCase();
        switch (dataTypeName) {
            case Constant.VARCHAR -> {
                SQLIntegerExpr sqlIntegerExpr = (SQLIntegerExpr) sqlExprs.get(0);
                builder.append("\"").append(columnName).append("\" ").append(dataTypeName).append(Constant.LEFT_PARENTHESIS).
                        append(sqlIntegerExpr.getNumber()).append(Constant.RIGHT_PARENTHESIS);
            }
            case Constant.TIMESTAMP, Constant.DATETIME ->
                    builder.append("\"").append(columnName).append("\" ").append("TIMESTAMP(0)");
            case Constant.BIT -> builder.append("\"").append(columnName).append("\" ").append("TINYINT");
            case Constant.LONGTEXT -> builder.append("\"").append(columnName).append("\" ").append("TEXT");
            case Constant.MEDIUMTEXT -> builder.append("\"").append(columnName).append("\" TEXT");
            case Constant.DECIMAL -> {
                SQLIntegerExpr precision = (SQLIntegerExpr) sqlExprs.get(0);
                SQLIntegerExpr scale = (SQLIntegerExpr) sqlExprs.get(1);
                builder.append("\"").append(columnName).append("\" ").append(" DECIMAL(").
                        append(precision.getNumber()).append(Constant.COMMA).append(scale.getNumber()).append(Constant.RIGHT_PARENTHESIS);
            }
            default -> builder.append("\"").append(columnName).append("\" ").append(dataTypeName);
        }
        if (autoIncrement) {
            if (StringUtils.isNotBlank(increment)) {
                builder.append(" IDENTITY(").append(increment).append(",1)");
            } else {
                builder.append(" IDENTITY(1,1)");
            }
        }
        SQLExpr sqlExpr = definition.getDefaultExpr();
        if (Objects.nonNull(sqlExpr)) {
            builder.append(" DEFAULT ");
            if (sqlExpr instanceof SQLIntegerExpr sqlIntegerExpr) {
                builder.append(sqlIntegerExpr.getValue());
            } else if (sqlExpr instanceof SQLBinaryExpr sqlBinaryExpr) {
                builder.append(sqlBinaryExpr.getValue());
            } else if (sqlExpr instanceof SQLCurrentTimeExpr) {
                builder.append(FUNCTION_CURRENT_TIMESTAMP);
            } else if (sqlExpr instanceof SQLCharExpr sqlCharExpr) {
                builder.append("'").append(sqlCharExpr.getText()).append("'");
            }
        }
        if (Objects.nonNull(constraints) && !constraints.isEmpty() && constraints.get(0) instanceof SQLNotNullConstraint) {
            builder.append(Constant.NOT_NULL);
        } else {
            if (Objects.isNull(sqlExpr) || sqlExpr instanceof SQLNullExpr) {
                builder.append(Constant.NULL);
            }
        }
        return builder.toString();
    }

}
