package com.cameracopilot.app

import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class CoPilotWorkspace { HOME_HUB, GROOMING_HAIR, FITNESS_BODY, STYLING_WARDROBE }

private fun isDisclaimerAccepted(c: Context) =
    c.getSharedPreferences("copilot_disclaimer_prefs", Context.MODE_PRIVATE).getBoolean("ai_disclaimer_v1", false)

private fun markDisclaimerAccepted(c: Context) =
    c.getSharedPreferences("copilot_disclaimer_prefs", Context.MODE_PRIVATE).edit().putBoolean("ai_disclaimer_v1", true).apply()

@Composable
fun HomeHubScreen(
    selectedTrack: UserTrack,
    onTrackSelected: (UserTrack) -> Unit,
    onOpenWorkspace: (CoPilotWorkspace) -> Unit
) {
    val context = LocalContext.current
    var showDisclaimer by remember { mutableStateOf(!isDisclaimerAccepted(context)) }

    Box(Modifier.fillMaxSize().background(Color(0xFF0B1120)).safeDrawingPadding()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("CAMERA COPILOT", color = Color(0xFF00E5A0), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                Text("Choose Your Studio", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("Real-time AR guides & photorealistic AI previews", color = Color(0xFF94A3B8), fontSize = 13.sp)
            }

            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF151E32)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(UserTrack.MEN to "Men", UserTrack.WOMEN to "Women", UserTrack.ALL to "Salon").forEach { (track, label) ->
                    val active = selectedTrack == track
                    Box(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                            .background(if (active) Color(0xFF00E5A0) else Color.Transparent)
                            .clickable { onTrackSelected(track) }.padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (active) Color(0xFF061318) else Color(0xFFCBD5E1), fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, fontSize = 14.sp)
                    }
                }
            }

            HubCard(
                "LIVE AR + AI", "Grooming & Hair",
                when (selectedTrack) {
                    UserTrack.MEN -> "Live AR beard shave-zone stencil, hairline & fade guide, brow clean-up, and photorealistic hairstyles."
                    UserTrack.WOMEN -> "Live AR makeup shading + skin/outfit color matcher, brow pluck-zone, hairstyles, nails & earrings."
                    UserTrack.ALL -> "Pro client consultation mirror, head-tilt lock, precision symmetry grids, and portfolio previews."
                },
                Color(0xFF00E5A0), "Open Live Mirror →"
            ) { onOpenWorkspace(CoPilotWorkspace.GROOMING_HAIR) }

            HubCard(
                "AI SCAN + COACH", "Fitness & Body",
                "Scan your physique, preview realistic body goals, and get tailored training, posture & supplement guidance.",
                Color(0xFF38BDF8), "Open Body & Gym →"
            ) { onOpenWorkspace(CoPilotWorkspace.FITNESS_BODY) }

            HubCard(
                "VIRTUAL TRY-ON + SHOP", "Styling & Wardrobe",
                "Snap any outfit or browse connected online stores to try clothes on your real body shape before you buy.",
                Color(0xFFFFB300), "Open Wardrobe →"
            ) { onOpenWorkspace(CoPilotWorkspace.STYLING_WARDROBE) }

            Text(
                "Note: AI previews, style picks, and fitness suggestions are for visual & general wellness guidance only. AI can make mistakes.",
                color = Color(0xFF64748B), fontSize = 11.sp, lineHeight = 15.sp
            )
        }
    }

    if (showDisclaimer) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = Color(0xFF111827),
            title = { Text("AI Guidance & Photo Notice", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Camera CoPilot uses on-device AR and third-party AI for photorealistic previews.\n\n" +
                        "• AI can make mistakes—previews are visual estimates, not guaranteed results.\n" +
                        "• Fitness tips are general wellness inspiration only, not medical advice.\n" +
                        "• AI Studio photos are sent to the configured AI service solely to generate your preview.",
                    color = Color(0xFFCBD5E1), fontSize = 13.sp, lineHeight = 19.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { markDisclaimerAccepted(context); showDisclaimer = false },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5A0))
                ) { Text("I Understand & Continue", color = Color(0xFF061318), fontWeight = FontWeight.Bold) }
            }
        )
    }
}

@Composable
private fun HubCard(badge: String, title: String, desc: String, accent: Color, cta: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp), color = Color(0xFF151E32), border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(badge, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(desc, color = Color(0xFF94A3B8), fontSize = 13.sp, lineHeight = 18.sp)
            Text(cta, color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun WorkspaceComingSoonShell(title: String, subtitle: String, accentColor: Color, onBackHome: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color(0xFF0B1120)).safeDrawingPadding().padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Surface(onClick = onBackHome, shape = RoundedCornerShape(50), color = Color(0xFF1E293B), border = BorderStroke(1.dp, Color(0xFF475569))) {
            Text("← Home", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFF94A3B8), fontSize = 14.sp, lineHeight = 20.sp)
            Button(onClick = onBackHome, colors = ButtonDefaults.buttonColors(containerColor = accentColor)) {
                Text("Back to Home Hub", color = Color(0xFF061318), fontWeight = FontWeight.Bold)
            }
        }
        Text("AI previews and recommendations are for visual & general wellness guidance only. AI can make mistakes.", color = Color(0xFF64748B), fontSize = 11.sp)
    }
}
