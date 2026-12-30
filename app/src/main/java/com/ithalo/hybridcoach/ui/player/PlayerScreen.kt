package com.ithalo.hybridcoach.ui.player

import android.Manifest
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.zIndex
import com.ithalo.hybridcoach.core.strength.EffortScale
import com.ithalo.hybridcoach.ui.common.HelpText
import com.ithalo.hybridcoach.ui.common.MuscleChips
import kotlin.math.roundToInt
import com.ithalo.hybridcoach.media.MediaBar
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.ithalo.hybridcoach.HybridCoachApp
import com.ithalo.hybridcoach.core.strength.Prescription
import com.ithalo.hybridcoach.core.strength.WarmupSet
import com.ithalo.hybridcoach.core.block.Progression
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ithalo.hybridcoach.R
import com.ithalo.hybridcoach.core.exercises.ExerciseCatalog
import com.ithalo.hybridcoach.core.game.GameEngine
import com.ithalo.hybridcoach.core.strength.SummaryExercise
import com.ithalo.hybridcoach.core.strength.SummarySet
import com.ithalo.hybridcoach.core.strength.TimedTarget
import com.ithalo.hybridcoach.core.strength.WorkoutSummaries
import com.ithalo.hybridcoach.core.strength.WorkoutSummary
import com.ithalo.hybridcoach.ui.common.setLine
import com.ithalo.hybridcoach.data.ExerciseEntity
import com.ithalo.hybridcoach.data.SetLogEntity
import com.ithalo.hybridcoach.ui.common.InfoCard
import com.ithalo.hybridcoach.ui.common.LabeledTextField
import com.ithalo.hybridcoach.ui.common.ScreenColumn
import com.ithalo.hybridcoach.ui.common.ScreenScaffold
import com.ithalo.hybridcoach.ui.common.SectionTitle
import com.ithalo.hybridcoach.ui.common.SwitchRow
import com.ithalo.hybridcoach.ui.common.appContextViewModel
import com.ithalo.hybridcoach.ui.retro.CountUpText
import com.ithalo.hybridcoach.ui.retro.HeartMeter
import com.ithalo.hybridcoach.ui.retro.HourglassSpinner
import com.ithalo.hybridcoach.ui.retro.PixelConfetti
import com.ithalo.hybridcoach.ui.retro.PixelIcon
import com.ithalo.hybridcoach.ui.retro.RetroButton
import com.ithalo.hybridcoach.ui.retro.RetroDialog
import com.ithalo.hybridcoach.ui.retro.RetroDivider
import com.ithalo.hybridcoach.ui.retro.RetroFilterChip
import com.ithalo.hybridcoach.ui.retro.RetroIconButton
import com.ithalo.hybridcoach.ui.retro.RetroIconKind
import com.ithalo.hybridcoach.ui.retro.RetroLinearProgress
import com.ithalo.hybridcoach.ui.retro.RetroOutlinedButton
import com.ithalo.hybridcoach.ui.retro.RetroTextButton
import com.ithalo.hybridcoach.ui.retro.RetroTextField
import com.ithalo.hybridcoach.ui.retro.RetroTopBarAction
import com.ithalo.hybridcoach.ui.retro.RetroWindow
import com.ithalo.hybridcoach.ui.retro.PixelSprite
import com.ithalo.hybridcoach.ui.retro.RetroLoading
import com.ithalo.hybridcoach.ui.retro.RetroRewardButton
import com.ithalo.hybridcoach.ui.retro.RetroTitleStrip
import com.ithalo.hybridcoach.ui.retro.pixelSprite
import com.ithalo.hybridcoach.ui.retro.pixelFloat
import com.ithalo.hybridcoach.ui.theme.Retro
import com.ithalo.hybridcoach.ui.theme.clockText
import com.ithalo.hybridcoach.ui.common.PT_BR
import androidx.compose.foundation.layout.BoxWithConstraints

/** " · " with a no-break space before the dot, so a line wrap never leaves the dot alone at the end of a line. */
private const val DOT = "\u00A0· "

/** Before the "Extra" tag: no-break spaces on both sides, so "· Extra" always stays together after the name. */
private const val EXTRA_DOT = "\u00A0·\u00A0"

