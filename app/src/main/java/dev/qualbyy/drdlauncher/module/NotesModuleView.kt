package dev.qualbyy.drdlauncher.module

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import dev.qualbyy.drdlauncher.data.AppearanceConfig
import dev.qualbyy.drdlauncher.data.LauncherStore
import dev.qualbyy.drdlauncher.data.NoteEntry
import dev.qualbyy.drdlauncher.data.NotesStore
import dev.qualbyy.drdlauncher.data.WidgetItem
import dev.qualbyy.drdlauncher.data.WidgetKind
import dev.qualbyy.drdlauncher.data.WidgetPlacement
import dev.qualbyy.drdlauncher.ui.Ds
import dev.qualbyy.drdlauncher.ui.FontManager
import dev.qualbyy.drdlauncher.ui.Haptics
import dev.qualbyy.drdlauncher.ui.L10n
import dev.qualbyy.drdlauncher.ui.MetroNotice
import dev.qualbyy.drdlauncher.ui.ResolvedPalette
import dev.qualbyy.drdlauncher.ui.SheetSurface
import dev.qualbyy.drdlauncher.ui.attachSpringPress
import dev.qualbyy.drdlauncher.ui.attachTextPress
import java.text.SimpleDateFormat
import java.util.Date

/**
 * Fullscreen Typographic Notes / Scratchpad module stored in `filesDir/notes.json`.
 * Supports instant capture, full Metro editor, pinning to Home as NOTE widget, and sending to AI.
 */
object NotesModuleView {

