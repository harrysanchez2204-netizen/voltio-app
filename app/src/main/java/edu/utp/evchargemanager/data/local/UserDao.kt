package edu.utp.evchargemanager.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** DAO de usuarios (inicio de sesión, registro y preferencias). */
@Dao
interface UserDao {

    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    suspend fun findByUsername(username: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    suspend fun findById(userId: Int): UserEntity?

    /** ABORT: falla si el nombre de usuario ya existe (índice único). */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(user: UserEntity): Long

    @Query("UPDATE users SET passwordHash = :passwordHash, fullName = :fullName WHERE id = :userId")
    suspend fun updateCredentials(userId: Int, passwordHash: String, fullName: String)

    @Query("UPDATE users SET themeMode = :themeMode WHERE id = :userId")
    suspend fun updateThemeMode(userId: Int, themeMode: String)

    @Query("SELECT COUNT(*) FROM users")
    suspend fun count(): Int
}