@Composable
fun PlayerScreen(sessionId: Long, onBack: () -> Unit) {
    val vm = appContextViewModel { repository, app ->
        val settings = (app as HybridCoachApp).container.settings
        PlayerViewModel(
            repository, Speaker(app), sessionId, RestNotifier(app),
            rules = { repository.progressionRules(settings.current().progressionRules) },
            warmupSetsOn = { settings.current().warmupSets },
            memory = PlayerMemory(app, sessionId),
        )
    }
    val ui by vm.ui.collectAsStateWithLifecycle()

    // The rest countdown lives in a notification; ask once (Android 13+) so it can show.
    val context = LocalContext.current
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (!RestNotifier.canNotify(context)) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    var dialog by remember { mutableStateOf<PlayerDialog?>(null) }
    var editing by remember { mutableStateOf<SetLogEntity?>(null) }
    // Which exercise the postpone dialog is for (null: the current one).
    var postponeIndex by remember { mutableStateOf<Int?>(null) }
    var confetti by remember { mutableIntStateOf(0) }
    // Stand-ins offered when the equipment is busy, carried from the postpone dialog to the substitute one.
    var standIns by remember { mutableStateOf<List<ExerciseEntity>>(emptyList()) }
    // The swap came from "Adiar" (equipment busy): the reason starts filled in.
    var substituteBusy by remember { mutableStateOf(false) }
    var swapCatalog by remember { mutableStateOf<List<ExerciseEntity>>(emptyList()) }
    val dialogScope = rememberCoroutineScope()

    ScreenScaffold(
        ui.session?.title ?: stringResource(R.string.player_title),
        onBack,
        actions = {
            RetroTopBarAction(
                "speaker",
                stringResource(if (ui.voiceOn) R.string.player_voice_on else R.string.player_voice_off),
                onClick = { vm.toggleVoice(!ui.voiceOn) },
                tint = if (ui.voiceOn) Retro.colors.ink else Retro.colors.inkFaint,
            )
            if (ui.current != null) {
                RetroTopBarAction("dots", stringResource(R.string.player_more), onClick = { dialog = PlayerDialog.More })
            }
        },
    ) {
        if (!ui.loaded) {
            RetroLoading()
            return@ScreenScaffold
        }
        val postponed by vm.postponed.collectAsStateWithLifecycle()
        Column(Modifier.fillMaxSize()) {
        // The rest countdown stays on top while the page scrolls under it.
        ui.rest?.takeIf { ui.current != null }?.let { rest ->
            RestBar(rest, onMinus = { vm.adjustRest(-15) }, onPlus = { vm.adjustRest(15) }, onSkip = vm::skipRest)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
        ScreenColumn {
            if (!ui.voiceAvailable && ui.voiceOn) InfoCard(stringResource(R.string.player_voice_missing))

            val current = ui.current
            if (current == null) {
                val alreadyDone = ui.session?.status == "done"
                LaunchedEffect(Unit) { if (!alreadyDone) confetti++ }
                val records by vm.sessionRecords.collectAsStateWithLifecycle()
                val previousVolume by vm.previousVolumeKg.collectAsStateWithLifecycle()
                val summary = remember(ui.exercises, records, previousVolume) { workoutSummary(ui.exercises, records, previousVolume) }
                FinishPanel(
                    alreadyDone = alreadyDone,
                    summary = summary,
                    setsLogged = ui.exercises.sumOf { it.logs.size },
                    onFinish = { rpe, note -> vm.finish(rpe, note, onBack) },
                    onExtraSet = vm::addExtraSet,
                    onExtraExercise = { dialog = PlayerDialog.ExtraExercise },
                    onUndo = vm::undoLast,
                )
            } else {
                val warmup by vm.warmup.collectAsStateWithLifecycle()
                warmup?.let { WarmupCard(it, onStart = vm::startWarmup, onPause = vm::pauseWarmup, onClose = vm::closeWarmup) }
                val ramp by vm.currentRamp.collectAsStateWithLifecycle()
                ExerciseHeader(
                    ui, current, ramp, onGoTo = vm::goTo, onPostpone = { dialog = PlayerDialog.Postpone },
                    onWarmupDone = vm::closeRamp, onWarmupSkip = vm::skipRamp,
                )
                ui.newRecord?.let { rec ->
                    LaunchedEffect(rec.serial) { confetti++ }
                    NewRecordWindow(rec, onDismiss = vm::dismissRecord)
                }
                SetInputs(ui, vm)
                LoggedSets(current, onEdit = { editing = it })
                NextExercise(ui, onGoTo = vm::doNow)
                QueueWindow(ui, onDoNow = vm::doNow, onPostpone = { i -> postponeIndex = i; dialog = PlayerDialog.Postpone }, onMove = vm::move)
            }
        }
        }
        // The log button stays on screen: it is what is tapped after every set.
        if (ui.current != null) LogBar(ui, vm, postponed)
        }
        PixelConfetti(confetti, Modifier.fillMaxSize(), particleCount = 90)

        when (dialog) {
            PlayerDialog.More -> MoreDialog(
                canUndo = ui.exercises.any { it.logs.isNotEmpty() },
                // The recommended stand-ins (same muscle and movement first) come before the whole catalog.
                onSubstitute = {
                    dialogScope.launch {
                        standIns = vm.standIns()
                        swapCatalog = vm.swapCatalog()
                        substituteBusy = false
                        dialog = PlayerDialog.Substitute
                    }
                },
                onSkip = { dialog = PlayerDialog.Skip },
                onExtraSet = { vm.addExtraSet(); dialog = null },
                onExtraExercise = { dialog = PlayerDialog.ExtraExercise },
                onUndo = { vm.undoLast(); dialog = null },
                onPain = { dialog = PlayerDialog.Pain },
                onDismiss = { dialog = null },
            )
            PlayerDialog.Pain -> ui.current?.let { ex ->
                PainDialog(
                    initialNote = ex.planned.painNote.orEmpty(),
                    onConfirm = { pain, note -> vm.setPain(pain, note); dialog = null },
                    onDismiss = { dialog = null },
                )
            }
            PlayerDialog.Skip -> ReasonDialog(
                title = stringResource(R.string.player_skip_title),
                onConfirm = { vm.skipExercise(it); dialog = null },
                onDismiss = { dialog = null },
            )
            PlayerDialog.Postpone -> {
                val index = postponeIndex ?: ui.currentIndex
                val name = index?.let { ui.exercises.getOrNull(it) }?.item?.exerciseName.orEmpty()
                val isCurrent = index != null && index == ui.currentIndex
                var found by remember { mutableStateOf<List<ExerciseEntity>>(emptyList()) }
                LaunchedEffect(index) { found = if (isCurrent) vm.standIns() else emptyList() }
                PostponeDialog(
                    exerciseName = name,
                    onConfirm = { reason -> index?.let { vm.postpone(it, reason) }; postponeIndex = null; dialog = null },
                    onDismiss = { postponeIndex = null; dialog = null },
                    standIns = found,
                    onSubstitute = if (isCurrent) ({
                        dialogScope.launch {
                            standIns = found
                            swapCatalog = vm.swapCatalog()
                            substituteBusy = true
                            postponeIndex = null
                            dialog = PlayerDialog.Substitute
                        }
                    }) else null,
                )
            }
            PlayerDialog.Substitute -> SubstituteDialog(
                exercises = swapCatalog.ifEmpty { ui.catalog },
                hasLogs = ui.current?.ownLogs?.isNotEmpty() == true,
                prescriptionFor = vm::prescriptionFor,
                onConfirm = { id, reason, p, reps -> vm.substitute(id, reason, p, reps); standIns = emptyList(); dialog = null },
                onDismiss = { standIns = emptyList(); dialog = null },
                suggested = standIns,
                initialReason = if (substituteBusy) stringResource(R.string.player_postpone_busy) else "",
            )
            PlayerDialog.ExtraExercise -> SubstituteDialog(
                exercises = ui.catalog,
                hasLogs = false,
                prescriptionFor = vm::prescriptionForExtra,
                onConfirm = { id, _, p, reps -> vm.addExtraExercise(id, p, reps); dialog = null },
                onDismiss = { dialog = null },
                title = stringResource(R.string.player_extra_exercise_title),
                withReason = false,
            )
            null -> Unit
        }
        editing?.let { log ->
            EditSetDialog(
                log = log,
                timed = ui.exercises.firstOrNull { it.planned.id == log.plannedExerciseId }?.planned?.reps?.let(TimedTarget::isTimed) == true,
                onSave = { reps, load, rpe -> vm.editSet(log.id, reps, load, rpe); editing = null },
                onDelete = { vm.deleteSet(log.id); editing = null },
                onDismiss = { editing = null },
            )
        }
    }
}

