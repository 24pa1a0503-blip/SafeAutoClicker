package com.safeautoclicker.app.overlay

import android.app.AlertDialog
import android.content.Context
import android.os.Build
import android.text.InputType
import android.view.ContextThemeWrapper
import android.view.View
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.safeautoclicker.app.model.ActionType
import com.safeautoclicker.app.model.ClickMode
import com.safeautoclicker.app.model.ClickProfile
import com.safeautoclicker.app.model.ClickStep
import com.safeautoclicker.app.model.MAX_DURATION_MS
import com.safeautoclicker.app.model.MIN_HOLD_MS
import com.safeautoclicker.app.model.MIN_INTERVAL_MS
import com.safeautoclicker.app.model.MIN_SWIPE_MS
import com.safeautoclicker.app.model.StopCondition

object OverlayDialogs {

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun themedContext(context: Context): Context =
        ContextThemeWrapper(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)

    fun showStepEditor(
        context: Context,
        stepIndex: Int,
        step: ClickStep,
        canDelete: Boolean,
        onSave: () -> Unit,
        onDelete: () -> Unit
    ) {
        val ctx = themedContext(context)
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(ctx, 20)
            setPadding(pad, dp(ctx, 12), pad, dp(ctx, 8))
        }

        val delayInput = addLabeledNumberField(
            ctx,
            container,
            "Delay after step (ms, min $MIN_INTERVAL_MS)",
            step.delayAfterMs.toString()
        )

        val durationLabel = if (step.type == ActionType.TAP) {
            "Tap hold duration (ms, $MIN_HOLD_MS–$MAX_DURATION_MS)"
        } else {
            "Swipe duration (ms, $MIN_SWIPE_MS–$MAX_DURATION_MS)"
        }
        val durationInput = addLabeledNumberField(
            ctx,
            container,
            durationLabel,
            step.durationMs.toString()
        )

        val xInput = addLabeledNumberField(ctx, container, "Start X (px)", step.x.toInt().toString())
        val yInput = addLabeledNumberField(ctx, container, "Start Y (px)", step.y.toInt().toString())

        val endXInput: EditText?
        val endYInput: EditText?
        if (step.type == ActionType.SWIPE) {
            endXInput = addLabeledNumberField(ctx, container, "End X (px)", step.endX.toInt().toString())
            endYInput = addLabeledNumberField(ctx, container, "End Y (px)", step.endY.toInt().toString())
        } else {
            endXInput = null
            endYInput = null
        }

        val title = if (step.type == ActionType.TAP) {
            "Edit Tap #${stepIndex + 1}"
        } else {
            "Edit Swipe #${stepIndex + 1}"
        }

        val scroll = ScrollView(ctx).apply { addView(container) }
        val builder = AlertDialog.Builder(ctx)
            .setTitle(title)
            .setView(scroll)
            .setPositiveButton("Save") { _, _ ->
                val delay = delayInput.text.toString().toLongOrNull() ?: step.delayAfterMs
                val minDur = if (step.type == ActionType.TAP) MIN_HOLD_MS else MIN_SWIPE_MS
                val dur = durationInput.text.toString().toLongOrNull() ?: step.durationMs
                step.delayAfterMs = delay.coerceAtLeast(MIN_INTERVAL_MS)
                step.durationMs = dur.coerceIn(minDur, MAX_DURATION_MS)
                step.x = (xInput.text.toString().toFloatOrNull() ?: step.x).coerceAtLeast(1f)
                step.y = (yInput.text.toString().toFloatOrNull() ?: step.y).coerceAtLeast(1f)
                if (endXInput != null && endYInput != null) {
                    step.endX = (endXInput.text.toString().toFloatOrNull() ?: step.endX).coerceAtLeast(1f)
                    step.endY = (endYInput.text.toString().toFloatOrNull() ?: step.endY).coerceAtLeast(1f)
                }
                onSave()
            }
            .setNegativeButton("Cancel", null)

        if (canDelete) {
            builder.setNeutralButton("Delete") { _, _ -> onDelete() }
        }

