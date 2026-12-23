package com.darkrai.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkrai.app.ui.DarkraiViewModel
import com.darkrai.app.ui.theme.DarkraiCard
import com.darkrai.app.ui.theme.DarkraiColors
import com.darkrai.app.ui.theme.DarkraiEmptyState
import com.darkrai.app.ui.theme.DarkraiPrimaryButton
import com.darkrai.app.ui.theme.DarkraiScreenHeader
import com.darkrai.app.ui.theme.DarkraiSecondaryButton
import com.darkrai.app.ui.theme.DarkraiSectionLabel
import com.darkrai.app.ui.theme.DarkraiStatusPill
import com.darkrai.app.ui.theme.DarkraiUnderlineTabs

@Composable
fun AiSuiteScreen(
    viewModel: DarkraiViewModel,
    onJumpToStudio: () -> Unit
) {
    val aiState by viewModel.aiState.collectAsState()
    val vaultSnap by viewModel.vaultSnapshot.collectAsState()
    val messages by viewModel.chatMessages.collectAsState()
    val clipboard = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkraiColors.Background)
    ) {
        DarkraiScreenHeader(
            title = "AI Suite",
            subtitle = "Editing Agent & Viral Caretaker",
            trailing = {
                DarkraiStatusPill(
                    text = if (vaultSnap.hasGemini) "Live AI" else "Offline Mode",
                    backgroundColor = if (vaultSnap.hasGemini) DarkraiColors.SuccessBg else DarkraiColors.WarningBg,
                    textColor = if (vaultSnap.hasGemini) DarkraiColors.SuccessText else DarkraiColors.WarningText
                )
            }
        )

        DarkraiUnderlineTabs(
            tabs = listOf("Chat", "Editing", "SEO Copy", "Caretaker"),
            selectedIndex = aiState.selectedTab,
            onSelect = { viewModel.setAiTab(it) }
        )

        Spacer(Modifier.height(6.dp))

        when (aiState.selectedTab) {
            0 -> ChatTab(
                messages = messages,
                loading = aiState.isChatLoading,
                onSend = { viewModel.sendChatMessage(it) },
                onClear = { viewModel.clearChat() }
            )
            1 -> EditingAgentTab(
                instruction = aiState.editInstruction,
                onInstructionChange = { viewModel.setAiEditInstruction(it) },
                loading = aiState.isEditAgentLoading,
                plan = aiState.lastEditPlan,
                onGenerate = { viewModel.runEditingAgent() },
                onApply = { plan, queue ->
                    viewModel.applyEditPlanToStudio(plan, queue)
                    if (!queue) onJumpToStudio()
                }
            )
            2 -> SeoTab(
                topic = aiState.seoTopic,
                onTopicChange = { viewModel.setAiSeoTopic(it) },
                loading = aiState.isSeoLoading,
                seo = aiState.lastSeoPackage,
                onGenerate = { viewModel.runSeoAgent() },
                onCopy = { text ->
                    clipboard.setText(AnnotatedString(text))
                    viewModel.postMessage("Copied to clipboard.")
                },
                onApply = { seo, hook ->
                    viewModel.applySeoToStudio(seo, hook)
                    onJumpToStudio()
                }
            )
            else -> ViralCaretakerTab(
                isTranscribing = aiState.isTranscribing,
                isAuditing = aiState.isAuditLoading,
                transcript = aiState.transcriptResult,
                audit = aiState.lastViralAudit,
                onTranscribeAndAudit = { viewModel.transcribeCurrentClipAndAudit() },
                onAuditOnly = { viewModel.runViralCaretakerAudit() },
                onApplyPlan = { plan ->
                    viewModel.applyEditPlanToStudio(plan, alsoQueue = false)
                    onJumpToStudio()
                }
            )
        }
    }
}

@Composable
private fun ChatTab(
    messages: List<com.darkrai.app.data.local.ChatMessageEntity>,
    loading: Boolean,
    onSend: (String) -> Unit,
    onClear: () -> Unit
) {
    var input by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    DarkraiEmptyState(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Ask Darkrai AI",
                        subtitle = "Grounded in your creator niche and synced top hooks. Works offline or live with Gemini API."
                    )
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "Give me 3 viral opening hooks under 10 words",
                            "Best editing pace for a 15s vertical Short?",
                            "How do I boost watch retention after second 3?"
                        ).forEach { prompt ->
                            Surface(
                                color = DarkraiColors.Card,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, DarkraiColors.Border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSend(prompt) }
                            ) {
                                Text(
                                    text = prompt,
                                    fontSize = 12.sp,
                                    color = DarkraiColors.Ink,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    val isUser = msg.role == "user"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
                    ) {
                        Surface(
                            color = if (isUser) DarkraiColors.Accent else DarkraiColors.Card,
                            shape = RoundedCornerShape(14.dp),
                            border = if (isUser) null else BorderStroke(1.dp, DarkraiColors.Border),
                            modifier = Modifier.fillMaxWidth(0.86f)
                        ) {
                            Text(
                                text = msg.content,
                                fontSize = 13.sp,
                                color = if (isUser) Color.White else DarkraiColors.Ink,
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
            if (loading) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = DarkraiColors.Accent)
                        Text("Thinking...", fontSize = 12.sp, color = DarkraiColors.Muted)
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DarkraiColors.Card)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (messages.isNotEmpty()) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Clear", tint = DarkraiColors.Muted)
                }
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Ask anything about hooks, edits...", fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = DarkraiColors.Accent,
                    unfocusedBorderColor = DarkraiColors.Border
                ),
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    val toSend = input
                    input = ""
                    onSend(toSend)
                }
            ) {
                Icon(Icons.Rounded.Send, contentDescription = "Send", tint = DarkraiColors.Accent)
            }
        }
    }
}

