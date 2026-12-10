package com.example.qlsvien_project

import android.content.res.ColorStateList
import android.graphics.Color
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.qlsvien_project.databinding.BottomSheetAddRoomBinding
import com.example.qlsvien_project.databinding.ItemRoomBinding
import com.example.qlsvien_project.databinding.LayoutRoomManagementBinding
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

private data class DormRoomItem(
    val code: String,
    val building: String,
    val floor: Int,
    val occupied: Int,
    val capacity: Int,
    val isMaintenance: Boolean = false,
    val note: String = "",
    val memberInitials: List<String> = emptyList(),
    val extraCount: Int = 0,
    val occupiedBeds: List<String> = emptyList()
)

private fun DormRoom.isMaintenanceEffective(): Boolean {
    if (isMaintenance) return true
    val combined = "${status} ${note}".lowercase()
    return combined.contains("bảo trì") || combined.contains("sửa")
}

private fun formatBedLabel(rawBed: String): String {
    val clean = rawBed.trim()
    if (clean.isEmpty()) return ""
    val numberPart = Regex("\\d+").find(clean)?.value?.toIntOrNull()
    return if (numberPart != null) "G$numberPart" else clean
}

fun bindRoomManagementScreen(activity: MainActivity) {
    val binding = LayoutRoomManagementBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    var selectedBuilding = "ALL" // ALL, A, B, C
    var selectedFloor = 0        // 0 = Tất cả, 1, 2, 3
    var searchQuery = ""

    var firestoreRooms: List<DormRoom> = emptyList()
    var firestoreStudents: List<Student> = emptyList()
    var allRooms: List<DormRoomItem> = emptyList()

    fun updateChipStyle(chip: TextView, active: Boolean) {
        if (active) {
            chip.setBackgroundResource(R.drawable.bg_stat_icon_blue)
            chip.setTextColor(Color.parseColor("#1D63ED"))
            chip.isFakeBoldTextCompat(true)
        } else {
            chip.setBackgroundResource(R.drawable.bg_search_box)
            chip.setTextColor(Color.parseColor("#475569"))
            chip.isFakeBoldTextCompat(false)
        }
    }

    fun openEditRoomSheet(targetRoom: DormRoomItem) {
        val originalRoom = firestoreRooms.firstOrNull {
            normalizeRoomCode(it.code).equals(targetRoom.code, ignoreCase = true)
        }

        val sheetDialog = BottomSheetDialog(activity)
        val sheetBinding = BottomSheetAddRoomBinding.inflate(LayoutInflater.from(activity))
        sheetDialog.setContentView(sheetBinding.root)

        val allowedBuildings = setOf("A", "B", "C")
        var chosenBuilding = targetRoom.building.uppercase().takeIf { it in allowedBuildings }
            ?: targetRoom.code.substringBefore("-").uppercase().takeIf { it in allowedBuildings }
            ?: "A"
        var chosenFloor = targetRoom.floor.takeIf { it in 1..3 } ?: 1
        var chosenCapacity = if (targetRoom.capacity >= 6) 6 else 4
        var isMaintenance = targetRoom.isMaintenance

        sheetBinding.etRoomCodeInput.setText(targetRoom.code)
        sheetBinding.etRoomCodeInput.isEnabled = false
        sheetBinding.etRoomNote.setText(if (isMaintenance) targetRoom.note else "")

        fun refreshEditSheetChips() {
            updateChipStyle(sheetBinding.btnSheetBuildingA, chosenBuilding == "A")
            updateChipStyle(sheetBinding.btnSheetBuildingB, chosenBuilding == "B")
            updateChipStyle(sheetBinding.btnSheetBuildingC, chosenBuilding == "C")

            updateChipStyle(sheetBinding.btnSheetFloor1, chosenFloor == 1)
            updateChipStyle(sheetBinding.btnSheetFloor2, chosenFloor == 2)
            updateChipStyle(sheetBinding.btnSheetFloor3, chosenFloor == 3)

            updateChipStyle(sheetBinding.btnCap4, chosenCapacity == 4)
            updateChipStyle(sheetBinding.btnCap6, chosenCapacity == 6)

            updateChipStyle(sheetBinding.btnStatusAvailable, !isMaintenance)
            updateChipStyle(sheetBinding.btnStatusMaintenance, isMaintenance)
        }

        sheetBinding.btnSheetBuildingA.setOnClickListener { chosenBuilding = "A"; refreshEditSheetChips() }
        sheetBinding.btnSheetBuildingB.setOnClickListener { chosenBuilding = "B"; refreshEditSheetChips() }
        sheetBinding.btnSheetBuildingC.setOnClickListener { chosenBuilding = "C"; refreshEditSheetChips() }

        sheetBinding.btnSheetFloor1.setOnClickListener { chosenFloor = 1; refreshEditSheetChips() }
        sheetBinding.btnSheetFloor2.setOnClickListener { chosenFloor = 2; refreshEditSheetChips() }
        sheetBinding.btnSheetFloor3.setOnClickListener { chosenFloor = 3; refreshEditSheetChips() }

        sheetBinding.btnCap4.setOnClickListener { chosenCapacity = 4; refreshEditSheetChips() }
        sheetBinding.btnCap6.setOnClickListener { chosenCapacity = 6; refreshEditSheetChips() }

        sheetBinding.btnStatusAvailable.setOnClickListener {
            isMaintenance = false
            sheetBinding.etRoomNote.setText("")
            refreshEditSheetChips()
        }
        sheetBinding.btnStatusMaintenance.setOnClickListener {
            isMaintenance = true
            if (sheetBinding.etRoomNote.text.isNullOrBlank()) {
                sheetBinding.etRoomNote.setText(targetRoom.note.ifBlank { "Đang sửa hệ thống điện" })
            }
            refreshEditSheetChips()
        }

        sheetBinding.btnCloseSheet.setOnClickListener { sheetDialog.dismiss() }

        sheetBinding.btnConfirmAddRoom.setOnClickListener {
            if (chosenBuilding !in allowedBuildings) {
                activity.showToast("Chỉ được phép chọn tòa A, B hoặc C")
                return@setOnClickListener
            }

            if (!isMaintenance && targetRoom.occupied > chosenCapacity) {
                activity.showToast("Phòng đang có ${targetRoom.occupied} sinh viên, không thể giảm sức chứa xuống $chosenCapacity")
                return@setOnClickListener
            }

            val noteText = sheetBinding.etRoomNote.text.toString().trim()
            val statusText = when {
                isMaintenance -> "Bảo trì"
                targetRoom.occupied >= chosenCapacity -> "Đã đầy"
                else -> "Còn chỗ"
            }
            val finalNote = if (isMaintenance) {
                noteText.ifBlank { "Đang bảo trì" }
            } else {
                ""
            }

            sheetBinding.btnConfirmAddRoom.isEnabled = false

            val updatedDormRoom = (originalRoom ?: DormRoom()).copy(
                code = targetRoom.code,
                building = chosenBuilding,
                floor = chosenFloor,
                capacity = chosenCapacity,
                isMaintenance = isMaintenance,
                status = statusText,
                note = finalNote
            )

            val db = FirebaseFirestore.getInstance()
            val roomsCol = db.collection("rooms")
            val payload = mapOf(
                "code" to targetRoom.code,
                "building" to chosenBuilding,
                "floor" to chosenFloor,
                "capacity" to chosenCapacity,
                "isMaintenance" to isMaintenance,
                "status" to statusText,
                "note" to finalNote
            )

            val finishSuccess = {
                sheetDialog.dismiss()
                activity.showToast("Đã cập nhật phòng ${targetRoom.code}")
            }

            val finishError = { e: Exception ->
                sheetBinding.btnConfirmAddRoom.isEnabled = true
                activity.showToast("Lỗi cập nhật phòng: ${e.message}")
            }

            val docId = originalRoom?.resolveDocId().orEmpty()
            if (docId.isNotBlank()) {
                roomsCol.document(docId)
                    .set(payload, SetOptions.merge())
                    .addOnSuccessListener { finishSuccess() }
                    .addOnFailureListener { e -> finishError(e) }
            } else {
                roomsCol.whereEqualTo("code", targetRoom.code)
                    .get()
                    .addOnSuccessListener { snap ->
                        val doc = snap.documents.firstOrNull()
                        if (doc != null) {
                            doc.reference.set(payload, SetOptions.merge())
                                .addOnSuccessListener { finishSuccess() }
                                .addOnFailureListener { e -> finishError(e) }
                        } else {
                            activity.repository.addRoom(
                                room = updatedDormRoom,
                                onSuccess = { finishSuccess() },
                                onError = { e -> finishError(e) }
                            )
                        }
                    }
                    .addOnFailureListener { e -> finishError(e) }
            }
        }

        refreshEditSheetChips()
        sheetDialog.show()
    }

    val adapter = RoomGridAdapter(
        onItemClick = { room ->
            val statusText = when {
                room.isMaintenance -> "Bảo trì (${room.note.ifBlank { "Đang bảo trì" }})"
                room.occupied >= room.capacity -> "Đã đầy"
                else -> "Còn chỗ"
            }
            val bedsInfo = if (room.occupiedBeds.isNotEmpty() && !room.isMaintenance) {
                " • ${room.occupiedBeds.joinToString(", ")}"
            } else {
                ""
            }
            activity.showToast("Phòng ${room.code} • ${room.occupied}/${room.capacity} giường • $statusText$bedsInfo")
        },
        onMoreClick = { room ->
            openEditRoomSheet(room)
        }
    )

    binding.rvRooms.layoutManager = GridLayoutManager(activity, 2)
    binding.rvRooms.adapter = adapter

    fun applyFilters() {
        val filtered = allRooms.filter { room ->
            val matchBuilding = selectedBuilding == "ALL" || room.building == selectedBuilding
            val matchFloor = selectedFloor == 0 || room.floor == selectedFloor
            val matchQuery = searchQuery.isBlank() ||
                    room.code.contains(searchQuery, ignoreCase = true) ||
                    "Tòa ${room.building}".contains(searchQuery, ignoreCase = true)
            matchBuilding && matchFloor && matchQuery
        }

        val totalFreeBeds = filtered.filter { !it.isMaintenance }
            .sumOf { (it.capacity - it.occupied).coerceAtLeast(0) }

        binding.tvRoomHeader.text = "${filtered.size} phòng"
        binding.tvAvailableBedsSummary.text = "$totalFreeBeds giường còn trống"
        adapter.submitList(filtered)
    }

    fun refreshFilterChips() {
        updateChipStyle(binding.chipBuildingAll, selectedBuilding == "ALL")
        updateChipStyle(binding.chipBuildingA, selectedBuilding == "A")
        updateChipStyle(binding.chipBuildingB, selectedBuilding == "B")
        updateChipStyle(binding.chipBuildingC, selectedBuilding == "C")

        updateChipStyle(binding.chipFloorAll, selectedFloor == 0)
        updateChipStyle(binding.chipFloor1, selectedFloor == 1)
        updateChipStyle(binding.chipFloor2, selectedFloor == 2)
        updateChipStyle(binding.chipFloor3, selectedFloor == 3)
    }

    fun openAddRoomSheet() {
        val sheetDialog = BottomSheetDialog(activity)
        val sheetBinding = BottomSheetAddRoomBinding.inflate(LayoutInflater.from(activity))
        sheetDialog.setContentView(sheetBinding.root)

        var chosenBuilding = if (selectedBuilding in setOf("A", "B", "C")) selectedBuilding else "A"
        var chosenFloor = if (selectedFloor in 1..3) selectedFloor else 1
        var chosenCapacity = 4
        var isMaintenance = false
        var userEditedCode = false

        fun suggestCode(): String {
            val existingCodes = allRooms.map { it.code }.toSet()
            var index = 1
            while (true) {
                val candidate = "$chosenBuilding-$chosenFloor${index.toString().padStart(2, '0')}"
                if (candidate !in existingCodes) return candidate
                index++
            }
        }

        fun refreshSheetChips() {
            updateChipStyle(sheetBinding.btnSheetBuildingA, chosenBuilding == "A")
            updateChipStyle(sheetBinding.btnSheetBuildingB, chosenBuilding == "B")
            updateChipStyle(sheetBinding.btnSheetBuildingC, chosenBuilding == "C")

            updateChipStyle(sheetBinding.btnSheetFloor1, chosenFloor == 1)
            updateChipStyle(sheetBinding.btnSheetFloor2, chosenFloor == 2)
            updateChipStyle(sheetBinding.btnSheetFloor3, chosenFloor == 3)

            updateChipStyle(sheetBinding.btnCap4, chosenCapacity == 4)
            updateChipStyle(sheetBinding.btnCap6, chosenCapacity == 6)

            updateChipStyle(sheetBinding.btnStatusAvailable, !isMaintenance)
            updateChipStyle(sheetBinding.btnStatusMaintenance, isMaintenance)

            if (!userEditedCode) {
                sheetBinding.etRoomCodeInput.setText(suggestCode())
            }
        }

        sheetBinding.etRoomCodeInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (sheetBinding.etRoomCodeInput.hasFocus()) {
                    userEditedCode = true
                }
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        sheetBinding.btnSheetBuildingA.setOnClickListener { chosenBuilding = "A"; refreshSheetChips() }
        sheetBinding.btnSheetBuildingB.setOnClickListener { chosenBuilding = "B"; refreshSheetChips() }
        sheetBinding.btnSheetBuildingC.setOnClickListener { chosenBuilding = "C"; refreshSheetChips() }

        sheetBinding.btnSheetFloor1.setOnClickListener { chosenFloor = 1; refreshSheetChips() }
        sheetBinding.btnSheetFloor2.setOnClickListener { chosenFloor = 2; refreshSheetChips() }
        sheetBinding.btnSheetFloor3.setOnClickListener { chosenFloor = 3; refreshSheetChips() }

        sheetBinding.btnCap4.setOnClickListener { chosenCapacity = 4; refreshSheetChips() }
        sheetBinding.btnCap6.setOnClickListener { chosenCapacity = 6; refreshSheetChips() }

        sheetBinding.btnStatusAvailable.setOnClickListener {
            isMaintenance = false
            refreshSheetChips()
        }
        sheetBinding.btnStatusMaintenance.setOnClickListener {
            isMaintenance = true
            if (sheetBinding.etRoomNote.text.isNullOrBlank()) {
                sheetBinding.etRoomNote.setText("Đang sửa hệ thống điện")
            }
            refreshSheetChips()
        }

        sheetBinding.btnCloseSheet.setOnClickListener { sheetDialog.dismiss() }

        sheetBinding.btnConfirmAddRoom.setOnClickListener {
            val allowedBuildings = setOf("A", "B", "C")
            val rawCode = sheetBinding.etRoomCodeInput.text.toString().trim().uppercase()
            val formattedCode = normalizeRoomCode(rawCode)
            val noteText = sheetBinding.etRoomNote.text.toString().trim()

            val codePrefix = formattedCode.substringBefore("-").trim()
            if (chosenBuilding !in allowedBuildings || (codePrefix.isNotEmpty() && codePrefix !in allowedBuildings)) {
                activity.showToast("Chỉ được phép thêm phòng thuộc tòa A, B hoặc C (không hỗ trợ tòa $codePrefix)")
                return@setOnClickListener
            }

            if (formattedCode.isBlank()) {
                activity.showToast("Vui lòng nhập mã phòng")
                return@setOnClickListener
            }
            if (allRooms.any { it.code.equals(formattedCode, ignoreCase = true) }) {
                activity.showToast("Mã phòng $formattedCode đã tồn tại")
                return@setOnClickListener
            }

            sheetBinding.btnConfirmAddRoom.isEnabled = false
            val newRoom = DormRoom(
                code = formattedCode,
                building = chosenBuilding,
                floor = chosenFloor,
                capacity = chosenCapacity,
                isMaintenance = isMaintenance,
                status = if (isMaintenance) "Bảo trì" else "Còn chỗ",
                note = if (isMaintenance && noteText.isBlank()) "Đang bảo trì" else noteText
            )

            activity.repository.addRoom(
                room = newRoom,
                onSuccess = {
                    sheetDialog.dismiss()
                    activity.showToast("Đã thêm phòng $formattedCode")
                },
                onError = { e ->
                    sheetBinding.btnConfirmAddRoom.isEnabled = true
                    activity.showToast("Lỗi thêm phòng: ${e.message}")
                }
            )
        }

        refreshSheetChips()
        sheetDialog.show()
    }

    binding.chipBuildingAll.setOnClickListener { selectedBuilding = "ALL"; refreshFilterChips(); applyFilters() }
    binding.chipBuildingA.setOnClickListener { selectedBuilding = "A"; refreshFilterChips(); applyFilters() }
    binding.chipBuildingB.setOnClickListener { selectedBuilding = "B"; refreshFilterChips(); applyFilters() }
    binding.chipBuildingC.setOnClickListener { selectedBuilding = "C"; refreshFilterChips(); applyFilters() }

    binding.chipFloorAll.setOnClickListener { selectedFloor = 0; refreshFilterChips(); applyFilters() }
    binding.chipFloor1.setOnClickListener { selectedFloor = 1; refreshFilterChips(); applyFilters() }
    binding.chipFloor2.setOnClickListener { selectedFloor = 2; refreshFilterChips(); applyFilters() }
    binding.chipFloor3.setOnClickListener { selectedFloor = 3; refreshFilterChips(); applyFilters() }

    binding.etSearchRoom.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            searchQuery = s?.toString()?.trim().orEmpty()
            applyFilters()
        }
        override fun afterTextChanged(s: Editable?) = Unit
    })

    binding.btnOpenTransfers.setOnClickListener {
        activity.navigateTo(DormitoryScreen.TRANSFER_ROOM)
    }

    binding.fabAddRoom.setOnClickListener {
        openAddRoomSheet()
    }

    refreshFilterChips()
    applyFilters()

    val studentReg = activity.repository.listenStudents(
        onResult = { students ->
            firestoreStudents = students
            allRooms = buildRoomsFromFirestore(firestoreRooms, firestoreStudents)
            applyFilters()
        },
        onError = { e ->
            activity.showToast("Lỗi tải sinh viên: ${e.message}")
        }
    )

    val roomReg = activity.repository.listenRooms(
        onResult = { rooms ->
            firestoreRooms = rooms
            allRooms = buildRoomsFromFirestore(firestoreRooms, firestoreStudents)
            applyFilters()
        },
        onError = { e ->
            activity.showToast("Lỗi tải danh sách phòng: ${e.message}")
        }
    )

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            studentReg.remove()
            roomReg.remove()
        }
    })
}

