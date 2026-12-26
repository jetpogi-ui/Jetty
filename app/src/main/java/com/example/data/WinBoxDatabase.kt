package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "imported_binaries")
data class ImportedBinaryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val localPath: String,
    val fileSizeBytes: Long,
    val formatBadge: String,
    val machineArch: String,
    val subsystem: String,
    val runtimeTier: String,
    val minOsVersion: String,
    val entropy: Double,
    val isPacked: Boolean,
    val canRun8086: Boolean,
    val dllCount: Int,
    val importedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "container_profiles")
data class ContainerProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val windowsVersion: String,
    val cpuEngine: String,
    val graphicsBackend: String,
    val audioBackend: String,
    val resolution: String,
    val dpi: Int,
    val envVars: String,
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface WinBoxDao {
    @Query("SELECT * FROM imported_binaries ORDER BY importedAt DESC")
    fun observeImportedBinaries(): Flow<List<ImportedBinaryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBinary(entity: ImportedBinaryEntity): Long

    @Query("DELETE FROM imported_binaries WHERE id = :id")
    suspend fun deleteBinaryById(id: Long)

    @Query("SELECT * FROM container_profiles ORDER BY isDefault DESC, createdAt ASC")
    fun observeContainers(): Flow<List<ContainerProfileEntity>>

    @Query("SELECT COUNT(*) FROM container_profiles")
    suspend fun countContainers(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContainer(entity: ContainerProfileEntity): Long

    @Update
    suspend fun updateContainer(entity: ContainerProfileEntity)

    @Query("DELETE FROM container_profiles WHERE id = :id")
    suspend fun deleteContainerById(id: Long)
}

@Database(
    entities = [ImportedBinaryEntity::class, ContainerProfileEntity::class],
    version = 1,
    exportSchema = false
)
abstract class WinBoxDatabase : RoomDatabase() {
    abstract fun dao(): WinBoxDao

    companion object {
        @Volatile
        private var instance: WinBoxDatabase? = null

        fun getInstance(context: Context): WinBoxDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    WinBoxDatabase::class.java,
                    "winbox_local.db"
                ).build().also { instance = it }
            }
        }
    }
}
