package com.example.qlsvien_project

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.qlsvien_project.databinding.ItemTransferRequestBinding
import com.example.qlsvien_project.databinding.LayoutTransferRoomBinding

fun bindTransferRoomScreen(activity: MainActivity) {
    val binding = LayoutTransferRoomBinding.inflate(
        LayoutInflater.from(activity),
        activity.binding.fragmentContainer,
        true
    )

    var latestStudents: List<Student> = emptyList()

    val adapter = TransferRequestAdapter(
        onApproveClick = { request ->
            activity.repository.approveTransfer(
                request = request,
                onSuccess = {
                    activity.showToast("Đã duyệt chuyển sang ${request.toRoom}")
                },
                onError = { e ->
                    activity.showToast("Lỗi duyệt yêu cầu: ${e.message}")
                }
            )
        },
        onRejectClick = { request ->
            activity.repository.rejectTransfer(
                requestId = request.id,
                onSuccess = {
                    activity.showToast("Đã từ chối yêu cầu chuyển phòng")
                },
                onError = { e ->
                    activity.showToast("Lỗi từ chối yêu cầu: ${e.message}")
                }
            )
        }
    )

    binding.rvTransferRequests.layoutManager = LinearLayoutManager(activity)
    binding.rvTransferRequests.adapter = adapter

    binding.btnCreateSampleRequest.setOnClickListener {
        val sampleStudent = latestStudents.firstOrNull()
        if (sampleStudent == null) {
            activity.showToast("Chưa có sinh viên để tạo phiếu mẫu")
            return@setOnClickListener
        }
        val targetRoom = if (sampleStudent.roomCode == "B202") "C303" else "B202"
        activity.repository.createTransferRequest(
            request = RoomTransferRequest(
                studentId = sampleStudent.id,
                studentCode = sampleStudent.studentCode,
                fullName = sampleStudent.fullName,
                fromRoom = sampleStudent.roomCode.ifBlank { "Chưa xếp" },
                toRoom = targetRoom,
                reason = "Đổi phòng theo nguyện vọng"
            ),
            onSuccess = {
                activity.showToast("Đã tạo phiếu chuyển phòng mẫu")
            },
            onError = { e ->
                activity.showToast("Lỗi tạo phiếu: ${e.message}")
            }
        )
    }

    val transferReg = activity.repository.listenTransferRequests(
        onResult = { list ->
            binding.tvTitleTransfers.text = "Duyệt chuyển phòng (${list.size})"
            adapter.submitList(list)
        },
        onError = { e ->
            activity.showToast("Lỗi tải phiếu chuyển phòng: ${e.message}")
        }
    )

    val studentReg = activity.repository.listenStudents(
        onResult = { students ->
            latestStudents = students
        }
    )

    binding.root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            transferReg.remove()
            studentReg.remove()
        }
    })
}

private class TransferRequestAdapter(
    private val onApproveClick: (RoomTransferRequest) -> Unit,
    private val onRejectClick: (RoomTransferRequest) -> Unit
) : RecyclerView.Adapter<TransferRequestAdapter.TransferViewHolder>() {

    private var items: List<RoomTransferRequest> = emptyList()

    fun submitList(newItems: List<RoomTransferRequest>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TransferViewHolder {
        val itemBinding = ItemTransferRequestBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return TransferViewHolder(itemBinding)
    }

    override fun onBindViewHolder(holder: TransferViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class TransferViewHolder(
        private val itemBinding: ItemTransferRequestBinding
    ) : RecyclerView.ViewHolder(itemBinding.root) {

        fun bind(request: RoomTransferRequest) {
            itemBinding.tvTransferStudent.text = "${request.fullName} (${request.studentCode})"
            itemBinding.tvTransferRooms.text = "Từ phòng ${request.fromRoom}  →  Sang phòng ${request.toRoom}"
            itemBinding.tvTransferReason.text = if (request.reason.isBlank()) {
                "Lý do: Không ghi chú"
            } else {
                "Lý do: ${request.reason}"
            }
            itemBinding.tvTransferStatus.text = "Trạng thái: ${request.status}"

            val isPending = request.status == "Chờ duyệt"
            itemBinding.layoutTransferActions.visibility = if (isPending) View.VISIBLE else View.GONE
            itemBinding.btnRejectTransfer.setOnClickListener { onRejectClick(request) }
            itemBinding.btnApproveTransfer.setOnClickListener { onApproveClick(request) }
        }
    }
}