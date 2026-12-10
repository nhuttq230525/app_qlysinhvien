package com.example.qlsvien_project

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.qlsvien_project.databinding.DialogAdminEditStudentBinding
import com.example.qlsvien_project.databinding.LayoutStudentDetailBinding
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private var pendingDetailStudent: Student? = null
private var pendingEmergencyContact: String = ""

private data class DetailHistoryEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val timestamp: Long
)

fun setSelectedStudentForDetail(student: Student?) {
    pendingDetailStudent = student
}

fun getSelectedStudentForDetail(): Student? = pendingDetailStudent

private fun detailInitials(fullName: String): String {
    val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return "SV"
    if (parts.size == 1) return parts[0].take(2).uppercase()
    return (parts.first().take(1) + parts.last().take(1)).uppercase()
}

private fun DormRoom.extractCode(): String {
    for (prop in listOf("roomCode", "code", "name", "title")) {
        runCatching {
            val field = this::class.java.getDeclaredField(prop)
            field.isAccessible = true
            val v = field.get(this)?.toString().orEmpty()
            if (v.isNotBlank()) return v
        }
    }
    return id
}

private fun DormRoom.extractOccupied(): Int {
    for (prop in listOf("occupied", "currentOccupants", "occupiedBeds", "currentCount")) {
        runCatching {
            val field = this::class.java.getDeclaredField(prop)
            field.isAccessible = true
            val v = field.get(this)
            if (v is Int) return v
            if (v is Long) return v.toInt()
        }
    }
    return 0
}

private fun DormRoom.extractStatus(): String {
    for (prop in listOf("status", "state", "roomStatus")) {
        runCatching {
            val field = this::class.java.getDeclaredField(prop)
            field.isAccessible = true
            val v = field.get(this)?.toString().orEmpty()
            if (v.isNotBlank()) return v
        }
    }
    return ""
}

private fun checkRoomAvailabilityError(
    room: DormRoom?,
    roomCodeInput: String,
    previousRoomCode: String
): String? {
    if (roomCodeInput.isBlank()) return null
    if (previousRoomCode.isNotBlank() && roomCodeInput.equals(previousRoomCode, ignoreCase = true)) {
        return null
    }
    if (room == null) return null

    val statusLower = room.extractStatus().trim().lowercase()
    if (statusLower.contains("bảo trì")) {
        return "Phòng ${room.extractCode()} đang bảo trì, không thể nhận sinh viên"
    }
    val occupied = room.extractOccupied()
    if (statusLower.contains("đầy") || (room.capacity > 0 && occupied >= room.capacity)) {
        return "Phòng ${room.extractCode()} đã đầy (${occupied}/${room.capacity}), vui lòng chọn phòng khác"
    }
    return null
}

private fun parseDetailDateMillis(raw: String): Long? {
    val clean = raw.trim()
    if (clean.isEmpty()) return null
    for (pattern in listOf("dd/MM/yyyy", "yyyy-MM-dd", "dd-MM-yyyy")) {
        runCatching {
            val sdf = SimpleDateFormat(pattern, Locale.getDefault()).apply { isLenient = false }
            return sdf.parse(clean)?.time
        }
    }
    return null
}

private fun extractDetailDocTimestamp(doc: DocumentSnapshot): Long {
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
                parseDetailDateMillis(raw)?.let { return it }
            }
        }
    }
    return parseDetailDateMillis(doc.getString("createdDate").orEmpty()) ?: 0L
}

private fun isDocForDetailStudent(doc: DocumentSnapshot, student: Student): Boolean {
    val docStudentId = doc.getString("studentId").orEmpty().trim()
    val docStudentCode = doc.getString("studentCode").orEmpty().trim()
    val docName = (doc.getString("studentName") ?: doc.getString("fullName").orEmpty()).trim()

    val matchId = student.id.isNotBlank() && docStudentId.equals(student.id, ignoreCase = true)
    val matchCode = student.studentCode.isNotBlank() &&
            docStudentCode.equals(student.studentCode, ignoreCase = true)
    val matchName = student.fullName.isNotBlank() &&
            docName.equals(student.fullName, ignoreCase = true)
    return matchId || matchCode || matchName
}

