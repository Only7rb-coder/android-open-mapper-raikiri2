package com.kinou.gameassist.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kinou.gameassist.R
import com.kinou.gameassist.data.model.GameProfile
import com.kinou.gameassist.data.repository.ScreenshotManager
import com.kinou.gameassist.engine.hud.HudLayoutEngine
import com.kinou.gameassist.ui.overlay.HudEditorOverlayView
import com.kinou.gameassist.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun VisualHudEditorScreen(
    profile: GameProfile,
    onSaveProfile: (GameProfile) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()

    // Chargement asynchrone du Bitmap HUD sur IO pour éviter un stall de 80-250ms sur le Main Thread.
    // On commence avec null (affichage vide) puis on met à jour dès que le chargement IO est terminé.
    var screenshotBitmap by remember(profile.id, profile.customScreenshotPath) {
        mutableStateOf<android.graphics.Bitmap?>(null)
    }
    LaunchedEffect(profile.id, profile.customScreenshotPath) {
        val loaded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            ScreenshotManager.loadScreenshotBitmap(context, profile.customScreenshotPath)
        }
        val old = screenshotBitmap
        screenshotBitmap = loaded
        if (old != null && old != loaded && !old.isRecycled) {
            old.recycle()
        }
    }

    var editorViewRef by remember { mutableStateOf<HudEditorOverlayView?>(null) }
    var showAutoStudio by remember { mutableStateOf(false) }
    var selectedStyle by remember { mutableStateOf(HudLayoutEngine.Style.BLACK_LABEL) }
    val optimization = remember(showAutoStudio, selectedStyle, profile.id) {
        if (showAutoStudio) HudLayoutEngine.optimize(HudLayoutEngine.generate(profile, selectedStyle)) else null
    }

    // Force landscape orientation to match the exact game screen aspect ratio
    DisposableEffect(Unit) {
        val previousOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose {
            activity?.requestedOrientation = previousOrientation
            editorViewRef?.releaseBitmap()
            screenshotBitmap?.let { bmp ->
                if (!bmp.isRecycled) {
                    bmp.recycle()
                }
            }
            screenshotBitmap = null
        }
    }

    // System Photo Picker launcher
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val savedPath = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    ScreenshotManager.saveScreenshotFromUri(context, profile.id, uri)
                }
                if (savedPath != null) {
                    profile.customScreenshotPath = savedPath
                    onSaveProfile(profile)
                    Toast.makeText(context, context.getString(R.string.screenshot_imported_toast), Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, context.getString(R.string.screenshot_import_error), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    BackHandler {
        onSaveProfile(profile)
        onBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                HudEditorOverlayView(
                    context = ctx,
                    profile = profile,
                    onSave = { updatedProfile ->
                        onSaveProfile(updatedProfile)
                        Toast.makeText(ctx, ctx.getString(R.string.profile_saved_toast), Toast.LENGTH_SHORT).show()
                    },
                    onClose = {
                        onSaveProfile(profile)
                        onBack()
                    },
                    onOpenGallery = {
                        photoPickerLauncher.launch("image/*")
                    },
                    onRemoveScreenshot = {
                        ScreenshotManager.deleteScreenshot(ctx, profile.customScreenshotPath)
                        profile.customScreenshotPath = null
                        onSaveProfile(profile)
                        Toast.makeText(ctx, ctx.getString(R.string.screenshot_removed_toast), Toast.LENGTH_SHORT).show()
                    }
                ).apply {
                    setScreenshot(screenshotBitmap)
                    editorViewRef = this
                }
            },
            update = { view ->
                view.setScreenshot(screenshotBitmap)
            }
        )

        FloatingActionButton(
            onClick = { showAutoStudio = true },
            modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(16.dp),
            containerColor = LabelAccent,
            contentColor = LabelVoid,
            shape = RoundedCornerShape(14.dp)
        ) {
            Text(stringResource(R.string.hud_auto_studio), style = MaterialTheme.typography.labelLarge)
        }

        if (showAutoStudio) {
            val proposal = optimization
            AlertDialog(
                onDismissRequest = { showAutoStudio = false },
                title = { Text(stringResource(R.string.hud_auto_studio_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.hud_auto_studio_description), color = TextSecondary)
                        HudLayoutEngine.Style.entries.forEach { style ->
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                RadioButton(selected = style == selectedStyle, onClick = { selectedStyle = style })
                                Spacer(Modifier.width(6.dp))
                                Text(style.name.replace('_', ' '), color = if (style == selectedStyle) LabelAccent else TextPrimary)
                            }
                        }
                        proposal?.let {
                            Surface(color = DarkCard, shape = RoundedCornerShape(10.dp)) {
                                Text(
                                    stringResource(R.string.hud_auto_studio_issues, it.remainingIssues.size, it.movedButtonIds.size),
                                    modifier = Modifier.padding(12.dp),
                                    color = LabelTechnical,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        proposal?.let {
                            editorViewRef?.applyProfileLayout(it.profile)
                            onSaveProfile(profile)
                        }
                        showAutoStudio = false
                    }) { Text(stringResource(R.string.hud_auto_studio_apply)) }
                },
                dismissButton = {
                    TextButton(onClick = { showAutoStudio = false }) {
                        Text(stringResource(R.string.hud_auto_studio_cancel))
                    }
                },
                containerColor = DarkSurface
            )
        }
    }
}
