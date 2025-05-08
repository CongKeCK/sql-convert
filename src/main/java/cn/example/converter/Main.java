package cn.example.converter;

import com.alibaba.druid.sql.SQLUtils;
import com.alibaba.druid.sql.ast.SQLStatement;
import com.alibaba.druid.util.JdbcConstants;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PushbackInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Scanner;
import java.util.zip.GZIPInputStream;

public class Main {
    final static private Charset INPUT_CHARSET = StandardCharsets.UTF_8;

    public static void main(String[] args) {
        String sql = "SELECT \n" +
                "    u.id AS user_id,\n" +
                "    u.name AS user_name,\n" +
                "    COUNT(o.id) AS total_orders,\n" +
                "    SUM(o.amount) AS total_amount,\n" +
                "    IFNULL(u.email, 'no_email') AS email,\n" +
                "    DATE_FORMAT(u.created_at, '%Y-%m') AS reg_month\n" +
                "FROM users u\n" +
                "LEFT JOIN orders o ON u.id = o.user_id\n" +
                "WHERE u.status = 1\n" +
                "GROUP BY u.id, u.name\n" +
                "HAVING total_orders > 5 AND total_amount > 1000\n" +
                "ORDER BY total_amount DESC\n" +
                "LIMIT 10 OFFSET 20;";
        String database = JdbcConstants.KINGBASE.name();
        long start = System.currentTimeMillis();
        List<SQLStatement> stmtList = SQLUtils.parseStatements(sql, JdbcConstants.MYSQL);
        String finalSchemaName = "";
        stmtList.forEach(item -> {
            if (JdbcConstants.DM.name().equals(database)) {
                DamengConverter damengConverter = new DamengConverter(item);
                List<String> result = damengConverter.convertStatement();
                result.forEach(System.out::println);
            } else if (JdbcConstants.GBASE.name().equals(database)) {
                // 南大通用
                GBaseConverter gBaseConverter = new GBaseConverter(item, finalSchemaName);
                List<String> result = gBaseConverter.convertStatement();
                result.forEach(System.out::println);
            } else if (JdbcConstants.KINGBASE.name().equals(database)) {
                KingBaseConverter kingBaseConverter = new KingBaseConverter(item, finalSchemaName);
                List<String> result = kingBaseConverter.convertStatement();
                result.forEach(System.out::println);
            }
        });
        System.out.println("用时："+(System.currentTimeMillis()- start));

    }

    public static void test(String[] args) throws IOException {
        if (args.length < 1) {
            System.err.println("Usage: input_file1 input_file2...");
            System.exit(1);
        }
        System.out.println("Please select database!\n1:Dameng\n2:GBase\n3:KingBase");
        Scanner sc = new Scanner(System.in);
        int database = sc.nextInt();
        if (!Arrays.asList(1,2,3).contains(database)) {
            System.err.println("Usage: 1/2/3");
        }
        String schemaName = null;
        if (Arrays.asList(2,3).contains(database)) {
            System.out.println("Please input schema!");
            Scanner schema = new Scanner(System.in);
            schemaName = schema.next();
        }
        StringBuilder sb = new StringBuilder();
        for (String str : args) {
            BufferedReader reader = new BufferedReader(new InputStreamReader(readFile(str), INPUT_CHARSET));
            String line = "";
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
            reader.close();
        }
        List<SQLStatement> stmtList = SQLUtils.parseStatements(sb.toString(), JdbcConstants.MYSQL);
        String finalSchemaName = schemaName;
        stmtList.forEach(item -> {
            if (database == 1) {
                DamengConverter damengConverter = new DamengConverter(item);
                List<String> result = damengConverter.convertStatement();
                result.forEach(sss -> {
                    System.out.println(sss);
                });
            } else if (database == 2) {
                GBaseConverter gBaseConverter = new GBaseConverter(item, finalSchemaName);
                List<String> result = gBaseConverter.convertStatement();
                result.forEach(sss -> {
                    System.out.println(sss);
                });
            } else if (database == 3) {
                KingBaseConverter kingBaseConverter = new KingBaseConverter(item, finalSchemaName);
                List<String> result = kingBaseConverter.convertStatement();
                result.forEach(sss -> {
                    System.out.println(sss);
                });
            }
        });
    }

    public static InputStream readFile(String name) throws IOException {
        InputStream input = new BufferedInputStream(new FileInputStream(name));
        PushbackInputStream pb = new PushbackInputStream( input, 2 );
        byte [] magicbytes = new byte[2];
        pb.read(magicbytes);
        pb.unread(magicbytes);
        ByteBuffer bb = ByteBuffer.wrap(magicbytes);
        bb.order(ByteOrder.LITTLE_ENDIAN);
        short magic = bb.getShort();
        if( magic == (short)GZIPInputStream.GZIP_MAGIC ) {
            return new GZIPInputStream( pb );
        } else {
            return pb;
        }
    }
}
