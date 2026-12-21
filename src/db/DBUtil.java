package db;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Properties;

/**
 * 数据库工具类（JDBC）。
 *
 * 职责：
 * 1. 从 config/db.properties 读取连接信息（url / 用户名 / 密码）；
 * 2. 提供获取数据库连接的方法；
 * 3. 提供统一关闭数据库资源（Connection / Statement / ResultSet）的方法；
 * 4. 把异常日志写入 logs/app.log，便于排查问题。
 *
 * 说明：db.properties 中含真实密码，已被 .gitignore 排除；
 *      仓库中只提交 db.properties.example 作为模板。
 */
public class DBUtil {

    /** 默认配置文件路径（相对于程序运行目录，即项目根目录） */
    private static final String DEFAULT_CONFIG = "config/db.properties";

    private static String url;
    private static String user;
    private static String password;
    private static boolean configLoaded = false;

    /** 工具类，不允许实例化 */
    private DBUtil() {
    }

    /** 读取配置文件（只在第一次获取连接时执行一次） */
    private static synchronized void loadConfig() throws SQLException {
        if (configLoaded) {
            return;
        }
        // 支持通过启动参数 -Ddb.config=路径 指定其他位置的配置文件
        String path = System.getProperty("db.config", DEFAULT_CONFIG);
        File file = new File(path);
        if (!file.exists()) {
            throw new SQLException("找不到数据库配置文件：" + file.getAbsolutePath()
                + "\n请把 config/db.properties.example 复制为 config/db.properties，并填写正确的连接信息。");
        }
        Properties props = new Properties();
        try (InputStream in = new FileInputStream(file);
             InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            props.load(reader);
        } catch (IOException e) {
            throw new SQLException("读取数据库配置文件失败：" + e.getMessage(), e);
        }
        url = props.getProperty("db.url", "").trim();
        user = props.getProperty("db.user", "").trim();
        password = props.getProperty("db.password", "");
        if (url.isEmpty()) {
            throw new SQLException("配置文件中缺少 db.url 配置项");
        }
        try {
            // 显式加载驱动类（JDBC 4.0+ 可自动加载，这里写出便于理解驱动加载原理）
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new SQLException("未找到 MySQL JDBC 驱动，请确认 lib 目录下存在 "
                + "mysql-connector-j-8.0.32.jar，且运行时已加入 classpath。", e);
        }
        configLoaded = true;
    }

    /** 获取数据库连接；失败时抛出带中文提示的 SQLException */
    public static Connection getConnection() throws SQLException {
        loadConfig();
        try {
            return DriverManager.getConnection(url, user, password);
        } catch (SQLException e) {
            throw new SQLException("数据库连接失败：" + e.getMessage()
                + "\n请检查：MySQL 是否已启动、config/db.properties 中的端口/用户名/密码是否正确、"
                + "数据库 logistics_system 是否已用 sql/init.sql 创建。", e);
        }
    }

    /** 按传入的相反顺序关闭数据库资源（关闭时出现的异常只记录日志，不再抛出） */
    public static void close(AutoCloseable... resources) {
        if (resources == null) {
            return;
        }
        for (int i = resources.length - 1; i >= 0; i--) {
            if (resources[i] != null) {
                try {
                    resources[i].close();
                } catch (Exception e) {
                    logError("关闭数据库资源失败", e);
                }
            }
        }
    }

    /** 把异常信息追加写入 logs/app.log（日志写入失败不影响主流程） */
    public static void logError(String context, Throwable t) {
        try {
            File logDir = new File("logs");
            if (!logDir.exists()) {
                logDir.mkdirs();
            }
            try (PrintWriter pw = new PrintWriter(new FileWriter(new File(logDir, "app.log"), true))) {
                String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
                pw.println("==== " + time + " | " + context + " ====");
                t.printStackTrace(pw);
                pw.println();
            }
        } catch (IOException ignore) {
            // 写日志失败不影响业务，故忽略
        }
    }
}
