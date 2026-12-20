package com.nudgepal.app

import com.nudgepal.app.data.datastore.UserSettings
import com.nudgepal.app.data.entity.AppLimit
import com.nudgepal.app.data.entity.DailyStat
import com.nudgepal.app.data.entity.NudgeLog
import com.nudgepal.app.data.entity.PauseLog
import com.nudgepal.app.data.entity.Reminder
import com.nudgepal.app.domain.companion.CompanionBrain
import com.nudgepal.app.domain.companion.CompanionContext
import com.nudgepal.app.domain.companion.CompanionMessages
import com.nudgepal.app.domain.companion.CompanionMood
import com.nudgepal.app.domain.companion.CompanionPersonality
import com.nudgepal.app.domain.companion.GentleHelpEvaluator
import com.nudgepal.app.domain.companion.MessageCategory
import com.nudgepal.app.util.DataExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class Stage7And8UnitTest {

    private val bannedSubstrings = listOf(
        "addicted",
        "wasted",
        "failed",
        "lazy",
        "cure addiction",
        "treat addiction"
    )

    @Test
    fun allCategoriesAndPersonalitiesHaveAtLeastSixUniqueVariants() {
        for (personality in CompanionPersonality.entries) {
            for (category in MessageCategory.entries) {
                val variants = CompanionMessages.variantsFor(personality, category)
                assertTrue(
                    "Expected >=6 variants for $personality / $category, found ${variants.size}",
                    variants.size >= 6
                )
                assertEquals(
                    "Duplicate IDs in $personality / $category",
                    variants.size,
                    variants.map { it.id }.toSet().size
                )
            }
        }
    }

    @Test
    fun noMessageContainsBannedWordsOrCommandsOrEmojis() {
        val all = CompanionMessages.allVariants()
        assertTrue(all.size >= 198)
        for (variant in all) {
            val lower = variant.template.lowercase()
            for (word in bannedSubstrings) {
                assertFalse("Banned word '$word' in ${variant.id}: ${variant.template}", lower.contains(word))
            }
            assertFalse("Command 'Stop' in ${variant.id}: ${variant.template}", lower.trimStart().startsWith("stop"))
            assertFalse("Command 'You must' in ${variant.id}: ${variant.template}", lower.trimStart().startsWith("you must"))
            // Ensure no supplementary Unicode emoji code points
            val hasEmoji = variant.template.codePoints().anyMatch { it > 0x2600 }
            assertFalse("Unexpected emoji/symbol in ${variant.id}: ${variant.template}", hasEmoji)
        }
    }

    @Test
    fun allPlaceholdersResolveCleanly() {
        for (variant in CompanionMessages.allVariants()) {
            val formatted = CompanionMessages.format(
                variant = variant,
                nickname = "Sam",
                appName = "Video Stream",
                minutesLeft = 18,
                streakDays = 5,
                whyText = "better sleep",
                timeSaved = "2h 15m"
            )
            assertFalse("Unresolved '{' in ${variant.id}: $formatted", formatted.contains("{"))
            assertFalse("Unresolved '}' in ${variant.id}: $formatted", formatted.contains("}"))
        }
    }

    @Test
    fun companionBrainAvoidsLastFiveAndFavorsPositiveResponses() {
        val allPraise = CompanionMessages.variantsFor(CompanionPersonality.CALM_COACH, MessageCategory.PRAISE)
        val lastFive = allPraise.take(5).map { it.id }
        val expectedRemainingId = allPraise.last().id

        val picked = CompanionBrain.pick(
            category = MessageCategory.PRAISE,
            context = CompanionContext(
                personality = CompanionPersonality.CALM_COACH,
                nickname = "Sam",
                whyText = "rest",
                timeSaved = "45m",
                streakDays = 5,
                lastUsedIds = lastFive
            ),
            seed = 0L
        )
        assertEquals(expectedRemainingId, picked.id)

        val logs = listOf(
            NudgeLog(1, 1000L, "pkg", 1, "cc_softHeadsUp_0", NudgeLog.RESPONSE_FOLLOWED),
            NudgeLog(2, 2000L, "pkg", 1, "cc_softHeadsUp_1", NudgeLog.RESPONSE_SNOOZED),
            NudgeLog(3, 3000L, "pkg", 1, "cc_softHeadsUp_2", NudgeLog.RESPONSE_DISMISSED)
        )
        assertTrue(
            CompanionBrain.scoreVariant("cc_softHeadsUp_0", logs) >
                CompanionBrain.scoreVariant("cc_softHeadsUp_1", logs)
        )
        assertTrue(
            CompanionBrain.scoreVariant("cc_softHeadsUp_1", logs) >
                CompanionBrain.scoreVariant("cc_softHeadsUp_2", logs)
        )
    }

    @Test
    fun homeGreetingRespectsThreeHourCooldownAndMoodMachine() {
        val base = 1_700_000_000_000L
        assertTrue(CompanionBrain.shouldShowHomeGreeting(0L, base))
        assertFalse(CompanionBrain.shouldShowHomeGreeting(base, base + 60 * 60 * 1000L))
        assertTrue(CompanionBrain.shouldShowHomeGreeting(base, base + CompanionBrain.GREETING_COOLDOWN_MILLIS))

        assertEquals(CompanionMood.Sleepy, CompanionMessages.moodForUsage(10, 200, isQuietHours = true, hasUsageData = true))
        assertEquals(CompanionMood.Worried, CompanionMessages.moodForUsage(190, 200, isQuietHours = false, hasUsageData = true))
        assertEquals(CompanionMood.Celebrating, CompanionMessages.moodForUsage(80, 200, isQuietHours = false, hasUsageData = true))
        assertEquals(CompanionMood.Celebrating, CompanionMessages.moodForUsage(150, 200, isQuietHours = false, hasUsageData = true, streakDays = 10))
        assertEquals(CompanionMood.Happy, CompanionMessages.moodForUsage(140, 200, isQuietHours = false, hasUsageData = true, streakDays = 2))
    }

    @Test
    fun gentleHelpRequiresRepeatedLateNightAndNegativeReflections() {
        val zone = ZoneId.systemDefault()
        val now = ZonedDateTime.of(2026, 12, 20, 12, 0, 0, 0, zone).toInstant().toEpochMilli()

        val lateNegative = listOf(
            PauseLog(1, ZonedDateTime.of(2026, 12, 18, 23, 30, 0, 0, zone).toInstant().toEpochMilli(), "2026-12-18", "pkg", "continued", "Feeling really stressed and stuck"),
            PauseLog(2, ZonedDateTime.of(2026, 12, 19, 1, 15, 0, 0, zone).toInstant().toEpochMilli(), "2026-12-19", "pkg", "continued", "Exhausted and overwhelmed tonight"),
            PauseLog(3, ZonedDateTime.of(2026, 12, 20, 0, 45, 0, 0, zone).toInstant().toEpochMilli(), "2026-12-20", "pkg", "breather", "")
        )
        assertTrue(GentleHelpEvaluator.shouldShowGentleHelp(lateNegative, emptyList(), now, zone))

        val dayPositive = listOf(
            PauseLog(1, ZonedDateTime.of(2026, 12, 19, 14, 0, 0, 0, zone).toInstant().toEpochMilli(), "2026-12-19", "pkg", "breather", "Doing fine, quick check")
        )
        assertFalse(GentleHelpEvaluator.shouldShowGentleHelp(dayPositive, emptyList(), now, zone))
    }
}