/** "Corrigir série": reps (or seconds), load and effort of a logged set, and "Apagar série" behind a second tap. */
@Composable
private fun EditSetDialog(
    log: SetLogEntity,
    timed: Boolean,
    onSave: (Int, Double, Int?) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Retro.colors
    var reps by remember(log.id) { mutableStateOf(log.repsDone.toString()) }
    var load by remember(log.id) { mutableStateOf(if (timed && log.loadKg == 0.0) "" else formatKg(log.loadKg)) }
    var rpe by remember(log.id) { mutableIntStateOf(log.rpe ?: 0) }
    var confirmDelete by remember(log.id) { mutableStateOf(false) }
    val repsValue = reps.trim().toIntOrNull()?.takeIf { it in 0..9999 }
    val loadValue = load.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..1000.0 } ?: if (timed && load.isBlank()) 0.0 else null
    RetroDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.edit_set_title, log.setIndex + 1),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    RetroTextField(
                        value = reps,
                        onValueChange = { v -> reps = v.filter(Char::isDigit).take(4) },
                        label = stringResource(if (timed) R.string.player_time_done else R.string.player_reps_done),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    RetroTextField(
                        value = load,
                        onValueChange = { v -> load = v.filter { ch -> ch.isDigit() || ch == '.' || ch == ',' }.take(6) },
                        label = stringResource(if (timed) R.string.player_load_optional else R.string.player_load_used),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f),
                    )
                }
                EffortBar(rpe, { rpe = it })
                if (confirmDelete) Text(stringResource(R.string.edit_set_delete_warning), style = Retro.type.bodySmall, color = c.danger)
                RetroTextButton(onClick = { if (confirmDelete) onDelete() else confirmDelete = true }) {
                    Text(stringResource(if (confirmDelete) R.string.edit_set_delete_confirm else R.string.edit_set_delete), color = c.danger)
                }
            }
        },
        confirmButton = {
            RetroButton(
                onClick = { if (repsValue != null && loadValue != null) onSave(repsValue, loadValue, rpe.takeIf { it > 0 }) },
                enabled = repsValue != null && loadValue != null,
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { RetroTextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

private enum class PlayerDialog { More, Skip, Substitute, Postpone, Pain, ExtraExercise }

/** "⋯" menu of the player: the occasional exercise actions, each with a one-line explanation. */
@Composable
private fun MoreDialog(
    canUndo: Boolean,
    onSubstitute: () -> Unit,
    onSkip: () -> Unit,
    onExtraSet: () -> Unit,
    onExtraExercise: () -> Unit,
    onUndo: () -> Unit,
    onPain: () -> Unit,
    onDismiss: () -> Unit,
) {
    RetroDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.player_more),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MenuItem("list", stringResource(R.string.player_substitute), stringResource(R.string.player_more_substitute_desc), onClick = onSubstitute)
                RetroDivider(dashed = true)
                MenuItem("arrow_right", stringResource(R.string.player_skip), stringResource(R.string.player_more_skip_desc), onClick = onSkip)
                RetroDivider(dashed = true)
                MenuItem("plus", stringResource(R.string.player_extra_set), stringResource(R.string.player_more_extra_desc), onClick = onExtraSet)
                RetroDivider(dashed = true)
                MenuItem("plus", stringResource(R.string.player_extra_exercise), stringResource(R.string.player_more_extra_exercise_desc), onClick = onExtraExercise)
                RetroDivider(dashed = true)
                MenuItem("x", stringResource(R.string.player_undo), stringResource(R.string.player_more_undo_desc), enabled = canUndo, onClick = onUndo)
                RetroDivider(dashed = true)
                MenuItem("heart", stringResource(R.string.player_pain), stringResource(R.string.player_more_pain_desc), onClick = onPain)
            }
        },
        confirmButton = { RetroOutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Plain tappable menu row: icon, title and a short description; no frame. */
@Composable
private fun MenuItem(icon: String, title: String, description: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Retro.colors
    val ink = if (enabled) c.ink else c.disabled
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PixelIcon(icon, tint = if (enabled) c.inkSoft else c.disabled, size = 20.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = Retro.type.heading, color = ink)
            Text(description, style = Retro.type.bodySmall, color = if (enabled) c.inkSoft else c.disabled)
        }
    }
}

@Composable
private fun ExerciseHeader(
    ui: PlayerUi,
    current: PlayerExercise,
    ramp: RampUi?,
    onGoTo: (Int) -> Unit,
    onPostpone: () -> Unit,
    onWarmupDone: (Long) -> Unit,
    onWarmupSkip: (Long) -> Unit,
) {
    val c = Retro.colors
    // Extra exercises (item 16) stay out of "EX. x/y" and of the bar: they are not part of the plan.
    val main = ui.exercises.filter { !it.planned.isExtra }
    val index = main.indexOf(current)
    val total = main.size.coerceAtLeast(1)
    val extras = ui.exercises.size - main.size
    val p = current.planned
    val timed = TimedTarget.isTimed(p.reps)
    // Hero: the exercise photo, or the barbell (an hourglass for timed work), scaled down on narrow screens.
    // The rest countdown is the fixed bar on top of the screen.
    val context = LocalContext.current
    val photoId = current.item.effectiveExerciseId
    if (photoId in remember { ExercisePhotos.ids(context) }) {
        // The exercise itself, start and end of the movement, instead of the generic barbell.
        ExercisePhoto(photoId, current.item.exerciseName, Modifier.fillMaxWidth())
    } else {
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val sprite = if (timed) "hourglass" else "barbell"
            val width = pixelSprite(sprite).width
            val pixel = if (timed) 5.dp else minOf(2.dp, maxWidth / width)
            PixelSprite(sprite, Modifier.pixelFloat(amplitude = 1.dp), pixel = pixel)
        }
    }
    // With extra sets: "Série 6/7 +1" over the planned ones, then "Série extra 1/1".
    val extraSets = p.extraSets
    val setTitle = when {
        extraSets == 0 -> stringResource(R.string.player_set_of, current.logs.size + 1, current.totalSets)
        current.logs.size < p.sets -> stringResource(R.string.player_set_of_extras, current.logs.size + 1, p.sets, extraSets)
        else -> stringResource(R.string.player_extra_set_of, (current.logs.size - p.sets + 1).coerceAtMost(extraSets), extraSets)
    }
    RetroTitleStrip(
        setTitle,
        trailing = when {
            current.planned.isExtra -> stringResource(R.string.session_extra_tag)
            // Extras are out of the count but in the queue: say how many, so "6/6" with 7 in the queue adds up.
            extras > 0 -> stringResource(R.string.player_exercise_short_extras, index + 1, total, extras)
            else -> stringResource(R.string.player_exercise_short, index + 1, total)
        },
    )
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val at = ui.currentIndex ?: 0
            RetroIconButton(onClick = { onGoTo(previousOpen(ui, at)) }, enabled = previousOpen(ui, at) != at) {
                PixelIcon("arrow_left", size = 18.dp, contentDescription = stringResource(R.string.calendar_previous))
            }
            RetroLinearProgress(
                progress = { main.count { it.progress.isComplete } / total.toFloat() },
                modifier = Modifier.weight(1f),
                segments = total.coerceIn(1, 20),
            )
            RetroIconButton(onClick = { onGoTo(nextOpen(ui, at)) }, enabled = nextOpen(ui, at) != at) {
                PixelIcon("arrow_right", size = 18.dp, contentDescription = stringResource(R.string.calendar_next))
            }
        }
        Text(current.item.exerciseName, style = Retro.type.title.copy(fontSize = 22.sp, lineHeight = 26.sp), color = c.ink)
        if (current.planned.isExtra) Text(stringResource(R.string.player_extra_hint), style = Retro.type.bodySmall, color = c.inkSoft)
        if (current.substituted) {
            Text(stringResource(R.string.player_substituted, current.item.originalName), style = Retro.type.bodySmall, color = c.inkSoft)
        }
        MuscleChips(current.item.effectiveExerciseId)
        if (p.pain) {
            Text(stringResource(R.string.player_pain_marked, p.painNote.orEmpty()).trimEnd(' ', ':'), style = Retro.type.bodySmall, color = c.danger)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            WatchExecutionLink(current.item.exerciseName)
            // Equipment taken: do it later without losing what was done.
            if (ui.exercises.count { !it.progress.isComplete } > 1) {
                RetroTextButton(onClick = onPostpone) { Text(stringResource(R.string.player_postpone)) }
            }
        }
        // Remaining sets as "lives" (only while they fit on one line), the warm-up set as a flame before them.
        val flame = ramp?.takeIf { !it.skipped }
        if (current.totalSets in 1..10 || flame != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                flame?.let { WarmupFlame(it, onDone = { onWarmupDone(it.plannedExerciseId) }) }
                if (current.totalSets in 1..10) HeartMeter(current = current.totalSets - current.logs.size, max = current.totalSets, size = 18.dp)
            }
        }
        ramp?.takeIf { !it.done }?.let {
            Text(
                stringResource(R.string.warmup_set_line, formatKg(it.set.loadKg), it.set.reps),
                style = Retro.type.bodySmall,
                color = c.inkSoft,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RetroOutlinedButton(onClick = { onWarmupDone(it.plannedExerciseId) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.warmup_set_register))
                }
                RetroTextButton(onClick = { onWarmupSkip(it.plannedExerciseId) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.warmup_set_skip))
                }
            }
        }
        val target = buildList {
            val seconds = TimedTarget.seconds(p.reps)
            add(if (seconds != null) TimedTarget.format(seconds) else stringResource(R.string.player_target_reps, p.reps))
            p.loadKg?.let { add("${formatKg(it)} kg") }
            p.rpeTarget?.let { add("esforço $it") }
            add(stringResource(R.string.session_rest, p.restSeconds))
        }
        Text(stringResource(R.string.player_target, target.joinToString(DOT)), style = Retro.type.body)
        if (p.notes.isNotBlank()) Text(p.notes, style = Retro.type.bodySmall, color = c.inkSoft)
    }
}

