package service

class BackupNotFoundException(name: String) :
    StockDomainException("BACKUP_NOT_FOUND", "Backup $name was not found")

class InvalidBackupException(message: String) :
    StockDomainException("INVALID_BACKUP", message)
