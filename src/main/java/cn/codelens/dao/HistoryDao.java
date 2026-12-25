package cn.codelens.dao;

import cn.codelens.model.Project;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** 只保存工程路径与统计摘要，不把用户源码写入历史库。 */
public final class HistoryDao {
    public record Entry(Path path, String time, int types, int issues) { }
    private final Path database;

    public HistoryDao(Path database) {
        this.database = database;
    }

    private Connection connect() throws SQLException, IOException {
        Files.createDirectories(database.toAbsolutePath().getParent());
        Connection db = DriverManager.getConnection("jdbc:sqlite:" + database.toAbsolutePath());
        try (Statement statement = db.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS recent (
                        path TEXT PRIMARY KEY, scanned TEXT NOT NULL,
                        types INTEGER NOT NULL, issues INTEGER NOT NULL)
                    """);
        } catch (SQLException ex) {
            db.close();
            throw ex;
        }
        return db;
    }

    public void save(Project project) throws SQLException, IOException {
        try (Connection db = connect();
             PreparedStatement ps = db.prepareStatement("INSERT OR REPLACE INTO recent VALUES (?, ?, ?, ?)")) {
            ps.setString(1, project.root().toString());
            ps.setString(2, LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            ps.setInt(3, project.types().size());
            ps.setInt(4, project.issues().size());
            ps.executeUpdate();
        }
    }

    public List<Entry> recent() throws SQLException, IOException {
        List<Entry> entries = new ArrayList<>();
        try (Connection db = connect();
             Statement query = db.createStatement();
             ResultSet rows = query.executeQuery("SELECT * FROM recent ORDER BY rowid DESC LIMIT 10")) {
            while (rows.next()) {
                entries.add(new Entry(Path.of(rows.getString(1)), rows.getString(2),
                        rows.getInt(3), rows.getInt(4)));
            }
        }
        return entries;
    }
}