/**
 * "Ver execução": opens a YouTube search for the exercise (the YouTube app when installed, else the browser).
 * Only an intent: the app itself needs no internet permission for it.
 */
@Composable
private fun WatchExecutionLink(exerciseName: String) {
    val context = LocalContext.current
    val c = Retro.colors
    Row(
        Modifier
            .clickable {
                val query = URLEncoder.encode("$exerciseName execução", "UTF-8")
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$query"))
                runCatching { context.startActivity(intent) }
            }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PixelIcon("play", tint = c.inkSoft, size = 14.dp)
        Text(stringResource(R.string.player_watch_execution), style = Retro.type.label, color = c.inkSoft)
    }
}

private fun previousOpen(ui: PlayerUi, from: Int): Int =
    (from - 1 downTo 0).firstOrNull { !ui.exercises[it].progress.isComplete } ?: from

private fun nextOpen(ui: PlayerUi, from: Int): Int =
    (from + 1 until ui.exercises.size).firstOrNull { !ui.exercises[it].progress.isComplete } ?: from

/**
 * The rest countdown, fixed on top of the player while the page scrolls: time, segmented bar and
 * -15 s / +15 s / skip, on one compact block.
 */
@Composable
private fun RestBar(rest: RestUi, onMinus: () -> Unit, onPlus: () -> Unit, onSkip: () -> Unit) {
    val c = Retro.colors
    Column(
        Modifier.fillMaxWidth().background(c.windowInset).padding(horizontal = 24.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HourglassSpinner(size = 24.dp, tint = c.accent2)
            Text(
                clockText("%d:%02d".format(rest.remaining / 60, rest.remaining % 60)),
                style = Retro.type.display.copy(fontSize = 30.sp, lineHeight = 36.sp),
                color = if (rest.remaining <= 3) c.accent else c.ink,
            )
            RetroLinearProgress(
                progress = { rest.remaining / rest.total.coerceAtLeast(1).toFloat() },
                modifier = Modifier.weight(1f),
                segments = 12,
                color = c.accent2,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            RetroOutlinedButton(onClick = onMinus, modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)) { Text("-15 s") }
            RetroOutlinedButton(onClick = onPlus, modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)) { Text("+15 s") }
            RetroButton(onClick = onSkip, modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)) { Text(stringResource(R.string.player_skip_rest)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetInputs(ui: PlayerUi, vm: PlayerViewModel) {
    val c = Retro.colors
    val inputs = ui.inputs
    val timer = ui.workTimer
    val bigField = Retro.type.number.copy(fontSize = 22.sp, lineHeight = 28.sp)
    if (timer != null) WorkTimerCard(timer, onStart = vm::startWork, onPause = vm::pauseWork, onReset = vm::resetWork)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        RetroTextField(
            value = inputs.reps,
            onValueChange = vm::onReps,
            label = stringResource(if (timer != null) R.string.player_time_done else R.string.player_reps_done),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = bigField,
            readOnly = timer?.running == true,
            modifier = Modifier.weight(1f),
        )
        RetroTextField(
            value = inputs.load,
            onValueChange = vm::onLoad,
            label = stringResource(if (timer != null) R.string.player_load_optional else R.string.player_load_used),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            textStyle = bigField,
            supportingText = ui.loadHint?.let { stringResource(R.string.player_last_load, formatKg(it)) },
            modifier = Modifier.weight(1f),
        )
    }
    if (timer == null && ui.current?.planned?.loadKg == null && inputs.loadValue == null) {
        Text(stringResource(R.string.player_ask_load), style = Retro.type.bodySmall, color = c.danger)
    }
    // The effort-based suggestion (T10): a discreet line; tapping it fills the load, nothing changes on its own.
    val suggestion by vm.suggestion.collectAsStateWithLifecycle()
    suggestion?.takeIf { timer == null && it.loadKg > 0.0 }?.let { s ->
        Text(
            stringResource(R.string.player_suggestion, formatKg(s.loadKg), s.rule),
            Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.player_suggestion_use)) { vm.useSuggestion() },
            style = Retro.type.bodySmall,
            color = c.inkSoft,
        )
    }
    SwitchRow(stringResource(R.string.player_failed), inputs.failed, vm::onFailed)
}

/**
 * Fixed bottom bar of the player: the record to beat, the effort of the set (10-segment bar, 0 = not logged)
 * and the button that logs the set. A just-postponed exercise shows its "Desfazer" here.
 */
