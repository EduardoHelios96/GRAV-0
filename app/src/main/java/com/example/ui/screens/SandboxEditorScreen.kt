package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.CustomBodyKind
import com.example.engine.CustomBodySpec
import com.example.engine.CustomDraftEntry
import com.example.engine.CustomLevelSpec
import com.example.engine.CustomPortalSpec
import com.example.engine.LevelDecodeError
import com.example.engine.SizePreset
import com.example.engine.validateCustomLevel
import com.example.game.GameCopy
import com.example.game.GameState
import com.example.game.LocalGameStrings
import com.example.physics.Vec2
import com.example.physics.WorldConfig
import com.example.ui.components.WorldTransform
import com.example.ui.theme.DeepSpace
import com.example.ui.theme.OrbitalCyan
import com.example.ui.theme.PortalTeal
import com.example.ui.theme.RepulsorCrimson
import com.example.ui.theme.RepulsorMagenta
import com.example.ui.theme.SingularityCoral
import com.example.ui.theme.SolarAmber
import com.example.ui.theme.SpaceBorder
import com.example.ui.theme.SpaceSurface
import com.example.ui.theme.SpaceSurfaceElevated
import com.example.ui.theme.StarWhite
import com.example.ui.theme.TargetEmerald
import com.example.ui.theme.TelemetryMuted

private sealed class SandboxSelection {
    data object None : SandboxSelection()
    data object Launcher : SandboxSelection()
    data object Target : SandboxSelection()
    data class Body(val index: Int) : SandboxSelection()
    data object PortalA : SandboxSelection()
    data object PortalB : SandboxSelection()
}

