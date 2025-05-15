package cn.example.converter;

import com.alibaba.druid.sql.ast.*;
import com.alibaba.druid.sql.ast.expr.*;
import com.alibaba.druid.sql.ast.statement.*;
import com.alibaba.druid.sql.dialect.mysql.ast.MySqlKey;
import com.alibaba.druid.sql.dialect.mysql.ast.MySqlPrimaryKey;
import com.alibaba.druid.sql.dialect.mysql.ast.MySqlUnique;
import com.alibaba.druid.sql.dialect.mysql.ast.statement.*;
import com.alibaba.druid.sql.visitor.SQLASTVisitor;
import com.alibaba.druid.sql.visitor.SQLASTVisitorAdapter;
import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * @Auther: sichen
 * @Date: 2023/5/15 16:17
 * @Description: DamengConverter
 */
public class DamengConverter extends BaseConverter {

    private SQLStatement statement;

    private List<String> tableList = new ArrayList<>();
    private List<String> commentList = new ArrayList<>();
    private List<String> indexList = new ArrayList<>();
    private List<String> alterList = new ArrayList<>();
    private List<String> insertList = new ArrayList<>();
    private List<String> updateList = new ArrayList<>();

    private List<String> selectList = new ArrayList<>();
    private Map<String, SQLExpr> selectAliasMap = new HashMap<>();

    // 定义MySQL和达梦数据库的函数映射
    private static final Map<String, String> FUNCTION_MAPPING = new HashMap<>();
    static {
//        FUNCTION_MAPPING.put("CONCAT", "||");
//        FUNCTION_MAPPING.put("NOW()", "SYSDATE");
//        FUNCTION_MAPPING.put("DATE_FORMAT", "TO_CHAR");
//        FUNCTION_MAPPING.put("SUBSTRING", "SUBSTR");
//        FUNCTION_MAPPING.put("DATEDIFF", "-");
//        FUNCTION_MAPPING.put("IFNULL", "NVL");
//        FUNCTION_MAPPING.put("UUID", "SYS_GUID");
        FUNCTION_MAPPING.put("CONCAT", "||");
        FUNCTION_MAPPING.put("NOW()", "SYSDATE");
        FUNCTION_MAPPING.put("CURRENT_TIMESTAMP", "CURRENT_TIMESTAMP");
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


    public DamengConverter(SQLStatement statement) {
        this.statement = statement;
    }

    public List<String> convertStatement() {
        List<String> result = new ArrayList<>();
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
        } else if (statement instanceof SQLSelectStatement){
            convertQueryStatement((SQLSelectStatement) statement);
        }

        if (CollectionUtils.isNotEmpty(tableList)) {
            result.addAll(tableList);
        }
        if (CollectionUtils.isNotEmpty(alterList)) {
            result.addAll(alterList);
        }
        if (CollectionUtils.isNotEmpty(commentList)) {
            result.addAll(commentList);
        }
        if (CollectionUtils.isNotEmpty(indexList)) {
            result.addAll(indexList);
        }
        if (CollectionUtils.isNotEmpty(insertList)) {
            result.addAll(insertList);
        }
        if (CollectionUtils.isNotEmpty(updateList)) {
            result.addAll(updateList);
        }
        if(CollectionUtils.isNotEmpty(selectList)){
            result.addAll(selectList);
        }
        return result;
    }

    // 转换函数
    private static String convertFunctions(String query) {
        for (Map.Entry<String, String> entry : FUNCTION_MAPPING.entrySet()) {
            String mysqlFunction = entry.getKey();
            String dmdbFunction = entry.getValue();
            // 使用正则表达式替换函数名
            query = query.replaceAll("(?i)" + Pattern.quote(mysqlFunction + "("), dmdbFunction + "(");
        }
        return query;
    }