@Composable
private fun LogBar(ui: PlayerUi, vm: PlayerViewModel, postponed: PostponedUi?) {
    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        postponed?.let { PostponedLine(it, onUndo = vm::undoPostpone, onDismiss = vm::dismissPostponed) }
        // Music sits in the fixed bar (it scrolled away when it was at the top of the page).
        MediaBar()
        RecordLine(ui.record)
        EffortBar(EffortScale.position(ui.inputs.rpe), onChange = { vm.onRpe(EffortScale.stored(it)) })
        RetroRewardButton(
            stringResource(R.string.player_log_set).uppercase(PT_BR),
            stringResource(R.string.game_xp_plus, GameEngine.XP_PER_SET),
            onClick = vm::logSet,
            modifier = Modifier.heightIn(min = 60.dp),
            icon = "check",
            enabled = ui.inputs.canLog(ui.current?.planned?.reps?.let(TimedTarget::isTimed) == true),
        )
    }
}

/** "RECORDE 60 kg × 8" under the inputs, so the player knows what beats it. */
@Composable
private fun RecordLine(record: RecordUi?) {
    val c = Retro.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
        PixelSprite("medal", pixel = 2.dp)
        Text(
            if (record == null) stringResource(R.string.player_record_none)
            else stringResource(R.string.player_record, recordText(record)),
            style = Retro.type.label,
            color = c.ink,
        )
    }
}

private fun recordText(r: RecordUi): String = when {
    r.timed -> TimedTarget.format(r.reps)
    r.loadKg <= 0.0 -> "${r.reps} reps"
    else -> "${formatKg(r.loadKg)} kg × ${r.reps}"
}

/**
 * "NOVO RECORDE!" pop-up in the XP window style: trophy, exercise, the new mark and the bonus.
 * Closes itself after a few seconds or with its X.
 */
@Composable
private fun NewRecordWindow(rec: NewRecordUi, onDismiss: () -> Unit) {
    val c = Retro.colors
    LaunchedEffect(rec.serial) {
        kotlinx.coroutines.delay(5000)
        onDismiss()
    }
    RetroWindow(stringResource(R.string.player_new_record), Modifier.fillMaxWidth(), onClose = onDismiss, framed = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            PixelSprite("trophy", Modifier.pixelFloat(), pixel = 3.dp)
            Column(Modifier.weight(1f)) {
                Text(rec.exercise, style = Retro.type.heading, color = c.ink)
                Text(recordText(rec.record), style = Retro.type.body, color = c.inkSoft)
            }
            Text(stringResource(R.string.game_xp_plus, GameEngine.XP_PR), style = Retro.type.button, color = c.ink)
        }
    }
}

/**
 * Effort on a 10-segment bar with "<" and ">" at the ends; a segment can also be tapped. [value] 0 reads
 * "não registrado" (only when [min] is 0). Touch targets are 48 dp.
 */
@Composable
private fun EffortBar(value: Int, onChange: (Int) -> Unit, min: Int = 0) {
    val c = Retro.colors
    val label = if (value == 0) stringResource(R.string.player_effort_none) else stringResource(R.string.player_effort_value, value)
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = false) { stateDescription = label }) {
        Text(label, style = Retro.type.label, color = if (value == 0) c.inkSoft else c.ink)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            RetroIconButton(onClick = { onChange((value - 1).coerceAtLeast(min)) }, enabled = value > min) {
                PixelIcon("arrow_left", size = 16.dp, contentDescription = stringResource(R.string.player_effort_less))
            }
            Row(Modifier.weight(1f).height(48.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                for (i in 1..EffortScale.MAX) {
                    val on = i <= value
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(onClickLabel = stringResource(R.string.player_effort_value, i)) { onChange(maxOf(i, min)) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .background(if (on) c.reward else c.windowInset)
                                .border(1.dp, if (on) c.ink else c.inkFaint),
                        )
                    }
                }
            }
            RetroIconButton(onClick = { onChange((value + 1).coerceAtMost(EffortScale.MAX)) }, enabled = value < EffortScale.MAX) {
                PixelIcon("arrow_right", size = 16.dp, contentDescription = stringResource(R.string.player_effort_more))
            }
        }
    }
}

/** "Supino adiado · Desfazer", for a few seconds after postponing. */
@Composable
private fun PostponedLine(p: PostponedUi, onUndo: () -> Unit, onDismiss: () -> Unit) {
    val c = Retro.colors
    LaunchedEffect(p) {
        kotlinx.coroutines.delay(6000)
        onDismiss()
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.player_postponed, p.exerciseName), Modifier.weight(1f), style = Retro.type.bodySmall, color = c.inkSoft, maxLines = 2)
        RetroTextButton(onClick = onUndo) { Text(stringResource(R.string.player_undo_short)) }
    }
}

/**
 * Stopwatch for timed exercises: big count-up with the target beside it, block progress toward the
 * target, and start/pause + reset. Past the target it keeps counting and switches to the accent.
 */
@Composable
private fun WorkTimerCard(timer: WorkTimerUi, onStart: () -> Unit, onPause: () -> Unit, onReset: () -> Unit) {
    val c = Retro.colors
    RetroWindow(stringResource(R.string.player_timer_window), Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            if (timer.running && !timer.reached) HourglassSpinner(size = 36.dp, tint = c.inkSoft)
            Text(
                clockText(TimedTarget.format(timer.elapsed)),
                Modifier.padding(start = 16.dp),
                style = Retro.type.display.copy(fontSize = 52.sp, lineHeight = 58.sp),
                color = if (timer.reached) c.accent else c.ink,
            )
        }
        Text(
            if (timer.reached) stringResource(R.string.player_timer_reached)
            else stringResource(R.string.player_timer_target, TimedTarget.format(timer.target)),
            Modifier.fillMaxWidth(),
            style = Retro.type.body,
            color = if (timer.reached) c.accent else c.inkSoft,
            textAlign = TextAlign.Center,
        )
        RetroLinearProgress(progress = { timer.elapsed / timer.target.toFloat() }, segments = 20, color = c.inkSoft)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            RetroButton(onClick = if (timer.running) onPause else onStart, modifier = Modifier.weight(2f).heightIn(min = 56.dp)) {
                PixelIcon(if (timer.running) "pause" else "play", size = 18.dp)
                Text(
                    stringResource(
                        when {
                            timer.running -> R.string.player_timer_pause
                            timer.elapsed > 0 -> R.string.player_timer_resume
                            else -> R.string.player_timer_start
                        },
                    ),
                )
            }
            RetroOutlinedButton(onClick = onReset, enabled = timer.elapsed > 0 || timer.running, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                Text(stringResource(R.string.player_timer_reset))
            }
        }
    }
}