@Composable
private fun EditingAgentTab(
    instruction: String,
    onInstructionChange: (String) -> Unit,
    loading: Boolean,
    plan: com.darkrai.app.data.model.AiEditPlan?,
    onGenerate: () -> Unit,
    onApply: (com.darkrai.app.data.model.AiEditPlan, Boolean) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkraiCard {
                DarkraiSectionLabel("Plain English → Media3 Edit Plan")
                OutlinedTextField(
                    value = instruction,
                    onValueChange = onInstructionChange,
                    placeholder = { Text("e.g. Vertical 9:16, Darkrai Noir, trim first 2s, speed 1.25x", fontSize = 12.sp) },
                    minLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = DarkraiColors.Accent,
                        unfocusedBorderColor = DarkraiColors.Border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                DarkraiPrimaryButton(
                    text = if (loading) "Generating Plan..." else "Generate Edit Plan",
                    enabled = !loading,
                    onClick = onGenerate,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (plan != null) {
            item {
                DarkraiCard {
                    DarkraiSectionLabel("Structured Plan")
                    Text("Aspect: ${plan.resolveAspect().label}  •  Effect: ${plan.resolveEffect().label}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DarkraiColors.Ink)
                    Text("Speed: ${String.format("%.2fx", plan.clampedSpeed())}  •  Res: ${plan.clampedHeight()}p  •  Mute: ${if (plan.mute) "Yes" else "No"}", fontSize = 12.sp, color = DarkraiColors.Muted)
                    if (plan.trimStartMs > 0L || plan.trimEndMs > 0L) {
                        Text("Trim: ${plan.trimStartMs / 1000}s → ${if (plan.trimEndMs > 0L) "${plan.trimEndMs / 1000}s" else "End"}", fontSize = 12.sp, color = DarkraiColors.Muted)
                    }
                    if (plan.reason.isNotBlank()) {
                        Text(plan.reason, fontSize = 12.sp, color = DarkraiColors.Ink)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DarkraiPrimaryButton("Apply to Studio", onClick = { onApply(plan, false) }, modifier = Modifier.weight(1.2f))
                        DarkraiSecondaryButton("Queue Now", onClick = { onApply(plan, true) }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SeoTab(
    topic: String,
    onTopicChange: (String) -> Unit,
    loading: Boolean,
    seo: com.darkrai.app.data.model.SeoPackage?,
    onGenerate: () -> Unit,
    onCopy: (String) -> Unit,
    onApply: (com.darkrai.app.data.model.SeoPackage, String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkraiCard {
                DarkraiSectionLabel("Hooks, Captions & SEO")
                OutlinedTextField(
                    value = topic,
                    onValueChange = onTopicChange,
                    placeholder = { Text("Video topic or brief (leave blank to use clip name)", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = DarkraiColors.Accent,
                        unfocusedBorderColor = DarkraiColors.Border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                DarkraiPrimaryButton(
                    text = if (loading) "Writing Copy..." else "Generate SEO Package",
                    enabled = !loading,
                    onClick = onGenerate,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (seo != null) {
            item {
                DarkraiCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        DarkraiSectionLabel("Hook Suggestions")
                        DarkraiStatusPill(
                            text = "SEO ${seo.seoScore}/100",
                            backgroundColor = DarkraiColors.AccentSoft,
                            textColor = DarkraiColors.AccentDark
                        )
                    }
                    seo.hooks.forEachIndexed { idx, hook ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(DarkraiColors.SubtleSurface)
                                .clickable { onApply(seo, hook) }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${idx + 1}. $hook", fontSize = 12.sp, color = DarkraiColors.Ink, modifier = Modifier.weight(1f))
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = DarkraiColors.Muted, modifier = Modifier.size(16.dp).clickable { onCopy(hook) })
                        }
                    }
                }
            }

            item {
                DarkraiCard {
                    DarkraiSectionLabel("YouTube Title & Hashtags")
                    Text(seo.ytTitle, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DarkraiColors.Ink)
                    Text(seo.hashtags.joinToString(" "), fontSize = 12.sp, color = DarkraiColors.Accent)
                    DarkraiSectionLabel("Instagram Caption")
                    Text(seo.igCaption, fontSize = 12.sp, color = DarkraiColors.Muted)
                    DarkraiSectionLabel("Facebook Caption")
                    Text(seo.fbCaption, fontSize = 12.sp, color = DarkraiColors.Muted)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DarkraiPrimaryButton("Apply to Studio", onClick = { onApply(seo, seo.hooks.firstOrNull().orEmpty()) }, modifier = Modifier.weight(1.3f))
                        DarkraiSecondaryButton("Copy Tags", onClick = { onCopy(seo.hashtags.joinToString(" ")) }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ViralCaretakerTab(
    isTranscribing: Boolean,
    isAuditing: Boolean,
    transcript: com.darkrai.app.data.model.TranscriptResult?,
    audit: com.darkrai.app.data.model.ViralAudit?,
    onTranscribeAndAudit: () -> Unit,
    onAuditOnly: () -> Unit,
    onApplyPlan: (com.darkrai.app.data.model.AiEditPlan) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            DarkraiCard {
                DarkraiSectionLabel("Transcript Critic & Viral Score")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DarkraiPrimaryButton(
                        text = if (isTranscribing) "Transcribing..." else "Read Audio & Audit",
                        icon = Icons.Rounded.GraphicEq,
                        enabled = !isTranscribing && !isAuditing,
                        onClick = onTranscribeAndAudit,
                        modifier = Modifier.weight(1.3f)
                    )
                    DarkraiSecondaryButton(
                        text = if (isAuditing) "Scoring..." else "Quick Score",
                        enabled = !isTranscribing && !isAuditing,
                        onClick = onAuditOnly,
                        modifier = Modifier.weight(0.9f)
                    )
                }
            }
        }

        if (audit != null) {
            item {
                DarkraiCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                            DarkraiSectionLabel("Viral Score")
                            Text(
                                text = "${audit.totalScore} / 100",
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkraiColors.Accent
                            )
                            Text(
                                text = "Best slot: ${audit.bestPostingTime}",
                                fontSize = 12.sp,
                                color = DarkraiColors.Muted
                            )
                        }
                        Box(modifier = Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val stroke = Stroke(width = 8.dp.toPx(), cap = StrokeCap.Round)
                                drawArc(
                                    color = DarkraiColors.SubtleSurface,
                                    startAngle = 140f,
                                    sweepAngle = 260f,
                                    useCenter = false,
                                    style = stroke
                                )
                                drawArc(
                                    color = DarkraiColors.Accent,
                                    startAngle = 140f,
                                    sweepAngle = 260f * (audit.totalScore / 100f),
                                    useCenter = false,
                                    style = stroke
                                )
                            }
                            Text(
                                text = "${audit.totalScore}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = DarkraiColors.Ink
                            )
                        }
                    }

                    ScoreBarRow("Hook", audit.hookScore)
                    ScoreBarRow("Retention", audit.retentionScore)
                    ScoreBarRow("SEO", audit.seoScore)
                    ScoreBarRow("Timing", audit.timingScore)
                }
            }

            item {
                DarkraiCard {
                    DarkraiSectionLabel("Transcript Critic")
                    Text(audit.transcriptCritique, fontSize = 13.sp, color = DarkraiColors.Ink, lineHeight = 19.sp)
                    audit.fixes.forEach { fix ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(DarkraiColors.SubtleSurface)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(fix.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DarkraiColors.Ink)
                                Text(fix.detail, fontSize = 11.sp, color = DarkraiColors.Muted)
                            }
                            Spacer(Modifier.width(8.dp))
                            DarkraiStatusPill(
                                text = fix.impact,
                                backgroundColor = if (fix.impact.equals("High", true)) DarkraiColors.AccentSoft else DarkraiColors.Card,
                                textColor = if (fix.impact.equals("High", true)) DarkraiColors.AccentDark else DarkraiColors.Muted
                            )
                        }
                    }
                    audit.suggestedEditPlan?.let { suggested ->
                        DarkraiSecondaryButton(
                            text = "Apply Suggested Edit (${suggested.resolveEffect().label})",
                            onClick = { onApplyPlan(suggested) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (transcript != null && transcript.segments.isNotEmpty()) {
            item {
                DarkraiCard {
                    DarkraiSectionLabel("Groq Whisper Transcript")
                    transcript.segments.take(16).forEach { seg ->
                        Text(
                            text = "[${String.format("%.1f", seg.startSec)}s] ${seg.text}",
                            fontSize = 12.sp,
                            color = DarkraiColors.Ink
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScoreBarRow(label: String, score: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, fontSize = 12.sp, color = DarkraiColors.Muted, modifier = Modifier.width(68.dp))
        LinearProgressIndicator(
            progress = { (score / 100f).coerceIn(0f, 1f) },
            color = DarkraiColors.Accent,
            trackColor = DarkraiColors.SubtleSurface,
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
        Text("$score", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DarkraiColors.Ink, modifier = Modifier.width(28.dp))
    }
}