private fun TextView.isFakeBoldTextCompat(bold: Boolean) {
    paint.isFakeBoldText = bold
    invalidate()
}

private fun isActiveStudentStatus(status: String): Boolean {
    val s = status.trim().lowercase()
    return !s.contains("kết thúc") && !s.contains("trả phòng") && !s.contains("rời")
}

private fun DormRoom.resolveDocId(): String {
    for (prop in listOf("id", "docId", "documentId", "code", "roomCode")) {
        runCatching {
            val field = this::class.java.getDeclaredField(prop)
            field.isAccessible = true
            val v = field.get(this)?.toString().orEmpty()
            if (v.isNotBlank()) return v
        }
    }
    return ""
}

private fun buildRoomsFromFirestore(rooms: List<DormRoom>, students: List<Student>): List<DormRoomItem> {
    val activeStudents = students.filter {
        it.roomCode.isNotBlank() && isActiveStudentStatus(it.status)
    }
    val groupedByCode = activeStudents.groupBy { normalizeRoomCode(it.roomCode) }

    val result = mutableListOf<DormRoomItem>()
    val seenCodes = mutableSetOf<String>()

    rooms.forEach { room ->
        val code = normalizeRoomCode(room.code)
        if (code.isNotBlank() && code !in seenCodes) {
            val members = groupedByCode[code].orEmpty()
            val initials = members.take(3).map { toInitials(it.fullName) }
            val extra = (members.size - 3).coerceAtLeast(0)
            val cap = if (room.capacity > 0) room.capacity else 4
            val maint = room.isMaintenanceEffective()

            val beds = if (maint) {
                emptyList()
            } else {
                members.mapNotNull { st ->
                    formatBedLabel(st.bedCode).ifBlank { null }
                }.distinct().sortedBy { bed ->
                    Regex("\\d+").find(bed)?.value?.toIntOrNull() ?: Int.MAX_VALUE
                }
            }

            result.add(
                DormRoomItem(
                    code = code,
                    building = room.building.ifBlank { code.firstOrNull()?.uppercase() ?: "A" },
                    floor = if (room.floor > 0) room.floor else 1,
                    occupied = if (maint) 0 else members.size.coerceAtMost(cap),
                    capacity = cap,
                    isMaintenance = maint,
                    note = room.note,
                    memberInitials = initials,
                    extraCount = extra,
                    occupiedBeds = beds
                )
            )
            seenCodes.add(code)
        }
    }

    return result
}

