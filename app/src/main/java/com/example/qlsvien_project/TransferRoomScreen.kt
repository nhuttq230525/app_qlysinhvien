package com.example.qlsvien_project

import android.app.AlertDialog
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import com.example.qlsvien_project.databinding.ItemTransferRequestBinding
import com.example.qlsvien_project.databinding.LayoutTransferRoomBinding
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class TransferRequestItem(
    val id: String = "",
    val studentId: String = "",
    val studentName: String = "",
    val studentCode: String = "",
    val oldRoomCode: String = "",
    val oldBedCode: String = "",
    val newRoomCode: String = "",
    val newBedCode: String = "",
    val reason: String = "",
    val createdDate: String = "",
    val status: String = "Chờ duyệt",
    val timestamp: Long = 0L
)

private fun DormRoom.safeRoomCode(): String {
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

private fun DormRoom.safeOccupied(): Int {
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

fun bindTransferRoomScreen(activity: MainActivity) {
    val binding = LayoutTransferRoomBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    val db = FirebaseFirestore.getInstance()
    val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    binding.tvTransferUpdatedDate.text = "Cập nhật ${dateFormat.format(Date())}"

    var allRequests: List<TransferRequestItem> = emptyList()
    var cachedStudents: List<Student> = emptyList()
    var cachedRooms: List<DormRoom> = emptyList()
    var currentStatusFilter: String = "Tất cả"

    fun normalizeStatus(raw: String): String {
        val lower = raw.trim().lowercase()
        return when {
            lower.contains("đã duyệt") || lower.contains("approved") -> "Đã duyệt"
            lower.contains("từ chối") || lower.contains("rejected") -> "Từ chối"
            else -> "Chờ duyệt"
        }
    }

    fun approveRequest(req: TransferRequestItem) {
        if (req.id.isBlank()) {
            activity.showToast("Thiếu mã yêu cầu để duyệt")
            return
        }

        val reqRef = db.collection("transfer_requests").document(req.id)
        val matchedStudent = cachedStudents.firstOrNull {
            (req.studentId.isNotBlank() && it.id == req.studentId) ||
                    (req.studentCode.isNotBlank() && it.studentCode == req.studentCode)
        }
        val oldRoom = cachedRooms.firstOrNull { it.safeRoomCode().equals(req.oldRoomCode, ignoreCase = true) }
        val newRoom = cachedRooms.firstOrNull { it.safeRoomCode().equals(req.newRoomCode, ignoreCase = true) }

        val targetBuilding = newRoom?.building?.ifBlank { req.newRoomCode.substringBefore("-", "A") }
            ?: req.newRoomCode.substringBefore("-", "A")
        val targetFloor = newRoom?.floor ?: (req.newRoomCode.substringAfter("-", "101").take(1).toIntOrNull() ?: 1)

        db.runTransaction { transaction ->
            transaction.update(reqRef, "status", "Đã duyệt")

            if (matchedStudent != null && matchedStudent.id.isNotBlank()) {
                val studentRef = db.collection("students").document(matchedStudent.id)
                transaction.update(
                    studentRef,
                    mapOf(
                        "roomCode" to req.newRoomCode,
                        "bedCode" to req.newBedCode,
                        "building" to targetBuilding,
                        "floor" to targetFloor
                    )
                )
            }

            val oldOccupied = oldRoom?.safeOccupied() ?: 0
            if (oldRoom != null && oldRoom.id.isNotBlank() && oldOccupied > 0) {
                val oldRoomRef = db.collection("rooms").document(oldRoom.id)
                val nextOldOcc = (oldOccupied - 1).coerceAtLeast(0)
                transaction.update(
                    oldRoomRef,
                    mapOf(
                        "occupied" to nextOldOcc,
                        "status" to if (nextOldOcc >= oldRoom.capacity) "Đầy" else "Còn chỗ"
                    )
                )
            }

            if (newRoom != null && newRoom.id.isNotBlank()) {
                val newRoomRef = db.collection("rooms").document(newRoom.id)
                val newOccupied = newRoom.safeOccupied()
                val nextNewOcc = (newOccupied + 1).coerceAtMost(newRoom.capacity.coerceAtLeast(1))
                transaction.update(
                    newRoomRef,
                    mapOf(
                        "occupied" to nextNewOcc,
                        "status" to if (nextNewOcc >= newRoom.capacity) "Đầy" else "Còn chỗ"
                    )
                )
            }
            null
        }.addOnSuccessListener {
            val todayStr = dateFormat.format(Date())
            db.collection("stay_timelines").add(
                mapOf(
                    "studentId" to (matchedStudent?.id ?: req.studentId),
                    "studentCode" to req.studentCode,
                    "studentName" to req.studentName,
                    "title" to "Chuyển từ ${req.oldRoomCode} sang ${req.newRoomCode}, ${req.newBedCode.lowercase()}",
                    "subtitle" to "$todayStr · Lý do: ${req.reason}",
                    "type" to "transfer",
                    "timestamp" to System.currentTimeMillis()
                )
            )
            activity.showToast("Đã duyệt chuyển phòng cho ${req.studentName}")
            if (matchedStudent != null) {
                setSelectedStudentForDetail(
                    matchedStudent.copy(
                        roomCode = req.newRoomCode,
                        bedCode = req.newBedCode,
                        building = targetBuilding,
                        floor = targetFloor
                    )
                )
            }
            activity.navigateTo(DormitoryScreen.STAY_TIMELINE)
        }.addOnFailureListener { e ->
            activity.showToast(e.message ?: "Không thể duyệt yêu cầu chuyển phòng")
        }
    }

    fun rejectRequest(req: TransferRequestItem) {
        if (req.id.isBlank()) return
        db.collection("transfer_requests")
            .document(req.id)
            .update("status", "Từ chối")
            .addOnSuccessListener {
                activity.showToast("Đã từ chối yêu cầu của ${req.studentName}")
            }
            .addOnFailureListener { e ->
                activity.showToast(e.message ?: "Lỗi khi cập nhật trạng thái")
            }
    }

    fun renderRequests() {
        val pendingCount = allRequests.count { normalizeStatus(it.status) == "Chờ duyệt" }
        val approvedCount = allRequests.count { normalizeStatus(it.status) == "Đã duyệt" }
        val rejectedCount = allRequests.count { normalizeStatus(it.status) == "Từ chối" }

        binding.badgeStatPending.text = pendingCount.toString()
        binding.tvStatPendingCount.text = pendingCount.toString()

        binding.badgeStatApproved.text = approvedCount.toString()
        binding.tvStatApprovedCount.text = approvedCount.toString()

        binding.badgeStatRejected.text = rejectedCount.toString()
        binding.tvStatRejectedCount.text = rejectedCount.toString()

        val filtered = if (currentStatusFilter == "Tất cả") {
            allRequests
        } else {
            allRequests.filter { normalizeStatus(it.status) == currentStatusFilter }
        }

        binding.tvTransferListCounter.text = "${filtered.size} / ${allRequests.size} yêu cầu"
        binding.containerTransferRequests.removeAllViews()

        if (filtered.isEmpty()) {
            binding.tvTransferEmptyState.visibility = View.VISIBLE
            return
        }
        binding.tvTransferEmptyState.visibility = View.GONE

        val inflater = LayoutInflater.from(activity)
        filtered.forEach { req ->
            val itemBinding = ItemTransferRequestBinding.inflate(
                inflater,
                binding.containerTransferRequests,
                false
            )
            val statusLabel = normalizeStatus(req.status)

            itemBinding.tvReqStudentName.text = req.studentName.ifBlank { "Sinh viên" }
            itemBinding.tvReqStudentCode.text = "MSSV ${req.studentCode}"
            itemBinding.tvReqOldRoomBed.text = "${req.oldRoomCode} · ${req.oldBedCode}"
            itemBinding.tvReqNewRoomBed.text = "${req.newRoomCode} · ${req.newBedCode}"
            itemBinding.tvReqReason.text = req.reason.ifBlank { "Thay đổi nhu cầu lưu trú" }
            itemBinding.tvReqCreatedDate.text = req.createdDate.ifBlank { dateFormat.format(Date()) }

            itemBinding.badgeReqStatus.text = statusLabel
            when (statusLabel) {
                "Đã duyệt" -> {
                    itemBinding.badgeReqStatus.setBackgroundColor(Color.parseColor("#DCFCE7"))
                    itemBinding.badgeReqStatus.setTextColor(Color.parseColor("#16A34A"))
                }
                "Từ chối" -> {
                    itemBinding.badgeReqStatus.setBackgroundColor(Color.parseColor("#FEE2E2"))
                    itemBinding.badgeReqStatus.setTextColor(Color.parseColor("#DC2626"))
                }
                else -> {
                    itemBinding.badgeReqStatus.setBackgroundColor(Color.parseColor("#FEF3C7"))
                    itemBinding.badgeReqStatus.setTextColor(Color.parseColor("#D97706"))
                }
            }

            val isPending = statusLabel == "Chờ duyệt"
            itemBinding.btnApproveTransfer.isEnabled = isPending
            itemBinding.btnRejectTransfer.isEnabled = isPending
            itemBinding.btnApproveTransfer.alpha = if (isPending) 1f else 0.5f
            itemBinding.btnRejectTransfer.alpha = if (isPending) 1f else 0.5f

            itemBinding.btnApproveTransfer.setOnClickListener {
                AlertDialog.Builder(activity)
                    .setTitle("Xác nhận duyệt chuyển phòng")
                    .setMessage("Duyệt cho ${req.studentName} chuyển từ ${req.oldRoomCode} sang ${req.newRoomCode}?")
                    .setPositiveButton("Duyệt") { _, _ -> approveRequest(req) }
                    .setNegativeButton("Hủy", null)
                    .show()
            }

            itemBinding.btnRejectTransfer.setOnClickListener {
                AlertDialog.Builder(activity)
                    .setTitle("Từ chối yêu cầu")
                    .setMessage("Từ chối yêu cầu chuyển phòng của ${req.studentName}?")
                    .setPositiveButton("Từ chối") { _, _ -> rejectRequest(req) }
                    .setNegativeButton("Hủy", null)
                    .show()
            }

            binding.containerTransferRequests.addView(itemBinding.root)
        }
    }

    fun showCreateTransferDialog() {
        val activeStudents = cachedStudents.filter {
            !it.status.contains("kết thúc", ignoreCase = true)
        }
        val availableRooms = cachedRooms.filter { it.safeOccupied() < it.capacity }

        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }

        val lblStudent = TextView(activity).apply {
            text = "Chọn sinh viên cần chuyển phòng"
            textSize = 12f
            setTextColor(Color.parseColor("#4B5563"))
        }
        val spStudent = Spinner(activity)
        val studentLabels = if (activeStudents.isNotEmpty()) {
            activeStudents.map { "${it.fullName} (${it.studentCode}) - ${it.roomCode}" }
        } else {
            listOf("Chưa có sinh viên trên Firebase")
        }
        spStudent.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, studentLabels)

        val lblRoom = TextView(activity).apply {
            text = "Phòng mới (còn trống)"
            textSize = 12f
            setTextColor(Color.parseColor("#4B5563"))
            setPadding(0, 16, 0, 0)
        }
        val spRoom = Spinner(activity)
        val roomLabels = if (availableRooms.isNotEmpty()) {
            availableRooms.map {
                val emptySlots = (it.capacity - it.safeOccupied()).coerceAtLeast(0)
                "${it.safeRoomCode()} (Tòa ${it.building} · còn $emptySlots chỗ)"
            }
        } else {
            listOf("Nhập mã phòng mới bên dưới")
        }
        spRoom.adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, roomLabels)

        val etManualRoom = EditText(activity).apply {
            hint = "Hoặc nhập mã phòng mới (VD: A-104)"
            visibility = if (availableRooms.isEmpty()) View.VISIBLE else View.GONE
        }

        val etNewBed = EditText(activity).apply {
            hint = "Giường mới (VD: Giường 03)"
            setText("Giường 01")
        }

        val etReason = EditText(activity).apply {
            hint = "Lý do chuyển phòng (VD: Gần bạn học)"
        }

        container.addView(lblStudent)
        container.addView(spStudent)
        container.addView(lblRoom)
        container.addView(spRoom)
        container.addView(etManualRoom)
        container.addView(etNewBed)
        container.addView(etReason)

        AlertDialog.Builder(activity)
            .setTitle("Tạo yêu cầu chuyển phòng")
            .setView(container)
            .setPositiveButton("Gửi yêu cầu") { _, _ ->
                if (activeStudents.isEmpty()) {
                    activity.showToast("Vui lòng thêm sinh viên trước khi tạo yêu cầu")
                    return@setPositiveButton
                }
                val selectedStudent = activeStudents[spStudent.selectedItemPosition]
                val targetRoomCode = if (availableRooms.isNotEmpty()) {
                    availableRooms[spRoom.selectedItemPosition].safeRoomCode()
                } else {
                    etManualRoom.text.toString().trim()
                }
                val targetBedCode = etNewBed.text.toString().trim().ifBlank { "Giường 01" }
                val reasonText = etReason.text.toString().trim().ifBlank { "Thay đổi nhu cầu lưu trú" }

                if (targetRoomCode.isBlank()) {
                    activity.showToast("Vui lòng chọn hoặc nhập phòng mới")
                    return@setPositiveButton
                }
                if (targetRoomCode.equals(selectedStudent.roomCode, ignoreCase = true)) {
                    activity.showToast("Phòng mới phải khác phòng hiện tại (${selectedStudent.roomCode})")
                    return@setPositiveButton
                }

                val payload = hashMapOf(
                    "studentId" to selectedStudent.id,
                    "studentName" to selectedStudent.fullName,
                    "studentCode" to selectedStudent.studentCode,
                    "oldRoomCode" to selectedStudent.roomCode.ifBlank { "A-101" },
                    "oldBedCode" to selectedStudent.bedCode.ifBlank { "Giường 01" },
                    "newRoomCode" to targetRoomCode,
                    "newBedCode" to targetBedCode,
                    "reason" to reasonText,
                    "createdDate" to dateFormat.format(Date()),
                    "status" to "Chờ duyệt",
                    "timestamp" to System.currentTimeMillis()
                )

                db.collection("transfer_requests")
                    .add(payload)
                    .addOnSuccessListener {
                        activity.showToast("Đã tạo yêu cầu chuyển phòng lên Firebase")
                    }
                    .addOnFailureListener { e ->
                        activity.showToast(e.message ?: "Không thể tạo yêu cầu")
                    }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    // Listeners Firebase Realtime
    val reqListener = db.collection("transfer_requests")
        .addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            allRequests = snapshot.documents.map { doc ->
                TransferRequestItem(
                    id = doc.id,
                    studentId = doc.getString("studentId") ?: "",
                    studentName = doc.getString("studentName") ?: "",
                    studentCode = doc.getString("studentCode") ?: "",
                    oldRoomCode = doc.getString("oldRoomCode") ?: "",
                    oldBedCode = doc.getString("oldBedCode") ?: "",
                    newRoomCode = doc.getString("newRoomCode") ?: "",
                    newBedCode = doc.getString("newBedCode") ?: "",
                    reason = doc.getString("reason") ?: "",
                    createdDate = doc.getString("createdDate") ?: "",
                    status = doc.getString("status") ?: "Chờ duyệt",
                    timestamp = doc.getLong("timestamp") ?: 0L
                )
            }.sortedByDescending { it.timestamp }
            renderRequests()
        }

    val studentListener = activity.repository.listenStudents(
        onResult = { cachedStudents = it },
        onError = {}
    )

    val roomListener = activity.repository.listenRooms(
        onResult = { cachedRooms = it },
        onError = {}
    )

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            reqListener.remove()
            studentListener.remove()
            roomListener.remove()
        }
    })

    // Bộ lọc theo thẻ thống kê
    binding.cardFilterPending.setOnClickListener {
        currentStatusFilter = if (currentStatusFilter == "Chờ duyệt") "Tất cả" else "Chờ duyệt"
        renderRequests()
    }
    binding.cardFilterApproved.setOnClickListener {
        currentStatusFilter = if (currentStatusFilter == "Đã duyệt") "Tất cả" else "Đã duyệt"
        renderRequests()
    }
    binding.cardFilterRejected.setOnClickListener {
        currentStatusFilter = if (currentStatusFilter == "Từ chối") "Tất cả" else "Từ chối"
        renderRequests()
    }

    binding.btnTransferMore.setOnClickListener {
        val filters = arrayOf("Tất cả yêu cầu", "Chờ duyệt", "Đã duyệt", "Từ chối")
        AlertDialog.Builder(activity)
            .setTitle("Lọc danh sách yêu cầu")
            .setItems(filters) { _, which ->
                currentStatusFilter = when (which) {
                    1 -> "Chờ duyệt"
                    2 -> "Đã duyệt"
                    3 -> "Từ chối"
                    else -> "Tất cả"
                }
                renderRequests()
            }
            .show()
    }

    binding.btnCreateTransferRequest.setOnClickListener {
        showCreateTransferDialog()
    }

    binding.btnBackTransfer.setOnClickListener {
        activity.navigateTo(DormitoryScreen.ROOMS)
    }

    // Bottom Navigation
    binding.navTransferOverview.setOnClickListener { activity.navigateTo(DormitoryScreen.OVERVIEW) }
    binding.navTransferStudents.setOnClickListener { activity.navigateTo(DormitoryScreen.STUDENTS) }
    binding.navTransferRooms.setOnClickListener { activity.navigateTo(DormitoryScreen.ROOMS) }
    binding.navTransferAccount.setOnClickListener { activity.navigateTo(DormitoryScreen.ACCOUNT) }
}