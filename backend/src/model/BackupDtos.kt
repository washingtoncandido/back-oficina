package model

import java.time.Instant

data class BackupResponse(
    val name: String,
    val sizeBytes: Long,
    val createdAt: Instant
)

data class BackupListResponse(
    val backups: List<BackupResponse>
)

data class BackupRestoreResponse(
    val restoredBackup: String,
    val status: String = "RESTORED"
)
