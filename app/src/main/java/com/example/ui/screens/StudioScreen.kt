package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.model.StudioTool
import com.example.ui.components.MarkdownMessageText
import com.example.ui.viewmodel.StudioResultState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    visionState: StudioResultState,
    imageGenState: StudioResultState,
    toolState: StudioResultState,
    onAnalyzeImage: (String, String) -> Unit,
    onGenerateImage: (String, String) -> Unit,
    onRunTool: (StudioTool, String) -> Unit,
    onResetTool: () -> Unit,
    onContinueInChat: (String, String, String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var pickedPhotoUri by rememberSaveable { mutableStateOf<String?>(null) }
    var visionQuestion by rememberSaveable { mutableStateOf("") }
    var imagePrompt by rememberSaveable { mutableStateOf("") }
    var selectedAspectRatio by rememberSaveable { mutableStateOf("16:9") }
    var activeTool by remember { mutableStateOf<StudioTool?>(null) }
    var toolInput by rememberSaveable { mutableStateOf("") }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedPhotoUri = uri.toString()
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 820.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(156.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_aura_hero_1797598284922),
                        contentDescription = "Aura Studio Banner",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color(0x880B0E14),
                                        Color(0xE60B0E14)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.studio_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color(0xFFF1F5FB)
                        )
                        Text(
                            text = stringResource(R.string.studio_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFA8B3C9)
                        )
                    }
                }
            }
        }

        // Vision Photo Analyzer
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ImageSearch,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.studio_vision_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.studio_vision_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (pickedPhotoUri != null) {
                        AsyncImage(
                            model = pickedPhotoUri?.toUri(),
                            contentDescription = "Selected photo for analysis",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(170.dp)
                                .clip(RoundedCornerShape(16.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }

                    OutlinedTextField(
                        value = visionQuestion,
                        onValueChange = { visionQuestion = it },
                        placeholder = { Text(stringResource(R.string.studio_vision_ask_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_vision_input"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_pick_photo_button")
                        ) {
                            Text(stringResource(R.string.studio_vision_pick))
                        }

                        Button(
                            onClick = {
                                pickedPhotoUri?.let { uri ->
                                    onAnalyzeImage(uri, visionQuestion)
                                }
                            },
                            enabled = pickedPhotoUri != null && visionState !is StudioResultState.Loading,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("studio_analyze_button")
                        ) {
                            Text(stringResource(R.string.studio_vision_analyze))
                        }
                    }

                    when (visionState) {
                        is StudioResultState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text("Analyzing with Gemini Vision…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        is StudioResultState.ToolSuccess -> {
                            MarkdownMessageText(markdown = visionState.result.content)
                            TextButton(
                                onClick = {
                                    onContinueInChat(
                                        visionQuestion.ifBlank { "Analyze this photo" },
                                        visionState.result.content,
                                        pickedPhotoUri
                                    )
                                }
                            ) {
                                Text(stringResource(R.string.studio_open_in_chat))
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                        is StudioResultState.Error -> {
                            Text(
                                text = visionState.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        else -> Unit
                    }
                }
            }
        }

        // Live AI Image Generator
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Brush,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.studio_image_gen_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = stringResource(R.string.studio_image_gen_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedTextField(
                        value = imagePrompt,
                        onValueChange = { imagePrompt = it },
                        placeholder = { Text(stringResource(R.string.studio_image_gen_hint)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_image_prompt_input"),
                        shape = RoundedCornerShape(14.dp)
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(listOf("1:1", "16:9", "3:4", "4:3")) { ratio ->
                            FilterChip(
                                selected = selectedAspectRatio == ratio,
                                onClick = { selectedAspectRatio = ratio },
                                label = { Text(ratio) }
                            )
                        }
                    }

                    Button(
                        onClick = { onGenerateImage(imagePrompt, selectedAspectRatio) },
                        enabled = imagePrompt.isNotBlank() && imageGenState !is StudioResultState.Loading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("studio_image_gen_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.studio_image_gen_button))
                    }

                    when (imageGenState) {
                        is StudioResultState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text(
                                    text = "Synthesizing artwork (may take 30–60s)…",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        is StudioResultState.ImageSuccess -> {
                            Image(
                                bitmap = imageGenState.result.bitmap.asImageBitmap(),
                                contentDescription = "Generated image for ${imageGenState.result.prompt}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp)),
                                contentScale = ContentScale.FillWidth
                            )
                        }
                        is StudioResultState.Error -> {
                            Text(
                                text = imageGenState.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        else -> Unit
                    }
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.studio_quick_tools_header),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(StudioTool.entries) { tool ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .clickable {
                        toolInput = tool.defaultPrompt
                        onResetTool()
                        activeTool = tool
                    },
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = toolIcon(tool),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tool.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = tool.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Open ${tool.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    activeTool?.let { tool ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeTool = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = tool.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = toolInput,
                    onValueChange = { toolInput = it },
                    placeholder = { Text(tool.inputHint) },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                Button(
                    onClick = { onRunTool(tool, toolInput) },
                    enabled = toolState !is StudioResultState.Loading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio_run_tool_button")
                ) {
                    Text(stringResource(R.string.studio_run_tool))
                }

                when (toolState) {
                    is StudioResultState.Loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Running ${tool.title} with Gemini…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    is StudioResultState.ToolSuccess -> {
                        MarkdownMessageText(markdown = toolState.result.content)
                        Button(
                            onClick = {
                                val prompt = toolInput.ifBlank { tool.defaultPrompt }
                                val reply = toolState.result.content
                                activeTool = null
                                onContinueInChat(prompt, reply, null)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.studio_open_in_chat))
                        }
                    }
                    is StudioResultState.Error -> {
                        Text(toolState.message, color = MaterialTheme.colorScheme.error)
                    }
                    else -> Unit
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

private fun toolIcon(tool: StudioTool): ImageVector = when (tool) {
    StudioTool.CODE_ARCHITECT -> Icons.Outlined.Code
    StudioTool.SMART_WRITER -> Icons.Outlined.EditNote
    StudioTool.BILINGUAL_TRANSLATOR -> Icons.Outlined.Translate
    StudioTool.STUDY_FLASHCARDS -> Icons.Outlined.School
    StudioTool.DAY_PLANNER -> Icons.Outlined.CalendarToday
}
