package com.sujanix.truereadlink.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.widget.Toast
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject


class ConnectivityCallback @Inject constructor(
    @ApplicationContext private val context: Context
): ConnectivityManager.NetworkCallback() {
    override fun onAvailable(network: Network) {
        super.onAvailable(network)


    }

    override fun onLost(network: Network) {
        super.onLost(network)
        Toast.makeText(context, "Internet connection lost", Toast.LENGTH_LONG).show()
    }

    override fun onUnavailable() {
        super.onUnavailable()
        Toast.makeText(context, "No Internet connection available", Toast.LENGTH_LONG).show()
    }
}