private fun openAdminEditStudentDialog(
    activity: MainActivity,
    student: Student?,
    rooms: List<DormRoom>,
    onSaved: (Student) -> Unit
) {
    val dialogBinding = DialogAdminEditStudentBinding.inflate(LayoutInflater.from(activity))
    val statuses = listOf("Đang lưu trú", "Đã trả phòng", "Kết thúc lưu trú")

    val currentName = student?.fullName.orEmpty()
    val currentCode = student?.studentCode.orEmpty()
    val currentMajor = student?.majorClass.orEmpty()
    val currentPhone = student?.phone.orEmpty()
    val currentEmergency = pendingEmergencyContact
    val currentBuilding = student?.building.orEmpty()
    val currentFloor = student?.floor?.takeIf { it > 0 }?.toString().orEmpty()
    val currentRoom = student?.roomCode.orEmpty()
    val currentBed = student?.bedCode.orEmpty()
    val currentCheckIn = student?.checkInDate.orEmpty()
    val currentStatus = student?.status.orEmpty()

    dialogBinding.tvEditStudentSubtitle.text = listOfNotNull(
        currentName.takeIf { it.isNotBlank() },
        currentCode.takeIf { it.isNotBlank() }?.let { "MSSV $it" }
    ).joinToString(" · ")

    dialogBinding.etEditFullName.setText(currentName)
    dialogBinding.etEditStudentCode.setText(currentCode)
    dialogBinding.etEditMajor.setText(currentMajor)
    dialogBinding.etEditPhone.setText(currentPhone)
    dialogBinding.etEditEmergency.setText(currentEmergency)
    dialogBinding.etEditBuilding.setText(currentBuilding)
    dialogBinding.etEditFloor.setText(currentFloor)
    dialogBinding.etEditRoomCode.setText(currentRoom)
    dialogBinding.etEditBedCode.setText(currentBed)
    dialogBinding.etEditCheckIn.setText(currentCheckIn)

    dialogBinding.spEditStatus.adapter = ArrayAdapter(
        activity,
        android.R.layout.simple_spinner_dropdown_item,
        statuses
    )
    val statusIndex = statuses.indexOfFirst { it.equals(currentStatus, ignoreCase = true) }
    if (statusIndex >= 0) {
        dialogBinding.spEditStatus.setSelection(statusIndex)
    }

    val dialog = AlertDialog.Builder(activity)
        .setView(dialogBinding.root)
        .create()
    dialog.window?.setBackgroundDrawable(
        ContextCompat.getDrawable(activity, android.R.color.transparent)
            ?: ColorDrawable(Color.TRANSPARENT)
    )

    dialogBinding.btnCancelEditStudent.setOnClickListener { dialog.dismiss() }

    dialogBinding.btnSaveEditStudent.setOnClickListener {
        val newName = dialogBinding.etEditFullName.text.toString().trim()
        val newCode = dialogBinding.etEditStudentCode.text.toString().trim()
        val newMajor = dialogBinding.etEditMajor.text.toString().trim()
        val newPhone = dialogBinding.etEditPhone.text.toString().trim()
        val newEmergency = dialogBinding.etEditEmergency.text.toString().trim()
        val newBuilding = dialogBinding.etEditBuilding.text.toString().trim()
        val newFloor = dialogBinding.etEditFloor.text.toString().trim().toIntOrNull() ?: 0
        val newRoom = dialogBinding.etEditRoomCode.text.toString().trim()
        val newBed = dialogBinding.etEditBedCode.text.toString().trim()
        val newCheckIn = dialogBinding.etEditCheckIn.text.toString().trim()
        val newStatus = statuses[dialogBinding.spEditStatus.selectedItemPosition]

        if (newName.isBlank()) {
            dialogBinding.etEditFullName.error = "Vui lòng nhập họ và tên"
            dialogBinding.etEditFullName.requestFocus()
            return@setOnClickListener
        }

        val targetRoom = rooms.firstOrNull { it.extractCode().equals(newRoom, ignoreCase = true) }
        val roomError = checkRoomAvailabilityError(
            room = targetRoom,
            roomCodeInput = newRoom,
            previousRoomCode = currentRoom
        )
        if (roomError != null) {
            dialogBinding.etEditRoomCode.error = roomError
            dialogBinding.etEditRoomCode.requestFocus()
            activity.showToast(roomError)
            return@setOnClickListener
        }

        val updates = mapOf(
            "fullName" to newName,
            "studentCode" to newCode,
            "majorClass" to newMajor,
            "phone" to newPhone,
            "emergencyContact" to newEmergency,
            "building" to newBuilding,
            "floor" to newFloor,
            "roomCode" to newRoom,
            "bedCode" to newBed,
            "checkInDate" to newCheckIn,
            "status" to newStatus
        )

        val updatedStudent = (student ?: Student()).copy(
            fullName = newName,
            studentCode = newCode,
            majorClass = newMajor,
            phone = newPhone,
            building = newBuilding,
            floor = newFloor,
            roomCode = newRoom,
            bedCode = newBed,
            checkInDate = newCheckIn,
            status = newStatus
        )

        val applySuccess = {
            pendingEmergencyContact = newEmergency
            onSaved(updatedStudent)
            activity.showToast("Đã cập nhật hồ sơ sinh viên lên Firebase")
            dialog.dismiss()
        }

        val db = FirebaseFirestore.getInstance()
        val collection = db.collection("students")
        val docId = student?.id.orEmpty()

        when {
            docId.isNotBlank() -> {
                collection.document(docId)
                    .set(updates, SetOptions.merge())
                    .addOnSuccessListener { applySuccess() }
                    .addOnFailureListener { e ->
                        activity.showToast(e.message ?: "Lỗi khi cập nhật lên Firebase")
                    }
            }
            newCode.isNotBlank() -> {
                collection.whereEqualTo("studentCode", newCode)
                    .get()
                    .addOnSuccessListener { snapshot ->
                        val doc = snapshot.documents.firstOrNull()
                        if (doc != null) {
                            doc.reference.set(updates, SetOptions.merge())
                                .addOnSuccessListener { applySuccess() }
                                .addOnFailureListener { e ->
                                    activity.showToast(e.message ?: "Lỗi khi cập nhật lên Firebase")
                                }
                        } else {
                            collection.document(newCode)
                                .set(updates, SetOptions.merge())
                                .addOnSuccessListener { applySuccess() }
                                .addOnFailureListener { e ->
                                    activity.showToast(e.message ?: "Lỗi khi cập nhật lên Firebase")
                                }
                        }
                    }
                    .addOnFailureListener { e ->
                        activity.showToast(e.message ?: "Lỗi khi cập nhật lên Firebase")
                    }
            }
            else -> activity.showToast("Không tìm thấy mã hồ sơ sinh viên để cập nhật")
        }
    }

    dialog.show()
}

