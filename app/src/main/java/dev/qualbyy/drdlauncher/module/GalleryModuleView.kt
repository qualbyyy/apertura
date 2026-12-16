package dev.qualbyy.drdlauncher.module

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.view.Gravity
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.qualbyy.drdlauncher.data.AppearanceConfig
import dev.qualbyy.drdlauncher.data.GalleryPhoto
import dev.qualbyy.drdlauncher.data.LauncherStore
import dev.qualbyy.drdlauncher.data.MediaGalleryRepository
import dev.qualbyy.drdlauncher.data.WidgetKind
import dev.qualbyy.drdlauncher.ui.Ds
import dev.qualbyy.drdlauncher.ui.FontManager
import dev.qualbyy.drdlauncher.ui.Haptics
import dev.qualbyy.drdlauncher.ui.L10n
import dev.qualbyy.drdlauncher.ui.MetroNotice
import dev.qualbyy.drdlauncher.ui.ResolvedPalette
import dev.qualbyy.drdlauncher.ui.SheetSurface
import dev.qualbyy.drdlauncher.ui.attachSpringPress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Fullscreen native Gallery module backed by MediaStore.Images with bounded LruCache thumbnails:
 * - Single-line scrollable Metro Pivot dynamically populated with ALL real device folders/albums
 * - 0dp 3-column contact sheet with spring press feedback & smooth thumbnail fade-in
 * - Full-canvas Metro Lightbox with pinch-to-zoom, EXIF, wallpaper apply & smart photo-widget pin
 */
object GalleryModuleView {

