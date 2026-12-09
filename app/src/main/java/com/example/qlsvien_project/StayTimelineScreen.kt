package com.example.qlsvien_project

import android.app.AlertDialog
import android.graphics.Color
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import com.example.qlsvien_project.databinding.ItemStayTimelineEventBinding
import com.example.qlsvien_project.databinding.LayoutStayTimelineBinding
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class StayTimelineEntry(
    val id: String = "",
    val studentCode: String = "",
    val studentName: String = "",
    val building: String = "A",
    val roomCode: String = "",
    val contractCode: String = "",
    val eventType: String = "Nhận phòng",
    val title: String = "",
    val subtitle: String = "",
    val dateStr: String = "",
    val timestamp: Long = 0L
)

fun bindStayTimelineScreen(activity: MainActivity) {
    val binding = LayoutStayTimelineBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    val db = FirebaseFirestore.getInstance()
    val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())

    var selectedStudent: Student? = null
    var allEvents: List<StayTimelineEntry> = emptyList()
    var activeTypeFilter: String = "Tất cả"
    var activeBuildingFilter: String = "Tất cả"
    var searchQuery: String = ""
    var hasSeededDefault = false

    fun normalizeEventType(rawType: String, rawTitle: String): String {
        val src = "$rawType $rawTitle".lowercase()
        return when {
            src.contains("chuyển") || src.contains("đổi phòng") || src.contains("transfer") -> "Đổi phòng"
            src.contains("gia hạn") || src.contains("extend") -> "Gia hạn"
            src.contains("trả phòng") || src.contains("kết thúc") || src.contains("checkout") -> "Trả phòng"
            else -> "Nhận phòng"
        }
    }

    fun renderStudentSummary(student: Student?) {
        val name = student?.fullName?.ifBlank { "Đặng Ngọc Hân" } ?: "Đặng Ngọc Hân"
        val code = student?.studentCode?.ifBlank { "21110783" } ?: "21110783"
        val building = student?.building?.ifBlank { "A" } ?: "A"
        val checkIn = student?.checkInDate?.ifBlank { "01/09/2025" } ?: "01/09/2025"
        val isEnded = student?.status?.contains("kết thúc", ignoreCase = true) == true

        binding.tvTimelineStudentName.text = name
        binding.tvTimelineStudentMeta.text = "MSSV $code · Tòa $building"
        binding.badgeTimelineStatus.text = if (isEnded) "Đã trả phòng" else "Hoàn tất"
        binding.tvTimelineCheckIn.text = checkIn
        binding.tvTimelineCheckOut.text = if (isEnded) dateFormat.format(Date()) else "31/01/2026"
        binding.tvTimelineDuration.text = "5 tháng"
        binding.tvTimelineDateRange.text = "$checkIn – 31/01/2026"
    }

    fun updateFilterChips() {
        val chips = listOf(
            binding.chipFilterAll to "Tất cả",
            binding.chipFilterCheckIn to "Nhận phòng",
            binding.chipFilterTransfer to "Đổi phòng",
            binding.chipFilterExtend to "Gia hạn",
            binding.chipFilterCheckOut to "Trả phòng"
        )
        chips.forEach { (tv, label) ->
            val selected = activeTypeFilter == label
            tv.setBackgroundColor(Color.parseColor(if (selected) "#1D64EC" else "#FFFFFF"))
            tv.setTextColor(Color.parseColor(if (selected) "#FFFFFF" else "#374151"))
        }
        binding.tvTimelineBuildingFilter.text = if (activeBuildingFilter == "Tất cả") {
            "Tất cả tòa ▾"
        } else {
            "Tòa $activeBuildingFilter ▾"
        }
    }

    fun renderTimeline() {
        updateFilterChips()

        val q = searchQuery.trim().lowercase()
        val filtered = allEvents.filter { item ->
            val typeOk = activeTypeFilter == "Tất cả" ||
                    normalizeEventType(item.eventType, item.title) == activeTypeFilter
            val buildingOk = activeBuildingFilter == "Tất cả" ||
                    item.building.equals(activeBuildingFilter, ignoreCase = true)
            val searchOk = q.isEmpty() ||
                    item.studentName.lowercase().contains(q) ||
                    item.studentCode.lowercase().contains(q) ||
                    item.building.lowercase().contains(q) ||
                    item.roomCode.lowercase().contains(q) ||
                    item.contractCode.lowercase().contains(q) ||
                    item.title.lowercase().contains(q) ||
                    item.subtitle.lowercase().contains(q)
            typeOk && buildingOk && searchOk
        }

        binding.tvTimelineEventCount.text = "${filtered.size} sự kiện"
        binding.tvTimelineSummaryNote.text =
            "${allEvents.size} sự kiện lưu trú: nhận phòng, đổi phòng, gia hạn và trả phòng."
        binding.tvTimelineFooterNote.text =
            "${filtered.size} sự kiện hiển thị · Dữ liệu trực tiếp từ Firebase"

        binding.containerStayTimelineItems.removeAllViews()
        if (filtered.isEmpty()) {
            binding.tvTimelineEmptyState.visibility = View.VISIBLE
            return
        }
        binding.tvTimelineEmptyState.visibility = View.GONE

        val inflater = LayoutInflater.from(activity)
        filtered.forEachIndexed { index, entry ->
            val itemBinding = ItemStayTimelineEventBinding.inflate(
                inflater,
                binding.containerStayTimelineItems,
                false
            )
            val normalizedType = normalizeEventType(entry.eventType, entry.title)
            itemBinding.tvEventTitle.text = entry.title.ifBlank { normalizedType }
            itemBinding.tvEventDate.text = entry.dateStr.ifBlank { dateFormat.format(Date()) }

            val roomPart = if (entry.roomCode.isNotBlank()) "Phòng ${entry.roomCode}" else "Phòng A-101"
            val bldPart = "Tòa ${entry.building.ifBlank { "A" }}"
            val contractPart = if (entry.contractCode.isNotBlank()) " · Hợp đồng ${entry.contractCode}" else ""
            itemBinding.tvEventRoomMeta.text = "$roomPart · $bldPart$contractPart"

            itemBinding.tvEventDescription.text = entry.subtitle.ifBlank {
                "Cập nhật quá trình lưu trú của ${entry.studentName.ifBlank { "sinh viên" }}."
            }

            itemBinding.lineTimelineConnector.visibility =
                if (index == filtered.lastIndex) View.INVISIBLE else View.VISIBLE

            binding.containerStayTimelineItems.addView(itemBinding.root)
        }
    }

    fun seedDefaultTimelineIfEmpty() {
        if (hasSeededDefault) return
        hasSeededDefault = true

        val targetName = selectedStudent?.fullName?.ifBlank { "Đặng Ngọc Hân" } ?: "Đặng Ngọc Hân"
        val targetCode = selectedStudent?.studentCode?.ifBlank { "21110783" } ?: "21110783"
        val targetRoom = selectedStudent?.roomCode?.ifBlank { "A-101" } ?: "A-101"
        val targetBuilding = selectedStudent?.building?.ifBlank { "A" } ?: "A"

        val defaults = listOf(
            mapOf(
                "studentCode" to targetCode,
                "studentName" to targetName,
                "building" to targetBuilding,
                "roomCode" to targetRoom,
                "contractCode" to "HD-2509-0783",
                "eventType" to "Nhận phòng",
                "title" to "Nhận phòng",
                "subtitle" to "Thời hạn ban đầu: 01/09/2025 – 30/11/2025",
                "dateStr" to "01/09/2025",
                "timestamp" to 1756684800000L
            ),
            mapOf(
                "studentCode" to targetCode,
                "studentName" to targetName,
                "building" to targetBuilding,
                "roomCode" to "A-204",
                "contractCode" to "HD-2509-0783",
                "eventType" to "Đổi phòng",
                "title" to "Đổi phòng",
                "subtitle" to "Chuyển từ $targetRoom sang A-204 · Lý do: yêu cầu đổi phòng trong tòa và được duyệt.",
                "dateStr" to "15/10/2025",
                "timestamp" to 1760486400000L
            ),
            mapOf(
                "studentCode" to targetCode,
                "studentName" to targetName,
                "building" to targetBuilding,
                "roomCode" to "A-204",
                "contractCode" to "HD-2509-0783",
                "eventType" to "Gia hạn",
                "title" to "Gia hạn hợp đồng",
                "subtitle" to "Gia hạn từ 01/12/2025 đến 31/01/2026 · Phí gia hạn đã được xác nhận.",
                "dateStr" to "20/11/2025",
                "timestamp" to 1763596800000L
            ),
            mapOf(
                "studentCode" to targetCode,
                "studentName" to targetName,
                "building" to targetBuilding,
                "roomCode" to "A-204",
                "contractCode" to "HD-2509-0783",
                "eventType" to "Trả phòng",
                "title" to "Trả phòng",
                "subtitle" to "Kết thúc hợp đồng lưu trú · Bàn giao phòng hoàn tất, không phát sinh thêm phí.",
                "dateStr" to "31/01/2026",
                "timestamp" to 1769817600000L
            )
        )
        defaults.forEach { db.collection("stay_timelines").add(it) }
    }

    fun showAddEventDialog() {
        val types = listOf("Nhận phòng", "Đổi phòng", "Gia hạn", "Trả phòng")
        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }

        val spType = Spinner(activity).apply {
            adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, types)
        }
        val etRoom = EditText(activity).apply {
            hint = "Mã phòng (VD: A-204)"
            setText(selectedStudent?.roomCode?.ifBlank { "A-204" } ?: "A-204")
        }
        val etBuilding = EditText(activity).apply {
            hint = "Tòa (VD: A)"
            setText(selectedStudent?.building?.ifBlank { "A" } ?: "A")
        }
        val etNote = EditText(activity).apply {
            hint = "Nội dung chi tiết / lý do"
        }

        container.addView(TextView(activity).apply { text = "Loại sự kiện lưu trú" })
        container.addView(spType)
        container.addView(etRoom)
        container.addView(etBuilding)
        container.addView(etNote)

        AlertDialog.Builder(activity)
            .setTitle("Thêm mốc quá trình lưu trú")
            .setView(container)
            .setPositiveButton("Lưu") { _, _ ->
                val chosenType = types[spType.selectedItemPosition]
                val roomVal = etRoom.text.toString().trim().ifBlank { "A-204" }
                val bldVal = etBuilding.text.toString().trim().ifBlank { "A" }
                val noteVal = etNote.text.toString().trim().ifBlank {
                    "Cập nhật sự kiện $chosenType tại phòng $roomVal · Tòa $bldVal"
                }
                val today = dateFormat.format(Date())

                val payload = hashMapOf(
                    "studentCode" to (selectedStudent?.studentCode ?: "21110783"),
                    "studentName" to (selectedStudent?.fullName ?: "Đặng Ngọc Hân"),
                    "building" to bldVal,
                    "roomCode" to roomVal,
                    "contractCode" to "HD-2509-0783",
                    "eventType" to chosenType,
                    "title" to chosenType,
                    "subtitle" to noteVal,
                    "dateStr" to today,
                    "timestamp" to System.currentTimeMillis()
                )

                db.collection("stay_timelines")
                    .add(payload)
                    .addOnSuccessListener {
                        activity.showToast("Đã lưu mốc lưu trú lên Firebase")
                    }
                    .addOnFailureListener { e ->
                        activity.showToast(e.message ?: "Không thể lưu mốc lưu trú")
                    }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    renderStudentSummary(null)

    val studentListener = activity.repository.listenStudents(
        onResult = { list ->
            val current = selectedStudent ?: list.firstOrNull()
            if (current != null) {
                selectedStudent = current
                renderStudentSummary(current)
            }
        },
        onError = {}
    )

    val timelineListener = db.collection("stay_timelines")
        .addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            if (snapshot.isEmpty) {
                seedDefaultTimelineIfEmpty()
                return@addSnapshotListener
            }
            allEvents = snapshot.documents.map { doc ->
                StayTimelineEntry(
                    id = doc.id,
                    studentCode = doc.getString("studentCode") ?: "",
                    studentName = doc.getString("studentName") ?: "",
                    building = doc.getString("building") ?: "A",
                    roomCode = doc.getString("roomCode") ?: "",
                    contractCode = doc.getString("contractCode") ?: "",
                    eventType = doc.getString("eventType") ?: "",
                    title = doc.getString("title") ?: "",
                    subtitle = doc.getString("subtitle") ?: "",
                    dateStr = doc.getString("dateStr") ?: "",
                    timestamp = doc.getLong("timestamp") ?: 0L
                )
            }.sortedBy { it.timestamp }
            renderTimeline()
        }

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            studentListener.remove()
            timelineListener.remove()
        }
    })

    binding.etSearchStayTimeline.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            searchQuery = s?.toString().orEmpty()
            renderTimeline()
        }
        override fun afterTextChanged(s: Editable?) = Unit
    })

    binding.chipFilterAll.setOnClickListener { activeTypeFilter = "Tất cả"; renderTimeline() }
    binding.chipFilterCheckIn.setOnClickListener { activeTypeFilter = "Nhận phòng"; renderTimeline() }
    binding.chipFilterTransfer.setOnClickListener { activeTypeFilter = "Đổi phòng"; renderTimeline() }
    binding.chipFilterExtend.setOnClickListener { activeTypeFilter = "Gia hạn"; renderTimeline() }
    binding.chipFilterCheckOut.setOnClickListener { activeTypeFilter = "Trả phòng"; renderTimeline() }

    binding.tvTimelineBuildingFilter.setOnClickListener {
        val buildings = arrayOf("Tất cả tòa", "Tòa A", "Tòa B", "Tòa C")
        AlertDialog.Builder(activity)
            .setTitle("Chọn tòa")
            .setItems(buildings) { _, which ->
                activeBuildingFilter = when (which) {
                    1 -> "A"
                    2 -> "B"
                    3 -> "C"
                    else -> "Tất cả"
                }
                renderTimeline()
            }
            .show()
    }

    binding.btnAddStayTimelineEvent.setOnClickListener { showAddEventDialog() }
    binding.btnBackStayTimeline.setOnClickListener { activity.navigateTo(DormitoryScreen.OVERVIEW) }

    // Bottom Navigation
    binding.navTimelineOverview.setOnClickListener { activity.navigateTo(DormitoryScreen.OVERVIEW) }
    binding.navTimelineStudents.setOnClickListener { activity.navigateTo(DormitoryScreen.STUDENTS) }
    binding.navTimelineRooms.setOnClickListener { activity.navigateTo(DormitoryScreen.ROOMS) }
    binding.navTimelineAccount.setOnClickListener { activity.navigateTo(DormitoryScreen.ACCOUNT) }
}