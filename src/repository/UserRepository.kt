package repository

import model.AppUser

interface UserRepository {
    fun findByUsername(username: String): Pair<AppUser, String>?
    fun create(username: String, passwordHash: String, role: model.UserRole, workshopId: Long?)
}
