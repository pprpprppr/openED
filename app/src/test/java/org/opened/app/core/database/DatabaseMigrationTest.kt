package org.opened.app.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseMigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        OpenEDDatabase::class.java
    )

    @Test
    fun testMigration6To7DropsFlashcardsAndPreservesExistingData() {
        val dbName = "migration-6-7-test.db"
        helper.createDatabase(dbName, 6).use { db ->
            db.execSQL(
                """
                INSERT INTO `study_paths`
                (`id`, `title`, `topic`, `userLevel`, `learningGoalsJson`, `createdAt`, `updatedAt`, `progress`, `customPrompt`)
                VALUES ('path-1', 'Systems Engineering', 'Operating Systems', 'INTERMEDIATE', '["Kernel"]', 1000, 2000, 0.5, 'Focus on concurrency')
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `modules`
                (`id`, `pathId`, `title`, `orderIndex`, `summary`)
                VALUES ('mod-1', 'path-1', 'Scheduling', 0, 'CPU scheduling basics')
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `chapters`
                (`id`, `moduleId`, `pathId`, `title`, `orderIndex`, `markdownContent`, `summary`, `status`, `createdAt`, `updatedAt`)
                VALUES ('ch-1', 'mod-1', 'path-1', 'CFS Scheduler', 0, '# CFS Scheduler\nRed-black tree runqueues.', 'CFS internals', 'COMPLETED', 1000, 2000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `flashcards`
                (`id`, `chapterId`, `pathId`, `front`, `back`, `intervalDays`, `easeFactor`, `repetitions`, `nextReviewTimestamp`, `createdAt`, `stability`, `difficulty`, `state`, `elapsedDays`, `lastReviewTimestamp`)
                VALUES ('fc-1', 'ch-1', 'path-1', 'Front?', 'Back.', 1, 2.5, 0, 5000, 1000, 1.0, 5.0, 0, 0, 0)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `mock_tests`
                (`id`, `pathId`, `title`, `examCategory`, `targetExamName`, `totalQuestions`, `timeLimitMinutes`, `status`, `score`, `totalCorrect`, `totalAnswered`, `timeSpentSeconds`, `completedAt`, `createdAt`)
                VALUES ('test-1', 'path-1', 'OS Midterm', 'UNIVERSITY', 'CS301', 10, 30, 'COMPLETED', 90, 9, 10, 1200, 3000, 1500)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `mock_test_questions`
                (`id`, `testId`, `questionIndex`, `topic`, `questionText`, `optionsJson`, `correctOptionIndex`, `explanation`, `userSelectedOption`, `isFlagged`, `questionType`, `correctAnswers`, `userSelectedAnswers`)
                VALUES ('q-1', 'test-1', 0, 'Scheduling', 'Which data structure does CFS use?', '["Heap","Red-black tree","Queue","Stack"]', 1, 'CFS orders tasks in a time-ordered RB tree.', 1, 0, 'SINGLE_CHOICE', '["Red-black tree"]', '["Red-black tree"]')
                """.trimIndent()
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            7,
            true,
            OpenEDDatabase.MIGRATION_6_7
        )

        migrated.use { db ->
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='flashcards'").use { cursor ->
                assertFalse("flashcards table must be dropped after 6->7", cursor.moveToFirst())
            }
            db.query("SELECT name FROM sqlite_master WHERE type='index' AND name LIKE '%flashcards%'").use { cursor ->
                assertEquals("All flashcard indexes must be dropped", 0, cursor.count)
            }

            db.query("SELECT id, title, topic, customPrompt FROM `study_paths` WHERE id='path-1'").use { c ->
                assertTrue("study_paths row must survive", c.moveToFirst())
                assertEquals("Systems Engineering", c.getString(1))
                assertEquals("Operating Systems", c.getString(2))
                assertEquals("Focus on concurrency", c.getString(3))
            }
            db.query("SELECT id, title, markdownContent, status FROM `chapters` WHERE id='ch-1'").use { c ->
                assertTrue("chapters row must survive", c.moveToFirst())
                assertEquals("CFS Scheduler", c.getString(1))
                assertTrue(c.getString(2).contains("Red-black tree runqueues"))
                assertEquals("COMPLETED", c.getString(3))
            }
            db.query("SELECT id, title, score, totalCorrect FROM `mock_tests` WHERE id='test-1'").use { c ->
                assertTrue("mock_tests row must survive", c.moveToFirst())
                assertEquals("OS Midterm", c.getString(1))
                assertEquals(90, c.getInt(2))
                assertEquals(9, c.getInt(3))
            }
            db.query("SELECT id, questionText, questionType, correctAnswers, userSelectedAnswers FROM `mock_test_questions` WHERE id='q-1'").use { c ->
                assertTrue("mock_test_questions row must survive", c.moveToFirst())
                assertEquals("Which data structure does CFS use?", c.getString(1))
                assertEquals("SINGLE_CHOICE", c.getString(2))
                assertEquals("""["Red-black tree"]""", c.getString(3))
                assertEquals("""["Red-black tree"]""", c.getString(4))
            }
        }
    }

    @Test
    fun testAllMigrations1Through7ValidateAndPreserveData() {
        val dbName = "migration-1-7-test.db"
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO `study_paths`
                (`id`, `title`, `topic`, `userLevel`, `learningGoalsJson`, `createdAt`, `updatedAt`, `progress`)
                VALUES ('v1-path', 'Legacy Path', 'Algorithms', 'BEGINNER', '["Graphs"]', 100, 200, 0.25)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `modules` (`id`, `pathId`, `title`, `orderIndex`, `summary`)
                VALUES ('v1-mod', 'v1-path', 'BFS & DFS', 0, 'Graph traversal')
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `chapters`
                (`id`, `moduleId`, `pathId`, `title`, `orderIndex`, `markdownContent`, `summary`, `status`, `createdAt`, `updatedAt`)
                VALUES ('v1-ch', 'v1-mod', 'v1-path', 'Depth-First Search', 0, '# DFS\nStack traversal.', 'DFS summary', 'COMPLETED', 100, 200)
                """.trimIndent()
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            7,
            true,
            *OpenEDDatabase.ALL_MIGRATIONS
        )

        migrated.use { db ->
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='flashcards'").use { c ->
                assertFalse("flashcards table must not exist at v7", c.moveToFirst())
            }
            db.query("SELECT title, customPrompt FROM `study_paths` WHERE id='v1-path'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Legacy Path", c.getString(0))
                assertEquals("", c.getString(1))
            }
            db.query("SELECT title, markdownContent FROM `chapters` WHERE id='v1-ch'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Depth-First Search", c.getString(0))
                assertTrue(c.getString(1).contains("Stack traversal."))
            }
        }
    }

    @Test
    fun testMissingMigrationFailsInsteadOfWipingData() {
        val dbName = "missing-migration-test.db"
        helper.createDatabase(dbName, 6).use { db ->
            db.execSQL(
                """
                INSERT INTO `study_paths`
                (`id`, `title`, `topic`, `userLevel`, `learningGoalsJson`, `createdAt`, `updatedAt`, `progress`, `customPrompt`)
                VALUES ('path-keep', 'Do Not Wipe', 'Physics', 'ADVANCED', '[]', 100, 200, 1.0, '')
                """.trimIndent()
            )
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val brokenDb = Room.databaseBuilder(context, OpenEDDatabase::class.java, dbName)
            .addMigrations(
                OpenEDDatabase.MIGRATION_1_2,
                OpenEDDatabase.MIGRATION_2_3,
                OpenEDDatabase.MIGRATION_3_4,
                OpenEDDatabase.MIGRATION_4_5,
                OpenEDDatabase.MIGRATION_5_6
                // Deliberately omit MIGRATION_6_7
            )
            .fallbackToDestructiveMigrationOnDowngrade()
            .allowMainThreadQueries()
            .build()

        var failedWithIllegalState = false
        try {
            brokenDb.openHelper.writableDatabase
        } catch (e: IllegalStateException) {
            failedWithIllegalState = true
        } finally {
            brokenDb.close()
        }

        assertTrue("Opening DB without MIGRATION_6_7 must fail loudly instead of silently wiping data", failedWithIllegalState)
    }

    @Test
    fun testMigration7To8ValidatesSchemaAndPreservesExistingMockTests() {
        val dbName = "migration-7-8-test.db"
        helper.createDatabase(dbName, 7).use { db ->
            db.execSQL(
                """
                INSERT INTO `study_paths`
                (`id`, `title`, `topic`, `userLevel`, `learningGoalsJson`, `createdAt`, `updatedAt`, `progress`, `customPrompt`)
                VALUES ('path-8', 'Distributed Systems', 'Algorithms', 'ADVANCED', '[]', 1000, 2000, 0.5, '')
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `mock_tests`
                (`id`, `pathId`, `title`, `examCategory`, `targetExamName`, `totalQuestions`, `timeLimitMinutes`, `status`, `score`, `totalCorrect`, `totalAnswered`, `timeSpentSeconds`, `completedAt`, `createdAt`)
                VALUES ('test-8', 'path-8', 'GATE Mock', 'ENTRANCE', 'GATE CSE', 20, 45, 'COMPLETED', 75, 15, 18, 2100, 4000, 2000)
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `mock_test_questions`
                (`id`, `testId`, `questionIndex`, `topic`, `questionText`, `optionsJson`, `correctOptionIndex`, `explanation`, `userSelectedOption`, `isFlagged`, `questionType`, `correctAnswers`, `userSelectedAnswers`)
                VALUES ('q-8', 'test-8', 0, 'Consensus', 'Which algorithm guarantees safety under async network?', '["Paxos","BubbleSort","DNS","RIP"]', 0, 'Paxos ensures safety.', 0, 0, 'SINGLE_CHOICE', '["Paxos"]', '["Paxos"]')
                """.trimIndent()
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            8,
            true,
            OpenEDDatabase.MIGRATION_7_8
        )

        migrated.use { db ->
            db.query("SELECT patternId, rawMarks, maxMarks, passedCutoffs FROM `mock_tests` WHERE id='test-8'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("", c.getString(0))
                assertEquals(0.0f, c.getFloat(1), 0.001f)
                assertEquals(0.0f, c.getFloat(2), 0.001f)
                assertEquals(1, c.getInt(3))
            }
            db.query("SELECT sectionName, positiveMarks, negativeMarks, timeSpentSeconds, isVisited, regenerationCount, reportReason FROM `mock_test_questions` WHERE id='q-8'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("", c.getString(0))
                assertEquals(1.0f, c.getFloat(1), 0.001f)
                assertEquals(0.0f, c.getFloat(2), 0.001f)
                assertEquals(0, c.getInt(3))
                assertEquals(0, c.getInt(4))
                assertEquals(0, c.getInt(5))
                assertEquals("", c.getString(6))
            }
            for (tbl in listOf("ai_usage_logs", "mock_test_attempts", "exam_plans", "study_plan_tasks")) {
                db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$tbl'").use { c ->
                    assertTrue("Expected v8 table $tbl to exist", c.moveToFirst())
                }
            }
        }
    }

    @Test
    fun testMigration8To9AddsDomainColumnAndPreservesData() {
        val dbName = "migration-8-9-test.db"
        helper.createDatabase(dbName, 8).use { db ->
            db.execSQL(
                """
                INSERT INTO `study_paths`
                (`id`, `title`, `topic`, `userLevel`, `learningGoalsJson`, `createdAt`, `updatedAt`, `progress`, `customPrompt`)
                VALUES ('path-tf', 'Terraform Cloud', 'Mastering Terraform HCL Configurations for AWS and GCP', 'BEGINNER', '["HCL"]', 1000, 2000, 0.25, '')
                """.trimIndent()
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            9,
            true,
            OpenEDDatabase.MIGRATION_8_9
        )

        migrated.use { db ->
            db.query("SELECT id, title, topic, domain FROM `study_paths` WHERE id='path-tf'").use { c ->
                assertTrue("study_paths row must survive 8->9", c.moveToFirst())
                assertEquals("Terraform Cloud", c.getString(1))
                assertEquals("Mastering Terraform HCL Configurations for AWS and GCP", c.getString(2))
                assertEquals("", c.getString(3))
            }
        }
    }

    @Test
    fun testMigration9To10AddsCodePrepTablesAndPreservesData() {
        val dbName = "migration-9-10-test.db"
        helper.createDatabase(dbName, 9).use { db ->
            db.execSQL(
                """
                INSERT INTO `study_paths`
                (`id`, `title`, `topic`, `userLevel`, `learningGoalsJson`, `createdAt`, `updatedAt`, `progress`, `customPrompt`, `domain`)
                VALUES ('path-10', 'CKA Prep', 'Kubernetes', 'INTERMEDIATE', '[]', 1000, 2000, 0.5, '', 'TECHNICAL')
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `exam_plans`
                (`id`, `pathId`, `examName`, `targetExamDateMillis`, `dailyMinutesTarget`, `reminderEnabled`, `reminderHour`, `reminderMinute`, `currentStreakDays`, `longestStreakDays`, `lastCompletedDateKey`, `createdAt`, `updatedAt`)
                VALUES ('plan-9', 'path-10', 'CKA Exam', 1800000000000, 45, 0, 20, 0, 2, 5, '2026-12-01', 1000, 2000)
                """.trimIndent()
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            10,
            true,
            OpenEDDatabase.MIGRATION_9_10
        )

        migrated.use { db ->
            db.query("SELECT domain FROM `study_paths` WHERE id='path-10'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("TECHNICAL", c.getString(0))
            }
            db.query("SELECT examName, dailyMinutesTarget FROM `exam_plans` WHERE id='plan-9'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("CKA Exam", c.getString(0))
                assertEquals(45, c.getInt(1))
            }
            for (tbl in listOf("code_prep_sets", "code_prep_questions", "code_prep_attempts")) {
                db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$tbl'").use { c ->
                    assertTrue("Expected v10 table $tbl to exist", c.moveToFirst())
                }
            }
        }
    }

    @Test
    fun testAllMigrations1Through10ValidateAndPreserveData() {
        val dbName = "migration-1-10-test.db"
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO `study_paths`
                (`id`, `title`, `topic`, `userLevel`, `learningGoalsJson`, `createdAt`, `updatedAt`, `progress`)
                VALUES ('v1-path-10', 'Legacy Path', 'Algorithms', 'BEGINNER', '["Graphs"]', 100, 200, 0.25)
                """.trimIndent()
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            10,
            true,
            *OpenEDDatabase.ALL_MIGRATIONS
        )

        migrated.use { db ->
            db.query("SELECT title, customPrompt, domain FROM `study_paths` WHERE id='v1-path-10'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Legacy Path", c.getString(0))
                assertEquals("", c.getString(1))
                assertEquals("", c.getString(2))
            }
            for (tbl in listOf("code_prep_sets", "code_prep_questions", "code_prep_attempts")) {
                db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$tbl'").use { c ->
                    assertTrue("Expected v10 table $tbl to exist after 1->10", c.moveToFirst())
                }
            }
        }
    }

    @Test
    fun testMigration10To11AddsCustomPromptAndMockTestPromptsTable() {
        val dbName = "migration-10-11-test.db"
        helper.createDatabase(dbName, 10).use { db ->
            db.execSQL(
                """
                INSERT INTO `study_paths`
                (`id`, `title`, `topic`, `userLevel`, `learningGoalsJson`, `createdAt`, `updatedAt`, `progress`, `customPrompt`, `domain`)
                VALUES ('path-11', 'AWS Prep', 'Cloud', 'INTERMEDIATE', '[]', 1000, 2000, 0.5, '', 'TECHNICAL')
                """.trimIndent()
            )
            db.execSQL(
                """
                INSERT INTO `mock_tests`
                (`id`, `pathId`, `title`, `examCategory`, `targetExamName`, `totalQuestions`, `timeLimitMinutes`, `status`, `score`, `totalCorrect`, `totalAnswered`, `timeSpentSeconds`, `completedAt`, `createdAt`, `patternId`, `examPatternJson`, `rawMarks`, `maxMarks`, `passedCutoffs`)
                VALUES ('test-11', 'path-11', 'SAA Mock', 'CERTIFICATION', 'AWS SAA-C03', 10, 20, 'COMPLETED', 80, 8, 10, 900, 3000, 1500, '', '', 8.0, 10.0, 1)
                """.trimIndent()
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            11,
            true,
            OpenEDDatabase.MIGRATION_10_11
        )

        migrated.use { db ->
            db.query("SELECT title, customPrompt FROM `mock_tests` WHERE id='test-11'").use { c ->
                assertTrue("mock_tests row must survive 10->11", c.moveToFirst())
                assertEquals("SAA Mock", c.getString(0))
                assertEquals("", c.getString(1))
            }
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='mock_test_prompts'").use { c ->
                assertTrue("Expected mock_test_prompts table to exist at v11", c.moveToFirst())
            }
            db.query("SELECT name FROM sqlite_master WHERE type='index' AND name='index_mock_test_prompts_testId_batchNumber'").use { c ->
                assertTrue("Expected unique (testId, batchNumber) index on mock_test_prompts", c.moveToFirst())
            }
        }
    }

    @Test
    fun testAllMigrations1Through11ValidateAndPreserveData() {
        val dbName = "migration-1-11-test.db"
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                """
                INSERT INTO `study_paths`
                (`id`, `title`, `topic`, `userLevel`, `learningGoalsJson`, `createdAt`, `updatedAt`, `progress`)
                VALUES ('v1-path-11', 'Legacy Path', 'Algorithms', 'BEGINNER', '["Graphs"]', 100, 200, 0.25)
                """.trimIndent()
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            11,
            true,
            *OpenEDDatabase.ALL_MIGRATIONS
        )

        migrated.use { db ->
            db.query("SELECT title, customPrompt, domain FROM `study_paths` WHERE id='v1-path-11'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Legacy Path", c.getString(0))
                assertEquals("", c.getString(1))
                assertEquals("", c.getString(2))
            }
            db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='mock_test_prompts'").use { c ->
                assertTrue("Expected v11 table mock_test_prompts to exist after 1->11", c.moveToFirst())
            }
        }
    }
}
