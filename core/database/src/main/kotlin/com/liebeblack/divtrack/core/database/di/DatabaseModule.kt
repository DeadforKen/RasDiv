package com.liebeblack.divtrack.core.database.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.liebeblack.divtrack.core.database.DatabaseRebuildTracker
import com.liebeblack.divtrack.core.database.DivTrackDatabase
import com.liebeblack.divtrack.core.database.RebuildingOpenHelperFactory
import com.liebeblack.divtrack.core.database.datasource.RateLocalDataSource
import com.liebeblack.divtrack.core.database.datasource.RoomRateLocalDataSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    /**
     * La base entra siempre por [RebuildingOpenHelperFactory]: un archivo dañado se recrea
     * (con aviso al usuario) en vez de tumbar la app al leer. El porqué, en el KDoc de la
     * fábrica y en la ADR 31.
     */
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
        tracker: DatabaseRebuildTracker,
    ): DivTrackDatabase =
        Room.databaseBuilder(
            context,
            DivTrackDatabase::class.java,
            DivTrackDatabase.NAME,
        )
            .openHelperFactory(RebuildingOpenHelperFactory(context, tracker))
            // WAL explícito: es el modo normal de Room, pero en un móvil de gama baja con poca
            // RAM Room puede elegir el diario de rollback. Con WAL, `synchronous=NORMAL` es
            // seguro y ahorra varios `fsync` por transacción en almacenamiento lento.
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addCallback(
                object : RoomDatabase.Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        // Se comprueba el modo antes de tocarlo: con rollback, NORMAL puede
                        // corromper la base si se corta la luz a mitad de escritura.
                        val journal = db.query("PRAGMA journal_mode").use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        }
                        if (journal.equals("wal", ignoreCase = true)) {
                            db.execSQL("PRAGMA synchronous=NORMAL")
                        }
                    }
                },
            )
            .build()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DatabaseBindingsModule {

    @Binds
    @Singleton
    abstract fun bindRateLocalDataSource(
        impl: RoomRateLocalDataSource,
    ): RateLocalDataSource
}
