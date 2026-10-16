package com.sujanix.truereadlink.ui.viewmodel


import androidx.lifecycle.ViewModel
import com.sujanix.truereadlink.utils.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    val preferences: UserPreferences
) : ViewModel()