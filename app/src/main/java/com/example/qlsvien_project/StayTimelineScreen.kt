package com.example.qlsvien_project

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private enum class StayFilterType(val label: String) {
    ALL("Tất cả"),
    CHECK_IN("Nhận phòng"),
    TRANSFER("Đổi phòng"),
    EXTEND("Gia hạn"),
    CHECK_OUT("Trả phòng")
}

private data class StayTimelineEvent(
    val id: String = "",
    val type: StayFilterType,
    val title: String,
    val dateLabel: String,
    val roomInfo: String,
    val detailNote: String,
    val building: String,
    val timestamp: Long
)

private fun parseDateMillis(raw: String): Long? {
    val clean = raw.trim()
    if (clean.isEmpty()) return null
    val patterns = listOf("dd/MM/yyyy", "yyyy-MM-dd", "dd-MM-yyyy")
    for (p in patterns) {
        runCatching {
            val sdf = SimpleDateFormat(p, Locale.getDefault()).apply { isLenient = false }
            return sdf.parse(clean)?.time
        }
    }
    return null
}

private fun extractEventTimestamp(doc: DocumentSnapshot): Long {
    for (field in listOf("timestamp", "createdAt", "updatedAt")) {
        val raw = doc.get(field) ?: continue
        when (raw) {
            is Number -> {
                val v = raw.toLong()
                if (v > 0L) return v
            }
            is Timestamp -> return raw.toDate().time
            is Date -> return raw.time
            is String -> {
                raw.toLongOrNull()?.let { if (it > 0L) return it }
                parseDateMillis(raw)?.let { return it }
            }
        }
    }
    val dateStr = doc.getString("createdDate").orEmpty()
    return parseDateMillis(dateStr) ?: 0L
}

private fun formatDurationSummary(startMillis: Long?, endMillis: Long?): String {
    if (startMillis == null) return "Đang cập nhật"
    val effectiveEnd = endMillis ?: System.currentTimeMillis()
    val diffDays = TimeUnit.MILLISECONDS.toDays((effectiveEnd - startMillis).coerceAtLeast(0L))
    val months = (diffDays / 30L).toInt()
    return when {
        months >= 1 -> "$months tháng"
        diffDays >= 1 -> "$diffDays ngày"
        else -> "Dưới 1 ngày"
    }
}

private fun makeCardBackground(
    fillColor: Int = Color.WHITE,
    strokeColor: Int = Color.parseColor("#E2E8F0"),
    radiusDp: Float = 14f,
    strokeWidthPx: Int = 2
): GradientDrawable {
    return GradientDrawable().apply {
        setColor(fillColor)
        cornerRadius = radiusDp
        setStroke(strokeWidthPx, strokeColor)
    }
}

private fun isStudentMatch(doc: DocumentSnapshot, student: Student): Boolean {
    val docStudentId = doc.getString("studentId").orEmpty().trim()
    val docStudentCode = doc.getString("studentCode").orEmpty().trim()
    val docName = (doc.getString("studentName") ?: doc.getString("fullName").orEmpty()).trim()

    val matchId = student.id.isNotBlank() && docStudentId.equals(student.id, ignoreCase = true)
    val matchCode = student.studentCode.isNotBlank() && docStudentCode.equals(student.studentCode, ignoreCase = true)
    val matchName = student.fullName.isNotBlank() && docName.equals(student.fullName, ignoreCase = true)
    return matchId || matchCode || matchName
}

