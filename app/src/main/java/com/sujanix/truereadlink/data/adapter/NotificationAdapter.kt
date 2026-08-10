package com.sujanix.truereadlink.data.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.local.entity.Notification
import com.sujanix.truereadlink.databinding.RowNotificationBinding
import com.sujanix.truereadlink.utils.visible


/**
 * Adapter class for displaying a list of notifications in a RecyclerView.
 *
 * This adapter uses the ListAdapter class to efficiently update the RecyclerView,
 * utilizing a DiffUtil.ItemCallback to handle item differences. It binds `Notification`
 * objects to the view and manages the display of images and their visibility states.
 */
class NotificationAdapter : ListAdapter<Notification, NotificationAdapter.ViewHolder>(DiffCallback()) {

    /**
     * ViewHolder class for holding and binding the view for each notification item.
     *
     * @param binding The layout binding for the row item.
     */
    inner class ViewHolder(
        private val binding: RowNotificationBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            binding.apply {
                root.setOnClickListener {
                    val position = adapterPosition
                    if (position != RecyclerView.NO_POSITION) {
                        val notification = getItem(position)
                        if (notification.image.isNotEmpty()) {
                            ivNotification.visible(false)
                            arrowDown.visible(true)
                        }
                    }
                }
                arrowDown.setOnClickListener {
                    val position = adapterPosition
                    if (position != RecyclerView.NO_POSITION) {
                        ivNotification.visible(true)
                        arrowDown.visible(false)
                    }
                }
            }
        }

        /**
         * Binds the notification data to the view elements.
         *
         * @param notification The notification data to bind to the view.
         */
        fun bind(notification: Notification) {
            binding.apply {
                notificationTitle.text = notification.title
                notificationMessage.text = notification.message
                notificationDate.text = notification.createdDateFormatted

                if (notification.image.isNotEmpty()) {
                    Glide.with(itemView)
                        .load(notification.image)
                        .transition(DrawableTransitionOptions.withCrossFade())
                        .placeholder(R.drawable.placeholder)
                        .error(R.drawable.placeholder)
                        .into(ivNotification)
                    arrowDown.visible(true)
                }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = RowNotificationBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val currentItem = getItem(position)
        holder.bind(currentItem)
    }

    override fun getItemId(position: Int): Long {
        return position.toLong()
    }

    override fun getItemViewType(position: Int): Int {
        return position
    }

    /**
     * DiffUtil callback for calculating differences between old and new items.
     */
    class DiffCallback : DiffUtil.ItemCallback<Notification>() {
        override fun areItemsTheSame(oldItem: Notification, newItem: Notification) =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: Notification, newItem: Notification) =
            oldItem == newItem
    }
}
