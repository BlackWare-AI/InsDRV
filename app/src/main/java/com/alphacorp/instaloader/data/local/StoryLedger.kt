package com.alphacorp.instaloader.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.alphacorp.instaloader.data.model.CollectedStory

class StoryLedger(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION,
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_STORIES (
                $COLUMN_KEY TEXT PRIMARY KEY NOT NULL,
                $COLUMN_MEDIA_ID TEXT NOT NULL,
                $COLUMN_USERNAME TEXT NOT NULL,
                $COLUMN_OWNER_ID TEXT NOT NULL,
                $COLUMN_PUBLISHED_AT INTEGER NOT NULL,
                $COLUMN_MEDIA_TYPE TEXT NOT NULL,
                $COLUMN_LOCAL_PATH TEXT NOT NULL,
                $COLUMN_SHA256 TEXT NOT NULL,
                $COLUMN_COLLECTED_AT INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            "CREATE INDEX index_story_username_date ON $TABLE_STORIES($COLUMN_USERNAME, $COLUMN_PUBLISHED_AT)",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE_STORIES ADD COLUMN $COLUMN_SHA256 TEXT NOT NULL DEFAULT ''")
        }
    }

    @Synchronized
    fun knownStoryKeys(): Set<String> {
        val keys = LinkedHashSet<String>()
        readableDatabase.query(
            true,
            TABLE_STORIES,
            arrayOf(COLUMN_OWNER_ID, COLUMN_MEDIA_ID),
            null,
            null,
            null,
            null,
            null,
            null,
        ).use { cursor ->
            while (cursor.moveToNext()) {
                keys += "${cursor.getString(0)}:${cursor.getString(1)}"
            }
        }
        return keys
    }

    @Synchronized
    fun save(stories: List<CollectedStory>) {
        if (stories.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val now = System.currentTimeMillis()
            stories.forEach { story ->
                val values = ContentValues().apply {
                    put(COLUMN_KEY, story.key)
                    put(COLUMN_MEDIA_ID, story.mediaId)
                    put(COLUMN_USERNAME, story.username)
                    put(COLUMN_OWNER_ID, story.ownerId)
                    put(COLUMN_PUBLISHED_AT, story.publishedAt)
                    put(COLUMN_MEDIA_TYPE, story.mediaType)
                    put(COLUMN_LOCAL_PATH, story.localPath)
                    put(COLUMN_SHA256, story.sha256)
                    put(COLUMN_COLLECTED_AT, now)
                }
                db.insertWithOnConflict(TABLE_STORIES, null, values, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun count(): Int = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM $TABLE_STORIES",
        null,
    ).use { cursor ->
        if (cursor.moveToFirst()) cursor.getInt(0) else 0
    }

    companion object {
        private const val DATABASE_NAME = "insdrv_story_ledger.db"
        private const val DATABASE_VERSION = 2
        private const val TABLE_STORIES = "stories"
        private const val COLUMN_KEY = "story_key"
        private const val COLUMN_MEDIA_ID = "media_id"
        private const val COLUMN_USERNAME = "username"
        private const val COLUMN_OWNER_ID = "owner_id"
        private const val COLUMN_PUBLISHED_AT = "published_at"
        private const val COLUMN_MEDIA_TYPE = "media_type"
        private const val COLUMN_LOCAL_PATH = "local_path"
        private const val COLUMN_SHA256 = "sha256"
        private const val COLUMN_COLLECTED_AT = "collected_at"
    }
}