@Composable
private fun LoggedSets(current: PlayerExercise, onEdit: (SetLogEntity) -> Unit) {
    if (current.logs.isEmpty()) return
    // A window, so the title and its rows always show together. Tapping a set opens "Corrigir série".
    RetroWindow(stringResource(R.string.player_logged), Modifier.fillMaxWidth()) {
        HelpText(stringResource(R.string.player_logged_hint))
        current.logs.forEach { log ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onEdit(log) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PixelIcon(if (log.failed) "x" else "check", tint = if (log.failed) Retro.colors.danger else Retro.colors.success, size = 16.dp)
                Text(setLine(log, current.planned.reps), style = Retro.type.body)
            }
        }
    }
}

/**
 * At the end of the page: which exercise comes after this one (tap to go to it), or that this is the last one.
 * "After" is the next unfinished exercise in the plan order, wrapping around to ones left behind.
 */
@Composable
private fun NextExercise(ui: PlayerUi, onGoTo: (Int) -> Unit) {
    val c = Retro.colors
    val index = ui.currentIndex ?: return
    val open = ui.exercises.indices.filter { it != index && !ui.exercises[it].progress.isComplete }
    val next = open.firstOrNull { it > index } ?: open.firstOrNull()
    RetroDivider(dashed = true)
    if (next == null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PixelIcon("flame", tint = c.inkSoft, size = 16.dp)
            Text(stringResource(R.string.player_last_exercise), style = Retro.type.body, color = c.inkSoft)
        }
        return
    }
    val ex = ui.exercises[next]
    val p = ex.planned
    val target = buildList {
        add("${ex.totalSets - ex.logs.size} × " + (TimedTarget.seconds(p.reps)?.let { TimedTarget.format(it) } ?: p.reps))
        p.loadKg?.let { add("${formatKg(it)} kg") }
    }.joinToString(DOT)
    Row(
        Modifier.fillMaxWidth().clickable { onGoTo(next) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PixelIcon("arrow_right", tint = c.inkSoft, size = 16.dp)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.player_next_exercise), style = Retro.type.label, color = c.inkSoft)
            Text(
                if (ex.planned.isExtra) "${ex.item.exerciseName}$EXTRA_DOT${stringResource(R.string.session_extra_tag)}" else ex.item.exerciseName,
                style = Retro.type.heading,
                color = c.ink,
            )
            Text(target, style = Retro.type.bodySmall, color = c.inkSoft)
        }
    }
}

/** "+N XP" reward box shown on the finish screens. */
@Composable
fun XpReward(xp: Int) {
    val c = Retro.colors
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        PixelIcon("coin", Modifier.pixelFloat(), tint = c.gold, size = 32.dp)
        CountUpText(
            target = xp,
            modifier = Modifier.padding(start = 12.dp),
            style = Retro.type.number.copy(fontSize = 26.sp, lineHeight = 32.sp),
            color = c.ink,
            durationMs = 1200,
            format = { "+$it XP" },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FinishPanel(
    alreadyDone: Boolean,
    summary: WorkoutSummary,
    setsLogged: Int,
    onFinish: (Int, String) -> Unit,
    onExtraSet: () -> Unit,
    onExtraExercise: () -> Unit,
    onUndo: () -> Unit,
) {
    val c = Retro.colors
    // The effort starts at the mean of the sets that had one (7 when none did); it can still be changed.
    val suggested = WorkoutSummaries.suggestedRpe(summary.avgRpe)
    var rpe by rememberSaveable(suggested) { mutableIntStateOf(suggested ?: 7) }
    var note by rememberSaveable { mutableStateOf("") }
    RetroWindow(stringResource(R.string.player_finish_window), Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            PixelIcon("trophy", Modifier.pixelFloat(amplitude = 3.dp), tint = c.gold, size = 56.dp)
        }
        Text(stringResource(R.string.player_all_done), Modifier.fillMaxWidth(), style = Retro.type.title, textAlign = TextAlign.Center)
        if (!alreadyDone) {
            XpReward(GameEngine.XP_SESSION + setsLogged * GameEngine.XP_PER_SET)
            Text(stringResource(R.string.player_xp_hint), Modifier.fillMaxWidth(), style = Retro.type.bodySmall, color = c.inkSoft, textAlign = TextAlign.Center)
        }
    }
    if (alreadyDone) InfoCard(stringResource(R.string.player_already_done))
    WorkoutSummaryWindow(summary)
    Text(stringResource(R.string.player_overall_rpe), style = Retro.type.heading)
    summary.avgRpe?.let {
        Text(stringResource(R.string.player_effort_avg, String.format(PT_BR, "%.1f", it)), style = Retro.type.bodySmall, color = c.inkSoft)
    }
    EffortBar(rpe, onChange = { rpe = it }, min = 1)
    LabeledTextField(stringResource(R.string.player_note), note, { note = it }, singleLine = false)
    RetroButton(onClick = { onFinish(rpe, note) }, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
        PixelIcon("floppy", size = 18.dp)
        Text(stringResource(R.string.player_finish))
    }
    // Both buttons take the height of the taller one.
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        RetroOutlinedButton(onClick = onExtraSet, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(stringResource(R.string.player_extra_set)) }
        RetroOutlinedButton(onClick = onUndo, modifier = Modifier.weight(1f).fillMaxHeight()) { Text(stringResource(R.string.player_undo)) }
    }
    RetroOutlinedButton(onClick = onExtraExercise, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.player_extra_exercise)) }
}

private fun workoutSummary(exercises: List<PlayerExercise>, records: List<String>, previousVolumeKg: Double?): WorkoutSummary {
    val sets = exercises.flatMap { ex ->
        val timed = TimedTarget.isTimed(ex.planned.reps)
        ex.logs.map { SummarySet(ex.item.exerciseName, it.repsDone, it.loadKg, it.failed, it.rpe, it.timestamp, timed) }
    }
    val items = exercises.map { SummaryExercise(it.totalSets, it.logs.size, it.skipped, it.substituted) }
    return WorkoutSummaries.build(sets, items, records, previousVolumeKg)
}