fun bindStudentDetailScreen(activity: MainActivity) {
    val binding = LayoutStudentDetailBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    val db = FirebaseFirestore.getInstance()
    val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    var currentStudent: Student? = pendingDetailStudent
    var cachedRooms: List<DormRoom> = emptyList()
    var transferHistoryEntries: List<DetailHistoryEntry> = emptyList()
    var timelineHistoryEntries: List<DetailHistoryEntry> = emptyList()

    fun activeStudent(): Student? = pendingDetailStudent ?: currentStudent

    val openStayHistoryScreen: () -> Unit = {
        setSelectedStudentForDetail(activeStudent())
        activity.navigateTo(DormitoryScreen.STAY_TIMELINE)
    }

    fun renderTransferHistory(student: Student?) {
        val merged = (timelineHistoryEntries + transferHistoryEntries)
            .distinctBy { "${it.title.lowercase()}|${it.subtitle.lowercase()}|${it.timestamp}" }
            .sortedByDescending { it.timestamp }

        val dynamicContainer = listOf(
            "containerTransferHistory",
            "containerStayHistory",
            "layoutTransferHistory",
            "layoutStayHistory"
        ).firstNotNullOfOrNull { propName ->
            runCatching {
                val field = binding::class.java.getDeclaredField(propName)
                field.isAccessible = true
                field.get(binding) as? ViewGroup
            }.getOrNull()
        }

        if (dynamicContainer != null) {
            dynamicContainer.removeAllViews()
            val d = activity.resources.displayMetrics.density
            if (merged.isEmpty()) {
                val tvEmpty = TextView(activity).apply {
                    text = "Chưa có lịch sử chuyển phòng trên Firebase"
                    textSize = 12f
                    setTextColor(Color.parseColor("#64748B"))
                    setPadding(0, (4 * d).toInt(), 0, (4 * d).toInt())
                }
                dynamicContainer.addView(tvEmpty)
            } else {
                merged.forEach { entry ->
                    val row = LinearLayout(activity).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(0, (6 * d).toInt(), 0, (6 * d).toInt())
                        setOnClickListener { openStayHistoryScreen() }
                    }
                    val tvTitle = TextView(activity).apply {
                        text = entry.title
                        textSize = 13f
                        setTextColor(Color.parseColor("#0F172A"))
                        paint.isFakeBoldText = true
                    }
                    val tvSub = TextView(activity).apply {
                        text = entry.subtitle
                        textSize = 12f
                        setTextColor(Color.parseColor("#64748B"))
                    }
                    row.addView(tvTitle)
                    row.addView(tvSub)
                    dynamicContainer.addView(row)
                }
            }
        }

        val roomText = student?.roomCode.orEmpty()
        val bedText = student?.bedCode.orEmpty()
        val checkInText = student?.checkInDate.orEmpty()
        val latestTransfer = merged.firstOrNull()

        if (latestTransfer != null) {
            binding.tvTimelineTitle1.text = latestTransfer.title
            binding.tvTimelineSub1.text = latestTransfer.subtitle
        } else {
            binding.tvTimelineTitle1.text = listOfNotNull(
                roomText.takeIf { it.isNotBlank() }?.let { "Nhận phòng $it" },
                bedText.takeIf { it.isNotBlank() }?.lowercase()
            ).joinToString(", ").ifBlank { "Chưa có mốc nhận phòng" }
            binding.tvTimelineSub1.text = checkInText.ifBlank { "—" }
        }
    }

    fun renderStudent(student: Student?) {
        currentStudent = student
        pendingDetailStudent = student

        val codeText = student?.studentCode.orEmpty()
        val nameText = student?.fullName.orEmpty()
        val genderText = student?.gender.orEmpty()
        val majorText = student?.majorClass.orEmpty()
        val buildingText = student?.building.orEmpty()
        val floorText = student?.floor?.takeIf { it > 0 }?.let { "Tầng $it" }.orEmpty()
        val roomText = student?.roomCode.orEmpty()
        val bedText = student?.bedCode.orEmpty()
        val phoneText = student?.phone.orEmpty()
        val emailText = student?.email.orEmpty()
        val emergencyText = pendingEmergencyContact
        val checkInText = student?.checkInDate.orEmpty()
        val stayStatusText = student?.status.takeIf { !it.isNullOrBlank() } ?: "Đang lưu trú"

        binding.tvDetailBreadcrumb.text = if (codeText.isNotBlank()) "SINH VIÊN / $codeText" else "SINH VIÊN"
        binding.tvDetailAvatar.text = detailInitials(nameText)
        binding.tvDetailName.text = nameText.ifBlank { "—" }
        binding.tvDetailMeta.text = listOfNotNull(
            codeText.takeIf { it.isNotBlank() }?.let { "MSSV $it" },
            majorText.takeIf { it.isNotBlank() }
        ).joinToString(" · ").ifBlank { "—" }

        binding.tvDetailRoomBed.text = listOfNotNull(
            buildingText.takeIf { it.isNotBlank() }?.let { "Tòa $it" },
            roomText.takeIf { it.isNotBlank() },
            bedText.takeIf { it.isNotBlank() }
        ).joinToString(" · ").ifBlank { "—" }

        binding.badgeStayStatus.text = stayStatusText
        binding.badgeGender.text = genderText.ifBlank { "—" }

        val isEnded = stayStatusText.contains("kết thúc", ignoreCase = true) ||
                stayStatusText.contains("trả phòng", ignoreCase = true)
        binding.badgeContractValid.text = if (isEnded) "Đã kết thúc lưu trú" else "Hợp đồng đang hiệu lực"

        binding.tvInfoStudentCode.text = codeText.ifBlank { "—" }
        binding.tvInfoGender.text = genderText.ifBlank { "—" }
        binding.tvInfoMajorClass.text = majorText.ifBlank { "—" }
        binding.tvInfoPhone.text = phoneText.ifBlank { "—" }
        binding.tvInfoEmail.text = emailText.ifBlank { "—" }
        binding.tvInfoEmergency.text = emergencyText.ifBlank { "—" }

        binding.tvStayBuildingFloor.text = listOfNotNull(
            buildingText.takeIf { it.isNotBlank() }?.let { "Tòa $it" },
            floorText.takeIf { it.isNotBlank() }
        ).joinToString(" / ").ifBlank { "—" }

        binding.tvStayRoomBed.text = listOfNotNull(
            roomText.takeIf { it.isNotBlank() },
            bedText.takeIf { it.isNotBlank() }
        ).joinToString(" / ").ifBlank { "—" }

        binding.tvStayCheckIn.text = checkInText.ifBlank { "—" }

        renderTransferHistory(student)
    }

    renderStudent(currentStudent)

    val studentListener = activity.repository.listenStudents(
        onResult = { list ->
            val current = activeStudent() ?: return@listenStudents
            val matched = list.firstOrNull { item ->
                (item.id.isNotBlank() && current.id.isNotBlank() && item.id == current.id) ||
                        (item.studentCode.isNotBlank() && current.studentCode.isNotBlank() &&
                                item.studentCode.equals(current.studentCode, ignoreCase = true)) ||
                        (item.id.isBlank() && item.studentCode.isBlank() &&
                                current.fullName.isNotBlank() &&
                                item.fullName.equals(current.fullName, ignoreCase = true))
            }

            if (matched != null) {
                renderStudent(matched)
            }
        },
        onError = { /* giữ dữ liệu hiện tại nếu lỗi mạng */ }
    )

    val roomListener = activity.repository.listenRooms(
        onResult = { cachedRooms = it },
        onError = {}
    )

    val transferReqListener = db.collection("transfer_requests")
        .addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            val st = activeStudent() ?: return@addSnapshotListener
            transferHistoryEntries = snapshot.documents
                .filter { isDocForDetailStudent(it, st) }
                .map { doc ->
                    val oldRoom = doc.getString("oldRoomCode") ?: doc.getString("fromRoom").orEmpty()
                    val newRoom = doc.getString("newRoomCode") ?: doc.getString("toRoom").orEmpty()
                    val newBed = doc.getString("newBedCode").orEmpty()
                    val status = doc.getString("status").orEmpty().ifBlank { "Chờ duyệt" }
                    val ts = extractDetailDocTimestamp(doc)
                    val dateStr = doc.getString("createdDate").orEmpty().ifBlank {
                        if (ts > 0L) dateFmt.format(Date(ts)) else ""
                    }
                    val roomRoute = listOfNotNull(
                        oldRoom.takeIf { it.isNotBlank() },
                        newRoom.takeIf { it.isNotBlank() }?.let {
                            if (newBed.isNotBlank()) "$it · $newBed" else it
                        }
                    ).joinToString(" → ")

                    DetailHistoryEntry(
                        id = doc.id,
                        title = "Chuyển phòng ($status)",
                        subtitle = listOfNotNull(
                            dateStr.takeIf { it.isNotBlank() }?.let { "Gửi $it" },
                            roomRoute.takeIf { it.isNotBlank() }
                        ).joinToString(" · "),
                        timestamp = ts
                    )
                }
            renderTransferHistory(st)
        }

    val stayTimelineListener = db.collection("stay_timelines")
        .addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            val st = activeStudent() ?: return@addSnapshotListener
            timelineHistoryEntries = snapshot.documents
                .filter { isDocForDetailStudent(it, st) }
                .map { doc ->
                    val ts = extractDetailDocTimestamp(doc)
                    val dateStr = if (ts > 0L) dateFmt.format(Date(ts)) else ""
                    DetailHistoryEntry(
                        id = doc.id,
                        title = doc.getString("title").orEmpty().ifBlank { "Cập nhật lưu trú" },
                        subtitle = doc.getString("subtitle").orEmpty().ifBlank { dateStr },
                        timestamp = ts
                    )
                }
            renderTransferHistory(st)
        }

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            studentListener.remove()
            roomListener.remove()
            transferReqListener.remove()
            stayTimelineListener.remove()
        }
    })

    binding.tvTimelineTitle1.setOnClickListener { openStayHistoryScreen() }
    binding.tvTimelineSub1.setOnClickListener { openStayHistoryScreen() }
    (binding.tvTimelineTitle1.parent as? View)?.setOnClickListener { openStayHistoryScreen() }
    (binding.tvTimelineTitle1.parent?.parent as? View)?.setOnClickListener { openStayHistoryScreen() }

    binding.btnBackStudentDetail.setOnClickListener {
        activity.navigateTo(DormitoryScreen.STUDENTS)
    }

    binding.btnStudentDetailMore.setOnClickListener {
        val current = activeStudent() ?: return@setOnClickListener
        val actions = arrayOf("Tạo hóa đơn", "Chuyển phòng", "Kết thúc lưu trú", "Lịch sử lưu trú")
        AlertDialog.Builder(activity)
            .setTitle("Thao tác hồ sơ sinh viên")
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> {
                        val studentId = current.id.ifBlank { current.studentCode.ifBlank { current.fullName } }
                        showCreateInvoiceDialog(
                            activity = activity,
                            studentId = studentId,
                            studentName = current.fullName,
                            roomCode = current.roomCode
                        )
                    }
                    1 -> {
                        setSelectedStudentForDetail(current)
                        activity.navigateTo(DormitoryScreen.TRANSFER_ROOM)
                    }
                    2 -> {
                        showEndStayDialog(activity, current) { reason ->
                            val targetId = current.id.ifBlank { current.studentCode }
                            activity.repository.endStudentStay(
                                studentId = targetId,
                                reason = reason,
                                onSuccess = {
                                    activity.showToast("Đã kết thúc lưu trú cho ${current.fullName}")
                                    activity.navigateTo(DormitoryScreen.STUDENTS)
                                },
                                onError = { err ->
                                    activity.showToast(err.message ?: "Không thể kết thúc lưu trú")
                                }
                            )
                        }
                    }
                    3 -> openStayHistoryScreen()
                }
            }
            .show()
    }

    binding.btnViewAllPayments.setOnClickListener {
        activity.navigateTo(DormitoryScreen.FINANCE)
    }

    binding.btnEditStudentDetail.setOnClickListener {
        openAdminEditStudentDialog(
            activity = activity,
            student = activeStudent(),
            rooms = cachedRooms,
            onSaved = { updated ->
                renderStudent(updated)
            }
        )
    }

    binding.btnTransferFromDetail.setOnClickListener {
        setSelectedStudentForDetail(activeStudent())
        activity.navigateTo(DormitoryScreen.TRANSFER_ROOM)
    }
}