        builder.create().apply {
            window?.setType(overlayWindowType())
            show()
        }
    }

    fun showRunSettings(
        context: Context,
        profile: ClickProfile,
        onApply: () -> Unit,
        onSaveProfile: (name: String) -> Unit
    ) {
        val ctx = themedContext(context)
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(ctx, 20)
            setPadding(pad, dp(ctx, 12), pad, dp(ctx, 8))
        }

        val nameInput = addLabeledTextField(ctx, container, "Profile name", profile.name)

        val intervalInput: EditText? = if (profile.mode == ClickMode.SINGLE && profile.steps.isNotEmpty()) {
            addLabeledNumberField(
                ctx,
                container,
                "Click interval (ms, min $MIN_INTERVAL_MS)",
                profile.steps.first().delayAfterMs.toString()
            )
        } else {
            null
        }

        val holdInput: EditText? = if (profile.mode == ClickMode.SINGLE && profile.steps.isNotEmpty()) {
            addLabeledNumberField(
                ctx,
                container,
                "Tap hold duration (ms, $MIN_HOLD_MS–$MAX_DURATION_MS)",
                profile.steps.first().durationMs.toString()
            )
        } else {
            null
        }

        container.addView(TextView(ctx).apply {
            text = "Stop Condition"
            setPadding(0, dp(ctx, 10), 0, dp(ctx, 4))
        })

        val stopOptions = listOf("Run indefinitely", "Stop after N cycles", "Stop after N seconds")
        val spinner = Spinner(ctx).apply {
            adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, stopOptions)
            setSelection(
                when (profile.stopCondition) {
                    StopCondition.INFINITE -> 0
                    StopCondition.REPEAT_COUNT -> 1
                    StopCondition.DURATION_SECONDS -> 2
                }
            )
        }
        container.addView(spinner)

        val valueInput = addLabeledNumberField(
            ctx,
            container,
            "Cycles (if repeat) / Seconds (if timer)",
            when (profile.stopCondition) {
                StopCondition.REPEAT_COUNT -> profile.repeatCount.toString()
                StopCondition.DURATION_SECONDS -> profile.runDurationSeconds.toString()
                StopCondition.INFINITE -> profile.repeatCount.toString()
            }
        )

        val scroll = ScrollView(ctx).apply { addView(container) }
        val dialog = AlertDialog.Builder(ctx)
            .setTitle(
                if (profile.mode == ClickMode.SINGLE) "Single Target Settings"
                else "Sequence Settings"
            )
            .setView(scroll)
            .setPositiveButton("Apply") { _, _ ->
                applyFields(profile, nameInput, intervalInput, holdInput, spinner, valueInput)
                onApply()
            }
            .setNeutralButton("Save Profile") { _, _ ->
                applyFields(profile, nameInput, intervalInput, holdInput, spinner, valueInput)
                val finalName = profile.name.ifBlank { "Saved Profile" }
                profile.name = finalName
                onSaveProfile(finalName)
                Toast.makeText(context, "Saved \"$finalName\"", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .create()

        dialog.window?.setType(overlayWindowType())
        dialog.show()
    }

    private fun applyFields(
        profile: ClickProfile,
        nameInput: EditText,
        intervalInput: EditText?,
        holdInput: EditText?,
        spinner: Spinner,
        valueInput: EditText
    ) {
        val enteredName = nameInput.text.toString().trim()
        if (enteredName.isNotEmpty()) profile.name = enteredName

        if (intervalInput != null && profile.steps.isNotEmpty()) {
            val v = intervalInput.text.toString().toLongOrNull() ?: profile.steps.first().delayAfterMs
            profile.steps.first().delayAfterMs = v.coerceAtLeast(MIN_INTERVAL_MS)
        }
        if (holdInput != null && profile.steps.isNotEmpty()) {
            val v = holdInput.text.toString().toLongOrNull() ?: profile.steps.first().durationMs
            profile.steps.first().durationMs = v.coerceIn(MIN_HOLD_MS, MAX_DURATION_MS)
        }

        val num = valueInput.text.toString().toIntOrNull()?.coerceAtLeast(1) ?: 10
        when (spinner.selectedItemPosition) {
            1 -> {
                profile.stopCondition = StopCondition.REPEAT_COUNT
                profile.repeatCount = num
            }
            2 -> {
                profile.stopCondition = StopCondition.DURATION_SECONDS
                profile.runDurationSeconds = num
            }
            else -> {
                profile.stopCondition = StopCondition.INFINITE
            }
        }
    }

    private fun addLabeledNumberField(
        context: Context,
        parent: LinearLayout,
        label: String,
        initialValue: String
    ): EditText {
        parent.addView(TextView(context).apply {
            text = label
            setPadding(0, dp(context, 8), 0, dp(context, 2))
        })
        return EditText(context).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(initialValue)
            selectAll()
            parent.addView(this)
        }
    }

    private fun addLabeledTextField(
        context: Context,
        parent: LinearLayout,
        label: String,
        initialValue: String
    ): EditText {
        parent.addView(TextView(context).apply {
            text = label
            setPadding(0, dp(context, 6), 0, dp(context, 2))
        })
        return EditText(context).apply {
            inputType = InputType.TYPE_CLASS_TEXT
            setText(initialValue)
            parent.addView(this)
        }
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
