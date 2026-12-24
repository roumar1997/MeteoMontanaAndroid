package com.meteomontana.android.screenshots

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.meteomontana.android.domain.usecase.journal.JournalStatsCalculator
import com.meteomontana.android.ui.screens.share.ShareFormat
import com.meteomontana.android.ui.screens.share.StatsCard
import com.meteomontana.android.ui.screens.share.StatsShot
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** La imagen de «Compartir mis estadísticas». */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h900dp-xxhdpi")
class ShareImagesScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val shot = StatsShot("ana", "Mis bloques", "2026", 124, JournalStatsCalculator.Summary(
        daysOut = 33, currentStreakWeeks = 2, projectsFallen = 4, avgPerDay = 3.8,
        pyramid = listOf("7B+" to 2, "7B" to 5, "7A+" to 3, "7A" to 19, "6C+" to 5, "6C" to 17), bestMonth = "2026-07", bestMonthCount = 42))

    @Test fun statsPost() = rule.captureVariants("share", "stats_post") {
        Box(Modifier.size(360.dp, 450.dp)) { StatsCard(shot, ShareFormat.POST) }
    }
}