    private fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    fun build(
        context: Context,
        isPreview: Boolean,
        appearance: AppearanceConfig,
        palette: ResolvedPalette,
        store: LauncherStore,
        galleryRepo: MediaGalleryRepository,
        sheet: SheetSurface?,
        scope: CoroutineScope,
        safeTopPx: Int,
        safeBottomPx: Int,
        onRequestImagesPermission: ((Boolean) -> Unit) -> Unit,
        onWallpaperApplied: () -> Unit,
        onPinPhotoWidget: (title: String, imagePath: String) -> Unit,
        onLongPress: (View) -> Boolean
    ): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(if (palette.isLightBackdrop) 0xCCFAF9F6.toInt() else 0xBD09090C.toInt())
            if (isPreview) setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12))
            else setPadding(dp(context, 24), safeTopPx + dp(context, 14), dp(context, 24), safeBottomPx + dp(context, 14))
        }

        var allPhotos: List<GalleryPhoto> = emptyList()
        var selectedBucket: String? = null // null = "all"

        val topBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val kickerTv = TextView(context).apply {
            text = L10n.kindLabel(WidgetKind.GALLERY).uppercase(L10n.locale())
            Ds.applyKicker(this, appearance, palette.inkMuted)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val refreshBtn = TextView(context).apply {
            text = L10n.calSync
            Ds.applyLabel(this, appearance, palette.inkSecondary)
            minimumHeight = dp(context, 40)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(context, 10), 0, 0, 0)
            if (!isPreview) attachSpringPress(0.92f)
        }
        topBar.addView(kickerTv)
        topBar.addView(refreshBtn)
        root.addView(topBar)

        // Single-line scrollable Metro Pivot populated dynamically with ALL real device albums!
        val pivotScroll = ModulePivotScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(context, 10) }
        }
        val pivotRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        pivotScroll.addView(pivotRow)
        root.addView(pivotScroll)

        if (isPreview) {
            listOf(L10n.galleryTabAll, L10n.galleryTabCamera, L10n.galleryTabScreenshots).forEachIndexed { idx, lbl ->
                pivotRow.addView(TextView(context).apply {
                    text = lbl
                    maxLines = 1
                    isSingleLine = true
                    setPadding(0, dp(context, 2), dp(context, 18), dp(context, 2))
                    Ds.applyPivotHeader(this, appearance, palette.inkPrimary, idx == 0)
                    textSize = 18f
                })
            }
            val previewGrid = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            val shades = intArrayOf(0xFF232730.toInt(), 0xFF1B1C20.toInt(), 0xFF2C2926.toInt(), 0xFF182026.toInt(), 0xFF26282E.toInt(), 0xFF1E2226.toInt())
            for (r in 0 until 2) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                        if (r > 0) topMargin = dp(context, 2)
                    }
                }
                for (c in 0 until 3) {
                    row.addView(View(context).apply {
                        setBackgroundColor(shades[(r * 3 + c) % shades.size])
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                            if (c > 0) marginStart = dp(context, 2)
                        }
                    })
                }
                previewGrid.addView(row)
            }
            root.addView(previewGrid)
            return root
        }

        val stateBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, dp(context, 16), 0, dp(context, 16))
        }
        root.addView(stateBox)

        val recycler = RecyclerView(context).apply {
            layoutManager = GridLayoutManager(context, 3)
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(recycler)

        fun openLightbox(photo: GalleryPhoto) {
            val s = sheet ?: return
            val body = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(context, 20), dp(context, 6), dp(context, 20), dp(context, 8))
            }

            var currentScale = 1f
            val imgView = ImageView(context).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(0xFF0A0A0D.toInt())
                alpha = 0f
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            }
            val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    currentScale = (currentScale * detector.scaleFactor).coerceIn(1f, 3.5f)
                    imgView.scaleX = currentScale
                    imgView.scaleY = currentScale
                    return true
                }
            })
            @SuppressLint("ClickableViewAccessibility")
            imgView.setOnTouchListener { _, ev ->
                scaleDetector.onTouchEvent(ev)
                true
            }
            body.addView(imgView)

            val exifTv = TextView(context).apply {
                text = photo.displayName
                typeface = FontManager.mono(context, 400)
                textSize = 10.5f
                setTextColor(palette.sheetInkMuted)
                setPadding(0, dp(context, 10), 0, dp(context, 4))
            }
            body.addView(exifTv)

            scope.launch {
                val bmp = galleryRepo.loadFullImage(photo, 1440)
                if (bmp != null) {
                    imgView.setImageBitmap(bmp)
                    imgView.animate().alpha(1f).setDuration(180).start()
                }
                val exif = galleryRepo.readExifSummary(photo, L10n.locale())
                if (exif.isNotBlank()) exifTv.text = exif
            }

            s.presentFull(
                kicker = photo.displayName,
                palette = palette,
                appearance = appearance,
                headerView = null,
                bodyView = body,
                footerActions = listOf(
                    L10n.galleryShare to {
                        runCatching {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "image/*"
                                putExtra(Intent.EXTRA_STREAM, photo.contentUri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(Intent.createChooser(share, L10n.galleryShare).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                    L10n.galleryToWidget to {
                        scope.launch {
                            val imported = withContext(Dispatchers.IO) { store.importImage(photo.contentUri, "widget") }
                            if (imported != null) {
                                s.dismiss(triggerCancel = false)
                                onPinPhotoWidget(photo.displayName.substringBeforeLast('.'), imported)
                            }
                        }
                    },
                    L10n.gallerySetWallpaper to {
                        scope.launch {
                            val imported = withContext(Dispatchers.IO) { store.importImage(photo.contentUri, "wall") }
                            if (imported != null) {
                                val cur = store.getWallpaperConfig()
                                store.saveWallpaperConfig(cur.copy(customImagePath = imported))
                                s.dismiss(triggerCancel = false)
                                MetroNotice.show(L10n.galleryWallpaperApplied)
                                onWallpaperApplied()
                            }
                        }
                    }
                )
            )
        }

        val adapter = PhotoGridAdapter(
            galleryRepo = galleryRepo,
            palette = palette,
            scope = scope,
            onClick = ::openLightbox
        )
        recycler.adapter = adapter

        fun applyFilter(animateGrid: Boolean = false) {
            val filtered = if (selectedBucket == null) {
                allPhotos
            } else {
                allPhotos.filter { it.bucketName.equals(selectedBucket, ignoreCase = true) }
            }
            val bucketLabel = selectedBucket?.uppercase(L10n.locale()) ?: L10n.kindLabel(WidgetKind.GALLERY).uppercase(L10n.locale())
            kickerTv.text = "$bucketLabel · ${filtered.size}"
            if (filtered.isEmpty() && galleryRepo.hasImagesPermission()) {
                stateBox.removeAllViews()
                stateBox.visibility = View.VISIBLE
                recycler.visibility = View.GONE
                stateBox.addView(TextView(context).apply {
                    text = L10n.galleryNoPhotos
                    Ds.applyBody(this, appearance, palette.inkMuted, 14f)
                })
            } else if (galleryRepo.hasImagesPermission()) {
                stateBox.visibility = View.GONE
                recycler.visibility = View.VISIBLE
                adapter.submit(filtered)
                recycler.scrollToPosition(0)
                if (animateGrid) {
                    recycler.alpha = 0.55f
                    recycler.animate().alpha(1f).setDuration(160).start()
                }
            }
        }

        fun rebuildAlbumTabs() {
            pivotRow.removeAllViews()
            // Build "all" + ALL real device buckets sorted by count descending
            val bucketCounts = allPhotos
                .groupBy { it.bucketName }
                .entries
                .sortedByDescending { it.value.size }
                .map { it.key }

            val tabs: List<Pair<String?, String>> = buildList {
                add(null to L10n.galleryTabAll)
                bucketCounts.forEach { b ->
                    add(b to b.lowercase(L10n.locale()))
                }
            }
            if (selectedBucket != null && bucketCounts.none { it.equals(selectedBucket, ignoreCase = true) }) {
                selectedBucket = null
            }

            val tabTvs = mutableListOf<Pair<String?, TextView>>()
            tabs.forEach { (bucketKey, label) ->
                val isActive = (bucketKey == null && selectedBucket == null) ||
                    (bucketKey != null && bucketKey.equals(selectedBucket, ignoreCase = true))
                val tv = TextView(context).apply {
                    text = label
                    maxLines = 1
                    isSingleLine = true
                    setPadding(0, dp(context, 2), dp(context, 22), dp(context, 2))
                    Ds.applyPivotHeader(this, appearance, palette.inkPrimary, isActive)
                    textSize = 24f
                    attachSpringPress(0.95f)
                    setOnClickListener {
                        Haptics.tick(it)
                        selectedBucket = bucketKey
                        tabTvs.forEach { (k, v) ->
                            val sel = (k == null && selectedBucket == null) ||
                                (k != null && k.equals(selectedBucket, ignoreCase = true))
                            Ds.applyPivotHeader(v, appearance, palette.inkPrimary, sel)
                            v.textSize = 24f
                            if (sel) {
                                pivotScroll.post { pivotScroll.smoothScrollTo(v.left.coerceAtLeast(0), 0) }
                            }
                        }
                        applyFilter(animateGrid = true)
                    }
                }
                tabTvs.add(bucketKey to tv)
                pivotRow.addView(tv)
            }
            pivotRow.addView(View(context).apply {
                layoutParams = LinearLayout.LayoutParams(dp(context, 64), 1)
            })
        }

        fun loadPhotos() {
            if (!galleryRepo.hasImagesPermission()) {
                pivotRow.removeAllViews()
                stateBox.removeAllViews()
                stateBox.visibility = View.VISIBLE
                recycler.visibility = View.GONE
                stateBox.addView(TextView(context).apply {
                    text = L10n.galleryGrantPhotos
                    Ds.applyBody(this, appearance, palette.accent, 15f)
                    minimumHeight = dp(context, Ds.TOUCH_MIN_DP)
                    gravity = Gravity.CENTER_VERTICAL
                    attachSpringPress(0.96f)
                    setOnClickListener {
                        Haptics.tick(it)
                        onRequestImagesPermission { granted ->
                            if (granted) loadPhotos()
                        }
                    }
                })
                return
            }
            scope.launch {
                allPhotos = galleryRepo.loadPhotos(600)
                rebuildAlbumTabs()
                applyFilter(animateGrid = false)
            }
        }

        refreshBtn.setOnClickListener {
            Haptics.tick(it)
            loadPhotos()
        }
        root.setOnLongClickListener(onLongPress)
        loadPhotos()
        return root
    }

    private class PhotoGridAdapter(
        private val galleryRepo: MediaGalleryRepository,
        private val palette: ResolvedPalette,
        private val scope: CoroutineScope,
        private val onClick: (GalleryPhoto) -> Unit
    ) : RecyclerView.Adapter<PhotoGridAdapter.VH>() {

        private var items: List<GalleryPhoto> = emptyList()

        fun submit(list: List<GalleryPhoto>) {
            items = list
            notifyDataSetChanged()
        }

        class VH(val frame: FrameLayout, val image: ImageView) : RecyclerView.ViewHolder(frame) {
            var boundId: Long = -1L
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val ctx = parent.context
            val gap = dp(ctx, 2)
            val squareSize = ((parent.measuredWidth.takeIf { it > 0 } ?: (ctx.resources.displayMetrics.widthPixels - dp(ctx, 48))) / 3) - gap
            val frame = FrameLayout(ctx).apply {
                setBackgroundColor(palette.surfaceBg)
                attachSpringPress(0.94f)
                layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, squareSize.coerceAtLeast(dp(ctx, 88))).apply {
                    setMargins(gap / 2, gap / 2, gap / 2, gap / 2)
                }
            }
            val iv = ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            }
            frame.addView(iv)
            return VH(frame, iv)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val photo = items[position]
            holder.boundId = photo.id
            val cached = galleryRepo.getCachedThumbnail(photo.id)
            if (cached != null) {
                holder.image.alpha = 1f
                holder.image.setImageBitmap(cached)
            } else {
                holder.image.setImageDrawable(null)
                holder.image.alpha = 0f
                scope.launch {
                    val bmp = galleryRepo.loadThumbnail(photo, 320)
                    if (holder.boundId == photo.id && bmp != null) {
                        holder.image.setImageBitmap(bmp)
                        holder.image.animate().alpha(1f).setDuration(140).start()
                    }
                }
            }
            holder.frame.setOnClickListener {
                Haptics.tick(it)
                onClick(photo)
            }
        }
    }
}
