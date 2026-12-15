package org.opened.app.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import org.opened.app.core.database.OpenEDDatabase
import org.opened.app.core.database.dao.AdaptiveLearningDao
import org.opened.app.core.database.dao.AiUsageDao
import org.opened.app.core.database.dao.ChapterDao
import org.opened.app.core.database.dao.ChapterLinkDao
import org.opened.app.core.database.dao.ChapterQaDao
import org.opened.app.core.database.dao.ChapterRevisionDao
import org.opened.app.core.database.dao.DocumentDao
import org.opened.app.core.database.dao.ExamPlanDao
import org.opened.app.core.database.dao.MasteryQuizDao
import org.opened.app.core.database.dao.MockTestDao
import org.opened.app.core.database.dao.ModuleDao
import org.opened.app.core.database.dao.StudyPathDao
import org.opened.app.core.database.dao.SyncTombstoneDao
import org.opened.app.domain.repository.OpenEDRepository
import org.opened.app.domain.repository.OpenEDRepositoryImpl
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): OpenEDDatabase {
        return Room.databaseBuilder(
            context,
            OpenEDDatabase::class.java,
            OpenEDDatabase.DATABASE_NAME
        )
            .addMigrations(
                OpenEDDatabase.MIGRATION_1_2,
                OpenEDDatabase.MIGRATION_2_3,
                OpenEDDatabase.MIGRATION_3_4,
                OpenEDDatabase.MIGRATION_4_5,
                OpenEDDatabase.MIGRATION_5_6,
                OpenEDDatabase.MIGRATION_6_7,
                OpenEDDatabase.MIGRATION_7_8,
                OpenEDDatabase.MIGRATION_8_9
            )
            .fallbackToDestructiveMigrationOnDowngrade()
            .build()
    }

    @Provides fun provideStudyPathDao(database: OpenEDDatabase): StudyPathDao = database.studyPathDao()
    @Provides fun provideModuleDao(database: OpenEDDatabase): ModuleDao = database.moduleDao()
    @Provides fun provideChapterDao(database: OpenEDDatabase): ChapterDao = database.chapterDao()
    @Provides fun provideChapterRevisionDao(database: OpenEDDatabase): ChapterRevisionDao = database.chapterRevisionDao()
    @Provides fun provideChapterLinkDao(database: OpenEDDatabase): ChapterLinkDao = database.chapterLinkDao()
    @Provides fun provideChapterQaDao(database: OpenEDDatabase): ChapterQaDao = database.chapterQaDao()
    @Provides fun provideMasteryQuizDao(database: OpenEDDatabase): MasteryQuizDao = database.masteryQuizDao()
    @Provides fun provideAdaptiveLearningDao(database: OpenEDDatabase): AdaptiveLearningDao = database.adaptiveLearningDao()
    @Provides fun provideDocumentDao(database: OpenEDDatabase): DocumentDao = database.documentDao()
    @Provides fun provideSyncTombstoneDao(database: OpenEDDatabase): SyncTombstoneDao = database.syncTombstoneDao()
    @Provides fun provideMockTestDao(database: OpenEDDatabase): MockTestDao = database.mockTestDao()
    @Provides fun provideAiUsageDao(database: OpenEDDatabase): AiUsageDao = database.aiUsageDao()
    @Provides fun provideExamPlanDao(database: OpenEDDatabase): ExamPlanDao = database.examPlanDao()

    @Provides
    @Singleton
    fun provideOpenEDRepository(impl: OpenEDRepositoryImpl): OpenEDRepository = impl
}
