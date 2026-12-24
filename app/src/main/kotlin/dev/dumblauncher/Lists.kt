package dev.dumblauncher

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView

class Row(parent: ViewGroup) : RecyclerView.ViewHolder(
    LayoutInflater.from(parent.context).inflate(R.layout.row, parent, false),
) {
    val name: TextView = itemView.findViewById(R.id.name)
    val action: TextView = itemView.findViewById(R.id.action)
    val handle: TextView = itemView.findViewById(R.id.handle)
}

/** All apps, A–Z, with an optional "show hidden" line at the end. */
@SuppressLint("NotifyDataSetChanged")
class DrawerAdapter(
    private val onOpen: (App) -> Unit,
    private val onMenu: (App) -> Unit,
    private val onFooter: () -> Unit,
) : RecyclerView.Adapter<Row>() {
    var apps: List<App> = emptyList()
        private set
    private var hidden: Set<String> = emptySet()
    private var footer: String? = null
    private var letters = false

    fun show(apps: List<App>, hidden: Set<String>, footer: String?, letters: Boolean) {
        this.apps = apps
        this.hidden = hidden
        this.footer = footer
        this.letters = letters
        notifyDataSetChanged()
    }

    override fun getItemCount() = apps.size + if (footer == null) 0 else 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Row(parent).apply {
        action.textSize = 14f
        action.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        handle.visibility = View.GONE
    }

    override fun onBindViewHolder(row: Row, position: Int) {
        val app = apps.getOrNull(position)
        row.name.text = app?.label ?: footer
        row.action.text = if (letters && app != null && initial(position) != initial(position - 1)) initial(position) else ""
        row.name.textSize = if (app == null) 16f else 22f
        row.name.setTextColor(
            row.itemView.context.getColor(if (app == null || app.key in hidden) R.color.soft else R.color.light),
        )
        row.itemView.setOnClickListener { if (app == null) onFooter() else onOpen(app) }
        if (app == null) {
            row.itemView.setOnLongClickListener(null)
            row.itemView.isLongClickable = false
        } else {
            row.itemView.setOnLongClickListener { onMenu(app); true }
        }
    }

    private fun initial(position: Int) = apps.getOrNull(position)?.label?.take(1)?.uppercase()
}

/** Chosen apps on top (draggable), everything else below with a "+". */
class ArrangeAdapter(private val onChange: (List<App>) -> Unit) : RecyclerView.Adapter<Row>() {
    private var chosen: List<App> = emptyList()
    private var others: List<App> = emptyList()
    private lateinit var list: RecyclerView

    private val dragger = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
        ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0,
    ) {
        override fun getDragDirs(list: RecyclerView, row: RecyclerView.ViewHolder) =
            if (row.bindingAdapterPosition in chosen.indices) super.getDragDirs(list, row) else 0

        override fun canDropOver(list: RecyclerView, row: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder) =
            target.bindingAdapterPosition in chosen.indices

        override fun onMove(list: RecyclerView, row: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
            val from = row.bindingAdapterPosition
            val to = target.bindingAdapterPosition
            if (from !in chosen.indices || to !in chosen.indices) return false
            chosen = chosen.moved(from, to)
            notifyItemMoved(from, to)
            onChange(chosen)
            return true
        }

        override fun onSwiped(row: RecyclerView.ViewHolder, direction: Int) = Unit
    })

    fun attachTo(list: RecyclerView) {
        this.list = list
        list.adapter = this
        dragger.attachToRecyclerView(list)
    }

    @SuppressLint("NotifyDataSetChanged")
    fun show(chosen: List<App>, others: List<App>) {
        this.chosen = chosen
        this.others = others
        notifyDataSetChanged()
    }

    override fun getItemCount() = chosen.size + others.size

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Row(parent).apply {
        handle.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) dragger.startDrag(this)
            false
        }
        val toggle = View.OnClickListener { toggle(bindingAdapterPosition) }
        action.setOnClickListener(toggle)
        itemView.setOnClickListener { if (bindingAdapterPosition >= chosen.size) toggle(bindingAdapterPosition) }
    }

    override fun onBindViewHolder(row: Row, position: Int) {
        val isChosen = position < chosen.size
        val context = row.itemView.context
        val app = if (isChosen) chosen[position] else others[position - chosen.size]
        row.name.text = app.label
        row.name.setTextColor(context.getColor(if (isChosen) R.color.light else R.color.soft))
        row.action.text = if (isChosen) "×" else "+"
        row.action.contentDescription = context.getString(if (isChosen) R.string.remove else R.string.add)
        row.handle.visibility = if (isChosen) View.VISIBLE else View.INVISIBLE
    }

    private fun toggle(position: Int) {
        if (position == RecyclerView.NO_POSITION) return
        // The list follows a moved row, which would push the chosen apps out of view.
        val atTop = !list.canScrollVertically(-1)
        if (position < chosen.size) {
            val app = chosen[position]
            chosen = chosen - app
            others = searchApps(others + app, "", emptySet(), true)
            notifyItemMoved(position, chosen.size + others.indexOf(app))
            notifyItemChanged(chosen.size + others.indexOf(app))
        } else {
            val app = others[position - chosen.size]
            others = others - app
            chosen = chosen + app
            notifyItemMoved(position, chosen.size - 1)
            notifyItemChanged(chosen.size - 1)
        }
        if (atTop) list.scrollToPosition(0)
        onChange(chosen)
    }
}