/** The recap of the workout: time, sets, volume, exercises, best set, mean effort and records beaten. */
@Composable
private fun WorkoutSummaryWindow(s: WorkoutSummary) {
    val c = Retro.colors
    @Composable
    fun line(label: String, value: String) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.padding(end = 12.dp), style = Retro.type.label, color = c.inkSoft)
            Text(value, style = Retro.type.body, color = c.ink, textAlign = TextAlign.End)
        }
    }
    RetroWindow(stringResource(R.string.summary_window), Modifier.fillMaxWidth()) {
        if (s.durationMinutes > 0) line(stringResource(R.string.summary_duration), stringResource(R.string.summary_minutes, s.durationMinutes))
        line(stringResource(R.string.summary_sets), "${s.setsDone}/${s.setsPlanned}")
        if (s.volumeKg > 0) {
            val volume = if (s.volumeKg >= 1000) String.format(PT_BR, "%.1f t", s.volumeKg / 1000) else "${formatKg(s.volumeKg)} kg"
            line(
                stringResource(R.string.summary_volume),
                s.volumeChangePercent?.let { stringResource(R.string.summary_volume_vs_last, volume, if (it > 0) "+$it" else "$it") } ?: volume,
            )
        }
        line(stringResource(R.string.summary_exercises), stringResource(R.string.summary_exercises_line, s.exercisesDone, s.exercisesSkipped, s.exercisesSubstituted))
        s.bestSet?.let { line(stringResource(R.string.summary_best), "${it.exercise}: ${formatKg(it.loadKg)} kg × ${it.reps}") }
        s.avgRpe?.let { line(stringResource(R.string.summary_effort), String.format(PT_BR, "%.1f", it)) }
        if (s.records.isNotEmpty()) {
            RetroDivider(dashed = true)
            Text(stringResource(R.string.summary_records), style = Retro.type.label, color = c.inkSoft)
            s.records.forEach { name ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PixelIcon("medal", tint = c.gold, size = 16.dp)
                    Text(name, style = Retro.type.body, color = c.ink)
                }
            }
        }
    }
}

@Composable
private fun ReasonDialog(title: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var reason by remember { mutableStateOf("") }
    RetroDialog(
        onDismissRequest = onDismiss,
        title = title,
        icon = RetroIconKind.QUESTION,
        text = { LabeledTextField(stringResource(R.string.session_skip_reason), reason, { reason = it }) },
        confirmButton = { RetroButton(onClick = { onConfirm(reason) }) { Text(stringResource(R.string.action_confirm)) } },
        dismissButton = { RetroOutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun SubstituteDialog(
    exercises: List<ExerciseEntity>,
    hasLogs: Boolean,
    prescriptionFor: suspend (String) -> Prescription?,
    onConfirm: (String, String, Prescription, String) -> Unit,
    onDismiss: () -> Unit,
    /** Stand-ins offered first (the plan's alternatives or the catalog's, T13), and the reason already chosen. */
    suggested: List<ExerciseEntity> = emptyList(),
    initialReason: String = "",
    /** The same picker adds an extra exercise (item 16): its own title and no reason. */
    title: String = stringResource(R.string.player_substitute_title),
    withReason: Boolean = true,
) {
    val c = Retro.colors
    var query by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf(initialReason) }
    var selected by remember { mutableStateOf<ExerciseEntity?>(null) }
    var prescription by remember { mutableStateOf<Prescription?>(null) }
    var reps by remember { mutableStateOf("") }
    LaunchedEffect(selected?.id) {
        prescription = null
        val id = selected?.id ?: return@LaunchedEffect
        val p = prescriptionFor(id)
        prescription = p
        reps = p?.reps.orEmpty()
    }
    val filtered = remember(query, exercises, suggested) {
        val q = ExerciseCatalog.normalize(query)
        val ids = suggested.map { it.id }.toSet()
        fun matches(e: ExerciseEntity) = q.isEmpty() || ExerciseCatalog.normalize(e.canonicalName).contains(q)
        suggested.filter(::matches) + exercises.filter { it.id !in ids && matches(it) }
    }
    RetroDialog(
        onDismissRequest = onDismiss,
        title = title,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasLogs) Text(stringResource(R.string.player_substitute_has_sets), style = Retro.type.bodySmall, color = c.danger)
                if (withReason) LabeledTextField(stringResource(R.string.session_skip_reason), reason, { reason = it })
                LabeledTextField(stringResource(R.string.import_map_search), query, { query = it })
                if (filtered.any { it in suggested }) Text(stringResource(R.string.player_substitute_suggested), style = Retro.type.label, color = c.inkSoft)
                LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    items(filtered, key = { it.id }) { exercise ->
                        val isSelected = exercise == selected
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .background(if (isSelected) c.accent2 else c.window)
                                .clickable { selected = exercise }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                        ) {
                            Text(
                                exercise.canonicalName,
                                Modifier.widthIn(max = 600.dp),
                                style = Retro.type.body,
                                color = if (isSelected) c.onAccent2 else c.ink,
                            )
                        }
                    }
                }
                prescription?.let { p ->
                    // The new exercise's own prescription; with nothing known, the reps are asked here.
                    val known = p.reps
                    if (known == null) {
                        LabeledTextField(stringResource(R.string.player_substitute_ask_reps), reps, { reps = it.take(8) })
                    } else {
                        val target = TimedTarget.seconds(known)?.let(TimedTarget::format) ?: stringResource(R.string.player_target_reps, known)
                        val load = p.loadKg?.let { "$DOT${formatKg(it)} kg" }.orEmpty()
                        Text(stringResource(R.string.player_substitute_plan, p.sets, target + load, p.restSeconds), style = Retro.type.bodySmall, color = c.inkSoft)
                    }
                }
            }
        },
        confirmButton = {
            val p = prescription
            RetroButton(
                onClick = { val e = selected; if (e != null && p != null) onConfirm(e.id, reason, p, reps.trim()) },
                enabled = selected != null && p != null && (Progression.minReps(reps) != null || TimedTarget.isTimed(reps)),
            ) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = { RetroTextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** The general warm-up before the first exercise: type, minutes, note and a simple stopwatch. */
@Composable
private fun WarmupCard(w: WarmupUi, onStart: () -> Unit, onPause: () -> Unit, onClose: () -> Unit) {
    val c = Retro.colors
    val type = stringResource(
        when (w.type) {
            "bike" -> R.string.warmup_type_bike
            "treadmill" -> R.string.warmup_type_treadmill
            "mobility" -> R.string.warmup_type_mobility
            else -> R.string.warmup_type_other
        },
    )
    RetroWindow(stringResource(R.string.warmup_window), Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.warmup_line, type, w.minutes), style = Retro.type.heading, color = c.ink)
        w.note?.let { Text(it, style = Retro.type.bodySmall, color = c.inkSoft) }
        Text("${TimedTarget.format(w.elapsed)} / ${TimedTarget.format(w.minutes * 60)}", style = Retro.type.number, color = c.ink)
        RetroLinearProgress(progress = { (w.elapsed / (w.minutes * 60f)).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            RetroButton(onClick = if (w.running) onPause else onStart, modifier = Modifier.weight(1f)) {
                PixelIcon(if (w.running) "pause" else "play", size = 16.dp)
                Text(stringResource(if (w.running) R.string.warmup_pause else R.string.warmup_start))
            }
            RetroOutlinedButton(onClick = onClose, modifier = Modifier.weight(1f)) {
                Text(stringResource(if (w.elapsed > 0) R.string.warmup_done else R.string.warmup_skip))
            }
        }
    }
}

/** The warm-up set as a flame: lit while pending (tap when done), faded after. Never logged as work, no XP. */
@Composable
private fun WarmupFlame(ramp: RampUi, onDone: () -> Unit) {
    val c = Retro.colors
    val label = stringResource(R.string.warmup_flame_desc, formatKg(ramp.set.loadKg), ramp.set.reps)
    Box(
        Modifier
            .size(28.dp)
            .clickable(enabled = !ramp.done, onClick = onDone),
        contentAlignment = Alignment.Center,
    ) {
        PixelIcon(
            "flame",
            if (ramp.done) Modifier else Modifier.pixelFloat(amplitude = 1.dp),
            tint = if (ramp.done) c.inkFaint else c.gold,
            size = 20.dp,
            contentDescription = label,
        )
    }
}

fun formatKg(v: Double): String = if (v == v.toLong().toDouble()) v.toLong().toString() else "%.1f".format(java.util.Locale.ROOT, v)

/**
 * The workout queue, in the order the exercises will be done: drag the handle to reorder, "Fazer agora" on any
 * open exercise, "Adiar" on the current one. Only this workout changes; the plan keeps its order.
 */
@Composable
private fun QueueWindow(ui: PlayerUi, onDoNow: (Int) -> Unit, onPostpone: (Int) -> Unit, onMove: (Int, Int) -> Unit) {
    val c = Retro.colors
    if (ui.exercises.size < 2) return
    var dragging by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableStateMapOf<Int, Int>() }
    RetroWindow(stringResource(R.string.player_queue_window), Modifier.fillMaxWidth()) {
        HelpText(stringResource(R.string.player_queue_help))
        ui.exercises.forEachIndexed { i, ex ->
            if (i > 0) RetroDivider(dashed = true)
            val done = ex.progress.isComplete
            Row(
                Modifier
                    .fillMaxWidth()
                    .onSizeChanged { heights[i] = it.height }
                    .zIndex(if (dragging == i) 1f else 0f)
                    .graphicsLayer { translationY = if (dragging == i) dragOffset else 0f }
                    .background(if (dragging == i) c.windowInset else Color.Transparent),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .size(48.dp)
                        .pointerInput(i, ui.exercises.size) {
                            detectDragGestures(
                                onDragStart = { dragging = i; dragOffset = 0f },
                                onDrag = { change, amount -> change.consume(); dragOffset += amount.y },
                                onDragEnd = {
                                    val h = (heights[i] ?: 1).coerceAtLeast(1)
                                    val to = (i + (dragOffset / h).roundToInt()).coerceIn(0, ui.exercises.size - 1)
                                    dragging = null
                                    dragOffset = 0f
                                    onMove(i, to)
                                },
                                onDragCancel = { dragging = null; dragOffset = 0f },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    PixelIcon("list", tint = c.inkSoft, size = 18.dp, contentDescription = stringResource(R.string.player_queue_drag))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (ex.planned.isExtra) "${ex.item.exerciseName}$EXTRA_DOT${stringResource(R.string.session_extra_tag)}" else ex.item.exerciseName,
                        style = Retro.type.body,
                        // inkSoft, not inkFaint: only ink and inkSoft are contrast-checked for reading text.
                        color = if (done) c.inkSoft else c.ink,
                    )
                    val status = buildList {
                        val extra = ex.planned.extraSets
                        add(
                            if (extra > 0) stringResource(R.string.player_queue_sets_extras, minOf(ex.logs.size, ex.planned.sets), ex.planned.sets, extra)
                            else pluralStringResource(R.plurals.player_queue_sets, ex.totalSets, ex.logs.size, ex.totalSets),
                        )
                        if (ex.skipped) add(stringResource(R.string.player_queue_skipped))
                        // Only while it is still waiting: not once done, nor while it is the one being done.
                        if (ex.planned.postponeCount > 0 && !done && i != ui.currentIndex) add(stringResource(R.string.player_queue_postponed))
                    }.joinToString(DOT)
                    Text(status, style = Retro.type.bodySmall, color = c.inkSoft)
                }
                when {
                    done -> PixelIcon(if (ex.skipped) "x" else "check", tint = if (ex.skipped) c.inkFaint else c.success, size = 16.dp)
                    i == ui.currentIndex -> RetroTextButton(onClick = { onPostpone(i) }) { Text(stringResource(R.string.player_postpone)) }
                    else -> RetroTextButton(onClick = { onDoNow(i) }) { Text(stringResource(R.string.player_do_now)) }
                }
            }
        }
    }
}

