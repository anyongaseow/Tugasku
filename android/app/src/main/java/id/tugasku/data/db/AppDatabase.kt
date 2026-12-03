package id.tugasku.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AreaEntity::class, ProjectEntity::class, SectionEntity::class, TaskEntity::class, TaskFts::class,
        ChecklistItemEntity::class, LabelEntity::class, TaskLabelEntity::class, ReminderEntity::class,
        OutboxEntity::class, AttachmentEntity::class, TimeEntryEntity::class,
        MemberEntity::class, FollowUpEntity::class,
    ],
    version = 6,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun team(): TeamDao
    abstract fun tasks(): TaskDao
    abstract fun projects(): ProjectDao
    abstract fun details(): DetailDao
    abstract fun attachments(): AttachmentDao
    abstract fun time(): TimeDao

    companion object {
        const val NAME = "tugasku.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME).build()
    }
}
