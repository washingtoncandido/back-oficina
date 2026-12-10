package service

import model.BackupListResponse
import model.BackupResponse
import model.BackupRestoreResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.Path
import repository.DatabaseProvider
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

class BackupService(
    private val databaseProvider: DatabaseProvider,
    backupDirectory: String = System.getenv("BACKUP_DIRECTORY") ?: "backups"
) {
    private val directory: Path = Path.of(backupDirectory)
    private val databasePath: String = databaseProvider.databasePath

    fun createBackup(): BackupResponse {
        Files.createDirectories(directory)
        val timestamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")
            .withZone(ZoneOffset.UTC)
            .format(Instant.now())
        val backup = directory.resolve("oficinas-$timestamp.db")
        val database = Path.of(databasePath).toAbsolutePath()

        if (!Files.isRegularFile(database)) {
            throw InvalidBackupException("Database file was not found: $database")
        }

        databaseProvider.openConnection(database.toString()).use { connection ->
            connection.createStatement().use { statement ->
                val escaped = backup.toAbsolutePath().toString().replace("'", "''")
                statement.execute("VACUUM INTO '$escaped'")
            }
        }

        validateBackup(backup)
        val createdAt = Instant.now()
        return BackupResponse(backup.fileName.toString(), Files.size(backup), createdAt)
    }

    fun listBackups(): BackupListResponse {
        Files.createDirectories(directory)
        val backups = Files.list(directory).use { paths ->
            paths
                .filter { Files.isRegularFile(it) && it.fileName.toString().endsWith(".db") }
                .sorted(Comparator.comparingLong<Path> { Files.getLastModifiedTime(it).toMillis() }.reversed())
                .map { path ->
                    BackupResponse(
                        name = path.fileName.toString(),
                        sizeBytes = Files.size(path),
                        createdAt = Files.getLastModifiedTime(path).toInstant()
                    )
                }
                .toList()
        }
        return BackupListResponse(backups)
    }

    fun restoreBackup(name: String): BackupRestoreResponse {
        val backup = safeBackupPath(name)
        if (!Files.isRegularFile(backup)) throw BackupNotFoundException(name)
        validateBackup(backup)

        val database = Path.of(databasePath).toAbsolutePath()
        Files.createDirectories(database.parent)
        val temporary = Files.createTempFile(database.parent, "restore-", ".db")

        Files.copy(backup, temporary, StandardCopyOption.REPLACE_EXISTING)
        validateBackup(temporary)
        Files.move(temporary, database, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)

        return BackupRestoreResponse(name)
    }

    private fun safeBackupPath(name: String): Path {
        require(name.matches(Regex("[A-Za-z0-9._-]+\\.db"))) {
            "Invalid backup name"
        }
        val backup = directory.resolve(name).normalize().toAbsolutePath()
        val base = directory.toAbsolutePath().normalize()
        require(backup.startsWith(base)) { "Invalid backup name" }
        return backup
    }

    private fun validateBackup(path: Path) {
        if (!Files.isRegularFile(path) || Files.size(path) == 0L) {
            throw InvalidBackupException("Backup is empty or missing")
        }

        try {
            databaseProvider.openConnection(path.toAbsolutePath().toString()).use { connection ->
                connection.createStatement().use { statement ->
                    statement.executeQuery("PRAGMA integrity_check").use { result ->
                        if (!result.next() || result.getString(1) != "ok") {
                            throw InvalidBackupException("Backup failed SQLite integrity validation")
                        }
                    }
                }
            }
        } catch (exception: java.sql.SQLException) {
            throw InvalidBackupException("Backup is not a valid SQLite database")
        }
    }
}