    private void convertQueryStatement(SQLSelectStatement statement){
        SQLSelect select = statement.getSelect();
        if (select != null) {
            SQLSelectQuery query = select.getQuery();
            if (query != null) {
                String convertedSql = processSelectQuery(query);
                if (StringUtils.isNotBlank(convertedSql)) {
                    selectList.add(convertedSql);
                }
            }
        }
    }
    private String processSelectQuery(SQLSelectQuery query) {
        StringBuilder sb = new StringBuilder();
        if (query instanceof SQLSelectQueryBlock) {
            SQLSelectQueryBlock block = (SQLSelectQueryBlock) query;
            // SELECT 列
            sb.append("SELECT ");
            List<SQLSelectItem> selectItems = block.getSelectList();
            for (int i = 0; i < selectItems.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(processSelectItem(selectItems.get(i)));
            }
            // FROM 子句
            SQLTableSource from = block.getFrom();
            if (from != null) {
                sb.append(" FROM ").append(processTableSource(from));
            }

            // WHERE 条件
            SQLExpr where = block.getWhere();
            if (where != null) {
                sb.append(" WHERE ").append(processWhereCondition(where));
            }
            collectSelectAliases(block);
            // GROUP BY
            List<SQLExpr> groupBy = block.getGroupBy() != null ? block.getGroupBy().getItems() : Collections.emptyList();
            if (!groupBy.isEmpty()) {
                sb.append(" GROUP BY ");
                for (int i = 0; i < groupBy.size(); i++) {
                    if (i > 0) {
                        sb.append(", ");
                    }
                    sb.append(groupBy.get(i).toString());
                }
                SQLExpr having = block.getGroupBy().getHaving();
                if (having != null) {
                    SQLExpr replacedHaving = replaceAliasWithExpr(having);
                    sb.append(" HAVING ").append(replacedHaving.toString());                }
            }

            // ORDER BY
            SQLOrderBy orderBy = block.getOrderBy();
            if (orderBy != null) {
                List<SQLSelectOrderByItem> orderByItems = orderBy.getItems();
                if (orderByItems != null && !orderByItems.isEmpty()) {
                    sb.append(" ORDER BY ");
                    for (int i = 0; i < orderByItems.size(); i++) {
                        SQLSelectOrderByItem item = orderByItems.get(i);
                        if (i > 0) {
                            sb.append(", ");
                        }
                        sb.append(item.getExpr().toString());
                        if (item.getType() == SQLOrderingSpecification.DESC) {
                            sb.append(" DESC");
                        } else {
                            sb.append(" ASC");
                        }
                    }
                }
            }

            // LIMIT / OFFSET 分页
            SQLLimit limit = block.getLimit();
            if (limit != null) {
                sb.append(" ").append(convertPagination(limit.toString()));
            }

        } else if (query instanceof SQLUnionQuery) {
            SQLUnionQuery unionQuery = (SQLUnionQuery) query;
            sb.append("(").append(processSelectQuery(unionQuery.getLeft())).append(")");
            sb.append(" ").append(unionQuery.getOperator()).append(" ");
            sb.append("(").append(processSelectQuery(unionQuery.getRight())).append(")");
        }

        return sb.toString();
    }
    private void collectSelectAliases(SQLSelectQueryBlock block) {
        selectAliasMap.clear();
        for (SQLSelectItem item : block.getSelectList()) {
            if (item.getAlias() != null) {
                selectAliasMap.put(item.getAlias(), item.getExpr());
            }
        }
    }
    private SQLExpr replaceAliasWithExpr(SQLExpr expr) {
        if (expr instanceof SQLIdentifierExpr) {
            String aliasName = ((SQLIdentifierExpr) expr).getName();
            return selectAliasMap.getOrDefault(aliasName, expr);
        } else if (expr instanceof SQLBinaryOpExpr) {
            SQLBinaryOpExpr binaryExpr = (SQLBinaryOpExpr) expr;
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
        if (item.getAlias() != null) {
            return expr + " AS " + item.getAlias() ;
        }
        return expr;
    }

    private String processTableSource(SQLTableSource source) {
        if (source instanceof SQLExprTableSource) {
            SQLIdentifierExpr expr = (SQLIdentifierExpr) ((SQLExprTableSource) source).getExpr();
            return expr.getName().replace("`", "");
        } else if (source instanceof SQLJoinTableSource) {
            SQLJoinTableSource join = (SQLJoinTableSource) source;
            String left = processTableSource(join.getLeft());
            String right = processTableSource(join.getRight());
            String on = join.getCondition() != null ? " ON " + join.getCondition().toString() : "";
            return left + " " + join.getJoinType().nameLCase + " " + right + on;
        } else if (source instanceof SQLSubqueryTableSource) {
            SQLSelect subQuery = ((SQLSubqueryTableSource) source).getSelect();
            String alias = ((SQLSubqueryTableSource) source).getAlias();
            return "(" + processSelectQuery(subQuery.getQuery()) + ") AS  " + alias ;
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
                System.out.println("funcName: " + funcName);
                String gbaseFunc = FUNCTION_MAPPING.get(funcName.toUpperCase());
                String gbaseFunc2 = gbaseFunc == null ? FUNCTION_MAPPING.get(funcName.toUpperCase() + "()") : gbaseFunc;
                if (gbaseFunc2 != null) {
                    // 特殊处理 GROUP_CONCAT -> STRING_AGG 需要加参数
                    if ("GROUP_CONCAT".equalsIgnoreCase(funcName)) {
                        handleGroupConcat(expr, gbaseFunc2);
                    } else if ("FIND_IN_SET".equalsIgnoreCase(funcName)) {
                        // FIND_IN_SET(a, b) => STRPOS(b, a) > 0
                        List<SQLExpr> parameters = expr.getParameters();
                        if (parameters.size() >= 2) {
                            SQLExpr a = parameters.get(0);  // 'apple'
                            SQLExpr b = parameters.get(1);  // fruits
                            // 构建 STRPOS(b, a)
                            SQLMethodInvokeExpr strpos = new SQLMethodInvokeExpr("INSTR");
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
                            }else if (parent instanceof SQLSelectQueryBlock) {
                                //  expr.setUsing(gtZero);
                                //expr.replace(expr, gtZero);
                                ((SQLSelectQueryBlock) parent).replace(expr, gtZero);
                            }
                            else if (parent instanceof SQLInListExpr) {
                                // 处理 FIND_IN_SET 在 IN 子句中的情况
                                SQLInListExpr inListExpr = (SQLInListExpr) parent;
                                inListExpr.addTarget(gtZero);
                            } else {
                                // 其他复杂结构需要单独处理
                                System.err.println("Unsupported parent type: " + parent.getClass());
                            }
                        }
                    } else {
                        expr.setMethodName(gbaseFunc2.replace("()", ""));
                    }
                }
            }

            private void handleGroupConcat(SQLMethodInvokeExpr expr, String gbaseFunc2) {
                if (expr instanceof SQLAggregateExpr) {
                    SQLAggregateExpr aggExpr = (SQLAggregateExpr) expr;
                    List<SQLExpr> parameters = aggExpr.getArguments();

                    if (parameters.size() >= 1) {
                        SQLExpr col = parameters.get(0);
                        SQLCharExpr defaultSep = new SQLCharExpr(",");
                        SQLMethodInvokeExpr stringAgg = new SQLMethodInvokeExpr("WM_CONCAT"); // STRING_AGG
                        stringAgg.addParameter(col);
                        stringAgg.addParameter(defaultSep);

                        SQLObject parent = expr.getParent();
                        if (parent instanceof SQLBinaryOpExpr) {
                            ((SQLBinaryOpExpr) parent).replace(expr, stringAgg);
                        } else if (parent instanceof SQLSelectItem) {
                            ((SQLSelectItem) parent).setExpr(stringAgg);
                        }
                    }
                } else if (expr instanceof SQLMethodInvokeExpr) {
                    // 处理 GROUP_CONCAT 作为普通函数的情况（如果有的话）
                    SQLMethodInvokeExpr methodExpr = (SQLMethodInvokeExpr) expr;
                    List<SQLExpr> parameters = methodExpr.getParameters();
                    if (parameters.size() == 1) {
                        SQLExpr col = parameters.get(0);
                        SQLCharExpr defaultSep = new SQLCharExpr(",");
                        SQLMethodInvokeExpr stringAgg = new SQLMethodInvokeExpr("STRING_AGG");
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


    // query主转换方法
    public static String convertQueryStatement(String mysqlQuery) {
        // 转换分页查询
        String convertedQuery = convertPagination(mysqlQuery);
        // 转换函数
        convertedQuery = convertFunctions(convertedQuery);
        return convertedQuery;
    }

    private void convertCreateTabletStatement(MySqlCreateTableStatement statement){
        String tableName = statement.getTableName()
                .replace("`", "").replace("\"", "").toUpperCase();
        String comment = null;
        if (Objects.nonNull(statement.getComment())) {
            comment = statement.getComment().toString().replace("'", "").replace("\"", "");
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
                String columnName = ((SQLColumnDefinition) column).getColumnName().replace("`", "").replace("\"", "").toUpperCase();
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
            } else if (column instanceof MySqlPrimaryKey) {
                MySqlPrimaryKey mySqlPrimaryKey = (MySqlPrimaryKey) column;
                List<SQLSelectOrderByItem> sqlSelectOrderByItems = mySqlPrimaryKey.getIndexDefinition().getColumns();
                SQLIdentifierExpr expr = (SQLIdentifierExpr) sqlSelectOrderByItems.get(0).getExpr();
                alterList.add("ALTER TABLE \"" + tableName + "\" ADD CONSTRAINT PRIMARY KEY(\"" + expr.getName().replace("`", "").toUpperCase() + "\");");
            } else if (column instanceof MySqlUnique) {
                MySqlUnique mySqlKey = (MySqlUnique) column;
                SQLIndexDefinition sqlIndexDefinition = mySqlKey.getIndexDefinition();
                List<SQLSelectOrderByItem> sqlSelectOrderByItems = sqlIndexDefinition.getColumns();
                List<String> keys = new ArrayList<>();
                sqlSelectOrderByItems.forEach(keyItem -> {
                    if (keyItem.getExpr() instanceof SQLIdentifierExpr) {
                        SQLIdentifierExpr expr = (SQLIdentifierExpr) keyItem.getExpr();
                        keys.add("\""+expr.getName().replace("`","").toUpperCase() + "\"");
                    } else if (keyItem.getExpr() instanceof SQLMethodInvokeExpr) {
                        SQLMethodInvokeExpr invokeExpr = (SQLMethodInvokeExpr) keyItem.getExpr();
                        keys.add("\""+invokeExpr.getMethodName().replace("`","").toUpperCase() + "\"");
                    }
                });
                String indexName = "UNIQUE_" + tableName + "_" + StringUtils.join(keys, "_").replace("\"","");
                alterList.add("ALTER TABLE \"" + tableName + "\" ADD CONSTRAINT \""+ indexName +"\" UNIQUE(" + StringUtils.join(keys, ",") + ");");
            } else if (column instanceof MySqlKey) {
                MySqlKey mySqlKey = (MySqlKey) column;
                SQLIndexDefinition sqlIndexDefinition = mySqlKey.getIndexDefinition();
                List<SQLSelectOrderByItem> sqlSelectOrderByItems = sqlIndexDefinition.getColumns();
                List<String> keys = new ArrayList<>();
                sqlSelectOrderByItems.forEach(keyItem -> {
                    SQLIdentifierExpr expr = (SQLIdentifierExpr) keyItem.getExpr();
                    keys.add("\""+expr.getName().replace("`","").toUpperCase() + "\"");
                });
                String indexName = "IDX_" + tableName + "_" + StringUtils.join(keys, "_").replace("\"","");
                indexList.add("CREATE INDEX \"" + indexName + "\" ON \"" + tableName + "\"(" + StringUtils.join(keys, ",") + ");");
            }
        });
        builder.replace(builder.length()-2, builder.length()-1, "");
        builder.append(");\n");
        tableList.add(builder.toString());
    }

    private void convertInsertStatement(MySqlInsertStatement statement){
        String tableName = statement.getTableName().toString().replace("`","").toUpperCase();
        StringBuilder builder = new StringBuilder("SET IDENTITY_INSERT \"");
        builder.append(tableName).append("\" ON;");
        insertList.add(builder.toString());
        String sql = statement.toString().replace("`", "").replace("CURRENT_TIMESTAMP()", "CURRENT_TIMESTAMP").replace("current_timestamp()", "CURRENT_TIMESTAMP").replace("b'0'","0").replace("b'1'","1");
        insertList.add(sql);

        StringBuilder builder1 = new StringBuilder("SET IDENTITY_INSERT \"");
        builder1.append(tableName).append("\" OFF;");
        insertList.add(builder1.toString());
    }

    private void convertCreateIndexStatement(SQLCreateIndexStatement statement){
        String tableName = statement.getTableName().replace("`","").toUpperCase();
        SQLIndexDefinition sqlIndexDefinition = statement.getIndexDefinition();
        List<SQLSelectOrderByItem> sqlSelectOrderByItems = sqlIndexDefinition.getColumns();
        String type = null;
        if (StringUtils.isNotBlank(sqlIndexDefinition.getType())) {
            type = sqlIndexDefinition.getType().toUpperCase();
        }
        List<String> keys = new ArrayList<>();
        sqlSelectOrderByItems.forEach(keyItem -> {
            if (keyItem.getExpr() instanceof SQLIdentifierExpr) {
                SQLIdentifierExpr expr = (SQLIdentifierExpr) keyItem.getExpr();
                keys.add("\""+expr.getName().replace("`","").toUpperCase() + "\"");
            } else if (keyItem.getExpr() instanceof SQLMethodInvokeExpr) {
                SQLMethodInvokeExpr invokeExpr = (SQLMethodInvokeExpr) keyItem.getExpr();
                keys.add("\""+invokeExpr.getMethodName().replace("`","").toUpperCase() + "\"");
            }
        });
        if (StringUtils.isNotBlank(type) && type.equals("UNIQUE")) {
            String indexName = "UNIQUE_" + tableName + "_" + StringUtils.join(keys, "_").replace("\"","");
            indexList.add("ALTER TABLE \"" + tableName + "\" ADD CONSTRAINT \""+ indexName +"\" UNIQUE(" + StringUtils.join(keys, ",") + ");");
        } else {
            String indexName = "IDX_" + tableName + "_" + StringUtils.join(keys, "_").replace("\"","");
            indexList.add("CREATE INDEX \"" + indexName + "\" ON \"" + tableName + "\"(" + StringUtils.join(keys, ",") + ");");
        }

    }

    private void convertUpdateStatement(MySqlUpdateStatement statement){
//        StringBuilder builder = new StringBuilder("UPDATE \"");
//        String tableName = statement.getTableName().toString().replace("`","").toUpperCase();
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
//            builder.append(" WHERE ").append(where);
//        }
//        builder.append(";");
//        updateList.add(builder.toString());
        String sql = statement.toString().replace("`", "").replace("CURRENT_TIMESTAMP()", "CURRENT_TIMESTAMP").replace("current_timestamp()", "CURRENT_TIMESTAMP").replace("b'0'","0").replace("b'1'","1");
        updateList.add(sql);
    }

    private void convertDeleteStatement(MySqlDeleteStatement statement){
//        StringBuilder builder = new StringBuilder("DELETE FROM \"");
//        String tableName = statement.getTableName().toString().replace("`","").toUpperCase();
//        builder.append(tableName).append("\" ");
//        SQLBinaryOpExpr sqlBinaryOpExpr = (SQLBinaryOpExpr) statement.getWhere();
//        if (Objects.nonNull(sqlBinaryOpExpr)) {
//            String where = buildWhere(sqlBinaryOpExpr);
//            builder.append(" WHERE ").append(where);
//        }
//        builder.append(";");
//        updateList.add(builder.toString());
        String sql = statement.toString().replace("`", "").replace("b'0'","0").replace("b'1'","1");
        updateList.add(sql);
    }

    private void convertAlterTableStatement(SQLAlterTableStatement statement){
        String tableName = statement.getTableName().toString().replace("`","").toUpperCase();
        statement.getItems().forEach(sqlAlterTableItem -> {
            if (sqlAlterTableItem instanceof SQLAlterTableAddColumn) {
                SQLAlterTableAddColumn addColumn = (SQLAlterTableAddColumn) sqlAlterTableItem;
                addColumn.getColumns().forEach(addColumnItem -> {
                    StringBuilder builder = new StringBuilder("ALTER TABLE \"");
                    builder.append(tableName).append("\"");
                    builder.append(" ADD ").append(buildColumn(addColumnItem, null)).append(";\n");
                    SQLCharExpr commentSqlExpr = (SQLCharExpr) addColumnItem.getComment();
                    String columnName = addColumnItem.getColumnName().replace("`", "").replace("\"", "").toUpperCase();;
                    String columnComment = null;
                    if (Objects.nonNull(commentSqlExpr)) {
                        columnComment = commentSqlExpr.getText();
                    }
                    if (StringUtils.isNotBlank(columnComment)) {
                        commentList.add("COMMENT ON COLUMN \"" + tableName + "\".\"" + columnName + "\" IS '" + columnComment + "';");
                    }
                    alterList.add(builder.toString());
                });
            } else if (sqlAlterTableItem instanceof MySqlAlterTableModifyColumn) {
                MySqlAlterTableModifyColumn alterColumn = (MySqlAlterTableModifyColumn) sqlAlterTableItem;
                SQLColumnDefinition definition = alterColumn.getNewColumnDefinition();
                StringBuilder builder = new StringBuilder("ALTER TABLE \"");
                builder.append(tableName).append("\"");
                builder.append(" MODIFY ").append(buildColumn(definition, null)).append(";\n");
                SQLCharExpr commentSqlExpr = (SQLCharExpr) definition.getComment();
                String columnName = definition.getColumnName().replace("`", "").replace("\"", "").toUpperCase();;
                String columnComment = null;
                if (Objects.nonNull(commentSqlExpr)) {
                    columnComment = commentSqlExpr.getText();
                }
                if (StringUtils.isNotBlank(columnComment)) {
                    commentList.add("COMMENT ON COLUMN \"" + tableName + "\".\"" + columnName + "\" IS '" + columnComment + "';");
                }
                alterList.add(builder.toString());
            } else if (sqlAlterTableItem instanceof SQLAlterTableAddIndex) {
                StringBuilder builder = new StringBuilder();
                SQLAlterTableAddIndex addIndex = (SQLAlterTableAddIndex) sqlAlterTableItem;
                SQLIndexDefinition sqlIndexDefinition = addIndex.getIndexDefinition();
                List<SQLSelectOrderByItem> sqlSelectOrderByItems = sqlIndexDefinition.getColumns();
                List<String> keys = new ArrayList<>();
                sqlSelectOrderByItems.forEach(keyItem -> {
                    if (keyItem.getExpr() instanceof SQLIdentifierExpr) {
                        SQLIdentifierExpr expr = (SQLIdentifierExpr) keyItem.getExpr();
                        keys.add("\""+expr.getName().replace("`","").toUpperCase() + "\"");
                    } else if (keyItem.getExpr() instanceof SQLMethodInvokeExpr) {
                        SQLMethodInvokeExpr invokeExpr = (SQLMethodInvokeExpr) keyItem.getExpr();
                        keys.add("\""+invokeExpr.getMethodName().replace("`","").toUpperCase() + "\"");
                    }
                });
                String indexName = "IDX_" + tableName + "_" + StringUtils.join(keys, "_").replace("\"","");
                alterList.add("CREATE INDEX \"" + indexName + "\" ON \"" + tableName + "\"(" + StringUtils.join(keys, ",") + ");");
            } else if (sqlAlterTableItem instanceof SQLAlterTableAddConstraint) {
                SQLAlterTableAddConstraint addIndex = (SQLAlterTableAddConstraint) sqlAlterTableItem;
                SQLConstraint sqlConstraint = addIndex.getConstraint();
                if (sqlConstraint instanceof MySqlPrimaryKey) {
                    MySqlPrimaryKey mySqlPrimaryKey = (MySqlPrimaryKey) sqlConstraint;
                    List<SQLSelectOrderByItem> sqlSelectOrderByItems = mySqlPrimaryKey.getIndexDefinition().getColumns();
                    SQLIdentifierExpr expr = (SQLIdentifierExpr) sqlSelectOrderByItems.get(0).getExpr();
                    alterList.add("ALTER TABLE \"" + tableName + "\" ADD CONSTRAINT  PRIMARY KEY(\"" + expr.getName().replace("`", "").toUpperCase() + "\");");
                } else if (sqlConstraint instanceof MySqlUnique) {
                    MySqlUnique mySqlKey = (MySqlUnique) sqlConstraint;
                    SQLIndexDefinition sqlIndexDefinition = mySqlKey.getIndexDefinition();
                    List<SQLSelectOrderByItem> sqlSelectOrderByItems = sqlIndexDefinition.getColumns();
                    List<String> keys = new ArrayList<>();
                    sqlSelectOrderByItems.forEach(keyItem -> {
                        if (keyItem.getExpr() instanceof SQLIdentifierExpr) {
                            SQLIdentifierExpr expr = (SQLIdentifierExpr) keyItem.getExpr();
                            keys.add("\""+expr.getName().replace("`","").toUpperCase() + "\"");
                        } else if (keyItem.getExpr() instanceof SQLMethodInvokeExpr) {
                            SQLMethodInvokeExpr invokeExpr = (SQLMethodInvokeExpr) keyItem.getExpr();
                            keys.add("\""+invokeExpr.getMethodName().replace("`","").toUpperCase() + "\"");
                        }
                    });
                    String indexName = "UNIQUE_" + tableName + "_" + StringUtils.join(keys, "_").replace("\"","");
                    alterList.add("ALTER TABLE \"" + tableName + "\" ADD CONSTRAINT \""+ indexName +"\" UNIQUE(\"" + StringUtils.join(keys, ",") + "\");");
                } else if (sqlConstraint instanceof MySqlKey) {
                    MySqlKey mySqlKey = (MySqlKey) sqlConstraint;
                    SQLIndexDefinition sqlIndexDefinition = mySqlKey.getIndexDefinition();
                    List<SQLSelectOrderByItem> sqlSelectOrderByItems = sqlIndexDefinition.getColumns();
                    List<String> keys = new ArrayList<>();
                    sqlSelectOrderByItems.forEach(keyItem -> {
                        if (keyItem.getExpr() instanceof SQLIdentifierExpr) {
                            SQLIdentifierExpr expr = (SQLIdentifierExpr) keyItem.getExpr();
                            keys.add("\""+expr.getName().replace("`","").toUpperCase() + "\"");
                        } else if (keyItem.getExpr() instanceof SQLMethodInvokeExpr) {
                            SQLMethodInvokeExpr invokeExpr = (SQLMethodInvokeExpr) keyItem.getExpr();
                            keys.add("\""+invokeExpr.getMethodName().replace("`","").toUpperCase() + "\"");
                        }
                    });
                    String indexName = "IDX_" + tableName + "_" + StringUtils.join(keys, "_").replace("\"","");
                    alterList.add("CREATE INDEX \"" + indexName + "\" ON \"" + tableName + "\"(" + StringUtils.join(keys, ",") + ");");
                }
            } else if (sqlAlterTableItem instanceof MySqlAlterTableChangeColumn) {
                String columnName = ((MySqlAlterTableChangeColumn) sqlAlterTableItem).getColumnName().getSimpleName().replace("`", "").replace("\"", "").toUpperCase();
                SQLColumnDefinition newColumn = ((MySqlAlterTableChangeColumn) sqlAlterTableItem).getNewColumnDefinition();
                String newColumnName = newColumn.getColumnName().replace("`", "").replace("\"", "").toUpperCase();
                alterList.add("ALTER TABLE \""+ tableName + "\" ALTER \""+ columnName +"\" RENAME TO \"" + newColumnName + "\";");
                StringBuilder builder = new StringBuilder("ALTER TABLE \"");
                builder.append(tableName).append("\"");
                builder.append(" MODIFY ").append(buildColumn(newColumn, null)).append(";\n");
                SQLCharExpr commentSqlExpr = (SQLCharExpr) newColumn.getComment();
                String columnComment = null;
                if (Objects.nonNull(commentSqlExpr)) {
                    columnComment = commentSqlExpr.getText();
                }
                if (StringUtils.isNotBlank(columnComment)) {
                    commentList.add("COMMENT ON COLUMN \"" + tableName + "\".\"" + newColumnName + "\" IS '" + columnComment + "';");
                }
                alterList.add(builder.toString());
            }
        });
    }

    private void convertRenameTableStatement(MySqlRenameTableStatement statement){
        MySqlRenameTableStatement.Item item = (MySqlRenameTableStatement.Item) statement.getItems().get(0);
        String name = item.getName().getSimpleName().replace("`","").toUpperCase();
        String toName = item.getTo().getSimpleName().replace("`","").toUpperCase();
        alterList.add("ALTER TABLE \"" + name + "\" RENAME TO \"" + toName + "\";");
    }

    private void convertDropTableStatement(SQLDropTableStatement statement){
        String table = ((SQLIdentifierExpr)statement.getTableSources().get(0).getExpr()).getName().replace("`","").toUpperCase();
        alterList.add("DROP TABLE IF EXISTS \"" + table + "\";");
    }

    private void convertTruncateStatement(SQLTruncateStatement statement){
        String table = ((SQLIdentifierExpr)statement.getTableSources().get(0).getExpr()).getName().replace("`","").toUpperCase();
        alterList.add("TRUNCATE TABLE \"" + table + "\";");
    }

    private String buildColumn(SQLColumnDefinition definition, String increment) {
        StringBuilder builder = new StringBuilder("");
        String columnName = definition.getColumnName().replace("`", "").replace("\"", "").toUpperCase();
        Boolean autoIncrement = definition.isAutoIncrement();
        SQLDataTypeImpl dataType = (SQLDataTypeImpl) definition.getDataType();
        String dataTypeName = dataType.getName().toUpperCase();
        List<SQLExpr> sqlExprs = dataType.getArguments();
        List<SQLColumnConstraint> constraints = definition.getConstraints();
        if ("VARCHAR".equals(dataTypeName)) {
            SQLIntegerExpr sqlIntegerExpr = (SQLIntegerExpr) sqlExprs.get(0);
            builder.append("\"").append(columnName).append("\" ").append(dataTypeName).append("(").append(sqlIntegerExpr.getNumber()).append(")");
        } else if ("TIMESTAMP".equals(dataTypeName) || "DATETIME".equals(dataTypeName)){
            builder.append("\"").append(columnName).append("\" ").append("TIMESTAMP(0)");
        } else if ("BIT".equals(dataTypeName)){
            builder.append("\"").append(columnName).append("\" ").append("TINYINT");
        } else if ("LONGTEXT".equals(dataTypeName)){
            builder.append("\"").append(columnName).append("\" ").append("TEXT");
        } else if ("MEDIUMTEXT".equals(dataTypeName)){
            builder.append("\"").append(columnName).append("\" TEXT");
        } else if ("DECIMAL".equals(dataTypeName)){
            SQLIntegerExpr precision = (SQLIntegerExpr) sqlExprs.get(0);
            SQLIntegerExpr scale = (SQLIntegerExpr) sqlExprs.get(1);
            builder.append("\"").append(columnName).append("\" ").append(" DECIMAL(").append(precision.getNumber()).append(", ").append(scale.getNumber()).append(")");
        } else {
            builder.append("\"").append(columnName).append("\" ").append(dataTypeName);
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
            if (sqlExpr instanceof SQLIntegerExpr) {
                SQLIntegerExpr sqlIntegerExpr = (SQLIntegerExpr) sqlExpr;
                builder.append(sqlIntegerExpr.getValue());
            } else if (sqlExpr instanceof SQLBinaryExpr) {
                SQLBinaryExpr sqlBinaryExpr = (SQLBinaryExpr) sqlExpr;
                builder.append(sqlBinaryExpr.getValue());
            } else if (sqlExpr instanceof SQLCurrentTimeExpr) {
                builder.append("CURRENT_TIMESTAMP()");
            } else if (sqlExpr instanceof SQLCharExpr) {
                SQLCharExpr sqlCharExpr = (SQLCharExpr) sqlExpr;
                builder.append("'").append(sqlCharExpr.getText()).append("'");
            }
        }
        if (CollectionUtils.isNotEmpty(constraints) && constraints.get(0) instanceof SQLNotNullConstraint) {
            builder.append(" NOT NULL");
        } else {
            if (Objects.isNull(sqlExpr) || sqlExpr instanceof SQLNullExpr) {
                builder.append(" NULL");
            }
        }
        return builder.toString();
    }
}
