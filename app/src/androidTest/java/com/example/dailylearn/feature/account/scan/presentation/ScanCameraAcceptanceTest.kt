package com.example.dailylearn.feature.account.scan.presentation

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.example.dailylearn.R
import com.example.dailylearn.ui.theme.DailyLearnTheme
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ScanCameraAcceptanceTest {
    @get:Rule(order = 0)
    val cameraPermission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.CAMERA)

    @get:Rule(order = 1)
    val compose = createComposeRule()

    @Test
    fun capturesARealPageToTheScanSession() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY))
        val captured = AtomicReference<File>()
        val target = File.createTempFile("camera-scan-", ".jpg", context.cacheDir)
        try {
            compose.setContent {
                DailyLearnTheme {
                    ScanCameraDialog(onClose = {}, newFile = { target }, onCaptured = { captured.set(it) }, onFallback = {})
                }
            }
            val capture = hasText(context.getString(R.string.scan_capture)) and isEnabled()
            compose.waitUntil(timeoutMillis = 20_000) { compose.onAllNodes(capture).fetchSemanticsNodes().size == 1 }
            compose.onNode(capture).performClick()
            compose.waitUntil(timeoutMillis = 20_000) { captured.get() != null }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(requireNotNull(captured.get()).path, bounds)
            assertTrue(bounds.outWidth > 0 && bounds.outHeight > 0)
        } finally {
            target.delete()
        }
    }
}
