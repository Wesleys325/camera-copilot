package com.cameracopilot.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun OnboardingOverlay(
    initialTrack: UserTrack,
    initialTexture: HairTexture,
    onComplete: (UserTrack, HairTexture) -> Unit
) {
    var selectedTrack by remember { mutableStateOf(initialTrack) }
    var selectedTexture by remember { mutableStateOf(initialTexture) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF50B1120))
            .safeDrawingPadding()
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Camera CoPilot Studio",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Choose your studio line and hair texture so live guides and recommendations fit you properly.",
                color = Color(0xFF94A3B8),
                fontSize = 14.sp
            )

            Text("1. Choose Studio Line", color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                UserTrack.entries.forEach { t ->
                    val active = selectedTrack == t
                    Surface(
                        onClick = { selectedTrack = t },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = if (active) Color(0xFF0EA5E9) else Color(0xFF1E293B),
                        border = BorderStroke(1.5.dp, if (active) Color(0xFF7DD3FC) else Color(0xFF334155))
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(t.label, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (t == UserTrack.MEN) "Line-Up, Fades, Beard & Brows" else "Asym Cuts, Brows, Shading, Earrings & Nails",
                                color = if (active) Color(0xFFE0F2FE) else Color(0xFF94A3B8),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            Text("2. Choose Hair Texture (Locks Recommendations)", color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HairTexture.entries.forEach { ht ->
                    val active = selectedTexture == ht
                    Surface(
                        onClick = { selectedTexture = ht },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = if (active) Color(0xFF0284C7) else Color(0xFF1E293B),
                        border = BorderStroke(1.5.dp, if (active) Color(0xFF38BDF8) else Color(0xFF334155))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("${ht.code}  •  ${ht.label}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(ht.detail, color = if (active) Color(0xFFE0F2FE) else Color(0xFF94A3B8), fontSize = 12.sp)
                            }
                            if (active) {
                                Text("SELECTED", color = Color(0xFFBAE6FD), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = { onComplete(selectedTrack, selectedTexture) },
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
            ) {
                Text(
                    text = "Launch ${selectedTrack.label}'s Studio (${selectedTexture.code})",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun FaceStyleCardOverlay(
    track: UserTrack,
    texture: HairTexture,
    report: FaceStructureReport?,
    onSelectMode: (GuideMode) -> Unit,
    onClose: () -> Unit
) {
    val shape = report?.shape ?: FaceShape.OVAL
    val recs = remember(track, texture, shape) {
        FaceShapeAnalyzer.buildRecommendations(track, texture, shape)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEE0B1120))
            .safeDrawingPadding()
            .padding(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Facial Structure & Style Guide", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = onClose) { Text("Close", color = Color(0xFF38BDF8)) }
            }

            Surface(
                color = Color(0xFF1E293B),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (report != null) "Detected Face Shape: ${shape.label}" else "Face Scan: Align face live to refine (showing ${shape.label})",
                        color = Color(0xFF38BDF8),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Track: ${track.label}  •  Hair Texture Lock: ${texture.code} (${texture.label})",
                        color = Color(0xFF10B981),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(shape.summary, color = Color(0xFFE2E8F0), fontSize = 13.sp)
                }
            }

            recs.forEach { rec ->
                Surface(
                    color = Color(0xFF172033),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF334155)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(rec.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(rec.detail, color = Color(0xFFCBD5E1), fontSize = 13.sp)
                        Text(rec.guardOrTip, color = Color(0xFFFACC15), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        onSelectMode(if (track == UserTrack.MEN) GuideMode.BEARD_JAWLINE else GuideMode.MAKEUP_SHADING)
                        onClose()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9))
                ) {
                    Text(if (track == UserTrack.MEN) "Try Beard Guide" else "Try Shading Map", color = Color.White)
                }
                if (track == UserTrack.WOMEN) {
                    Button(
                        onClick = {
                            onSelectMode(GuideMode.NAILS)
                            onClose()
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEC4899))
                    ) {
                        Text("Try Nail Studio", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsOverlay(
    settings: StudioSettings,
    screenPinned: Boolean,
    onUpdate: (StudioSettings) -> Unit,
    onReopenOnboarding: () -> Unit,
    onOpenManual: () -> Unit,
    onClose: () -> Unit
) {
    var draft by remember(settings) { mutableStateOf(settings) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF50B1120))
            .safeDrawingPadding()
            .padding(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Studio Settings", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = {
                    onUpdate(draft)
                    onClose()
                }) {
                    Text("Save & Close", color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                }
            }

            SectionLabel("Profile & Help")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = {
                        onUpdate(draft)
                        onClose()
                        onReopenOnboarding()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B))
                ) {
                    Text("Switch Men / Women", color = Color.White, fontSize = 13.sp)
                }
                Button(
                    onClick = {
                        onUpdate(draft)
                        onClose()
                        onOpenManual()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9))
                ) {
                    Text("Video Manual", color = Color.White, fontSize = 13.sp)
                }
            }

            SectionLabel("AI Guided Mode & Calibration")
            SettingToggle("Live Visual Coach HUD", "On-screen framing, tilt & step tips", draft.guidedHudEnabled) {
                draft = draft.copy(guidedHudEnabled = it)
            }
            SettingToggle("Voice Coach (Text-to-Speech)", "Spoken hands-free alignment & shading cues", draft.voiceCoachEnabled) {
                draft = draft.copy(voiceCoachEnabled = it)
            }
            SettingToggle("Gravity Stand-Tilt Compensation", "Keep Head Level 0° true even on angled stands", draft.standCompensationEnabled) {
                draft = draft.copy(standCompensationEnabled = it)
            }
            SettingToggle("Burn Guides on Capture", "Include neon guides & stamp in saved photos", draft.burnGuidesDefault) {
                draft = draft.copy(burnGuidesDefault = it)
            }

            SectionLabel("Dock Feature Toggles (Customize Per Shop)")
            SettingToggle("Symmetrical Line-Up", "Hairline bar & C-cup box-up", draft.enableLineUp) {
                draft = draft.copy(enableLineUp = it)
            }
            SettingToggle("Asymmetrical Cut Guide", "Diagonal sweep & part flip", draft.enableAsym) {
                draft = draft.copy(enableAsym = it)
            }
            SettingToggle("Beard Trim Outliner", "Full Box, Thin Jaw & Clean Goatee", draft.enableBeard) {
                draft = draft.copy(enableBeard = it)
            }
            SettingToggle("Eyebrow Shape Studio", "Soft Arch, High Arch, Straight & Feathered", draft.enableBrows) {
                draft = draft.copy(enableBrows = it)
            }
            SettingToggle("Makeup Shading & Contour Map", "Cheeks, nose bridge & frame zones", draft.enableShading) {
                draft = draft.copy(enableShading = it)
            }
            SettingToggle("Earrings & Accessories AR", "Studs, Hoops, Drops & Teardrop", draft.enableEarrings) {
                draft = draft.copy(enableEarrings = it)
            }
            SettingToggle("Nail Salon Hand Studio", "Live 10-finger nail shapes & patterns", draft.enableNails) {
                draft = draft.copy(enableNails = it)
            }
            SettingToggle("Full Barber Grid", "All-in-one chair-side grid", draft.enableFullGrid) {
                draft = draft.copy(enableFullGrid = it)
            }

            if (!screenPinned) {
                SectionLabel("Cloud AI & Video Manual URLs (Local Only — Never in Git)")
                OutlinedTextField(
                    value = draft.aiApiKey,
                    onValueChange = { draft = draft.copy(aiApiKey = it) },
                    label = { Text("Direct Gemini API Key (Slice 2B Ready)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = draft.aiModelId,
                    onValueChange = { draft = draft.copy(aiModelId = it) },
                    label = { Text("AI Image Model ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = draft.aiBackendUrl,
                    onValueChange = { draft = draft.copy(aiBackendUrl = it) },
                    label = { Text("Custom Shop Backend URL (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = draft.manualVideoBaseUrl,
                    onValueChange = { draft = draft.copy(manualVideoBaseUrl = it) },
                    label = { Text("AI Video Manual Base URL (Optional MP4 Host)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(
                    "Unpin screen with Barber PIN to edit API keys or backend URLs.",
                    color = Color(0xFFF59E0B),
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private data class ManualChapter(
    val number: String,
    val title: String,
    val duration: String,
    val steps: String,
    val clipSlug: String
)

@Composable
fun VideoManualOverlay(
    context: Context,
    baseVideoUrl: String,
    onClose: () -> Unit
) {
    val chapters = remember {
        listOf(
            ManualChapter(
                "01", "Men / Women Track & Hair Texture Lock", "15s",
                "Pick Men or Women and your exact hair texture (1A–4C). Camera CoPilot measures your facial structure live so every cut, brow, and beard tip matches your real hair type.",
                "chapter_01_onboarding.mp4"
            ),
            ManualChapter(
                "02", "Live AR Line-Up, Asym Cut & Beard Outliner", "20s",
                "Square your head until the badge turns green (HEAD LEVEL 0°). Use Height and Width sliders to hug temple corners, or flip Part L/R for asymmetrical cuts.",
                "chapter_02_barber_outliner.mp4"
            ),
            ManualChapter(
                "03", "Eyebrow Shapes, Makeup Shading & Earrings", "20s",
                "Switch between Soft Arch, High Arch, Straight, and Feathered brows. In Shading, follow Steps 1–3: bronze marks dark contour shadows, gold marks highlight lift.",
                "chapter_03_beauty_shading.mp4"
            ),
            ManualChapter(
                "04", "Nail Salon Hand & Pattern Try-On", "15s",
                "Tap Nails, switch to Rear or Front camera, and hold the back of your hand ~30 cm away with fingers spread. Cycle Almond, Coffin, Stiletto, Square and 5 patterns live.",
                "chapter_04_nail_studio.mp4"
            ),
            ManualChapter(
                "05", "Shop Stand Pinning & Private Previews", "20s",
                "Tap Pin Screen to set a 4–6 digit Barber PIN. Client previews stay memory-only (never saved to gallery) and wipe cleanly on New Client or 90s idle.",
                "chapter_05_kiosk_mode.mp4"
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF50B1120))
            .safeDrawingPadding()
            .padding(18.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("AI Video Instruction Manual", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = onClose) { Text("Close", color = Color(0xFF38BDF8)) }
            }

            Text(
                text = if (baseVideoUrl.isBlank()) {
                    "Offline Interactive Manual active. Add your hosted MP4 folder URL in Settings -> Video Manual Base URL to stream AI video clips directly."
                } else {
                    "AI Video Clips linked: $baseVideoUrl"
                },
                color = Color(0xFF94A3B8),
                fontSize = 13.sp
            )

            chapters.forEach { ch ->
                Surface(
                    color = Color(0xFF172033),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color(0xFF334155)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${ch.number}. ${ch.title}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(ch.duration, color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Text(ch.steps, color = Color(0xFFCBD5E1), fontSize = 13.sp)
                        if (baseVideoUrl.isNotBlank()) {
                            val cleanBase = baseVideoUrl.trimEnd('/')
                            val fullUrl = "$cleanBase/${ch.clipSlug}"
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fullUrl)))
                                    }
                                }
                            ) {
                                Text("Watch AI Video Clip (${ch.duration})", color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = Color(0xFF38BDF8),
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 6.dp)
    )
}

@Composable
private fun SettingToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        color = Color(0xFF172033),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = Color(0xFF94A3B8), fontSize = 12.sp)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
