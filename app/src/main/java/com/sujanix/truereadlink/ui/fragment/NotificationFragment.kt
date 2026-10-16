package com.sujanix.truereadlink.ui.fragment

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.sujanix.truereadlink.R
import com.sujanix.truereadlink.data.adapter.NotificationAdapter
import com.sujanix.truereadlink.databinding.NotificationFragmentBinding
import com.sujanix.truereadlink.ui.viewmodel.NotificationViewModel
import com.sujanix.truereadlink.utils.visible
import dagger.hilt.android.AndroidEntryPoint

/**
 * A [Fragment] responsible for displaying and managing notifications in the application.
 * This fragment includes a list of notifications that users can swipe to delete, and it provides an option to undo
 * the delete operation through a Snackbar.
 *
 * @property viewModel The [NotificationViewModel] instance used for managing notification-related operations.
 * @property binding The binding instance for the fragment's layout.
 * @property notificationAdapter The adapter used for displaying notifications in the RecyclerView.
 */
@AndroidEntryPoint
class NotificationFragment : Fragment(R.layout.notification_fragment){

    private val viewModel: NotificationViewModel by viewModels()
    private lateinit var binding: NotificationFragmentBinding

    val notificationAdapter = NotificationAdapter()

    /**
     * Initializes the UI elements and sets up the RecyclerView with an adapter and swipe-to-delete functionality.
     * Observes notifications from the [NotificationViewModel] and updates the RecyclerView visibility accordingly.
     * Collects notification events to show undo messages when a notification is deleted.
     *
     * @param view The root view of the fragment.
     * @param savedInstanceState A Bundle containing the saved state of the fragment.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding = NotificationFragmentBinding.bind(view)

        binding.apply {

            ivBack.setOnClickListener { findNavController().popBackStack() }
            recyclerView.apply {
                adapter = notificationAdapter
                layoutManager = LinearLayoutManager(requireContext())
                setHasFixedSize(true)
            }

            ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0,
                ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
                override fun onMove(
                    recyclerView: RecyclerView,
                    viewHolder: RecyclerView.ViewHolder,
                    target: RecyclerView.ViewHolder
                ): Boolean {
                    return false
                }

                override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                    val notification = notificationAdapter.currentList[viewHolder.adapterPosition]
                    viewModel.onTaskSwiped(notification)
                }
            }).attachToRecyclerView(recyclerView)
        }

        viewModel.notifications.observe(viewLifecycleOwner){
            if (it.isNotEmpty()){
                showRecyclerView(true)
                notificationAdapter.submitList(it)
            } else
                showRecyclerView(false)

        }

        viewLifecycleOwner.lifecycleScope.launchWhenStarted {

            viewModel.notificationEvent.collect { event->
                when(event){
                    is NotificationViewModel.NotificationsEvent.ShowUndoDeleteTaskMessage ->{
                        Snackbar.make(requireView(), "Notification deleted", Snackbar.LENGTH_LONG)
                            .setAction("Undo"){
                                viewModel.onUndoDeleteClick(event.notification)
                            }.show()
                    }
                }
            }
        }
    }

    /**
     * Toggles the visibility of the RecyclerView and the no data view based on the provided flag.
     *
     * @param isVisible If true, the RecyclerView is shown and the no data view is hidden. If false, the RecyclerView is hidden and the no data view is shown.
     */
    private fun showRecyclerView(isVisible: Boolean){
        binding.apply {
            recyclerView.visible(isVisible)
            noData.visible(!isVisible)
        }
    }
}