/** "Adiar exercício": optional reason, with "equipamento ocupado" one tap away. */
@Composable
private fun PostponeDialog(
    exerciseName: String,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit,
    /** Equipment busy: swap instead of postponing (T13); null when it is not the current exercise. */
    standIns: List<ExerciseEntity> = emptyList(),
    onSubstitute: (() -> Unit)? = null,
) {
    val busy = stringResource(R.string.player_postpone_busy)
    var reason by remember { mutableStateOf(busy) }
    RetroDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.player_postpone_title),
        icon = RetroIconKind.QUESTION,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.player_postpone_text, exerciseName), style = Retro.type.body)
                RetroFilterChip(selected = reason == busy, onClick = { reason = if (reason == busy) "" else busy }, label = { Text(busy) })
                LabeledTextField(stringResource(R.string.player_postpone_reason), reason, { reason = it })
                if (reason == busy && onSubstitute != null) {
                    Text(stringResource(R.string.player_standins_title), style = Retro.type.label, color = Retro.colors.ink)
                    if (standIns.isEmpty()) HelpText(stringResource(R.string.player_standins_none))
                    else Text(standIns.joinToString(DOT) { it.canonicalName }, style = Retro.type.bodySmall, color = Retro.colors.inkSoft)
                    RetroOutlinedButton(onClick = onSubstitute, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.player_standins_swap)) }
                }
            }
        },
        confirmButton = { RetroButton(onClick = { onConfirm(reason.trim().ifEmpty { null }) }) { Text(stringResource(R.string.player_postpone)) } },
        dismissButton = { RetroOutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** "Senti dor": yes or no and a short note; it goes to the block summary and the next block's prompt. */
@Composable
private fun PainDialog(initialNote: String, onConfirm: (Boolean, String) -> Unit, onDismiss: () -> Unit) {
    // Opened from "Senti dor": yes by default; unmarking is one tap.
    var pain by remember { mutableStateOf(true) }
    var note by remember { mutableStateOf(initialNote) }
    RetroDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.player_pain),
        icon = RetroIconKind.WARNING,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SwitchRow(stringResource(R.string.player_pain_switch), pain) { pain = it }
                LabeledTextField(stringResource(R.string.player_pain_note), note, { note = it })
                Text(stringResource(R.string.player_pain_help), style = Retro.type.bodySmall, color = Retro.colors.inkSoft)
            }
        },
        confirmButton = { RetroButton(onClick = { onConfirm(pain, note) }) { Text(stringResource(R.string.action_confirm)) } },
        dismissButton = { RetroOutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
