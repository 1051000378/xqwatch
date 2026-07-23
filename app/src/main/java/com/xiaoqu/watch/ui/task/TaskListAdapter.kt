package com.xiaoqu.watch.ui.task

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.xiaoqu.watch.R
import com.xiaoqu.watch.data.task.TaskItem

/**
 * 任务列表 RecyclerView 适配器
 * 显示任务卡片：任务名 + 地点+时间 + 积分+状态标签
 */
class TaskListAdapter(
    private val onItemClick: (TaskItem) -> Unit
) : RecyclerView.Adapter<TaskListAdapter.TaskViewHolder>() {

    private val tasks = mutableListOf<TaskItem>()

    /** 更新数据 */
    fun submitList(newTasks: List<TaskItem>) {
        tasks.clear()
        tasks.addAll(newTasks)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TaskViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_task_card, parent, false)
        return TaskViewHolder(view)
    }

    override fun onBindViewHolder(holder: TaskViewHolder, position: Int) {
        holder.bind(tasks[position])
    }

    override fun getItemCount(): Int = tasks.size

    inner class TaskViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val tvTaskName: TextView = view.findViewById(R.id.tvTaskName)
        private val tvTaskSub: TextView = view.findViewById(R.id.tvTaskSub)
        private val tvPoints: TextView = view.findViewById(R.id.tvPoints)
        private val tvStatus: TextView = view.findViewById(R.id.tvStatus)

        fun bind(task: TaskItem) {
            // 任务名（queryTaskIds 返回 name 字段）
            tvTaskName.text = task.displayName

            // 地点 + 时间
            val sub = StringBuilder()
            if (task.positionName.isNotEmpty()) sub.appendLine(task.positionName)
            if (task.beginTime.isNotEmpty()) sub.append(task.beginTime)
            tvTaskSub.text = sub.toString()

            // 积分
            tvPoints.text = if (task.point > 0) "+${task.point}" else ""

            // 状态标签
            val context = itemView.context
            when (task.status) {
                2 -> {
                    tvStatus.text = "待抢单"
                    tvStatus.setTextColor(context.getColor(R.color.primary))
                    tvStatus.setBackgroundResource(R.drawable.bg_pill_blue)
                }
                3 -> {
                    tvStatus.text = "待打卡"
                    tvStatus.setTextColor(context.getColor(R.color.warning))
                    tvStatus.setBackgroundResource(R.drawable.bg_pill_orange)
                }
                4 -> {
                    tvStatus.text = "进行中"
                    tvStatus.setTextColor(context.getColor(R.color.success))
                    tvStatus.setBackgroundResource(R.drawable.bg_pill_green)
                }
                else -> {
                    tvStatus.text = "已完成"
                    tvStatus.setTextColor(context.getColor(R.color.text_secondary))
                    tvStatus.background = null
                }
            }

            // 点击事件
            itemView.setOnClickListener { onItemClick(task) }
        }
    }
}