@Composable
fun SandboxEditorScreen(
    state: GameState,
    onBack: () -> Unit,
    onSpecChange: (CustomLevelSpec) -> Unit,
    onNewDraft: () -> Unit,
    onLoadDraft: (CustomDraftEntry) -> Unit,
    onDeleteDraft: (Int) -> Unit,
    onOpenImportDialog: () -> Unit,
    onDismissImportDialog: () -> Unit,
    onClearImportError: () -> Unit,
    onSubmitImportCode: (String) -> Boolean,
    onStartClearCheck: () -> Boolean,
    onShareCard: () -> Unit
) {
    BackHandler { onBack() }

    val copy = LocalGameStrings.current
    val context = LocalContext.current
    val spec = state.editingSpec
    val validationError = remember(spec) { validateCustomLevel(spec) }
    val canVerify = validationError == null
    val isVerified = state.isSandboxVerified && state.verifiedCustomCode != null

    var selection by remember { mutableStateOf<SandboxSelection>(SandboxSelection.None) }
    var transform by remember { mutableStateOf(WorldTransform.fit(1080f, 1280f)) }

    val latestSpec by rememberUpdatedState(spec)
    val latestTransform by rememberUpdatedState(transform)
    val latestOnSpecChange by rememberUpdatedState(onSpecChange)

    val safeDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(14f, 12f)) }
    val tetherDashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 14f)) }

    // Keep body selection safe if list size shrinks
    val safeSelection = when (val sel = selection) {
        is SandboxSelection.Body -> if (sel.index in spec.bodies.indices) sel else SandboxSelection.None
        SandboxSelection.PortalA, SandboxSelection.PortalB -> if (spec.portalPair != null) sel else SandboxSelection.None
        else -> sel
    }
    val selectedBodyIndex = (safeSelection as? SandboxSelection.Body)?.index
    val selectedBody = selectedBodyIndex?.let { spec.bodies.getOrNull(it) }
    val canDeleteSelected = safeSelection is SandboxSelection.Body ||
        safeSelection is SandboxSelection.PortalA ||
        safeSelection is SandboxSelection.PortalB

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DeepSpace)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top bar (360dp-safe): Back + Title + Verified/Unverified pill + Import button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = SpaceSurface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, SpaceBorder)
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("sandbox_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = copy.backToBase,
                            tint = StarWhite,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = copy.sandboxTitle,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        ),
                        color = StarWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isVerified) TargetEmerald.copy(alpha = 0.16f) else SolarAmber.copy(alpha = 0.14f),
                        border = BorderStroke(
                            1.dp,
                            if (isVerified) TargetEmerald.copy(alpha = 0.72f) else SolarAmber.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier.testTag("sandbox_status_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (isVerified) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = if (isVerified) TargetEmerald else SolarAmber,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = if (isVerified) copy.sandboxVerifiedBadge else copy.sandboxUnverifiedBadge,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = if (isVerified) TargetEmerald else SolarAmber,
                                maxLines = 1
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SpaceSurface.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, OrbitalCyan.copy(alpha = 0.55f))
                ) {
                    IconButton(
                        onClick = onOpenImportDialog,
                        modifier = Modifier.testTag("sandbox_import_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = copy.sandboxImport,
                            tint = OrbitalCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Draft strip (max 5 saved drafts + new draft button)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        selection = SandboxSelection.None
                        onNewDraft()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = SpaceSurfaceElevated.copy(alpha = 0.84f),
                    border = BorderStroke(1.dp, OrbitalCyan.copy(alpha = 0.52f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("sandbox_new_draft_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = copy.sandboxNewDraft,
                            tint = OrbitalCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = copy.sandboxDraftPrefix,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = OrbitalCyan
                        )
                    }
                }

                state.progress.customDrafts.forEachIndexed { idx, draft ->
                    val active = state.activeDraftId == draft.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) OrbitalCyan.copy(alpha = 0.16f) else SpaceSurface.copy(alpha = 0.78f),
                        border = BorderStroke(
                            1.dp,
                            if (active) OrbitalCyan else SpaceBorder
                        ),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 10.dp)
                        ) {
                            Surface(
                                onClick = {
                                    selection = SandboxSelection.None
                                    onLoadDraft(draft)
                                },
                                color = Color.Transparent,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("sandbox_draft_${idx}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = "${copy.sandboxDraftPrefix}${idx + 1}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (active) StarWhite else TelemetryMuted
                                    )
                                    if (draft.isVerified) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .background(TargetEmerald, CircleShape)
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { onDeleteDraft(draft.id) },
                                modifier = Modifier.testTag("sandbox_delete_draft_${idx}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = copy.sandboxDelete,
                                    tint = TelemetryMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Interactive orbital canvas editor
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .weight(1f),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF060C1A),
                border = BorderStroke(
                    1.2.dp,
                    if (validationError != null) SingularityCoral.copy(alpha = 0.72f) else SpaceBorder
                )
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("sandbox_editor_canvas")
                            .onSizeChanged { sz ->
                                transform = WorldTransform.fit(sz.width.toFloat(), sz.height.toFloat())
                            }
                            .pointerInput(Unit) {
                                detectTapGestures { tapOffset ->
                                    val worldPt = latestTransform.screenToWorld(tapOffset)
                                    selection = hitTestSandbox(latestSpec, worldPt)
                                }
                            }
                            .pointerInput(Unit) {
                                var dragging: SandboxSelection = SandboxSelection.None
                                var dragOffset = Vec2.ZERO
                                detectDragGestures(
                                    onDragStart = { startOffset ->
                                        val cur = latestSpec
                                        val worldStart = latestTransform.screenToWorld(startOffset)
                                        dragging = hitTestSandbox(cur, worldStart)
                                        selection = dragging
                                        val anchor = positionOfSelection(cur, dragging)
                                        dragOffset = if (anchor != null) anchor - worldStart else Vec2.ZERO
                                    },
                                    onDrag = { change, _ ->
                                        if (dragging != SandboxSelection.None) {
                                            change.consume()
                                            val worldPos = latestTransform.screenToWorld(change.position) + dragOffset
                                            val clamped = CustomLevelSpec.quantizePoint(
                                                CustomLevelSpec.clampToSafeBounds(worldPos)
                                            )
                                            val updated = moveSelection(latestSpec, dragging, clamped)
                                            latestOnSpecChange(updated)
                                        }
                                    },
                                    onDragEnd = { dragging = SandboxSelection.None },
                                    onDragCancel = { dragging = SandboxSelection.None }
                                )
                            }
                    ) {
                        val tr = transform
                        // World viewport frame
                        drawRect(
                            color = OrbitalCyan.copy(alpha = 0.14f),
                            topLeft = Offset(tr.offsetX, tr.offsetY),
                            size = Size(tr.viewportWidth, tr.viewportHeight),
                            style = Stroke(width = 1.4f)
                        )
                        // Subtle coordinate grid
                        val gridStep = 125f
                        var gx = gridStep
                        while (gx < WorldConfig.WIDTH) {
                            val xPx = tr.worldToScreen(Vec2(gx, 0f)).x
                            drawLine(
                                color = OrbitalCyan.copy(alpha = 0.06f),
                                start = Offset(xPx, tr.offsetY),
                                end = Offset(xPx, tr.offsetY + tr.viewportHeight),
                                strokeWidth = 1f
                            )
                            gx += gridStep
                        }
                        var gy = 180f
                        while (gy < WorldConfig.HEIGHT) {
                            val yPx = tr.worldToScreen(Vec2(0f, gy)).y
                            drawLine(
                                color = OrbitalCyan.copy(alpha = 0.06f),
                                start = Offset(tr.offsetX, yPx),
                                end = Offset(tr.offsetX + tr.viewportWidth, yPx),
                                strokeWidth = 1f
                            )
                            gy += 180f
                        }

                        // Safe margin dashed rectangle
                        val safeTL = tr.worldToScreen(Vec2(CustomLevelSpec.SAFE_MARGIN_X, CustomLevelSpec.SAFE_MARGIN_TOP))
                        val safeBR = tr.worldToScreen(
                            Vec2(
                                WorldConfig.WIDTH - CustomLevelSpec.SAFE_MARGIN_X,
                                WorldConfig.HEIGHT - CustomLevelSpec.SAFE_MARGIN_BOTTOM
                            )
                        )
                        drawRect(
                            color = OrbitalCyan.copy(alpha = 0.25f),
                            topLeft = safeTL,
                            size = Size(safeBR.x - safeTL.x, safeBR.y - safeTL.y),
                            style = Stroke(width = 1.6f, pathEffect = safeDashEffect)
                        )

                        // Portal pair
                        spec.portalPair?.let { pair ->
                            val a = tr.worldToScreen(pair.centerA)
                            val b = tr.worldToScreen(pair.centerB)
                            val pr = tr.worldLengthToPx(pair.radius)
                            drawLine(
                                color = PortalTeal.copy(alpha = 0.35f),
                                start = a,
                                end = b,
                                strokeWidth = 2.4f,
                                cap = StrokeCap.Round,
                                pathEffect = tetherDashEffect
                            )
                            for ((pt, selKey) in listOf(a to SandboxSelection.PortalA, b to SandboxSelection.PortalB)) {
                                drawCircle(
                                    color = PortalTeal.copy(alpha = 0.18f),
                                    radius = pr * 1.45f,
                                    center = pt
                                )
                                drawCircle(color = Color(0xFF040914), radius = pr * 0.72f, center = pt)
                                drawCircle(
                                    color = PortalTeal,
                                    radius = pr,
                                    center = pt,
                                    style = Stroke(width = 3f)
                                )
                                if (safeSelection == selKey) {
                                    drawCircle(
                                        color = StarWhite,
                                        radius = pr + 7f,
                                        center = pt,
                                        style = Stroke(width = 2.2f, pathEffect = safeDashEffect)
                                    )
                                }
                            }
                        }

                        // Celestial bodies
                        spec.bodies.forEachIndexed { idx, body ->
                            val c = tr.worldToScreen(body.position)
                            val r = tr.worldLengthToPx(body.size.radius)
                            val isRepulsor = body.kind == CustomBodyKind.REPULSOR
                            val ringColor = if (isRepulsor) RepulsorCrimson else SolarAmber
                            val innerBrush = if (isRepulsor) {
                                Brush.radialGradient(
                                    listOf(RepulsorMagenta.copy(alpha = 0.8f), Color(0xFF7F1D1D), Color(0xFF1F0A14)),
                                    center = c,
                                    radius = r
                                )
                            } else {
                                Brush.radialGradient(
                                    listOf(SolarAmber.copy(alpha = 0.55f), Color(0xFF142038), Color(0xFF070C18)),
                                    center = c,
                                    radius = r
                                )
                            }
                            drawCircle(
                                color = ringColor.copy(alpha = 0.18f),
                                radius = r * 1.65f,
                                center = c
                            )
                            drawCircle(brush = innerBrush, radius = r, center = c)
                            drawCircle(color = ringColor, radius = r, center = c, style = Stroke(width = 2.8f))
                            if (isRepulsor) {
                                drawLine(
                                    color = StarWhite,
                                    start = c + Offset(-r * 0.42f, 0f),
                                    end = c + Offset(r * 0.42f, 0f),
                                    strokeWidth = 3.2f,
                                    cap = StrokeCap.Round
                                )
                            }
                            if (safeSelection == SandboxSelection.Body(idx)) {
                                drawCircle(
                                    color = StarWhite,
                                    radius = r + 8f,
                                    center = c,
                                    style = Stroke(width = 2.4f, pathEffect = safeDashEffect)
                                )
                            }
                        }

                        // Launcher
                        val lc = tr.worldToScreen(spec.launcher)
                        val lr = tr.worldLengthToPx(CustomLevelSpec.LAUNCHER_RADIUS)
                        drawCircle(color = OrbitalCyan.copy(alpha = 0.18f), radius = lr * 1.45f, center = lc)
                        drawCircle(color = OrbitalCyan, radius = lr, center = lc, style = Stroke(width = 2.8f))
                        drawCircle(color = StarWhite, radius = lr * 0.34f, center = lc)
                        if (safeSelection == SandboxSelection.Launcher) {
                            drawCircle(
                                color = StarWhite,
                                radius = lr + 8f,
                                center = lc,
                                style = Stroke(width = 2.2f, pathEffect = safeDashEffect)
                            )
                        }

                        // Target
                        val tc = tr.worldToScreen(spec.target)
                        val tRad = tr.worldLengthToPx(spec.targetRadius)
                        drawCircle(color = TargetEmerald.copy(alpha = 0.20f), radius = tRad * 1.45f, center = tc)
                        drawCircle(color = TargetEmerald, radius = tRad, center = tc, style = Stroke(width = 3f))
                        drawCircle(color = StarWhite, radius = tRad * 0.24f, center = tc)
                        if (safeSelection == SandboxSelection.Target) {
                            drawCircle(
                                color = StarWhite,
                                radius = tRad + 8f,
                                center = tc,
                                style = Stroke(width = 2.2f, pathEffect = safeDashEffect)
                            )
                        }
                    }

                    // Inline overlap/bounds warning banner
                    if (validationError != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SingularityCoral.copy(alpha = 0.90f),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(10.dp)
                                .testTag("sandbox_overlap_warning")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = DeepSpace,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = copy.sandboxOverlapHint,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = DeepSpace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Compact element count chip
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = SpaceSurface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, SpaceBorder),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = "${spec.bodies.size}/${CustomLevelSpec.MAX_BODIES} · P:${if (spec.portalPair != null) 1 else 0}/1",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = TelemetryMuted,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Compact horizontally scrollable editing toolbar (48dp touch targets)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EditorChipButton(
                    label = copy.sandboxAddAttractor,
                    accent = SolarAmber,
                    enabled = spec.bodies.size < CustomLevelSpec.MAX_BODIES,
                    testTag = "sandbox_add_attractor",
                    onClick = {
                        if (spec.bodies.size >= CustomLevelSpec.MAX_BODIES) {
                            Toast.makeText(context, copy.sandboxMaxBodiesHit, Toast.LENGTH_SHORT).show()
                        } else {
                            val newPos = findOpenSpot(spec, CustomBodyKind.ATTRACTOR)
                            val updated = spec.copy(
                                bodies = spec.bodies + CustomBodySpec(
                                    kind = CustomBodyKind.ATTRACTOR,
                                    size = SizePreset.M,
                                    position = newPos
                                )
                            )
                            onSpecChange(updated)
                            selection = SandboxSelection.Body(updated.bodies.lastIndex)
                        }
                    }
                )
                EditorChipButton(
                    label = copy.sandboxAddRepulsor,
                    accent = RepulsorCrimson,
                    enabled = spec.bodies.size < CustomLevelSpec.MAX_BODIES,
                    testTag = "sandbox_add_repulsor",
                    onClick = {
                        if (spec.bodies.size >= CustomLevelSpec.MAX_BODIES) {
                            Toast.makeText(context, copy.sandboxMaxBodiesHit, Toast.LENGTH_SHORT).show()
                        } else {
                            val newPos = findOpenSpot(spec, CustomBodyKind.REPULSOR)
                            val updated = spec.copy(
                                bodies = spec.bodies + CustomBodySpec(
                                    kind = CustomBodyKind.REPULSOR,
                                    size = SizePreset.M,
                                    position = newPos
                                )
                            )
                            onSpecChange(updated)
                            selection = SandboxSelection.Body(updated.bodies.lastIndex)
                        }
                    }
                )
                EditorChipButton(
                    label = copy.sandboxAddPortal,
                    accent = PortalTeal,
                    enabled = spec.portalPair == null,
                    testTag = "sandbox_add_portal",
                    onClick = {
                        if (spec.portalPair != null) {
                            Toast.makeText(context, copy.sandboxPortalCapHit, Toast.LENGTH_SHORT).show()
                        } else {
                            onSpecChange(
                                spec.copy(
                                    portalPair = CustomPortalSpec(
                                        centerA = Vec2(216f, 1184f),
                                        centerB = Vec2(784f, 624f)
                                    )
                                )
                            )
                            selection = SandboxSelection.PortalA
                        }
                    }
                )
                EditorChipButton(
                    label = selectedBody?.size?.label ?: "S/M/L",
                    accent = OrbitalCyan,
                    enabled = selectedBody != null,
                    testTag = "sandbox_cycle_size",
                    onClick = {
                        val idx = selectedBodyIndex ?: return@EditorChipButton
                        val current = spec.bodies.getOrNull(idx) ?: return@EditorChipButton
                        val nextBodies = spec.bodies.toMutableList()
                        nextBodies[idx] = current.copy(size = SizePreset.next(current.size))
                        onSpecChange(spec.copy(bodies = nextBodies))
                    }
                )
                Surface(
                    onClick = {
                        when (val sel = safeSelection) {
                            is SandboxSelection.Body -> {
                                val nextBodies = spec.bodies.filterIndexed { i, _ -> i != sel.index }
                                onSpecChange(spec.copy(bodies = nextBodies))
                                selection = SandboxSelection.None
                            }
                            SandboxSelection.PortalA, SandboxSelection.PortalB -> {
                                onSpecChange(spec.copy(portalPair = null))
                                selection = SandboxSelection.None
                            }
                            else -> Unit
                        }
                    },
                    enabled = canDeleteSelected,
                    shape = RoundedCornerShape(12.dp),
                    color = if (canDeleteSelected) SingularityCoral.copy(alpha = 0.14f) else SpaceSurface.copy(alpha = 0.45f),
                    border = BorderStroke(
                        1.dp,
                        if (canDeleteSelected) SingularityCoral.copy(alpha = 0.65f) else SpaceBorder.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("sandbox_delete_selected")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = copy.sandboxDelete,
                            tint = if (canDeleteSelected) SingularityCoral else TelemetryMuted.copy(alpha = 0.45f),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = copy.sandboxDelete,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (canDeleteSelected) SingularityCoral else TelemetryMuted.copy(alpha = 0.45f),
                            maxLines = 1
                        )
                    }
                }
            }

            // Bottom action row: Clear Check + gated Copy G0L + gated Share Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onStartClearCheck() },
                    enabled = canVerify,
                    modifier = Modifier
                        .weight(1.2f)
                        .height(50.dp)
                        .testTag("sandbox_clear_check_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TargetEmerald,
                        contentColor = DeepSpace,
                        disabledContainerColor = SpaceSurfaceElevated,
                        disabledContentColor = TelemetryMuted
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = copy.sandboxClearCheck,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        val code = state.verifiedCustomCode ?: return@OutlinedButton
                        copyG0LToClipboard(context, code, copy.sandboxCodeCopied)
                    },
                    enabled = isVerified,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("sandbox_copy_code_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isVerified) OrbitalCyan.copy(alpha = 0.78f) else SpaceBorder.copy(alpha = 0.55f)
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(
                        imageVector = if (isVerified) Icons.Rounded.ContentCopy else Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = if (isVerified) OrbitalCyan else TelemetryMuted.copy(alpha = 0.55f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = copy.sandboxCopyCode,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        ),
                        color = if (isVerified) OrbitalCyan else TelemetryMuted.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Transparent,
                    border = BorderStroke(
                        1.dp,
                        if (isVerified) SolarAmber.copy(alpha = 0.78f) else SpaceBorder.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.size(50.dp)
                ) {
                    IconButton(
                        onClick = onShareCard,
                        enabled = isVerified && !state.isSharingCard,
                        modifier = Modifier.testTag("sandbox_share_card_button")
                    ) {
                        if (state.isSharingCard) {
                            CircularProgressIndicator(
                                color = SolarAmber,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (isVerified) Icons.Rounded.Share else Icons.Rounded.Lock,
                                contentDescription = copy.sandboxShareCard,
                                tint = if (isVerified) SolarAmber else TelemetryMuted.copy(alpha = 0.55f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        if (state.showImportCodeDialog) {
            ImportLevelCodeDialog(
                copy = copy,
                error = state.importCodeError,
                onInputChanged = onClearImportError,
                onDismiss = onDismissImportDialog,
                onSubmit = onSubmitImportCode
            )
        }
    }
}

@Composable
private fun EditorChipButton(
    label: String,
    accent: Color,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        color = if (enabled) accent.copy(alpha = 0.14f) else SpaceSurface.copy(alpha = 0.45f),
        border = BorderStroke(
            1.dp,
            if (enabled) accent.copy(alpha = 0.65f) else SpaceBorder.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (enabled) accent else TelemetryMuted.copy(alpha = 0.45f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ImportLevelCodeDialog(
    copy: GameCopy,
    error: LevelDecodeError?,
    onInputChanged: () -> Unit,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Boolean
) {
    var text by remember { mutableStateOf("") }
    val errorText = error?.let {
        when (it) {
            LevelDecodeError.EMPTY -> copy.sandboxImportErrEmpty
            LevelDecodeError.INVALID_PREFIX -> copy.sandboxImportErrPrefix
            LevelDecodeError.INVALID_BASE64, LevelDecodeError.TRUNCATED -> copy.sandboxImportErrFormat
            LevelDecodeError.UNSUPPORTED_VERSION, LevelDecodeError.INVALID_BODY_FLAG -> copy.sandboxImportErrVersion
            LevelDecodeError.BAD_CHECKSUM -> copy.sandboxImportErrChecksum
            LevelDecodeError.INVALID_GEOMETRY -> copy.sandboxImportErrGeometry
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SpaceSurfaceElevated,
        title = {
            Text(
                text = copy.sandboxImportTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = StarWhite
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = copy.sandboxImportHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = TelemetryMuted
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        onInputChanged()
                    },
                    placeholder = { Text(copy.sandboxImportPlaceholder) },
                    singleLine = true,
                    isError = errorText != null,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OrbitalCyan,
                        unfocusedBorderColor = SpaceBorder,
                        focusedTextColor = StarWhite,
                        unfocusedTextColor = StarWhite,
                        cursorColor = OrbitalCyan
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sandbox_import_input")
                )
                if (errorText != null) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.labelSmall,
                        color = SingularityCoral,
                        modifier = Modifier.testTag("sandbox_import_error")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(text) },
                colors = ButtonDefaults.buttonColors(containerColor = OrbitalCyan, contentColor = DeepSpace),
                modifier = Modifier.testTag("sandbox_import_confirm")
            ) {
                Text(copy.sandboxImportAction, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(copy.seedCancel, color = TelemetryMuted)
            }
        }
    )
}

private fun hitTestSandbox(spec: CustomLevelSpec, worldPt: Vec2): SandboxSelection {
    val hitPad = 24f
    spec.bodies.forEachIndexed { idx, body ->
        if (worldPt.distanceTo(body.position) <= body.size.radius + hitPad) {
            return SandboxSelection.Body(idx)
        }
    }
    spec.portalPair?.let { pair ->
        if (worldPt.distanceTo(pair.centerA) <= pair.radius + hitPad) return SandboxSelection.PortalA
        if (worldPt.distanceTo(pair.centerB) <= pair.radius + hitPad) return SandboxSelection.PortalB
    }
    if (worldPt.distanceTo(spec.launcher) <= CustomLevelSpec.LAUNCHER_RADIUS + hitPad) {
        return SandboxSelection.Launcher
    }
    if (worldPt.distanceTo(spec.target) <= spec.targetRadius + hitPad) {
        return SandboxSelection.Target
    }
    return SandboxSelection.None
}

private fun positionOfSelection(spec: CustomLevelSpec, selection: SandboxSelection): Vec2? =
    when (selection) {
        SandboxSelection.None -> null
        SandboxSelection.Launcher -> spec.launcher
        SandboxSelection.Target -> spec.target
        is SandboxSelection.Body -> spec.bodies.getOrNull(selection.index)?.position
        SandboxSelection.PortalA -> spec.portalPair?.centerA
        SandboxSelection.PortalB -> spec.portalPair?.centerB
    }

private fun moveSelection(
    spec: CustomLevelSpec,
    selection: SandboxSelection,
    newPos: Vec2
): CustomLevelSpec = when (selection) {
    SandboxSelection.None -> spec
    SandboxSelection.Launcher -> spec.copy(launcher = newPos)
    SandboxSelection.Target -> spec.copy(target = newPos)
    is SandboxSelection.Body -> {
        if (selection.index !in spec.bodies.indices) spec
        else spec.copy(
            bodies = spec.bodies.mapIndexed { i, b ->
                if (i == selection.index) b.copy(position = newPos) else b
            }
        )
    }
    SandboxSelection.PortalA -> spec.portalPair?.let {
        spec.copy(portalPair = it.copy(centerA = newPos))
    } ?: spec
    SandboxSelection.PortalB -> spec.portalPair?.let {
        spec.copy(portalPair = it.copy(centerB = newPos))
    } ?: spec
}

private fun findOpenSpot(spec: CustomLevelSpec, kind: CustomBodyKind): Vec2 {
    val candidates = listOf(
        Vec2(640f, 920f),
        Vec2(320f, 680f),
        Vec2(680f, 680f),
        Vec2(500f, 1144f),
        Vec2(240f, 960f),
        Vec2(760f, 960f)
    )
    for (pt in candidates) {
        val candidate = spec.copy(
            bodies = spec.bodies + CustomBodySpec(kind = kind, size = SizePreset.M, position = pt)
        )
        if (validateCustomLevel(candidate) == null) return pt
    }
    return candidates[spec.bodies.size % candidates.size]
}

private fun copyG0LToClipboard(context: Context, code: String, message: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("GRAV-0 Level Code", code))
    Toast.makeText(context, "$message: $code", Toast.LENGTH_SHORT).show()
}
