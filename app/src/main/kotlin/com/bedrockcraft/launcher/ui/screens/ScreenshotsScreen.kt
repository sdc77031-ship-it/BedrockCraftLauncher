package com.bedrockcraft.launcher.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.bedrockcraft.launcher.MainViewModel
import com.bedrockcraft.launcher.R
import com.bedrockcraft.launcher.core.common.FormatUtils
import com.bedrockcraft.launcher.core.model.ScreenshotEntry
import com.bedrockcraft.launcher.ui.components.ClientTag
import com.bedrockcraft.launcher.ui.theme.CornRadii
import com.bedrockcraft.launcher.ui.theme.CornTokens
import java.io.File

@Composable
fun ScreenshotsScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val screenshots by vm.screenshots.collectAsStateWithLifecycle()
    var previewItem by remember { mutableStateOf<ScreenshotEntry?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) vm.importScreenshot(uri)
    }

    LaunchedEffect(Unit) { vm.refreshScreenshots() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                }
                Column {
                    Text(stringResource(R.string.screenshots_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("${screenshots.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.refreshScreenshots() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.refresh))
                }
                Button(
                    onClick = { imagePicker.launch(arrayOf("image/*")) },
                    shape = RoundedCornerShape(CornRadii.control),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.import_short), fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.width(8.dp))
            }
        }

        if (screenshots.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(44.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(stringResource(R.string.no_screenshots), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(screenshots, key = { it.id }) { item ->
                    val model: Any = if (item.isContentUri) Uri.parse(item.pathOrUri) else File(item.pathOrUri)
                    val shape = RoundedCornerShape(CornRadii.container)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(MaterialTheme.colorScheme.surface)
                            .border(CornTokens.BorderWidth, MaterialTheme.colorScheme.outline, shape)
                            .clickable { previewItem = item }
                    ) {
                        AsyncImage(
                            model = model,
                            contentDescription = item.name,
                            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f),
                            contentScale = ContentScale.Crop
                        )
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.name, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    FormatUtils.formatBytes(item.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                ClientTag(item.sourceLabel, CornTokens.NeutralDarkSecondary)
                            }
                        }
                    }
                }
            }
        }
    }

    previewItem?.let { item ->
        val model: Any = if (item.isContentUri) Uri.parse(item.pathOrUri) else File(item.pathOrUri)
        AlertDialog(
            onDismissRequest = { previewItem = null },
            shape = RoundedCornerShape(CornRadii.container),
            title = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(
                        model = model,
                        contentDescription = item.name,
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f),
                        contentScale = ContentScale.Fit
                    )
                    Text(
                        "${item.sourceLabel} • ${FormatUtils.formatBytes(item.sizeBytes)} • ${FormatUtils.formatDateTime(item.timestampMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.shareScreenshot(item) }, shape = RoundedCornerShape(CornRadii.control)) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.share_action))
                        }
                        if (item.isAppOwned && !item.isContentUri) {
                            OutlinedButton(
                                onClick = {
                                    vm.deleteScreenshot(item)
                                    previewItem = null
                                },
                                shape = RoundedCornerShape(CornRadii.control)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = CornTokens.StatusError)
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.delete), color = CornTokens.StatusError)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { previewItem = null }) { Text(stringResource(R.string.close)) }
            }
        )
    }
}
