package com.cameracopilot.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BarberSimScreen(
    activeBeardAsset: String = "models/beard_full.glb",
    onBackToLiveAr: () -> Unit
) {
    val beardPresets = listOf(
        "Stubble" to "models/beard_stubble.glb",
        "Full" to "models/beard_full.glb",
        "Goatee" to "models/beard_goatee.glb",
        "Faded Boxed" to "models/beard_faded_boxed.glb"
    )
    var selectedAsset by remember { mutableStateOf(activeBeardAsset) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.align(Alignment.Center).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("360 AR Beard Studio", style = MaterialTheme.typography.headlineSmall)
            Spacer(modifier = Modifier.height(8.dp))
            Text("Active GLB: $selectedAsset")
            Spacer(modifier = Modifier.height(8.dp))
            Text("Mount head_male_base.glb + invisible occlusion mesh inside SceneView 4.83.1.")
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                beardPresets.forEach { (label, asset) ->
                    FilterChip(
                        selected = selectedAsset == asset,
                        onClick = { selectedAsset = asset },
                        label = { Text(label) }
                    )
                }
            }
        }
        Button(
            onClick = onBackToLiveAr,
            modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp)
        ) {
            Text("Back to Live AR CoPilot")
        }
    }
}