    private fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    fun build(
        context: Context,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette,
        store: LauncherStore,
        notesStore: NotesStore,
        sheet: SheetSurface?,
        safeTopPx: Int,
        safeBottomPx: Int,
        onAskAi: (String) -> Unit,
        onPinNoteWidget: (title: String, body: String) -> Unit,
        onLongPress: (View) -> Boolean
    ): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(if (palette.isLightBackdrop) 0xCCFAF9F6.toInt() else 0xBD09090C.toInt())
            if (isPreview) setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
            else setPadding(dp(context, 24), safeTopPx + dp(context, 14), dp(context, 24), safeBottomPx + dp(context, 16))
        }

        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topBar.addView(TextView(context).apply {
            text = L10n.kindLabel(WidgetKind.NOTES_HUB).uppercase(L10n.locale())
            Ds.applyKicker(this, appearance, palette.inkMuted)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        val newBtn = TextView(context).apply {
            text = L10n.notesAdd
            Ds.applyLabel(this, appearance, palette.inkPrimary)
            minimumHeight = dp(context, 42)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 10), 0, 0, 0)
            if (!isPreview) attachSpringPress(0.92f)
        }
        topBar.addView(newBtn)
        root.addView(topBar)

        root.addView(TextView(context).apply {
            text = L10n.kindLabel(WidgetKind.NOTES_HUB)
            Ds.applyPageTitle(this, appearance, palette.inkPrimary)
            textSize = if (isPreview) 22f else 32f
            setPadding(0, 0, 0, dp(context, 10))
        })

        // Quick-capture bar
        val quickRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(context, 10))
        }
        val quickInput = EditText(context).apply {
            hint = L10n.notesNewHint
            Ds.applyBody(this, appearance, palette.inkPrimary, 14.5f)
            setHintTextColor(palette.inkMuted)
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            defaultFocusHighlightEnabled = false
            maxLines = 2
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
            privateImeOptions = "nm"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val quickAddBtn = TextView(context).apply {
            text = "+"
            Ds.applyTitle(this, appearance, Ds.contrastInkFor(palette.accent), 18f)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(palette.accent)
            }
            layoutParams = LinearLayout.LayoutParams(dp(context, 40), dp(context, 40)).apply {
                marginStart = dp(context, 8)
            }
            if (!isPreview) attachSpringPress(0.88f)
        }
        quickRow.addView(quickInput)
        quickRow.addView(quickAddBtn)
        root.addView(quickRow)

        root.addView(View(context).apply {
            setBackgroundColor(palette.hairlineStrong)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply {
                bottomMargin = dp(context, 6)
            }
        })

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val listBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(listBox)
        root.addView(scroll)

        lateinit var renderNotes: () -> Unit

        fun openNoteEditor(existing: NoteEntry?) {
            val s = sheet ?: return
            val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val titleInput = s.metroInput(
                "заголовок",
                existing?.title ?: "",
                palette,
                appearance
            )
            val textInput = s.metroInput(
                L10n.notesNewHint,
                existing?.body ?: "",
                palette,
                appearance,
                multiline = true
            ).apply {
                minLines = 5
                gravity = Gravity.TOP or Gravity.START
            }
            body.addView(titleInput)
            body.addView(textInput)

            if (existing != null) {
                body.addView(
                    s.metroRow(palette, appearance, L10n.notesAskAi, "отправить текст заметки в AI-экран") {
                        val txt = listOf(titleInput.text.toString(), textInput.text.toString())
                            .filter { it.isNotBlank() }.joinToString("\n")
                        if (txt.isNotBlank()) {
                            s.dismiss()
                            onAskAi(txt)
                        }
                    }
                )
                body.addView(
                    s.metroRow(palette, appearance, L10n.notesPinHome, "показать на главном или доске виджетов") {
                        val t = titleInput.text.toString().trim().ifBlank { "Заметка" }
                        val b = textInput.text.toString().trim().ifBlank { t }
                        s.dismiss()
                        onPinNoteWidget(t, b)
                    }
                )
                body.addView(
                    s.metroRow(palette, appearance, "копировать текст", null) {
                        val txt = listOf(titleInput.text.toString(), textInput.text.toString())
                            .filter { it.isNotBlank() }.joinToString("\n")
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("Apertura Note", txt))
                        MetroNotice.show(L10n.copied)
                    }
                )
            }

            val actions = buildList<Pair<String, () -> Unit>> {
                if (existing != null) {
                    add(L10n.delete to {
                        notesStore.delete(existing.id)
                        s.dismiss()
                        renderNotes()
                    })
                }
                add(L10n.save to {
                    val t = titleInput.text.toString().trim()
                    val b = textInput.text.toString().trim()
                    if (t.isNotEmpty() || b.isNotEmpty()) {
                        val finalTitle = t.ifBlank { b.lineSequence().firstOrNull().orEmpty().take(42) }
                        val entry = existing?.copy(title = finalTitle, body = b)
                            ?: NoteEntry(title = finalTitle, body = b)
                        notesStore.upsert(entry)
                        renderNotes()
                    }
                    s.dismiss()
                })
            }

            s.presentPanel(
                kicker = L10n.kindLabel(WidgetKind.NOTES_HUB).uppercase(L10n.locale()),
                title = existing?.title?.ifBlank { L10n.notesAdd } ?: L10n.notesAdd,
                palette = palette,
                appearance = appearance,
                content = body,
                footerActions = actions
            )
        }

        renderNotes = {
            listBox.removeAllViews()
            val notes = if (isPreview) {
                listOf(
                    NoteEntry("1", "Идеи для ролика", "Контраст 0dp геометрии, монохромный свет и короткий монтаж на 15 секунд"),
                    NoteEntry("2", "Список покупок", "■ кофе в зёрнах · □ плёнка Ilford HP5 · □ блокнот A5")
                )
            } else {
                notesStore.loadAll()
            }

            if (notes.isEmpty()) {
                listBox.addView(TextView(context).apply {
                    text = L10n.notesEmpty
                    Ds.applyBody(this, appearance, palette.inkMuted, 14f)
                    setPadding(0, dp(context, 14), 0, 0)
                })
            } else {
                val dateFmt = SimpleDateFormat("d MMM", L10n.locale())
                notes.forEach { note ->
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(0, dp(context, 12), 0, dp(context, 12))
                        if (!isPreview) {
                            attachTextPress()
                            setOnClickListener {
                                Haptics.tick(it)
                                openNoteEditor(note)
                            }
                        }
                    }
                    val head = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    head.addView(TextView(context).apply {
                        text = note.title.ifBlank { L10n.untitled }
                        Ds.applySettingTitle(this, appearance, palette.inkPrimary)
                        textSize = 16.5f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    head.addView(TextView(context).apply {
                        text = dateFmt.format(Date(note.updatedAtMs)).uppercase(L10n.locale())
                        typeface = FontManager.mono(context, 400)
                        textSize = 9.5f
                        setTextColor(palette.inkMuted)
                        setPadding(dp(context, 8), 0, 0, 0)
                    })
                    row.addView(head)
                    if (note.body.isNotBlank() && note.body != note.title) {
                        row.addView(TextView(context).apply {
                            text = note.body.replace('\n', ' ')
                            Ds.applyBody(this, appearance, palette.inkSecondary, 13f)
                            maxLines = 2
                            ellipsize = TextUtils.TruncateAt.END
                            setPadding(0, dp(context, 3), 0, 0)
                        })
                    }
                    listBox.addView(row)
                    listBox.addView(View(context).apply {
                        setBackgroundColor(palette.hairline)
                        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1)
                    })
                }
            }
        }

        if (!isPreview) {
            fun saveQuickNote() {
                val txt = quickInput.text.toString().trim()
                if (txt.isEmpty()) return
                val firstLine = txt.lineSequence().firstOrNull().orEmpty().take(48)
                notesStore.upsert(NoteEntry(title = firstLine, body = txt))
                quickInput.setText("")
                renderNotes()
                MetroNotice.show(L10n.done)
            }
            quickAddBtn.setOnClickListener {
                Haptics.tick(it)
                saveQuickNote()
            }
            quickInput.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    saveQuickNote()
                    true
                } else false
            }
            newBtn.setOnClickListener {
                Haptics.tick(it)
                openNoteEditor(null)
            }
            root.setOnLongClickListener(onLongPress)
        }

        renderNotes()
        return root
    }
}