private fun normalizeRoomCode(raw: String): String {
    val clean = raw.trim().uppercase()
    if ("-" in clean) return clean
    return if (clean.length >= 2 && clean[0].isLetter()) {
        "${clean[0]}-${clean.substring(1)}"
    } else {
        clean
    }
}

private fun toInitials(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return "SV"
    if (parts.size == 1) return parts[0].take(2).uppercase()
    return (parts.first().take(1) + parts.last().take(1)).uppercase()
}

private class RoomGridAdapter(
    private val onItemClick: (DormRoomItem) -> Unit,
    private val onMoreClick: (DormRoomItem) -> Unit
) : RecyclerView.Adapter<RoomGridAdapter.RoomViewHolder>() {

    private var items: List<DormRoomItem> = emptyList()

    fun submitList(newItems: List<DormRoomItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RoomViewHolder {
        val binding = ItemRoomBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return RoomViewHolder(binding)
    }

    override fun onBindViewHolder(holder: RoomViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class RoomViewHolder(
        private val itemBinding: ItemRoomBinding
    ) : RecyclerView.ViewHolder(itemBinding.root) {

        fun bind(room: DormRoomItem) {
            itemBinding.tvRoomName.text = room.code
            itemBinding.tvRoomOccupancy.text = "${room.occupied}/${room.capacity} giường"

            val percent = if (room.capacity > 0) {
                (room.occupied * 100 / room.capacity).coerceIn(0, 100)
            } else {
                0
            }
            itemBinding.pbRoomCapacity.progress = percent

            when {
                room.isMaintenance -> {
                    itemBinding.tvRoomStatusBadge.text = "Bảo trì"
                    itemBinding.tvRoomStatusBadge.setBackgroundColor(Color.parseColor("#FEE2E2"))
                    itemBinding.tvRoomStatusBadge.setTextColor(Color.parseColor("#EF4444"))
                    itemBinding.pbRoomCapacity.progressTintList =
                        ColorStateList.valueOf(Color.parseColor("#CBD5E1"))
                }
                room.occupied >= room.capacity -> {
                    itemBinding.tvRoomStatusBadge.text = "Đã đầy"
                    itemBinding.tvRoomStatusBadge.setBackgroundColor(Color.parseColor("#F1F5F9"))
                    itemBinding.tvRoomStatusBadge.setTextColor(Color.parseColor("#64748B"))
                    itemBinding.pbRoomCapacity.progressTintList =
                        ColorStateList.valueOf(Color.parseColor("#94A3B8"))
                }
                else -> {
                    itemBinding.tvRoomStatusBadge.text = "Còn chỗ"
                    itemBinding.tvRoomStatusBadge.setBackgroundColor(Color.parseColor("#E8F8EE"))
                    itemBinding.tvRoomStatusBadge.setTextColor(Color.parseColor("#16A34A"))
                    itemBinding.pbRoomCapacity.progressTintList =
                        ColorStateList.valueOf(Color.parseColor("#1D63ED"))
                }
            }

            if (room.isMaintenance) {
                itemBinding.layoutRoomAvatars.visibility = View.GONE
                itemBinding.tvRoomMembers.visibility = View.VISIBLE
                itemBinding.tvRoomMembers.setTextColor(Color.parseColor("#EF4444"))
                itemBinding.tvRoomMembers.text = room.note.ifBlank { "Đang bảo trì" }
            } else if (room.occupiedBeds.isNotEmpty()) {
                itemBinding.tvRoomMembers.visibility = View.GONE
                itemBinding.layoutRoomAvatars.visibility = View.VISIBLE
                renderOccupiedBedChips(room.occupiedBeds)
            } else {
                itemBinding.tvRoomMembers.visibility = View.GONE
                itemBinding.layoutRoomAvatars.visibility = View.VISIBLE
                renderAvatars(room.memberInitials, room.extraCount)
            }

            itemBinding.root.setOnClickListener { onItemClick(room) }
            itemBinding.tvRoomMore.isClickable = true
            itemBinding.tvRoomMore.isFocusable = true
            itemBinding.tvRoomMore.setOnClickListener {
                onMoreClick(room)
            }

            val moreView = listOf("btnRoomMore", "btnMore", "ivRoomMore", "ivMore", "btnRoomOptions")
                .firstNotNullOfOrNull { propName ->
                    runCatching {
                        val field = itemBinding::class.java.getDeclaredField(propName)
                        field.isAccessible = true
                        field.get(itemBinding) as? View
                    }.getOrNull()
                }
            moreView?.setOnClickListener { onMoreClick(room) }
        }

        private fun renderOccupiedBedChips(beds: List<String>) {
            val container = itemBinding.layoutRoomAvatars
            container.removeAllViews()
            val ctx = container.context
            val d = ctx.resources.displayMetrics.density

            val maxVisible = 4
            val visibleBeds = beds.take(maxVisible)
            val remaining = (beds.size - maxVisible).coerceAtLeast(0)

            visibleBeds.forEachIndexed { idx, bedLabel ->
                val chip = TextView(ctx).apply {
                    text = bedLabel
                    maxLines = 1
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#1D63ED"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                    paint.isFakeBoldText = true
                    setBackgroundResource(R.drawable.bg_stat_icon_blue)
                    setPadding(
                        (6 * d).toInt(),
                        (2 * d).toInt(),
                        (6 * d).toInt(),
                        (2 * d).toInt()
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (idx > 0) marginStart = (3 * d).toInt()
                    }
                }
                container.addView(chip)
            }

            if (remaining > 0) {
                val extraChip = TextView(ctx).apply {
                    text = "+$remaining"
                    maxLines = 1
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#64748B"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                    setPadding(
                        (4 * d).toInt(),
                        (2 * d).toInt(),
                        (2 * d).toInt(),
                        (2 * d).toInt()
                    )
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginStart = (3 * d).toInt()
                    }
                }
                container.addView(extraChip)
            }
        }

        private fun renderAvatars(initialsList: List<String>, extraCount: Int) {
            val container = itemBinding.layoutRoomAvatars
            container.removeAllViews()
            val ctx = container.context
            val d = ctx.resources.displayMetrics.density
            val sizePx = (24 * d).toInt()

            initialsList.forEachIndexed { idx, code ->
                val tv = TextView(ctx).apply {
                    text = code
                    gravity = Gravity.CENTER
                    setTextColor(Color.parseColor("#1D63ED"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f)
                    paint.isFakeBoldText = true
                    setBackgroundResource(R.drawable.bg_circle_soft_blue)
                    layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                        if (idx > 0) marginStart = (-4 * d).toInt()
                    }
                }
                container.addView(tv)
            }

            if (extraCount > 0) {
                val tvExtra = TextView(ctx).apply {
                    text = "+$extraCount"
                    setTextColor(Color.parseColor("#64748B"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        marginStart = (6 * d).toInt()
                    }
                }
                container.addView(tvExtra)
            }
        }
    }
}