fun bindStayTimelineScreen(activity: MainActivity) {
    val student = getSelectedStudentForDetail()
    val context = activity
    val d = context.resources.displayMetrics.density
    val dp = { value: Int -> (value * d).toInt() }
    val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    val db = FirebaseFirestore.getInstance()

    val scrollView = ScrollView(context).apply {
        setBackgroundColor(Color.parseColor("#F8FAFC"))
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
    }

    val rootLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(28))
        layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    val tvBreadcrumb = TextView(context).apply {
        text = "TỔNG QUAN / QUÁ TRÌNH LƯU TRÚ"
        textSize = 11f
        setTextColor(Color.parseColor("#64748B"))
        paint.isFakeBoldText = true
    }

    val headerRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(8), 0, dp(14))
    }

    val btnBack = TextView(context).apply {
        text = "‹"
        textSize = 24f
        gravity = Gravity.CENTER
        setTextColor(Color.parseColor("#0F172A"))
        setPadding(dp(8), 0, dp(12), 0)
        setOnClickListener {
            if (student != null) {
                setSelectedStudentForDetail(student)
                activity.navigateTo(DormitoryScreen.STUDENT_DETAIL)
            } else {
                activity.navigateTo(DormitoryScreen.STUDENTS)
            }
        }
    }

    val tvScreenTitle = TextView(context).apply {
        text = "Quá trình lưu trú"
        textSize = 20f
        setTextColor(Color.parseColor("#0F172A"))
        paint.isFakeBoldText = true
    }

    headerRow.addView(btnBack)
    headerRow.addView(tvScreenTitle)

    rootLayout.addView(tvBreadcrumb)
    rootLayout.addView(headerRow)

    val summaryCard = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = makeCardBackground(radiusDp = 16f * d)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(12)
        }
    }

    val nameRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    val tvStudentName = TextView(context).apply {
        text = student?.fullName?.ifBlank { "Sinh viên" } ?: "Chưa chọn sinh viên"
        textSize = 16f
        setTextColor(Color.parseColor("#0F172A"))
        paint.isFakeBoldText = true
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    }

    val stayStatusRaw = student?.status?.trim().orEmpty()
    val isCompletedStay = stayStatusRaw.lowercase().contains("kết thúc") ||
            stayStatusRaw.lowercase().contains("trả phòng") ||
            stayStatusRaw.lowercase().contains("hoàn tất") ||
            student?.endStayDate != null

    val tvStatusBadge = TextView(context).apply {
        text = if (student == null) {
            "—"
        } else if (isCompletedStay) {
            "Hoàn tất"
        } else {
            stayStatusRaw.ifBlank { "Đang lưu trú" }
        }
        textSize = 11f
        paint.isFakeBoldText = true
        setPadding(dp(10), dp(4), dp(10), dp(4))
        if (isCompletedStay) {
            setTextColor(Color.parseColor("#15803D"))
            background = makeCardBackground(
                fillColor = Color.parseColor("#DCFCE7"),
                strokeColor = Color.parseColor("#BBF7D0"),
                radiusDp = 12f * d,
                strokeWidthPx = 1
            )
        } else {
            setTextColor(Color.parseColor("#1D63ED"))
            background = makeCardBackground(
                fillColor = Color.parseColor("#EFF6FF"),
                strokeColor = Color.parseColor("#BFDBFE"),
                radiusDp = 12f * d,
                strokeWidthPx = 1
            )
        }
    }

    nameRow.addView(tvStudentName)
    nameRow.addView(tvStatusBadge)

    val tvStudentMeta = TextView(context).apply {
        val codePart = student?.studentCode?.takeIf { it.isNotBlank() }?.let { "MSSV $it" }
        val buildingPart = student?.building?.takeIf { it.isNotBlank() }?.let { "Tòa $it" }
        text = listOfNotNull(codePart, buildingPart).joinToString(" · ").ifBlank { "—" }
        textSize = 12f
        setTextColor(Color.parseColor("#64748B"))
        setPadding(0, dp(4), 0, dp(12))
    }

    val checkInMillis = parseDateMillis(student?.checkInDate.orEmpty())
        ?: student?.createdAt?.takeIf { it > 0L }
    val checkOutMillis = student?.endStayDate

    val metricsRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    fun buildMetricBox(label: String, value: String): LinearLayout {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = makeCardBackground(
                fillColor = Color.parseColor("#F8FAFC"),
                strokeColor = Color.parseColor("#E2E8F0"),
                radiusDp = 10f * d,
                strokeWidthPx = 1
            )
            setPadding(dp(10), dp(8), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            val tvLbl = TextView(context).apply {
                text = label
                textSize = 11f
                setTextColor(Color.parseColor("#64748B"))
            }
            val tvVal = TextView(context).apply {
                text = value
                textSize = 13f
                setTextColor(Color.parseColor("#0F172A"))
                paint.isFakeBoldText = true
                setPadding(0, dp(2), 0, 0)
            }
            addView(tvLbl)
            addView(tvVal)
        }
    }

    val boxCheckIn = buildMetricBox(
        "Nhận phòng",
        student?.checkInDate?.takeIf { it.isNotBlank() }
            ?: checkInMillis?.let { dateFmt.format(Date(it)) }
            ?: "—"
    )
    val boxCheckOut = buildMetricBox(
        "Trả phòng",
        checkOutMillis?.let { dateFmt.format(Date(it)) } ?: "Chưa trả"
    )
    val boxDuration = buildMetricBox(
        "Thời gian lưu trú",
        formatDurationSummary(checkInMillis, checkOutMillis)
    ).apply {
        (layoutParams as LinearLayout.LayoutParams).marginEnd = 0
    }

    metricsRow.addView(boxCheckIn)
    metricsRow.addView(boxCheckOut)
    metricsRow.addView(boxDuration)

    val tvEventSummary = TextView(context).apply {
        text = "Đang tải dòng thời gian lưu trú..."
        textSize = 11f
        setTextColor(Color.parseColor("#64748B"))
        setPadding(0, dp(10), 0, 0)
    }

    summaryCard.addView(nameRow)
    summaryCard.addView(tvStudentMeta)
    summaryCard.addView(metricsRow)
    summaryCard.addView(tvEventSummary)
    rootLayout.addView(summaryCard)

    val etSearch = EditText(context).apply {
        hint = "Tìm phòng, tòa hoặc nội dung sự kiện..."
        textSize = 13f
        setTextColor(Color.parseColor("#0F172A"))
        setHintTextColor(Color.parseColor("#94A3B8"))
        background = makeCardBackground(
            fillColor = Color.WHITE,
            strokeColor = Color.parseColor("#E2E8F0"),
            radiusDp = 12f * d,
            strokeWidthPx = 1
        )
        setPadding(dp(14), dp(10), dp(14), dp(10))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(10)
        }
    }
    rootLayout.addView(etSearch)

    var selectedFilter = StayFilterType.ALL
    var searchQuery = ""

    val chipScroll = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            bottomMargin = dp(14)
        }
    }
    val chipRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
    }
    chipScroll.addView(chipRow)
    rootLayout.addView(chipScroll)

    val timelineHeaderRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(2), 0, dp(10))
    }

    val tvTimelineHeading = TextView(context).apply {
        text = "Dòng thời gian lưu trú"
        textSize = 15f
        setTextColor(Color.parseColor("#0F172A"))
        paint.isFakeBoldText = true
        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    }

    val tvTimelineCount = TextView(context).apply {
        text = "0 sự kiện"
        textSize = 12f
        setTextColor(Color.parseColor("#1D63ED"))
        paint.isFakeBoldText = true
    }

    timelineHeaderRow.addView(tvTimelineHeading)
    timelineHeaderRow.addView(tvTimelineCount)
    rootLayout.addView(timelineHeaderRow)

    val timelineContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
    }
    rootLayout.addView(timelineContainer)
    scrollView.addView(rootLayout)

    var allEvents: List<StayTimelineEvent> = emptyList()

    fun renderTimelineList() {
        val filtered = allEvents.filter { ev ->
            val matchType = selectedFilter == StayFilterType.ALL || ev.type == selectedFilter
            val matchQuery = searchQuery.isBlank() ||
                    ev.title.contains(searchQuery, ignoreCase = true) ||
                    ev.roomInfo.contains(searchQuery, ignoreCase = true) ||
                    ev.detailNote.contains(searchQuery, ignoreCase = true) ||
                    ev.building.contains(searchQuery, ignoreCase = true)
            matchType && matchQuery
        }

        tvEventSummary.text = "${allEvents.size} sự kiện lưu trú được ghi nhận trên hệ thống."
        tvTimelineCount.text = "${filtered.size} sự kiện"
        timelineContainer.removeAllViews()

        if (filtered.isEmpty()) {
            val tvEmpty = TextView(context).apply {
                text = "Không có sự kiện lưu trú nào khớp với bộ lọc hiện tại."
                textSize = 13f
                setTextColor(Color.parseColor("#64748B"))
                background = makeCardBackground(radiusDp = 14f * d)
                setPadding(dp(16), dp(16), dp(16), dp(16))
            }
            timelineContainer.addView(tvEmpty)
            return
        }

        filtered.forEachIndexed { idx, ev ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }

            val railColumn = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(dp(24), ViewGroup.LayoutParams.MATCH_PARENT)
            }

            val dot = View(context).apply {
                val dotSize = dp(10)
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#1D63ED"))
                }
                layoutParams = LinearLayout.LayoutParams(dotSize, dotSize).apply {
                    topMargin = dp(16)
                }
            }

            val connector = View(context).apply {
                setBackgroundColor(Color.parseColor("#CBD5E1"))
                val lp = LinearLayout.LayoutParams(dp(2), 0)
                lp.weight = 1f
                lp.topMargin = dp(4)
                layoutParams = lp
                visibility = if (idx < filtered.lastIndex) View.VISIBLE else View.INVISIBLE
            }

            railColumn.addView(dot)
            railColumn.addView(connector)

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = makeCardBackground(radiusDp = 14f * d)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(6)
                    bottomMargin = dp(10)
                }
            }

            val topLine = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val tvEvTitle = TextView(context).apply {
                text = ev.title
                textSize = 14f
                setTextColor(Color.parseColor("#0F172A"))
                paint.isFakeBoldText = true
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val tvEvDate = TextView(context).apply {
                text = ev.dateLabel
                textSize = 12f
                setTextColor(Color.parseColor("#64748B"))
            }

            topLine.addView(tvEvTitle)
            topLine.addView(tvEvDate)

            val tvEvRoom = TextView(context).apply {
                text = ev.roomInfo
                textSize = 12f
                setTextColor(Color.parseColor("#475569"))
                setPadding(0, dp(4), 0, 0)
                visibility = if (ev.roomInfo.isNotBlank()) View.VISIBLE else View.GONE
            }

            val tvEvNote = TextView(context).apply {
                text = ev.detailNote
                textSize = 12f
                setTextColor(Color.parseColor("#64748B"))
                setPadding(0, dp(4), 0, 0)
                visibility = if (ev.detailNote.isNotBlank()) View.VISIBLE else View.GONE
            }

            card.addView(topLine)
            card.addView(tvEvRoom)
            card.addView(tvEvNote)

            row.addView(railColumn)
            row.addView(card)
            timelineContainer.addView(row)
        }
    }

    fun rebuildFilterChips() {
        chipRow.removeAllViews()
        StayFilterType.entries.forEachIndexed { index, filter ->
            val active = selectedFilter == filter
            val chip = TextView(context).apply {
                text = filter.label
                textSize = 12f
                paint.isFakeBoldText = active
                setTextColor(
                    if (active) Color.parseColor("#1D63ED") else Color.parseColor("#475569")
                )
                background = makeCardBackground(
                    fillColor = if (active) Color.parseColor("#EFF6FF") else Color.WHITE,
                    strokeColor = if (active) Color.parseColor("#93C5FD") else Color.parseColor("#E2E8F0"),
                    radiusDp = 16f * d,
                    strokeWidthPx = 1
                )
                setPadding(dp(12), dp(7), dp(12), dp(7))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (index > 0) marginStart = dp(8)
                }
                setOnClickListener {
                    selectedFilter = filter
                    rebuildFilterChips()
                    renderTimelineList()
                }
            }
            chipRow.addView(chip)
        }
    }

    etSearch.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            searchQuery = s?.toString()?.trim().orEmpty()
            renderTimelineList()
        }
        override fun afterTextChanged(s: Editable?) = Unit
    })

    rebuildFilterChips()

    val baseEvents = mutableListOf<StayTimelineEvent>()
    if (student != null) {
        if (student.roomCode.isNotBlank()) {
            val buildingLabel = student.building.takeIf { it.isNotBlank() }?.let { "Tòa $it" }
            val bedLabel = student.bedCode.takeIf { it.isNotBlank() }
            val dateStr = student.checkInDate.ifBlank {
                if (student.createdAt > 0L) dateFmt.format(Date(student.createdAt)) else "—"
            }
            baseEvents.add(
                StayTimelineEvent(
                    id = "checkin_${student.id}_${student.roomCode}",
                    type = StayFilterType.CHECK_IN,
                    title = "Nhận phòng",
                    dateLabel = dateStr,
                    roomInfo = listOfNotNull(
                        "Phòng ${student.roomCode}",
                        buildingLabel,
                        bedLabel
                    ).joinToString(" · "),
                    detailNote = "Trạng thái: ${student.status.ifBlank { "Đang lưu trú" }}",
                    building = student.building,
                    timestamp = parseDateMillis(student.checkInDate) ?: student.createdAt
                )
            )
        }

        if (student.endStayDate != null) {
            val buildingLabel = student.building.takeIf { it.isNotBlank() }?.let { "Tòa $it" }
            val reasonPart = student.endStayReason.takeIf { it.isNotBlank() }?.let { "Lý do: $it" }
                ?: "Đã hoàn tất thủ tục trả phòng"
            baseEvents.add(
                StayTimelineEvent(
                    id = "checkout_${student.id}_${student.endStayDate}",
                    type = StayFilterType.CHECK_OUT,
                    title = "Trả phòng",
                    dateLabel = dateFmt.format(Date(student.endStayDate)),
                    roomInfo = listOfNotNull(
                        student.roomCode.takeIf { it.isNotBlank() }?.let { "Phòng $it" },
                        buildingLabel
                    ).joinToString(" · "),
                    detailNote = reasonPart,
                    building = student.building,
                    timestamp = student.endStayDate
                )
            )
        }
    }

    var transferRequestEvents: List<StayTimelineEvent> = emptyList()
    var stayTimelineDocEvents: List<StayTimelineEvent> = emptyList()

    fun mergeAndRenderEvents() {
        val approvedRoutes = transferRequestEvents
            .filter { it.detailNote.contains("đã duyệt", ignoreCase = true) }
            .map { it.roomInfo.lowercase() }
            .toSet()

        val filteredTimelineDocs = stayTimelineDocEvents.filter { ev ->
            if (ev.type != StayFilterType.TRANSFER) true
            else approvedRoutes.none { route ->
                ev.title.lowercase().contains(route) || ev.roomInfo.lowercase().contains(route)
            }
        }

        allEvents = (baseEvents + transferRequestEvents + filteredTimelineDocs)
            .distinctBy { "${it.type}|${it.title.lowercase()}|${it.roomInfo.lowercase()}|${it.timestamp}" }
            .sortedByDescending { it.timestamp }
        renderTimelineList()
    }

    mergeAndRenderEvents()

    if (student != null) {
        val transferReqListener = db.collection("transfer_requests")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                transferRequestEvents = snapshot.documents
                    .filter { isStudentMatch(it, student) }
                    .map { doc ->
                        val oldRoom = doc.getString("oldRoomCode") ?: doc.getString("fromRoom").orEmpty()
                        val oldBed = doc.getString("oldBedCode").orEmpty()
                        val newRoom = doc.getString("newRoomCode") ?: doc.getString("toRoom").orEmpty()
                        val newBed = doc.getString("newBedCode").orEmpty()
                        val statusText = doc.getString("status").orEmpty().ifBlank { "Chờ duyệt" }
                        val reasonText = doc.getString("reason").orEmpty().trim()
                        val ts = extractEventTimestamp(doc)
                        val dateStr = doc.getString("createdDate").orEmpty().ifBlank {
                            if (ts > 0L) dateFmt.format(Date(ts)) else "—"
                        }

                        val fromLabel = listOfNotNull(
                            oldRoom.takeIf { it.isNotBlank() },
                            oldBed.takeIf { it.isNotBlank() }
                        ).joinToString(" · ")
                        val toLabel = listOfNotNull(
                            newRoom.takeIf { it.isNotBlank() },
                            newBed.takeIf { it.isNotBlank() }
                        ).joinToString(" · ")

                        val routeInfo = when {
                            fromLabel.isNotBlank() && toLabel.isNotBlank() -> "Chuyển từ $fromLabel sang $toLabel"
                            toLabel.isNotBlank() -> "Chuyển sang $toLabel"
                            else -> "Yêu cầu đổi phòng"
                        }

                        val notes = buildList {
                            if (reasonText.isNotBlank()) add("Lý do: $reasonText")
                            add("Trạng thái: $statusText")
                        }.joinToString(" · ")

                        StayTimelineEvent(
                            id = "tr_${doc.id}",
                            type = StayFilterType.TRANSFER,
                            title = "Đổi phòng",
                            dateLabel = dateStr,
                            roomInfo = routeInfo,
                            detailNote = notes,
                            building = newRoom.substringBefore("-", student.building),
                            timestamp = ts
                        )
                    }
                mergeAndRenderEvents()
            }

        val stayTimelineListener = db.collection("stay_timelines")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                stayTimelineDocEvents = snapshot.documents
                    .filter { isStudentMatch(it, student) }
                    .map { doc ->
                        val rawType = doc.getString("type").orEmpty().lowercase()
                        val rawTitle = doc.getString("title").orEmpty().ifBlank { "Sự kiện lưu trú" }
                        val rawSub = doc.getString("subtitle").orEmpty()
                        val ts = extractEventTimestamp(doc)
                        val dateStr = if (ts > 0L) dateFmt.format(Date(ts)) else "—"

                        val evType = when {
                            rawType.contains("transfer") || rawTitle.lowercase().contains("chuyển") || rawTitle.lowercase().contains("đổi") -> StayFilterType.TRANSFER
                            rawType.contains("extend") || rawTitle.lowercase().contains("gia hạn") -> StayFilterType.EXTEND
                            rawType.contains("checkout") || rawTitle.lowercase().contains("trả phòng") -> StayFilterType.CHECK_OUT
                            rawType.contains("checkin") || rawTitle.lowercase().contains("nhận phòng") -> StayFilterType.CHECK_IN
                            else -> StayFilterType.TRANSFER
                        }

                        StayTimelineEvent(
                            id = "tl_${doc.id}",
                            type = evType,
                            title = rawTitle,
                            dateLabel = dateStr,
                            roomInfo = rawSub,
                            detailNote = "",
                            building = student.building,
                            timestamp = ts
                        )
                    }
                mergeAndRenderEvents()
            }

        scrollView.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                transferReqListener.remove()
                stayTimelineListener.remove()
            }
        })
    }

    activity.binding.fragmentContainer.addView(scrollView)
}

fun showApprovalResultNotice(
    activity: MainActivity,
    newStatus: String,
    studentName: String = "",
    toRoom: String = ""
) {
    val normalized = newStatus.trim().lowercase()
    val isApproved = normalized.contains("đồng ý") ||
            normalized.contains("chấp nhận") ||
            normalized.contains("đã duyệt") ||
            normalized.contains("duyệt")
    val isRejected = normalized.contains("từ chối") || normalized.contains("hủy")

    if (!isApproved && !isRejected) return

    val actionLabel = if (isApproved) "Đã đồng ý xét duyệt" else "Đã từ chối xét duyệt"
    val whoPart = studentName.takeIf { it.isNotBlank() }?.let { " cho $it" }.orEmpty()
    val roomPart = toRoom.takeIf { it.isNotBlank() }?.let { " → $it" }.orEmpty()

    activity.showToast("Thành công: $actionLabel$whoPart$roomPart")
}
