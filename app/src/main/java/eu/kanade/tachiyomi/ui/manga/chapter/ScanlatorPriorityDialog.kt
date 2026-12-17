package eu.kanade.tachiyomi.ui.manga.chapter

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.databinding.ScanlatorPriorityDialogBinding
import eu.kanade.tachiyomi.databinding.ScanlatorPriorityItemBinding
import eu.kanade.tachiyomi.util.chapter.NO_SCANLATOR
import eu.kanade.tachiyomi.util.chapter.mergeScanlatorPriority
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.materialAlertDialog
import eu.kanade.tachiyomi.util.view.setNegativeButton
import eu.kanade.tachiyomi.util.view.setPositiveButton
import eu.kanade.tachiyomi.util.view.setTitle
import yokai.i18n.MR
import yokai.util.lang.getString
import android.R as AR

fun Context.scanlatorDisplayName(key: String): String =
    if (key.isBlank()) getString(MR.strings.no_scanlator_group) else key

class ScanlatorPriorityDialog(
    private val activity: Activity,
    private val savedPriority: List<String>,
    scanlators: Collection<String>,
    private val onSave: (List<String>) -> Unit,
) {
    private val order: MutableList<String> = (
        savedPriority.filter { it in scanlators } +
            scanlators.filterNot { it in savedPriority }
                .sortedWith(compareBy<String> { it == NO_SCANLATOR }.thenBy(String.CASE_INSENSITIVE_ORDER) { it })
        ).toMutableList()

    private val binding = ScanlatorPriorityDialogBinding.inflate(activity.layoutInflater)
    private val adapter = Adapter()
    private val touchHelper = ItemTouchHelper(DragCallback())

    fun show() {
        binding.downloadOneVersion.isChecked = savedPriority.isNotEmpty()
        binding.downloadOneVersion.setOnCheckedChangeListener { _, _ -> updateListEnabled() }
        binding.scanlatorList.layoutManager = LinearLayoutManager(activity)
        binding.scanlatorList.adapter = adapter
        touchHelper.attachToRecyclerView(binding.scanlatorList)
        updateListEnabled()

        activity.materialAlertDialog()
            .setTitle(MR.strings.preferred_groups)
            .setView(binding.root)
            .setNegativeButton(AR.string.cancel, null)
            .setPositiveButton(MR.strings.save) { _, _ ->
                onSave(if (binding.downloadOneVersion.isChecked) mergeScanlatorPriority(savedPriority, order) else emptyList())
            }
            .show()
    }

    private val isEnabled get() = binding.downloadOneVersion.isChecked

    private fun updateListEnabled() {
        binding.scanlatorList.alpha = if (isEnabled) 1f else DISABLED_ALPHA
        adapter.notifyItemRangeChanged(0, order.size)
    }

    private fun move(from: Int, to: Int) {
        if (from !in order.indices || to !in order.indices || from == to) return
        order.add(to, order.removeAt(from))
        adapter.notifyItemMoved(from, to)
        adapter.notifyItemRangeChanged(minOf(from, to), kotlin.math.abs(from - to) + 1, POSITION_PAYLOAD)
    }

    private inner class Holder(val itemBinding: ScanlatorPriorityItemBinding) : RecyclerView.ViewHolder(itemBinding.root) {
        @SuppressLint("ClickableViewAccessibility")
        fun setUp() {
            itemBinding.dragHandle.setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN && isEnabled) touchHelper.startDrag(this)
                false
            }
            ViewCompat.addAccessibilityAction(itemView, activity.getString(MR.strings.move_up)) { _, _ ->
                isEnabled && bindingAdapterPosition > 0 && run {
                    move(bindingAdapterPosition, bindingAdapterPosition - 1)
                    true
                }
            }
            ViewCompat.addAccessibilityAction(itemView, activity.getString(MR.strings.move_down)) { _, _ ->
                isEnabled && bindingAdapterPosition in 0 until order.lastIndex && run {
                    move(bindingAdapterPosition, bindingAdapterPosition + 1)
                    true
                }
            }
        }

        fun bindPosition(position: Int) {
            itemBinding.position.text = (position + 1).toString()
        }
    }

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        override fun getItemCount() = order.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ScanlatorPriorityItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))
                .apply { setUp() }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.itemBinding.name.text = activity.scanlatorDisplayName(order[position])
            holder.itemBinding.dragHandle.isEnabled = isEnabled
            holder.bindPosition(position)
        }

        override fun onBindViewHolder(holder: Holder, position: Int, payloads: MutableList<Any>) {
            if (payloads.isNotEmpty() && payloads.all { it == POSITION_PAYLOAD }) {
                holder.bindPosition(position)
            } else {
                onBindViewHolder(holder, position)
            }
        }
    }

    private inner class DragCallback : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
        override fun isLongPressDragEnabled() = isEnabled

        override fun onMove(
            recyclerView: RecyclerView,
            viewHolder: RecyclerView.ViewHolder,
            target: RecyclerView.ViewHolder,
        ): Boolean {
            move(viewHolder.bindingAdapterPosition, target.bindingAdapterPosition)
            return true
        }

        override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

        override fun onSelectedChanged(viewHolder: RecyclerView.ViewHolder?, actionState: Int) {
            super.onSelectedChanged(viewHolder, actionState)
            if (actionState == ItemTouchHelper.ACTION_STATE_DRAG) {
                viewHolder?.itemView?.apply {
                    setBackgroundColor(context.getResourceColor(R.attr.colorSurface))
                    elevation = DRAG_ELEVATION_DP.dpToPx.toFloat()
                }
            }
        }

        override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
            super.clearView(recyclerView, viewHolder)
            viewHolder.itemView.background = null
            viewHolder.itemView.elevation = 0f
        }
    }

    private companion object {
        const val POSITION_PAYLOAD = "position"
        const val DISABLED_ALPHA = 0.38f
        const val DRAG_ELEVATION_DP = 4
    }
}
