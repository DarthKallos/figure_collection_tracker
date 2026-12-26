package com.example.figfolio.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(entities = [Figure::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun figureDao(): FigureDao

    companion object {
        /** Figures that a fresh install starts with, in the same format as an export. */
        private const val STARTER_FILE = "starter.csv"

        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext).also { instance = it }
            }

        private fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "figfolio.db")
                .addCallback(object : Callback() {
                    // Runs once, when the database is first created
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        CoroutineScope(Dispatchers.IO).launch { addStarterFigures(context) }
                    }
                })
                .build()

        private suspend fun addStarterFigures(context: Context) {
            val text = runCatching {
                context.assets.open(STARTER_FILE).bufferedReader().use { it.readText() }
            }.getOrNull() ?: return
            val dao = get(context).figureDao()
            FigureCsv.read(text)?.forEach { dao.insert(it.copy(customOrder = dao.nextOrder())) }
        }
    }
}
