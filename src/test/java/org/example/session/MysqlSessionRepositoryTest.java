package org.example.session;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

/**
 * MysqlSessionRepository 集成测试：需要本机 MySQL 可用。
 *
 * <p>使用独立数据库 {@code superbizagent_test}，不污染业务库。
 * 若无法连接（.env 缺账号或 MySQL 未启动），整个测试类自动跳过。
 */
class MysqlSessionRepositoryTest {

    private static final String DB = "superbizagent_test";
    private static final String HOST = "localhost";
    private static final int PORT = 3306;

    private static String user;
    private static String password;
    private static boolean available;

    private JdbcTemplate jdbcTemplate;
    private MysqlSessionRepository repository;
    private MutableClock clock;

    @BeforeAll
    static void prepareDatabase() {
        Properties env = readDotEnv();
        user = firstNonBlank(System.getenv("MYSQL_USER"), env.getProperty("MYSQL_USER"), "root");
        password = firstNonBlank(System.getenv("MYSQL_PASSWORD"), env.getProperty("MYSQL_PASSWORD"), "");

        try (Connection conn = DriverManager.getConnection(serverUrl(), user, password);
             Statement st = conn.createStatement()) {
            st.execute("CREATE DATABASE IF NOT EXISTS " + DB + " DEFAULT CHARACTER SET utf8mb4");
        } catch (Exception e) {
            available = false;
            return;
        }

        try (Connection conn = DriverManager.getConnection(dbUrl(), user, password);
             Statement st = conn.createStatement()) {
            for (String sql : readSchema().split(";")) {
                if (!sql.isBlank()) {
                    st.execute(sql);
                }
            }
            available = true;
        } catch (Exception e) {
            available = false;
        }
    }

    @BeforeEach
    void setUp() {
        Assumptions.assumeTrue(available, "本机 MySQL 不可用，跳过 MySQL 集成测试");
        clock = new MutableClock(Instant.parse("2026-09-10T00:00:00Z"));
        jdbcTemplate = new JdbcTemplate(new DriverManagerDataSource(dbUrl(), user, password));
        jdbcTemplate.execute("DELETE FROM chat_message");
        jdbcTemplate.execute("DELETE FROM chat_session");
        repository = new MysqlSessionRepository(jdbcTemplate, clock, 6);
    }

    @Test
    @DisplayName("保存后能查到会话及历史消息，且顺序正确")
    void savesAndFindsWithMessages() {
        Session session = new Session("s1", clock.instant(), 6);
        session.addTurn("你好", "你好呀");

        repository.save(session);

        Session loaded = repository.find("s1").orElseThrow();
        List<Message> messages = loaded.messages();
        assertEquals(2, messages.size());
        assertEquals(Message.Role.USER, messages.get(0).role());
        assertEquals("你好", messages.get(0).content());
        assertEquals(Message.Role.ASSISTANT, messages.get(1).role());
        assertEquals("你好呀", messages.get(1).content());
    }

    @Test
    @DisplayName("查询不存在的会话返回空")
    void findMissingReturnsEmpty() {
        assertTrue(repository.find("nope").isEmpty());
    }

    @Test
    @DisplayName("删除会话时，其历史消息一并删除（外键级联）")
    void deletesSessionAndMessages() {
        Session session = new Session("s1", clock.instant(), 6);
        session.addTurn("q", "a");
        repository.save(session);

        repository.delete("s1");

        assertTrue(repository.find("s1").isEmpty());
        Integer remaining = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM chat_message WHERE session_id = ?", Integer.class, "s1");
        assertEquals(0, remaining);
    }

    @Test
    @DisplayName("换一个 repository 实例仍能读到（模拟进程重启不丢）")
    void survivesNewRepositoryInstance() {
        Session session = new Session("s1", clock.instant(), 6);
        session.addTurn("q1", "a1");
        repository.save(session);

        MysqlSessionRepository another = new MysqlSessionRepository(jdbcTemplate, clock, 6);

        assertTrue(another.find("s1").isPresent());
        assertEquals("q1", another.find("s1").orElseThrow().messages().get(0).content());
    }

    // ==================== 辅助方法 ====================

    private static String serverUrl() {
        return "jdbc:mysql://" + HOST + ":" + PORT + "/?useUnicode=true&characterEncoding=utf8"
                + "&serverTimezone=UTC&useSSL=false&allowPublicKeyRetrieval=true";
    }

    private static String dbUrl() {
        return "jdbc:mysql://" + HOST + ":" + PORT + "/" + DB + "?useUnicode=true&characterEncoding=utf8"
                + "&serverTimezone=UTC&useSSL=false&allowPublicKeyRetrieval=true";
    }

    private static String readSchema() {
        try (InputStream in = MysqlSessionRepositoryTest.class.getResourceAsStream("/schema.sql")) {
            assertNotNull(in, "classpath 下应存在 schema.sql");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("读取 schema.sql 失败", e);
        }
    }

    private static Properties readDotEnv() {
        Properties props = new Properties();
        Path path = Path.of(".env");
        if (!Files.exists(path)) {
            return props;
        }
        try {
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#") || !trimmed.contains("=")) {
                    continue;
                }
                int idx = trimmed.indexOf('=');
                props.setProperty(trimmed.substring(0, idx).trim(), trimmed.substring(idx + 1).trim());
            }
        } catch (IOException e) {
            // 读不到就当作没有，交给可用性判断
        }
        return props;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }
}
